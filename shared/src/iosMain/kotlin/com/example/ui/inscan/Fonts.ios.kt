package com.example.ui.inscan

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

// The same bundled fonts as Android, copied into the app bundle (iosApp/project.yml). A missing
// file falls back to the system font rather than crashing.
@OptIn(ExperimentalForeignApi::class)
private fun bundled(name: String, weight: FontWeight): Font? {
    val path = NSBundle.mainBundle.pathForResource(name, "ttf") ?: return null
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val bytes = ByteArray(data.length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
    return Font(identity = name, data = bytes, weight = weight)
}

private fun family(vararg fonts: Font?): FontFamily =
    fonts.filterNotNull().takeIf { it.isNotEmpty() }?.let { FontFamily(it) } ?: FontFamily.Default

actual val Barlow: FontFamily = family(bundled("barlow_semi_condensed_bold", FontWeight.Bold))
actual val Atkinson: FontFamily = family(
    bundled("atkinson_next_regular", FontWeight.Normal),
    bundled("atkinson_next_medium", FontWeight.Medium),
    bundled("atkinson_next_semibold", FontWeight.SemiBold),
    bundled("atkinson_next_bold", FontWeight.Bold),
)
actual val AtkinsonMono: FontFamily = family(
    bundled("atkinson_mono_medium", FontWeight.Medium),
    bundled("atkinson_mono_bold", FontWeight.Bold),
)
