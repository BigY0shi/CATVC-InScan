package com.example.shop

import com.countryatv.core.LabelContent
import com.countryatv.core.LabelPayload
import com.countryatv.core.LabelSpec
import com.countryatv.core.UnitStatus
import com.countryatv.core.Vin
import com.example.data.AppDatabase
import com.example.data.MoveResult
import com.example.data.OutboxEntry
import com.example.data.ScanLookup
import com.example.data.ShopUnitEntity
import com.example.label.LabelSettings
import com.example.network.NhtsaClient
import com.example.platform.SettingsFactory
import com.example.time.Instant
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.io.IOException

// Everything the InScan screens do with the shop: this phone's connection and sign-in, its copy of
// the inventory and the queue of changes waiting to send, check-in, scan lookups, tags and reports.
// Shared by Android (owned by InventoryViewModel, in its viewModelScope) and iOS (owned by the app).
class ShopModel(
    val database: AppDatabase,
    val client: ShopClient,
    private val labelSettings: LabelSettings,
    private val scope: CoroutineScope,
) {
    constructor(database: AppDatabase, settings: SettingsFactory, allowPlainHttp: Boolean, scope: CoroutineScope) : this(
        database,
        ShopClient(settings.open(ShopClient.PREFS_NAME), allowPlainHttp),
        LabelSettings(settings.open(LabelSettings.PREFS_NAME)),
        scope,
    )

    val dao = database.shopDao()
    val sync = ShopSync(dao, client)

    // ---- Shop system: connection, sync, and this phone's copy of the inventory ----

    val connection: StateFlow<ConnectionState> = client.state

    // Reports and My history read straight from the shop system (online only, D-RS3). The client
    // still holds the tokens; screens only get these calls.
    val reports: ReportsApi get() = client

    val shopUnits: StateFlow<List<ShopUnitEntity>> = dao.units()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    // This phone's copy of the shop's units, for the rebuilt screens (Home, Stock, Scan).
    val units: StateFlow<List<ShopUnitEntity>> = shopUnits

    // When this phone last both sent and received from the shop system. Null until the first
    // round that reached it. Home's status strip shows it ("Up to date at 2:14 pm").
    private val _lastSyncedAt = MutableStateFlow<Instant?>(null)
    val lastSyncedAt: StateFlow<Instant?> = _lastSyncedAt.asStateFlow()


    val outbox: StateFlow<List<OutboxEntry>> = dao.outboxFlow()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    // Why the last attempt to reach the shop system stopped (no signal, needs sign-in). Null when it worked.
    private val _syncProblem = MutableStateFlow<String?>(null)
    val syncProblem: StateFlow<String?> = _syncProblem.asStateFlow()

    // A one-off message for the employee (shown once, then cleared with consumeNotice).
    val mutableNotice = MutableStateFlow<String?>(null)
    private val _notice get() = mutableNotice
    val notice: StateFlow<String?> = _notice.asStateFlow()
    fun consumeNotice() { _notice.value = null }

    fun addressProblem(url: String): String? = client.problemWithAddress(url)

    // Returns null when this phone is now set up, otherwise what went wrong in plain words.
    suspend fun connect(serverUrl: String, setupCode: String, phoneLabel: String): String? =
        when (val r = client.enroll(serverUrl, setupCode, phoneLabel)) {
            is ShopResult.Ok -> null
            is ShopResult.Refused -> r.message
            is ShopResult.NotSignedIn -> r.message
            is ShopResult.Unreachable -> r.message
        }

    suspend fun employeeNames(): ShopResult<List<String>> = client.employeeNames()

    suspend fun signIn(name: String, pin: String): String? =
        when (val r = client.signIn(name, pin)) {
            is ShopResult.Ok -> { syncSoon(); null }
            is ShopResult.Refused -> r.message
            is ShopResult.NotSignedIn -> r.message
            is ShopResult.Unreachable -> r.message
        }

    // The sign-in gate needs the shop system's own answer (wrong PIN, locked, unreachable) to pick
    // its screen, not just the message.
    suspend fun trySignIn(name: String, pin: String): ShopResult<Unit> =
        client.signIn(name, pin).also { if (it is ShopResult.Ok) syncSoon() }

    fun signOut() = client.signOut()

    fun syncSoon() {
        scope.launch { runSync() }
    }

    // One round: send what's waiting, oldest first, then fetch the shop system's latest copy.
    suspend fun runSync() {
        if (!connection.value.enrolled || connection.value.signedInAs == null) return
        val report = sync.syncNow()
        _syncProblem.value = report.stoppedBecause
        if (report.stoppedBecause == null) _lastSyncedAt.value = Instant.now()
        if (report.overlapped.isNotEmpty()) {
            _notice.value = "Someone else changed ${report.overlapped.size} of these items just before you. " +
                "Your change was saved on top of theirs; the earlier details are kept in the shop's history."
        }
    }

    // ---- Changes the shop system refused ----

    fun itemName(itemId: String): String =
        shopUnits.value.firstOrNull { it.id == itemId }?.let { listOfNotNull(it.year?.toString(), it.make, it.model).joinToString(" ") }
            ?: itemId

    fun retryChange(entry: OutboxEntry) {
        scope.launch { sync.retry(entry); runSync() }
    }

    // For a VIN that fails the check-digit test: the employee looked at the frame and it matches.
    fun retryWithVinMatchingFrame(entry: OutboxEntry) {
        scope.launch {
            val unit = sync.newUnitIn(entry)
            val edits = sync.editsIn(entry)
            when {
                unit != null -> sync.retry(entry, correctedUnit = unit.copy(vinFrameVerified = true))
                edits != null -> sync.retry(entry, correctedEdits = edits.copy(vinFrameVerified = true))
                else -> sync.retry(entry)
            }
            runSync()
        }
    }

    // Only from an explicit "Throw this change away" button, after the employee confirmed.
    fun discardChange(entry: OutboxEntry) {
        scope.launch { sync.discard(entry) }
    }

    private val _labelSpec = MutableStateFlow(labelSettings.load())
    val labelSpec: StateFlow<LabelSpec> = _labelSpec.asStateFlow()

    fun saveLabelSpec(spec: LabelSpec) {
        labelSettings.save(spec)
        _labelSpec.value = labelSettings.load()
    }

    fun labelContentFor(unit: ShopUnitEntity) = LabelContent(
        id = unit.id, make = unit.make, model = unit.model, subModel = unit.subModel,
        year = unit.year?.toString().orEmpty(), color = unit.color, unitType = unit.unitType, vin = unit.vin.orEmpty()
    )

    // The label image went to another app to print. Recorded as "shared": the confirm-scan, not
    // this, is the proof a readable label is on the box.
    fun recordLabelShared(unit: ShopUnitEntity, reprintReason: String) {
        scope.launch {
            sync.logTagPrinted(unit.id, LabelPayload.encode(labelContentFor(unit)), printedVia = "shared", reprintReason = reprintReason)
            runSync()
        }
    }

    // ---- Check in a unit (ui/checkin) ----

    // The unit on this phone that already has this VIN or serial, if any.
    suspend fun unitWithVin(vin: String): ShopUnitEntity? = dao.unitByVin(vin)

    sealed class VinLookup {
        data class Found(val make: String?, val model: String?, val year: String?, val bodyClass: String?) : VinLookup()
        object Nothing : VinLookup()
        object Offline : VinLookup()
        object Failed : VinLookup()
    }

    // The NHTSA vPIC lookup on its own: it returns what came back and touches no form fields, so
    // the check-in flow decides what to fill (empty fields only).
    suspend fun lookUpVin(vin: String): VinLookup = try {
        val d = NhtsaClient.decodeVinDetails(vin)
        fun clean(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Not Applicable", ignoreCase = true) && it != "0" }
        val make = clean(d?.make)?.lowercase()?.split(" ")?.joinToString(" ") { w -> w.replaceFirstChar { it.titlecase() } }
        if (d == null || (make == null && clean(d.model) == null && clean(d.modelYear) == null)) VinLookup.Nothing
        else VinLookup.Found(make, clean(d.model), clean(d.modelYear), clean(d.bodyClass))
    } catch (e: IOException) {
        VinLookup.Offline
    } catch (e: Exception) {
        VinLookup.Failed
    }

    sealed class CheckInSave {
        data class Saved(val unit: ShopUnitEntity) : CheckInSave()
        data class Duplicate(val unit: ShopUnitEntity) : CheckInSave()
    }

    // Saves a new unit as Incoming and queues it to send, in one transaction; works offline.
    // Idempotent on the unit ID made when the flow opened, so a double tap or a restored screen
    // can't make two units. Duplicates are checked one last time here.
    suspend fun checkIn(unit: NewUnit): CheckInSave {
        dao.unit(unit.id)?.let { return CheckInSave.Saved(it) }
        val vin = unit.vin?.let { Vin.normalize(it) }?.takeIf { it.isNotEmpty() }
        if (vin != null) dao.unitByVin(vin)?.takeIf { it.id != unit.id }?.let { return CheckInSave.Duplicate(it) }
        val saved = database.useWriterConnection { c -> c.immediateTransaction { sync.logNew(unit) } }
        syncSoon()
        return CheckInSave.Saved(saved)
    }

    // ---- The unit screen (stock/{unitId}) ----

    // Opening a unit always asks the shop system for its latest copy. Returns null when it answered
    // (or simply doesn't know the unit), otherwise why it couldn't be checked, in plain words.
    suspend fun refreshUnit(id: String): String? = when (val r = sync.findOnServer(id)) {
        is ShopResult.Ok -> null
        is ShopResult.Refused -> if (r.code == "ITEM_NOT_FOUND") null else r.message
        is ShopResult.NotSignedIn -> r.message
        is ShopResult.Unreachable -> r.message
    }

    // The filled sales agreement, ready to share to a printer. Null value with a message on failure.
    // A unit that is only on this phone so far can't have one yet: the shop system fills the form.
    suspend fun salesAgreement(unitId: String, dir: okio.Path): Pair<okio.Path?, String?> = when (val r = client.salesAgreement(unitId, dir)) {
        is ShopResult.Ok -> r.value to null
        is ShopResult.Refused -> null to (if (r.code == "ITEM_NOT_FOUND") "The shop system doesn't have this unit yet. Send changes now, then try again." else r.message)
        is ShopResult.NotSignedIn -> null to r.message
        is ShopResult.Unreachable -> null to r.message
    }

    // Only from an explicit, labelled button on the unit screen. Follows the shop's status rules
    // (UnitStatus.canMoveTo); the change is saved on this phone first and sent when it can be.
    fun changeStatus(unitId: String, next: UnitStatus, reason: String = "") {
        scope.launch {
            val unit = dao.unit(unitId) ?: return@launch
            val current = UnitStatus.entries.firstOrNull { it.name == unit.status } ?: return@launch
            if (!current.canMoveTo(next)) {
                _notice.value = "This unit is ${current.label.lowercase()}, so it can't move to ${next.label.lowercase()}."
                return@launch
            }
            sync.logStatus(unitId, next, reason.trim())
            _notice.value = "${itemName(unitId)} is now ${next.label.lowercase()}."
            runSync()
        }
    }

    // ---- Scan screen (scan-pin-ui-spec.md section 2) ----

    // Looks up what was read: this phone's copy first (our QR tag, an item ID, the 8-character tag
    // ID with O/I/L read as 0/1, or a VIN), then the shop system. Unlike onBarcodeScanned it
    // touches no form state.
    suspend fun lookUpForScan(raw: String): ScanLookup {
        val code = raw.trim()
        val tag = LabelPayload.decode(code)
        when (val onPhone = sync.matchOnPhone(code)) {
            is ShopSync.PhoneMatch.ShortIdClash -> return ScanLookup.ShortIdClash
            is ShopSync.PhoneMatch.Found -> {
                var unit = onPhone.unit
                var online = true
                // Online, refresh first, so a unit someone already moved or sold shows that instead.
                if (unit.status == UnitStatus.INCOMING.name) {
                    when (val r = sync.findOnServer(unit.id)) {
                        is ShopResult.Ok -> unit = r.value
                        is ShopResult.NotSignedIn -> return ScanLookup.NeedsSignIn
                        is ShopResult.Unreachable -> online = false
                        is ShopResult.Refused -> online = false
                    }
                }
                return found(unit, tag, code, online)
            }
            is ShopSync.PhoneMatch.NotFound -> Unit
        }
        return when (val r = sync.findOnServer(code)) {
            is ShopResult.Ok -> found(r.value, tag, code, online = true)
            is ShopResult.NotSignedIn -> ScanLookup.NeedsSignIn
            is ShopResult.Unreachable -> if (tag != null) ScanLookup.TagOnly(tag) else ScanLookup.Unreachable
            is ShopResult.Refused -> when {
                r.code == "SHORT_ID_AMBIGUOUS" -> ScanLookup.ShortIdClash
                tag != null -> ScanLookup.TagOnly(tag)
                else -> ScanLookup.NotFound
            }
        }
    }

    private fun found(unit: ShopUnitEntity, tag: LabelContent?, code: String, online: Boolean): ScanLookup.Found {
        val ours = tag != null && tag.id == unit.id
        val printed = labelContentFor(unit)
        fun same(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)
        val outOfDate = ours && tag != null && !(same(tag.make, printed.make) && same(tag.model, printed.model) &&
            same(tag.subModel, printed.subModel) && same(tag.year, printed.year) && same(tag.color, printed.color) &&
            same(tag.unitType, printed.unitType) && same(tag.vin, printed.vin))
        return ScanLookup.Found(unit, tagPayload = if (ours) code else null, tagOutOfDate = outOfDate, checkedOnline = online)
    }

    // Move to In stock, only from a read tag. Queued once: a second tap (or a second read of the
    // same tag) while a confirm is still waiting adds nothing. Then one send-and-fetch round.
    suspend fun moveToInStock(unitId: String, tagPayload: String): MoveResult {
        val waiting = dao.outbox().any { it.itemId == unitId && it.kind == ShopSync.KIND_TAG_CONFIRM && it.state == OutboxEntry.STATE_PENDING }
        if (!waiting) sync.logTagConfirmed(unitId, tagPayload)
        runSync()
        val unit = dao.unit(unitId) ?: error("No item $unitId on this phone")
        val mine = dao.outbox().filter { it.itemId == unitId && it.kind == ShopSync.KIND_TAG_CONFIRM }
        mine.firstOrNull { it.state == OutboxEntry.STATE_NEEDS_ATTENTION }?.let {
            return MoveResult.Refused(unit, it.problemMessage ?: "The shop system didn't accept it.")
        }
        val stillIncoming = dao.allUnitsOnce().count { it.status == UnitStatus.INCOMING.name }
        return MoveResult.Moved(unit, sent = mine.isEmpty(), stillIncoming = stillIncoming)
    }

}
