package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.countryatv.core.Label
import com.countryatv.core.LabelContent
import com.countryatv.core.LabelSpec
import com.example.label.LabelLayout
import com.example.ui.scan.CameraIssue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontEdging
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIAccessibilityAnnouncementNotification
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityPostNotification
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// iOS has no system Back button: every screen shows its own back control.
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

// True while the app is the active app (not in the background, not behind Control Centre).
@Composable
private fun rememberAppActive(): Boolean {
    var active by remember { mutableStateOf(isAppActive()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val on = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ -> active = true }
        val off = center.addObserverForName(UIApplicationWillResignActiveNotification, null, NSOperationQueue.mainQueue) { _ -> active = false }
        onDispose { center.removeObserver(on); center.removeObserver(off) }
    }
    return active
}

private fun isAppActive(): Boolean =
    UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive

@Composable
actual fun WhileOnScreen(key: Any?, block: suspend CoroutineScope.() -> Unit) {
    val active = rememberAppActive()
    val current by rememberUpdatedState(block)
    LaunchedEffect(active, key) { if (active) current() }
}

@Composable
actual fun OnResume(block: () -> Unit) {
    val current by rememberUpdatedState(block)
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val token = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ -> current() }
        onDispose { center.removeObserver(token) }
    }
}

@Composable
actual fun rememberIsResumed(): () -> Boolean = remember { { isAppActive() } }

// iOS doesn't let an app block screenshots. The PIN is never drawn in clear, so nothing is lost.
@Composable
actual fun SecureWhileShown() = Unit

// The status bar style comes from Info.plist (light content on the dark app).
@Composable
actual fun DarkSystemBars() = Unit

@Composable
actual fun reduceMotion(): Boolean = remember { UIAccessibilityIsReduceMotionEnabled() }

@Composable
actual fun rememberAnnouncer(): (String) -> Unit = remember {
    { text: String -> UIAccessibilityPostNotification(UIAccessibilityAnnouncementNotification, text as Any?) }
}

@Composable
actual fun rememberHaptics(): (Haptic) -> Unit = remember {
    val generator = UINotificationFeedbackGenerator();
    { h: Haptic ->
        generator.notificationOccurred(
            if (h == Haptic.CONFIRM) UINotificationFeedbackType.UINotificationFeedbackTypeSuccess
            else UINotificationFeedbackType.UINotificationFeedbackTypeError
        )
    }
}

actual interface JavaSerializable

actual val systemFileSystem: FileSystem get() = FileSystem.SYSTEM

// ---- Tags ----

// A drawn tag at printer resolution. PNG for the share sheet, an ImageBitmap for the screen.
actual class TagImage(val image: Image) {
    val width: Int get() = image.width
    val height: Int get() = image.height
    fun png(): ByteArray = requireNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "The tag couldn't be saved as PNG." }.bytes
}

actual fun TagImage.toImageBitmap(): ImageBitmap = image.toComposeImageBitmap()

// The same tag as Android: QR code on the left, the words on the right, pure black and white.
// Text is drawn without anti-aliasing so every dot is black or white, ready for a thermal printer.
actual object LabelRenderer {
    private val typeface: Typeface? by lazy {
        runCatching { FontMgr.default.matchFamilyStyle("Helvetica Neue", FontStyle.BOLD) }.getOrNull()
            ?: runCatching { FontMgr.default.legacyMakeTypeface("", FontStyle.BOLD) }.getOrNull()
    }

    private fun font(size: Float) = Font(typeface, size).apply { edging = FontEdging.ALIAS }

    private fun measure(text: String, size: Float): Float = font(size).measureTextWidth(text)

    actual fun render(content: LabelContent, spec: LabelSpec, box: String?): Result<TagImage> = runCatching {
        val (qrImage, qr) = Label.drawQr(content, spec).getOrThrow()
        val surface = Surface.makeRasterN32Premul(spec.widthDots, spec.heightDots)
        val canvas = surface.canvas
        canvas.clear(Color.WHITE)
        val black = Paint().apply { color = Color.BLACK; isAntiAlias = false }
        // The QR code, one run of black dots at a time.
        for (y in 0 until qrImage.height) {
            var x = 0
            while (x < qrImage.width) {
                if (!qrImage[x, y]) { x++; continue }
                val start = x
                while (x < qrImage.width && qrImage[x, y]) x++
                canvas.drawRect(Rect.makeXYWH(start.toFloat(), y.toFloat(), (x - start).toFloat(), 1f), black)
            }
        }
        val textLeft = LabelLayout.textLeft(qr)
        val textWidth = LabelLayout.textWidthFor(qr, spec)
        if (textWidth > 0) {
            val rows = LabelLayout.layout(LabelLayout.linesWithBox(content, box), textWidth.toFloat(), spec, ::measure)
            val f = font(rows.textSize)
            var baseline = rows.firstBaseline
            for (row in rows.rows) {
                canvas.drawString(row, textLeft.toFloat(), baseline, f, black)
                baseline += rows.textSize * LabelLayout.LINE
            }
        }
        TagImage(surface.makeImageSnapshot())
    }

    actual fun printedRows(content: LabelContent, spec: LabelSpec, box: String?): List<String>? =
        LabelLayout.printedRows(content, spec, box, ::measure)
}

// ---- Leaving the app ----

@Composable
actual fun rememberPlatformActions(): PlatformActions = remember { IosActions() }

private class IosActions : PlatformActions {
    override val cacheDir: Path
        get() = (NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true).first() as String).toPath()

    override fun shareTags(images: List<TagImage>, itemId: String, onPicked: () -> Unit): Boolean {
        val dir = cacheDir / "tags"
        val fs = FileSystem.SYSTEM
        fs.createDirectories(dir)
        // Last time's tags are no longer needed.
        fs.listOrNull(dir)?.forEach { runCatching { fs.delete(it) } }
        val urls = images.mapIndexed { i, image ->
            val file = dir / (if (images.size == 1) "tag-$itemId.png" else "tag-$itemId-${i + 1}.png")
            fs.write(file) { write(image.png()) }
            NSURL.fileURLWithPath(file.toString())
        }
        return present(urls) { completed -> if (completed) onPicked() }
    }

    override fun shareFile(file: Path, mimeType: String, title: String): Boolean =
        present(listOf(NSURL.fileURLWithPath(file.toString()))) {}

    override fun openAppSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any>(), null)
    }
}

internal fun topViewController(): UIViewController? {
    var vc = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return null
    while (true) vc = vc.presentedViewController ?: return vc
}

// The share sheet. [done] gets true once the person picked an app and it finished.
@OptIn(ExperimentalForeignApi::class)
private fun present(items: List<Any>, done: (Boolean) -> Unit): Boolean {
    val top = topViewController() ?: return false
    val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
    sheet.completionWithItemsHandler = { _, completed, _, _ -> done(completed) }
    // iPad shows the sheet as a popover, which needs an anchor: the middle of the screen.
    sheet.popoverPresentationController?.let { pop ->
        pop.sourceView = top.view
        top.view.bounds.useContents { pop.sourceRect = CGRectMake(size.width / 2, size.height / 2, 1.0, 1.0) }
        pop.permittedArrowDirections = 0uL
    }
    top.presentViewController(sheet, animated = true, completion = null)
    return true
}

// ---- Camera permission ----

@Composable
actual fun rememberCameraPermission(onChange: () -> Unit): CameraPermission {
    val changed by rememberUpdatedState(onChange)
    val actions = rememberPlatformActions()
    return remember {
        object : CameraPermission {
            private fun status() = AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)
            override fun issue(): CameraIssue? = when (status()) {
                AVAuthorizationStatusAuthorized -> null
                AVAuthorizationStatusNotDetermined -> CameraIssue.NOT_ALLOWED
                // Denied or restricted: iOS asks only once, after that it's Settings.
                else -> CameraIssue.NOT_ALLOWED_SETTINGS
            }
            override val shouldAskNow: Boolean get() = status() == AVAuthorizationStatusNotDetermined
            override fun ask() {
                AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { _ -> dispatch_async(dispatch_get_main_queue()) { changed() } }
            }
            override fun openSettings() = actions.openAppSettings()
        }
    }
}
