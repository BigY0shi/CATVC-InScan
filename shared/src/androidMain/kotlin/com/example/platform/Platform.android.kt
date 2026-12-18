package com.example.platform

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSystemSettings
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.scan.CameraIssue
import kotlinx.coroutines.CoroutineScope
import okio.Path
import okio.Path.Companion.toOkioPath
import java.io.File

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

@Composable
actual fun WhileOnScreen(key: Any?, block: suspend CoroutineScope.() -> Unit) {
    val owner = LocalLifecycleOwner.current
    val current by rememberUpdatedState(block)
    LaunchedEffect(owner, key) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { current() } }
}

@Composable
actual fun OnResume(block: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current by rememberUpdatedState(block)
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) current() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
}

@Composable
actual fun SecureWhileShown() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        val activity = view.context.findActivity()
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(false)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(true)
        }
    }
}

@Composable
actual fun DarkSystemBars() {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }
}

@Composable
actual fun reduceMotion(): Boolean {
    val context = LocalContext.current
    return AndroidSystemSettings.Global.getFloat(context.contentResolver, AndroidSystemSettings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

@Composable
actual fun rememberAnnouncer(): (String) -> Unit {
    val view = LocalView.current
    return remember(view) { { text: String -> view.announceForAccessibility(text) } }
}

@Composable
actual fun rememberHaptics(): (Haptic) -> Unit {
    val view = LocalView.current
    return remember(view) {
        { h: Haptic ->
            when (h) {
                Haptic.CONFIRM -> view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
                Haptic.REJECT -> view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)
            }
            Unit
        }
    }
}

@Composable
actual fun rememberPlatformActions(): PlatformActions {
    val context = LocalContext.current
    val actions = remember(context) { AndroidActions(context) }
    // A share reports back only once the person picks an app in the chooser.
    DisposableEffect(actions) {
        ContextCompat.registerReceiver(context, actions.receiver, IntentFilter(actions.pickedAction), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(actions.receiver) }
    }
    return actions
}

private class AndroidActions(private val context: Context) : PlatformActions {
    val pickedAction = "${context.packageName}.TAG_SHARE_PICKED"
    private val waiting = mutableMapOf<String, () -> Unit>()
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { i.getStringExtra("itemId")?.let { waiting[it]?.invoke() } }
    }

    override fun shareTags(images: List<TagImage>, itemId: String, onPicked: () -> Unit): Boolean {
        waiting[itemId] = onPicked
        val picked = PendingIntent.getBroadcast(
            context, itemId.hashCode(), Intent(pickedAction).setPackage(context.packageName).putExtra("itemId", itemId),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        return runCatching { LabelShare.intentFor(context, images, itemId, picked.intentSender) }
            .onSuccess { context.startActivity(it) }
            .isSuccess
    }

    // The system share sheet for a file in the app's cache, through FileProvider.
    override fun shareFile(file: Path, mimeType: String, title: String): Boolean = runCatching {
        val f = file.toFile()
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(f.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }.isSuccess

    override fun openAppSettings() {
        context.startActivity(
            Intent(AndroidSystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        )
    }

    override val cacheDir: Path get() = context.cacheDir.toOkioPath()
}

@Composable
actual fun rememberCameraPermission(onChange: () -> Unit): CameraPermission {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("scan_screen", Context.MODE_PRIVATE) }
    val changed by rememberUpdatedState(onChange)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { changed() }
    return remember(context, launcher) {
        object : CameraPermission {
            private fun granted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            override fun issue(): CameraIssue? {
                if (granted()) return null
                val asked = prefs.getBoolean(KEY_ASKED, false)
                val rationale = context.findActivity()?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) ?: false
                // Open settings when the system won't ask again: denied, no rationale, and we've asked before.
                return if (asked && !rationale) CameraIssue.NOT_ALLOWED_SETTINGS else CameraIssue.NOT_ALLOWED
            }
            override val shouldAskNow: Boolean get() = !granted() && !prefs.getBoolean(KEY_ASKED, false)
            override fun ask() { prefs.edit().putBoolean(KEY_ASKED, true).apply(); launcher.launch(Manifest.permission.CAMERA) }
            override fun openSettings() {
                context.startActivity(Intent(AndroidSystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
    }
}

private const val KEY_ASKED = "camera_asked"

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// For code that still works with java.io.File (the earlier screens).
fun Path.asFile(): File = toFile()

actual val systemFileSystem: okio.FileSystem get() = okio.FileSystem.SYSTEM

@Composable
actual fun rememberIsResumed(): () -> Boolean {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return remember(lifecycle) { { lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) } }
}
