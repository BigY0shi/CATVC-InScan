package com.countryatv.core

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import java.security.SecureRandom

internal actual fun encodeQr(text: String): QrModules {
    val code = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
    val m = code.matrix
    return QrModules(m.width, Array(m.height) { y -> BooleanArray(m.width) { x -> m.get(x, y).toInt() == 1 } })
}

private val random = SecureRandom()

internal actual fun secureRandomBytes(count: Int): ByteArray = ByteArray(count).also { random.nextBytes(it) }
