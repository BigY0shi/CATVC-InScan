package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.countryatv.core.LabelContent
import com.countryatv.core.LabelSpec
import com.example.ui.scan.CameraIssue
import kotlinx.coroutines.CoroutineScope
import okio.Path
import kotlin.time.TimeSource

// The few things the shared screens need from the phone itself. Each has an Android and an iOS
// version (androidMain, iosMain); the screens never call platform APIs directly.

private val appStart = TimeSource.Monotonic.markNow()

// Milliseconds on a clock that only goes forward (SystemClock.uptimeMillis on Android). For
// measuring gaps between key presses and taps, never for dates.
fun uptimeMillis(): Long = appStart.elapsedNow().inWholeMilliseconds

// The system Back button or gesture. iOS has no system Back: every screen has its own back button.
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)

// Runs [block] while the app is on screen, and cancels it when the app goes to the background.
@Composable
expect fun WhileOnScreen(key: Any?, block: suspend CoroutineScope.() -> Unit)

// Called each time the app comes back to the screen (after the camera permission sheet, or Settings).
@Composable
expect fun OnResume(block: () -> Unit)

// Keeps a screen out of screenshots and the app switcher while it is shown (the PIN screen).
@Composable
expect fun SecureWhileShown()

// Light icons on the dark system bars.
@Composable
expect fun DarkSystemBars()

// The person turned animations off (Android: animator duration scale 0; iOS: Reduce Motion).
@Composable
expect fun reduceMotion(): Boolean

// Says [text] to the screen reader, if one is on.
@Composable
expect fun rememberAnnouncer(): (String) -> Unit

enum class Haptic { CONFIRM, REJECT }

@Composable
expect fun rememberHaptics(): (Haptic) -> Unit

// A printed tag at the printer's exact size: a Bitmap on Android, a UIImage on iOS.
expect class TagImage

expect fun TagImage.toImageBitmap(): ImageBitmap

// Draws whole tags (QR code and words) at printer resolution. One drawing per platform, the same
// layout rules (LabelLayout) on both.
expect object LabelRenderer {
    // [box] is "Box 1 of 2" when a unit comes in more than one box (D-C4); it prints above the ID.
    fun render(content: LabelContent, spec: LabelSpec, box: String? = null): Result<TagImage>

    // The rows that will print beside the QR code, or null when the tag doesn't fit at all.
    fun printedRows(content: LabelContent, spec: LabelSpec, box: String? = null): List<String>?
}

// Actions that leave the app: the share sheet (to a printer app, or a report file) and the app's
// page in Settings. Each returns false when nothing could be opened.
interface PlatformActions {
    // Hands tag images to another app to print. [onPicked] runs only once the person picked an app
    // (Android 5.1+ chooser callback; iOS share sheet completion), so a cancelled share records nothing.
    fun shareTags(images: List<TagImage>, itemId: String, onPicked: () -> Unit): Boolean

    fun shareFile(file: Path, mimeType: String, title: String): Boolean

    fun openAppSettings()

    // Private folder for files this app makes (exported reports): cacheDir on Android, Caches on iOS.
    val cacheDir: Path
}

@Composable
expect fun rememberPlatformActions(): PlatformActions

// Camera permission for Scan and check-in's VIN reader (scan-pin-ui-spec.md 2f).
interface CameraPermission {
    // Null when the camera may be used, otherwise why not.
    fun issue(): CameraIssue?
    // True the first time, when Scan should ask by itself.
    val shouldAskNow: Boolean
    fun ask()
    fun openSettings()
}

// [onChange] runs after the person answers the system question.
@Composable
expect fun rememberCameraPermission(onChange: () -> Unit): CameraPermission

// The camera picture with the barcode reader (QR, Data Matrix, Code 128, Code 39):
// - [paused]: a read is showing. The picture freezes and nothing more is reported.
// - [ignoreUntilGone]: the value just read is ignored until it has been out of view for about 1 s.
// - [onePerFrame]: with several codes in view take one, preferring our QR tag, then a valid VIN.
// - [torchOn] asks for the light; [onTorch] reports whether the camera has one and its real state.
@Composable
expect fun CameraPreviewScanner(
    onBarcodeDetected: (String) -> Unit,
    onFailure: () -> Unit = {},
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    ignoreUntilGone: String? = null,
    onePerFrame: Boolean = false,
    torchOn: Boolean = false,
    onTorch: (available: Boolean, on: Boolean) -> Unit = { _, _ -> },
)

// java.io.Serializable on Android, so drafts survive in the saved-state Bundle; nothing on iOS,
// where Compose keeps saved state in memory.
expect interface JavaSerializable

// The phone's own file system (okio's FileSystem.SYSTEM, which exists on Android and iOS but not
// in every common source set).
expect val systemFileSystem: okio.FileSystem

// Whether the app is in front right now (Android: lifecycle RESUMED; iOS: the app is active).
@Composable
expect fun rememberIsResumed(): () -> Boolean
