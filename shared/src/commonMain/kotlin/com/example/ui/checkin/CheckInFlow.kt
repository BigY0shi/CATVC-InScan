package com.example.ui.checkin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.countryatv.core.ItemId
import com.countryatv.core.LabelContent
import com.countryatv.core.LabelPayload
import com.countryatv.core.LabelSpec
import com.countryatv.core.LabelTooSmall
import com.countryatv.core.UnitStatus
import com.example.shop.ShopModel
import com.example.data.ShopUnitEntity
import com.example.ui.LabelSizeDialog
import com.example.ui.home.recordCard
import com.example.ui.inscan.DepthTokens
import com.example.ui.inscan.InType
import com.example.ui.inscan.Palette
import com.example.ui.inscan.PrimaryButton
import com.example.ui.inscan.RaisedButton
import com.example.ui.inscan.Space
import com.example.ui.inscan.TextAction
import com.example.ui.inscan.statusOf
import kotlinx.coroutines.launch
import com.example.platform.CameraPreviewScanner
import com.example.platform.LabelRenderer
import com.example.platform.OnResume
import com.example.platform.PlatformBackHandler
import com.example.platform.rememberCameraPermission
import com.example.platform.rememberPlatformActions
import com.example.platform.toImageBitmap
import com.example.time.Fmt
import com.example.time.LocalDate
import com.example.time.ZoneId

// The PT-P910BT on 36 mm tape: a 70 mm tag with a 32 mm print area, at 360 dpi.
val PT_36MM_TAPE = LabelSpec(70.0, 32.0, 360)

private fun mm(v: Double) = if (v % 1.0 == 0.0) Fmt.fixed(v, 0) else Fmt.fixed(v, 1)

fun tagCaption(spec: LabelSpec): String =
    if (spec == PT_36MM_TAPE) "Actual proportions: 70 × 32 mm print area on 36 mm tape."
    else "Actual proportions: ${mm(spec.widthMm)} × ${mm(spec.heightMm)} mm label."

fun labelSizeLine(spec: LabelSpec): String =
    if (spec == PT_36MM_TAPE) "70 mm long, this phone's setting"
    else "${mm(spec.widthMm)} × ${mm(spec.heightMm)} mm, this phone's setting"

// What the tag preview shows for a saved unit: the real render, and whether the VIN row fit.
fun tagPreview(content: LabelContent, spec: LabelSpec, copies: Int): TagPreview {
    val box = if (copies > 1) "Box 1 of $copies" else null
    val rendered = LabelRenderer.render(content, spec, box)
    val short = ItemId.shortForm(content.id)
    val rows = LabelRenderer.printedRows(content, spec, box)
    val words = listOf(listOf(content.year, content.make, content.model, content.subModel).filter { it.isNotBlank() }.joinToString(" "), content.color, content.unitType)
        .filter { it.isNotBlank() }
    val spoken = "Tag preview: " + (words + listOfNotNull(content.vin.takeIf { it.isNotBlank() }?.let { "V I N ${it.toList().joinToString(" ")}" }) +
        "I D ${short.toList().joinToString(" ")}").joinToString(", ")
    return TagPreview(
        image = rendered.getOrNull()?.toImageBitmap(),
        problem = rendered.exceptionOrNull()?.let { (it as? LabelTooSmall)?.problem?.message ?: "This tag couldn't be drawn at this label size. Set another label size." },
        caption = tagCaption(spec), sizeLine = labelSizeLine(spec),
        vinFits = content.vin.isBlank() || rows == null || rows.any { it.startsWith("VIN ") },
        shortId = short, spoken = spoken,
    )
}

fun newDraft(prefillVin: String?): CheckInDraft =
    CheckInDraft(unitId = ItemId.new()).let { if (prefillVin.isNullOrBlank()) it else it.withScannedVin(prefillVin) }

private fun ShopUnitEntity.isGone() = statusOf(status).let { it == UnitStatus.SOLD || it == UnitStatus.RETIRED }

// Check in a unit, with its state and side effects: the VIN lookup and duplicate check, saving
// (Incoming, queued to send, offline-first), and sending the tag to the printer's own app.
@Composable
fun CheckInFlow(
    vm: ShopModel,
    signedInAs: String,
    prefillVin: String?,
    onClose: () -> Unit,
    onOpenUnit: (String) -> Unit,
    onScanTag: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable { mutableStateOf(newDraft(prefillVin)) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var sizing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val units by vm.units.collectAsState()
    val spec by vm.labelSpec.collectAsState()
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val scope = rememberCoroutineScope()
    val platform = rememberPlatformActions()

    // The duplicate check, then the VIN lookup: once per VIN, and a result for an old VIN is dropped.
    val checkVin = checkableVin(draft).takeIf { draft.vinKind == VinKind.VIN && draft.vinShown && !draft.saved }
    LaunchedEffect(checkVin) {
        val vin = checkVin ?: return@LaunchedEffect
        val existing = vm.unitWithVin(vin)?.takeIf { it.id != draft.unitId }
        if (existing != null) {
            if (checkableVin(draft) == vin) draft = draft.copy(existing = ExistingUnit(existing.id, existing.isGone()))
            return@LaunchedEffect
        }
        val cached = draft.lookup
        if (cached != null && cached.vin == vin && cached.outcome != LookupOutcome.RUNNING) return@LaunchedEffect
        draft = draft.copy(lookup = LookupResult(vin, LookupOutcome.RUNNING))
        val result = when (val r = vm.lookUpVin(vin)) {
            is ShopModel.VinLookup.Found -> LookupResult(vin, LookupOutcome.FOUND, r.make, r.model, r.year, typeFromBodyClass(r.bodyClass))
            ShopModel.VinLookup.Nothing -> LookupResult(vin, LookupOutcome.NOTHING)
            ShopModel.VinLookup.Offline -> LookupResult(vin, LookupOutcome.OFFLINE)
            ShopModel.VinLookup.Failed -> LookupResult(vin, LookupOutcome.FAILED)
        }
        draft = draft.withLookup(result)
    }

    val unit = units.firstOrNull { it.id == draft.unitId }.takeIf { draft.saved }
    val content = unit?.let { vm.labelContentFor(it) }
    val tag = remember(content, spec, draft.copies) { content?.let { tagPreview(it, spec, draft.copies) } }

    // Records the tag once per send. A second send from "Print again" is recorded as a reprint.
    fun record() {
        val u = unit ?: return
        if (draft.recorded) return
        vm.recordLabelShared(u, if (draft.again) "Printed again at check-in" else "")
        draft = draft.copy(recorded = true)
    }

    // A share records only once the person picks an app (a cancelled share records nothing).
    val onPicked by rememberUpdatedState { id: String -> if (id == draft.unitId) record() }

    fun send() {
        val u = unit ?: return
        val c = content ?: return
        val images = (1..draft.copies).map { i -> LabelRenderer.render(c, spec, if (draft.copies > 1) "Box $i of ${draft.copies}" else null).getOrNull() }
        if (images.any { it == null }) { problem = "This tag doesn't fit the label size set for this phone. Set a larger label size."; return }
        // Printing again starts a new record.
        if (draft.phase == PrintPhase.SEND && draft.recorded) draft = draft.copy(recorded = false, again = true)
        val opened = runCatching { platform.shareTags(images.map { it!! }, u.id) { onPicked(u.id) } }.getOrDefault(false)
        if (opened) draft = draft.copy(phase = PrintPhase.ASK_DID_IT_PRINT, sheet = null)
        else problem = "Couldn't save the tag image to share it. Free up some space on the phone and try again."
    }

    fun save() {
        if (draft.saving || draft.saved) return
        // Every step is checked again; the first one with a problem opens, marked.
        val bad = listOf(CheckInStep.VIN, CheckInStep.TYPE, CheckInStep.MAKE, CheckInStep.YEAR, CheckInStep.PRICE)
            .firstOrNull { nextProblem(draft.copy(step = it)) != null }
        if (bad != null) { draft = draft.copy(step = bad, fromReview = true).next(); return }
        draft = draft.copy(saving = true)
        scope.launch {
            val r = runCatching { vm.checkIn(toNewUnit(draft)) }
            r.onFailure {
                draft = draft.copy(saving = false)
                problem = "Couldn't save this unit on the phone. Nothing was saved. Try again; if it keeps failing, restart the app."
            }
            when (val s = r.getOrNull()) {
                is ShopModel.CheckInSave.Saved -> draft = draft.copy(saving = false, saved = true, step = CheckInStep.PRINT,
                    phase = PrintPhase.SEND, fromReview = false, sheet = null)
                is ShopModel.CheckInSave.Duplicate -> draft = draft.copy(saving = false, step = CheckInStep.VIN, fromReview = false,
                    vinShown = true, existing = ExistingUnit(s.unit.id, s.unit.isGone()))
                null -> Unit
            }
        }
    }

    val ui = CheckInUi(
        draft = draft, signedInAs = signedInAs, today = today,
        makeChips = remember(units) { mostUsed(units.map { it.make }) },
        colourChips = remember(units) { mostUsed(units.map { it.color.trim().replaceFirstChar { c -> c.titlecase() } }) },
        existingCard = draft.existing?.let { e -> units.firstOrNull { it.id == e.unitId }?.let { recordCard(it, today, zone) } },
        tag = tag,
    )
    val actions = CheckInActions(
        onDraft = { draft = it },
        onScanVin = { scanning = true },
        onOpenExisting = onOpenUnit,
        onSave = ::save,
        onSend = ::send,
        onYesPrinted = { record(); draft = draft.copy(phase = PrintPhase.PRINTED, recorded = true) },
        onLabelSize = { sizing = true },
        onScanTag = { onScanTag(draft.unitId) },
        onLeave = { if (draft.saved) onOpenUnit(draft.unitId) else onClose() },
        onAnother = { draft = CheckInDraft(unitId = ItemId.new()) },
    )

    Box(modifier.fillMaxSize()) {
        CheckInScreen(ui, actions, statusBarSpace = WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
        if (scanning) VinScanner(
            onRead = { raw -> scanning = false; draft = draft.withScannedVin(raw) },
            onCancel = { scanning = false },
        )
    }
    if (sizing) LabelSizeDialog(spec, onSave = { vm.saveLabelSpec(it); sizing = false }, onDismiss = { sizing = false })
    problem?.let { msg ->
        AlertDialog(onDismissRequest = { problem = null }, confirmButton = { TextAction("OK", { problem = null }) },
            title = { Text("Something went wrong", style = InType.appTitle) }, text = { Text(msg, style = InType.body) })
    }
}

// Scan, in VIN mode: the camera reads the VIN barcode and comes back with it. Our own QR tags are
// skipped (they aren't a VIN). The camera runs only while this is open.
@Composable
private fun VinScanner(onRead: (String) -> Unit, onCancel: () -> Unit) {
    PlatformBackHandler(onBack = onCancel)
    var tick by remember { mutableStateOf(0) }
    val camera = rememberCameraPermission(onChange = { tick++ })
    OnResume { tick++ }
    val issue = remember(tick) { camera.issue() }
    val granted = issue == null
    var failed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Palette.bg).testTag("checkin.vinScan")) {
        if (granted && !failed) {
            CameraPreviewScanner(
                onBarcodeDetected = { raw -> if (LabelPayload.decode(raw) == null && raw.isNotBlank()) onRead(raw) },
                onFailure = { failed = true },
            )
        }
        Column(Modifier.fillMaxWidth().background(DepthTokens.overCamera).windowInsetsPadding(WindowInsets.statusBars).padding(Space.gutter)) {
            Text("Point the camera at the VIN barcode", style = InType.section, color = Palette.text)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(DepthTokens.overCamera).navigationBarsPadding().padding(Space.gutter),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                failed -> Text("The camera didn't start. Close other apps using it and try again, or type the VIN.", style = InType.body, color = Palette.text)
                !granted -> {
                    Text("InScan needs the camera to read the VIN barcode. It's only on while this screen is open.", style = InType.body, color = Palette.text)
                    if (issue == com.example.ui.scan.CameraIssue.NOT_ALLOWED_SETTINGS) {
                        PrimaryButton("Open settings", { camera.openSettings() }, Modifier.fillMaxWidth())
                    } else {
                        PrimaryButton("Allow camera", { camera.ask() }, Modifier.fillMaxWidth().testTag("checkin.vinScan.allow"))
                    }
                }
            }
            RaisedButton(if (granted && !failed) "Cancel" else "Type it instead", onCancel, Modifier.fillMaxWidth().testTag("checkin.vinScan.cancel"))
        }
    }
}
