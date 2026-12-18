package com.example.platform

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.countryatv.core.LabelPayload
import com.countryatv.core.Vin
import com.countryatv.core.VinCheck
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVCaptureConnection
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVCaptureDeviceInput
import platform.AVFoundation.AVCaptureMetadataOutput
import platform.AVFoundation.AVCaptureMetadataOutputObjectsDelegateProtocol
import platform.AVFoundation.AVCaptureOutput
import platform.AVFoundation.AVCaptureSession
import platform.AVFoundation.AVCaptureTorchModeOff
import platform.AVFoundation.AVCaptureTorchModeOn
import platform.AVFoundation.AVCaptureVideoPreviewLayer
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVMetadataMachineReadableCodeObject
import platform.AVFoundation.AVMetadataObjectTypeCode128Code
import platform.AVFoundation.AVMetadataObjectTypeCode39Code
import platform.AVFoundation.AVMetadataObjectTypeDataMatrixCode
import platform.AVFoundation.AVMetadataObjectTypeQRCode
import platform.AVFoundation.hasTorch
import platform.AVFoundation.torchMode
import platform.CoreGraphics.CGRectMake
import platform.QuartzCore.CATransaction
import platform.UIKit.UIColor
import platform.UIKit.UIView
import platform.darwin.DISPATCH_QUEUE_PRIORITY_DEFAULT
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue

// The camera picture with the barcode reader, on AVFoundation's own reader (QR, Data Matrix,
// Code 128, Code 39), with the same rules as Android's (see the expect declaration).
@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun CameraPreviewScanner(
    onBarcodeDetected: (String) -> Unit,
    onFailure: () -> Unit,
    modifier: Modifier,
    paused: Boolean,
    ignoreUntilGone: String?,
    onePerFrame: Boolean,
    torchOn: Boolean,
    onTorch: (available: Boolean, on: Boolean) -> Unit,
) {
    val report by rememberUpdatedState(onBarcodeDetected)
    val fail by rememberUpdatedState(onFailure)
    val torchReport by rememberUpdatedState(onTorch)
    val isPaused by rememberUpdatedState(paused)
    val ignore by rememberUpdatedState(ignoreUntilGone)
    val single by rememberUpdatedState(onePerFrame)

    val camera = remember { Camera() }
    LaunchedEffect(ignoreUntilGone) { camera.ignoreSeenAt = uptimeMillis() }
    camera.onCodes = { values ->
        if (!isPaused) {
            val now = uptimeMillis()
            var found = values.filter { it.isNotBlank() }
            val skip = ignore
            if (skip != null && found.any { it == skip }) {
                val gone = now - camera.ignoreSeenAt > 1000
                camera.ignoreSeenAt = now
                if (!gone) found = found.filter { it != skip }
            }
            if (single) found = listOfNotNull(pick(found))
            for (raw in found) {
                if (raw != camera.lastValue || now - camera.lastAt > 2500L) {
                    camera.lastValue = raw
                    camera.lastAt = now
                    report(raw)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        if (!camera.start()) fail() else torchReport(camera.hasTorch, false)
        onDispose { camera.stop() }
    }
    // Freeze the picture while a read shows: the preview connection stops updating the layer.
    LaunchedEffect(paused) { camera.preview.connection?.enabled = !paused }
    LaunchedEffect(torchOn) { if (camera.hasTorch) torchReport(true, camera.setTorch(torchOn)) }

    UIKitView(
        factory = { PreviewView(camera.preview) },
        modifier = modifier.fillMaxSize(),
    )
}

@OptIn(ExperimentalForeignApi::class)
private class Camera {
    val session = AVCaptureSession()
    val preview = AVCaptureVideoPreviewLayer(session = session).apply { videoGravity = AVLayerVideoGravityResizeAspectFill }
    private var device: AVCaptureDevice? = null
    var onCodes: (List<String>) -> Unit = {}
    var ignoreSeenAt = 0L
    var lastValue = ""
    var lastAt = 0L
    val hasTorch: Boolean get() = device?.hasTorch == true

    private val delegate = object : NSObject(), AVCaptureMetadataOutputObjectsDelegateProtocol {
        override fun captureOutput(output: AVCaptureOutput, didOutputMetadataObjects: List<*>, fromConnection: AVCaptureConnection) {
            val values = didOutputMetadataObjects.mapNotNull { (it as? AVMetadataMachineReadableCodeObject)?.stringValue }
            if (values.isNotEmpty()) onCodes(values)
        }
    }

    // False when there is no camera (the Simulator) or it can't be opened.
    fun start(): Boolean {
        val d = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo) ?: return false
        val input = AVCaptureDeviceInput.deviceInputWithDevice(d, null) as? AVCaptureDeviceInput ?: return false
        if (!session.canAddInput(input)) return false
        session.addInput(input)
        val output = AVCaptureMetadataOutput()
        if (!session.canAddOutput(output)) return false
        session.addOutput(output)
        output.setMetadataObjectsDelegate(delegate, dispatch_get_main_queue())
        val wanted = listOf(AVMetadataObjectTypeQRCode, AVMetadataObjectTypeDataMatrixCode, AVMetadataObjectTypeCode128Code, AVMetadataObjectTypeCode39Code)
        output.metadataObjectTypes = wanted.filter { it in output.availableMetadataObjectTypes }
        device = d
        // startRunning blocks, so it runs off the main thread.
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.startRunning() }
        return true
    }

    fun stop() {
        setTorch(false)
        dispatch_async(dispatch_get_global_queue(DISPATCH_QUEUE_PRIORITY_DEFAULT.toLong(), 0u)) { session.stopRunning() }
    }

    // Returns the torch's real state afterwards.
    fun setTorch(on: Boolean): Boolean {
        val d = device ?: return false
        if (!d.hasTorch) return false
        if (d.lockForConfiguration(null)) {
            d.torchMode = if (on) AVCaptureTorchModeOn else AVCaptureTorchModeOff
            d.unlockForConfiguration()
        }
        return d.torchMode == AVCaptureTorchModeOn
    }
}

// Keeps the preview layer the size of the view as Compose lays it out.
@OptIn(ExperimentalForeignApi::class)
private class PreviewView(private val preview: AVCaptureVideoPreviewLayer) : UIView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    init {
        backgroundColor = UIColor.blackColor
        layer.addSublayer(preview)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        preview.frame = bounds
        CATransaction.commit()
    }
}

// Our QR tag first, then a valid VIN, then anything else.
private fun pick(found: List<String>): String? = found.minByOrNull { v0 ->
    val v = v0.trim()
    when {
        LabelPayload.decode(v) != null -> 0
        Vin.normalize(v).length == 17 && Vin.check(v) == VinCheck.Ok -> 1
        else -> 2
    }
}
