package com.countryatv.core

import kotlin.math.floor

// The size of the label stock and the printer's resolution. Everything is laid out in printer
// dots so the QR modules land on whole dots and print crisp.
data class LabelSpec(val widthMm: Double, val heightMm: Double, val dpi: Int) {
    val widthDots: Int get() = mmToDots(widthMm)
    val heightDots: Int get() = mmToDots(heightMm)
    fun mmToDots(mm: Double): Int = floor(mm / 25.4 * dpi + 0.5).toInt()

    companion object {
        // A common small thermal label: 50 x 30 mm at 203 dpi.
        val DEFAULT = LabelSpec(widthMm = 50.0, heightMm = 30.0, dpi = 203)
    }
}

// A black-and-white image, one bit per printer dot. This is what a label printer receives.
class MonoImage(val width: Int, val height: Int, private val bits: BooleanArray = BooleanArray(width * height)) {
    init {
        require(bits.size == width * height)
    }
    operator fun get(x: Int, y: Int): Boolean = bits[y * width + x]
    operator fun set(x: Int, y: Int, black: Boolean) { bits[y * width + x] = black }
    fun blackCount(): Int = bits.count { it }
}

// The square QR code for one tag, as modules (true = black), before scaling.
class QrModules(val size: Int, private val dark: Array<BooleanArray>) {
    operator fun get(x: Int, y: Int): Boolean = dark[y][x]
}

sealed class LabelProblem(val message: String) {
    class TooSmall(neededMm: Double, spec: LabelSpec) : LabelProblem(
        "This tag needs a label at least ${wholeMm(neededMm)} mm tall to print a QR code phones can read. " +
            "The printer is set to ${wholeMm(spec.widthMm)} x ${wholeMm(spec.heightMm)} mm."
    )
}

// What goes on a printed tag: a QR code (item ID plus the entered details, never price, status or
// customer data) and the same details in words, so a person can read it without a phone.
object Label {
    // Each QR module is at least this many dots; smaller modules blur on thermal labels and phone cameras miss them.
    const val MIN_DOTS_PER_MODULE = 3
    // Blank border around the QR code, in modules (the QR standard asks for 4).
    const val QUIET_ZONE_MODULES = 4

    // Error correction M, UTF-8. ZXing on the JVM and Android; on iOS see QrEncoder.ios.kt.
    fun qr(content: LabelContent): QrModules = encodeQr(LabelPayload.encode(content))

    // The human-readable lines, most important first. A short form of the ID is last, so a tag can
    // be looked up by typing it if the QR code gets damaged.
    fun lines(content: LabelContent): List<String> = buildList {
        add(listOf(content.year, content.make, content.model).filter { it.isNotBlank() }.joinToString(" "))
        listOf(content.subModel, content.color).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotEmpty() }?.let(::add)
        content.unitType.takeIf { it.isNotBlank() }?.let(::add)
        content.vin.takeIf { it.isNotBlank() }?.let { add("VIN $it") }
        add("ID ${ItemId.shortForm(content.id)}")
    }

    // Where the QR code goes on the label: a square on the left, as tall as the label allows. The
    // quiet zone is on the label itself, since the box under a label edge may not be white.
    data class QrPlacement(val left: Int, val top: Int, val dotsPerModule: Int, val sizeDots: Int)

    fun placeQr(qr: QrModules, spec: LabelSpec): Result<QrPlacement> {
        val modulesWithQuiet = qr.size + 2 * QUIET_ZONE_MODULES
        // The QR code takes at most a little over half the width, leaving room for the words.
        val perModule = minOf(spec.heightDots, spec.widthDots * 11 / 20) / modulesWithQuiet
        if (perModule < MIN_DOTS_PER_MODULE) {
            val neededDots = modulesWithQuiet * MIN_DOTS_PER_MODULE
            return Result.failure(LabelTooSmall(LabelProblem.TooSmall(neededDots * 25.4 / spec.dpi, spec)))
        }
        val size = qr.size * perModule
        return Result.success(
            QrPlacement(left = QUIET_ZONE_MODULES * perModule, top = (spec.heightDots - size) / 2, dotsPerModule = perModule, sizeDots = size)
        )
    }

    // The QR code alone, drawn into a label-sized image. The app draws the text beside it.
    fun drawQr(content: LabelContent, spec: LabelSpec): Result<Pair<MonoImage, QrPlacement>> {
        val qr = qr(content)
        val placement = placeQr(qr, spec).getOrElse { return Result.failure(it) }
        val image = MonoImage(spec.widthDots, spec.heightDots)
        for (my in 0 until qr.size) for (mx in 0 until qr.size) {
            if (!qr[mx, my]) continue
            for (dy in 0 until placement.dotsPerModule) for (dx in 0 until placement.dotsPerModule) {
                image[placement.left + mx * placement.dotsPerModule + dx, placement.top + my * placement.dotsPerModule + dy] = true
            }
        }
        return Result.success(image to placement)
    }
}

class LabelTooSmall(val problem: LabelProblem) : Exception(problem.message)

// A length in whole millimetres, rounded half up, as String.format("%.0f") did on the JVM.
internal fun wholeMm(mm: Double): String = floor(mm + 0.5).toLong().toString()

// Encodes [text] as a QR code (error correction M, UTF-8). Each platform has its own encoder.
internal expect fun encodeQr(text: String): QrModules
