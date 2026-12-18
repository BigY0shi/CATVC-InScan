package com.countryatv.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import qrcode.raw.ErrorCorrectionLevel
import qrcode.raw.QRCodeProcessor

// ZXing is JVM-only, so iOS uses qrcode-kotlin, a pure Kotlin encoder, with the same error
// correction level (M). Its mask choice can differ from ZXing's, so the module pattern may differ;
// both read back as the same text, which is what the tag needs.
internal actual fun encodeQr(text: String): QrModules {
    val raw = QRCodeProcessor(text, ErrorCorrectionLevel.MEDIUM).encode()
    val size = raw.size
    return QrModules(size, Array(size) { y -> BooleanArray(size) { x -> raw[y][x].dark } })
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun secureRandomBytes(count: Int): ByteArray {
    val bytes = ByteArray(count)
    val status = bytes.usePinned { SecRandomCopyBytes(kSecRandomDefault, count.toULong(), it.addressOf(0)) }
    check(status == errSecSuccess) { "The phone's secure random source failed ($status)." }
    return bytes
}
