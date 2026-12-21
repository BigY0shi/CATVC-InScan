package com.example.shop

import com.countryatv.core.reports.ExportRequest
import com.countryatv.core.reports.HistoryPage
import com.countryatv.core.reports.ReportDto
import com.countryatv.core.reports.ReportSummary
import com.countryatv.core.reports.UnitFilter
import com.example.network.platformHttpEngine
import com.example.platform.Settings
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.http.parseUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.io.IOException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.SYSTEM
import okio.buffer
import okio.use

// Shapes match the shop server's JSON (server/.../Units.kt, App.kt).
@Serializable
data class UnitDto(
    val id: String,
    val vin: String?,
    val vinCheck: String,
    val vinFrameVerifiedBy: String?,
    val year: Int?,
    val make: String,
    val model: String,
    val subModel: String,
    val color: String,
    val unitType: String,
    val priceCents: Long,
    val status: String,
    val notes: String,
    val version: Int,
    val createdAt: String,
    val createdBy: String,
    val updatedAt: String,
    val updatedBy: String,
    // Sent by newer shop systems; older ones leave them out.
    val checkedInAt: String? = null,
    val inStockSince: String? = null
)

@Serializable
data class NewUnit(
    val id: String,
    val make: String,
    val model: String,
    val subModel: String = "",
    val year: Int? = null,
    val color: String = "",
    val unitType: String,
    val vin: String? = null,
    val vinFrameVerified: Boolean = false,
    val priceCents: Long,
    val notes: String = ""
)

@Serializable
data class UnitChanges(
    val baseVersion: Int,
    val make: String? = null,
    val model: String? = null,
    val subModel: String? = null,
    val year: Int? = null,
    val color: String? = null,
    val unitType: String? = null,
    val vin: String? = null,
    val vinFrameVerified: Boolean = false,
    val priceCents: Long? = null,
    val notes: String? = null
)

@Serializable
data class StatusChange(val status: String, val reason: String = "")
@Serializable
data class TagPrinted(val id: String, val payload: String, val printedVia: String, val printedAt: String, val reprintReason: String = "")
@Serializable
data class TagConfirm(val payload: String)
@Serializable
data class TagDto(
    val id: String, val unitId: String, val payload: String, val printedVia: String, val printedAt: String,
    val printedBy: String, val reprintReason: String, val confirmedAt: String?, val confirmedBy: String?
)
@Serializable
data class UnitSaved(val unit: UnitDto, val overwroteOtherChanges: Boolean = false)
@Serializable
data class ScanMatch(val matchedBy: String, val unit: UnitDto)
@Serializable
private data class ProblemBody(val code: String, val message: String, val details: List<String> = emptyList())
@Serializable
private data class EnrollRequest(val code: String, val label: String)
@Serializable
private data class EnrollResponse(val deviceToken: String)
@Serializable
private data class LoginRequest(val name: String, val pin: String)
// employeeId, roleName and permissions come from shop systems with roles; older ones leave them out.
@Serializable
private data class LoginResponse(
    val sessionToken: String,
    val displayName: String,
    val role: String,
    val employeeId: String = "",
    val roleName: String = "",
    val permissions: List<String> = emptyList()
)

// What a call to the shop system came to. Every outcome carries words an employee can read.
sealed class ShopResult<out T> {
    data class Ok<T>(val value: T) : ShopResult<T>()

    // The shop system answered and said no (missing details, duplicate VIN...). Retrying won't help.
    data class Refused(val code: String, val message: String, val details: List<String>) : ShopResult<Nothing>()

    // This phone needs to sign in (again). Pending changes are kept.
    data class NotSignedIn(val message: String) : ShopResult<Nothing>()

    // No answer: no signal, server down, or not set up yet. Safe to retry later.
    data class Unreachable(val message: String) : ShopResult<Nothing>()
}

data class ConnectionState(
    val serverUrl: String?,
    val enrolled: Boolean,
    val signedInAs: String?,
    val role: String?,
    // The signed-in person's id and permission names (server Permission, e.g. "SEE_REPORTS"), as
    // the shop system sent them at sign-in. Null when this sign-in predates roles: sign in again.
    val employeeId: String? = null,
    val permissions: Set<String>? = null,
    // The name this phone was given when it was connected ("Counter phone"). Null for phones
    // connected before the name was kept on the phone.
    val phoneName: String? = null
) {
    fun can(permission: String): Boolean = permissions?.contains(permission) ?: false
}

// Permission names the app reads (server Roles.kt). Only the shop system enforces them; the app
// uses them to decide what to show.
object Permissions {
    const val SEE_REPORTS = "SEE_REPORTS"
    const val EXPORT_REPORTS = "EXPORT_REPORTS"
    const val SEE_OWN_HISTORY = "SEE_OWN_HISTORY"
}

// The only door to the shop system. It alone holds the phone's device token and the employee's
// session token: they are stored privately here and never handed to any other part of the app.
// Stored in "shop_connection" (the Android preferences file it always used).
class ShopClient(
    private val prefs: Settings,
    private val allowPlainHttp: Boolean = false,
    private val http: HttpClient = defaultHttp(),
    private val fileSystem: FileSystem = com.example.platform.systemFileSystem,
) : ReportsApi {
    // Requests and replies are JSON the shop server reads with kotlinx.serialization too. Unknown
    // fields from a newer shop system are skipped; empty values are left out, as Moshi did.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    private val _state = MutableStateFlow(readState())
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    // Checks a typed address. Returns a plain message if it can't be used, null if it's fine.
    fun problemWithAddress(raw: String): String? {
        val text = raw.trim().trimEnd('/')
        val scheme = text.substringBefore("://", "").lowercase()
        val url = if (scheme == "http" || scheme == "https") parseUrl(text) else null
        val host = url?.host.orEmpty()
        if (url == null || host.isBlank() || host.any { it.isWhitespace() }) {
            return "That doesn't look like a web address. It should start with https://"
        }
        if (scheme != "https" && !(allowPlainHttp && host in LOCAL_DEV_HOSTS)) {
            return "The shop system address must start with https:// so customer details are encrypted on the way."
        }
        return null
    }

    suspend fun enroll(serverUrl: String, setupCode: String, phoneLabel: String): ShopResult<Unit> {
        problemWithAddress(serverUrl)?.let { return ShopResult.Refused("BAD_ADDRESS", it, emptyList()) }
        val base = serverUrl.trim().trimEnd('/')
        val result = call(base, "POST", "/auth/enroll", encode(EnrollRequest.serializer(), EnrollRequest(setupCode.trim(), phoneLabel.trim())),
            EnrollResponse.serializer(), auth = Auth.NONE)
        if (result is ShopResult.Ok) {
            prefs.edit {
                clear()
                putString(KEY_URL, base)
                putString(KEY_DEVICE, result.value.deviceToken)
                putString(KEY_PHONE_NAME, phoneLabel.trim())
            }
            _state.value = readState()
            return ShopResult.Ok(Unit)
        }
        @Suppress("UNCHECKED_CAST")
        return result as ShopResult<Unit>
    }

    suspend fun employeeNames(): ShopResult<List<String>> =
        call(baseOrNull(), "GET", "/auth/employees", null, ListSerializer(String.serializer()), auth = Auth.DEVICE)

    suspend fun signIn(name: String, pin: String): ShopResult<Unit> {
        val result = call(baseOrNull(), "POST", "/auth/login", encode(LoginRequest.serializer(), LoginRequest(name, pin)),
            LoginResponse.serializer(), auth = Auth.DEVICE)
        if (result is ShopResult.Ok) {
            prefs.edit {
                putString(KEY_SESSION, result.value.sessionToken)
                putString(KEY_NAME, result.value.displayName)
                putString(KEY_ROLE, result.value.role)
                putString(KEY_EMPLOYEE, result.value.employeeId.ifBlank { null })
                putString(KEY_PERMISSIONS, result.value.permissions.takeIf { it.isNotEmpty() }?.joinToString(","))
            }
            _state.value = readState()
            return ShopResult.Ok(Unit)
        }
        @Suppress("UNCHECKED_CAST")
        return result as ShopResult<Unit>
    }

    fun signOut() {
        prefs.edit { remove(KEY_SESSION); remove(KEY_NAME); remove(KEY_ROLE); remove(KEY_EMPLOYEE); remove(KEY_PERMISSIONS) }
        _state.value = readState()
    }

    suspend fun listUnits(): ShopResult<List<UnitDto>> =
        call(baseOrNull(), "GET", "/units", null, ListSerializer(UnitDto.serializer()))

    suspend fun byCode(code: String): ShopResult<ScanMatch> =
        call(baseOrNull(), "GET", "/units/by-code/" + enc(code), null, ScanMatch.serializer())

    suspend fun createUnit(unit: NewUnit): ShopResult<UnitSaved> =
        call(baseOrNull(), "POST", "/units", encode(NewUnit.serializer(), unit), UnitSaved.serializer())

    suspend fun updateUnit(id: String, changes: UnitChanges): ShopResult<UnitSaved> =
        call(baseOrNull(), "PATCH", "/units/$id", encode(UnitChanges.serializer(), changes), UnitSaved.serializer())

    suspend fun changeStatus(id: String, change: StatusChange): ShopResult<UnitSaved> =
        call(baseOrNull(), "POST", "/units/$id/status", encode(StatusChange.serializer(), change), UnitSaved.serializer())

    suspend fun recordTag(unitId: String, tag: TagPrinted): ShopResult<TagDto> =
        call(baseOrNull(), "POST", "/units/$unitId/tags", encode(TagPrinted.serializer(), tag), TagDto.serializer())

    suspend fun confirmTag(unitId: String, confirm: TagConfirm): ShopResult<UnitSaved> =
        call(baseOrNull(), "POST", "/units/$unitId/tags/confirm", encode(TagConfirm.serializer(), confirm), UnitSaved.serializer())

    // ---------- Reports and My history (online only, D-RS3) ----------

    override suspend fun reportSummary(): ShopResult<ReportSummary> =
        fetch("/reports/summary") { json.decodeFromString(ReportSummary.serializer(), it) }

    override suspend fun report(key: String, range: RangeQuery): ShopResult<ReportDto> =
        fetch("/reports/" + enc(key) + range.query("?")) { json.decodeFromString(ReportDto.serializer(), it) }

    override suspend fun unitQuery(filter: UnitFilter, cursor: String?, limit: Int): ShopResult<UnitPage> {
        val q = buildString {
            append("?filter=").append(enc(json.encodeToString(UnitFilter.serializer(), filter)))
            if (cursor != null) append("&cursor=").append(enc(cursor))
            append("&limit=").append(limit)
        }
        return fetch("/units/query$q") { json.decodeFromString(UnitPage.serializer(), it) }
    }

    override suspend fun history(personId: String?, range: RangeQuery, asOf: String?, cursor: String?): ShopResult<HistoryPage> {
        val path = if (personId == null) "/me/history" else "/people/" + enc(personId) + "/history"
        val q = buildString {
            append(range.query("?"))
            if (asOf != null) append(if (isEmpty()) "?" else "&").append("asOf=").append(enc(asOf))
            if (cursor != null) append(if (isEmpty()) "?" else "&").append("cursor=").append(enc(cursor))
        }
        return fetch(path + q) { json.decodeFromString(HistoryPage.serializer(), it) }
    }

    // A POST: the export writes an audit row, which a retried GET would write twice (reports spec §8).
    // The body is written to the file only after the status is checked, because errors come back as JSON.
    override suspend fun exportCsv(key: String, request: ExportRequest, dir: Path): ShopResult<Path> {
        val body = json.encodeToString(ExportRequest.serializer(), request)
        return exchange("POST", "/reports/" + enc(key) + "/export", body, timeoutMillis = 60_000) { response ->
            val name = Regex("filename=\"?([A-Za-z0-9._-]+)\"?").find(response.headers["Content-Disposition"].orEmpty())?.groupValues?.get(1)
                ?: "inscan-$key.csv"
            fileSystem.createDirectories(dir)
            val file = dir / name
            val bytes = response.readRawBytes()
            fileSystem.sink(file).buffer().use { it.write(bytes) }
            file
        }
    }

    // The shop's sales agreement for a unit, with its details filled in by the shop system
    // (docs/sales-agreement.md). Saved as a PDF in [dir] so it can be shared to print.
    suspend fun salesAgreement(unitId: String, dir: Path): ShopResult<Path> =
        exchange("GET", "/units/" + enc(unitId) + "/sales-agreement", null, timeoutMillis = 60_000) { response ->
            val name = Regex("filename=\"?([A-Za-z0-9._-]+)\"?").find(response.headers["Content-Disposition"].orEmpty())?.groupValues?.get(1)
                ?: "sales-agreement.pdf"
            fileSystem.createDirectories(dir)
            val file = dir / name
            val bytes = response.readRawBytes()
            fileSystem.sink(file).buffer().use { it.write(bytes) }
            file
        }

    private fun RangeQuery.query(lead: String): String = when {
        preset != null -> lead + "preset=" + enc(preset)
        from != null && to != null -> lead + "from=" + enc(from) + "&to=" + enc(to)
        else -> ""
    }

    // Percent-encodes one path segment or query value (spaces as %20).
    private fun enc(s: String) = s.encodeURLParameter(spaceToPlus = false)

    private fun <T> encode(serializer: KSerializer<T>, value: T): String = json.encodeToString(serializer, value)

    private suspend fun <T> fetch(path: String, decode: suspend (String) -> T): ShopResult<T> =
        exchange("GET", path, null) { decode(it.bodyAsText()) }

    // One signed-in call that the caller's coroutine can cancel: cancelling it cancels the HTTP
    // call, and a reply that arrives for a cancelled request is dropped (reports spec §6).
    private suspend fun <T> exchange(method: String, path: String, body: String?, timeoutMillis: Long? = null, onOk: suspend (HttpResponse) -> T): ShopResult<T> {
        val base = baseOrNull() ?: return ShopResult.Unreachable("This phone isn't connected to the shop system yet.")
        val session = prefs.string(KEY_SESSION) ?: return ShopResult.NotSignedIn("Sign in with your PIN first.")
        return try {
            val response = http.request(base + path) {
                this.method = HttpMethod.parse(method)
                header("Authorization", "Bearer $session")
                if (body != null) { contentType(ContentType.Application.Json); setBody(body) }
                if (timeoutMillis != null) timeout { socketTimeoutMillis = timeoutMillis; requestTimeoutMillis = timeoutMillis * 2 }
            }
            if (response.status.isSuccess()) ShopResult.Ok(onOk(response)) else problemResult(response.status.value, response.bodyAsText())
        } catch (e: IOException) {
            ShopResult.Unreachable(NO_SIGNAL)
        } catch (e: SerializationException) {
            ShopResult.Unreachable(UNEXPECTED)
        } catch (e: IllegalArgumentException) {
            // kotlinx.serialization reports a missing or wrong field this way.
            ShopResult.Unreachable(UNEXPECTED)
        }
    }

    // 401s sign out, 5xx and unreadable bodies are "unreachable", other refusals carry their reason.
    private fun problemResult(code: Int, text: String): ShopResult<Nothing> {
        val problem = runCatching { json.decodeFromString(ProblemBody.serializer(), text) }.getOrNull()
        if (code == 401 && problem?.code in setOf("NOT_SIGNED_IN", "PHONE_NOT_ENROLLED")) {
            if (problem?.code == "NOT_SIGNED_IN") signOut()
            return ShopResult.NotSignedIn(problem!!.message)
        }
        if (code >= 500 || problem == null) return ShopResult.Unreachable(problem?.message ?: UNEXPECTED)
        return ShopResult.Refused(problem.code, problem.message, problem.details)
    }

    private enum class Auth { NONE, DEVICE, SESSION }

    private suspend fun <T> call(
        base: String?,
        method: String,
        path: String,
        body: String?,
        type: KSerializer<T>,
        auth: Auth = Auth.SESSION,
    ): ShopResult<T> {
        if (base == null) return ShopResult.Unreachable("This phone isn't connected to the shop system yet.")
        val token = when (auth) {
            Auth.NONE -> null
            Auth.DEVICE -> "X-Device-Token" to (prefs.string(KEY_DEVICE) ?: return ShopResult.NotSignedIn("This phone isn't set up for the shop system yet."))
            Auth.SESSION -> "Authorization" to ("Bearer " + (prefs.string(KEY_SESSION) ?: return ShopResult.NotSignedIn("Sign in with your PIN first.")))
        }
        return try {
            val response = http.request(base + path) {
                this.method = HttpMethod.parse(method)
                token?.let { header(it.first, it.second) }
                if (body != null) { contentType(ContentType.Application.Json); setBody(body) }
            }
            val text = response.bodyAsText()
            if (response.status.isSuccess()) {
                if (text.isBlank() || text.trim() == "null") return ShopResult.Refused("BAD_RESPONSE", UNEXPECTED, emptyList())
                ShopResult.Ok(json.decodeFromString(type, text))
            } else {
                problemResult(response.status.value, text)
            }
        } catch (e: IOException) {
            ShopResult.Unreachable(NO_SIGNAL)
        } catch (e: SerializationException) {
            ShopResult.Unreachable(UNEXPECTED)
        } catch (e: IllegalArgumentException) {
            ShopResult.Unreachable(UNEXPECTED)
        }
    }

    private fun baseOrNull(): String? = prefs.string(KEY_URL)

    private fun readState() = ConnectionState(
        serverUrl = prefs.string(KEY_URL),
        enrolled = prefs.string(KEY_DEVICE) != null,
        signedInAs = prefs.string(KEY_NAME)?.takeIf { prefs.string(KEY_SESSION) != null },
        role = prefs.string(KEY_ROLE),
        employeeId = prefs.string(KEY_EMPLOYEE),
        permissions = prefs.string(KEY_PERMISSIONS)?.split(',')?.filter { it.isNotBlank() }?.toSet(),
        phoneName = prefs.string(KEY_PHONE_NAME)
    )

    companion object {
        const val PREFS_NAME = "shop_connection"
        private const val KEY_URL = "server_url"
        private const val KEY_DEVICE = "device_token"
        private const val KEY_SESSION = "session_token"
        private const val KEY_NAME = "employee_name"
        private const val KEY_ROLE = "employee_role"
        private const val KEY_EMPLOYEE = "employee_id"
        private const val KEY_PERMISSIONS = "employee_permissions"
        private const val KEY_PHONE_NAME = "phone_name"
        private const val NO_SIGNAL = "Can't reach the shop system right now. Check the phone's Wi-Fi or signal."
        private const val UNEXPECTED = "The shop system sent back something this app doesn't understand. Update the app, then try again."

        // Plain http is accepted only in debug builds, and only for a server on this computer or the emulator's host.
        private val LOCAL_DEV_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

        fun defaultHttp(): HttpClient = HttpClient(platformHttpEngine()) { configure() }

        // The same settings on an engine made elsewhere (tests: OkHttp with a "lose signal" switch).
        fun httpOn(engine: io.ktor.client.engine.HttpClientEngine): HttpClient = HttpClient(engine) { configure() }

        private fun io.ktor.client.HttpClientConfig<*>.configure() {
            expectSuccess = false
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                socketTimeoutMillis = 20_000
                requestTimeoutMillis = 40_000
            }
        }
    }
}
