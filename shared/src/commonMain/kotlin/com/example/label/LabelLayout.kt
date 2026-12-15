package com.example.label

import com.countryatv.core.Label
import com.countryatv.core.LabelContent
import com.countryatv.core.LabelSpec

// Where the words go on a tag, the same on every platform: each platform only measures text
// (bold sans-serif at a size in printer dots) and draws. The QR code always carries everything.
object LabelLayout {
    // Smallest text worth printing; below this the words are dropped from the end rather than
    // printed unreadably small.
    private const val MIN_TEXT_MM = 1.6
    const val LINE = 1.18f

    class Rows(val rows: List<String>, val textSize: Float, val firstBaseline: Float)

    fun textLeft(qr: Label.QrPlacement): Int = qr.left + qr.sizeDots + Label.QUIET_ZONE_MODULES * qr.dotsPerModule

    fun textWidthFor(qr: Label.QrPlacement, spec: LabelSpec): Int = spec.widthDots - spec.mmToDots(1.0) - textLeft(qr)

    fun linesWithBox(content: LabelContent, box: String?): List<String> {
        val lines = Label.lines(content)
        return if (box == null) lines else lines.dropLast(1) + box + lines.last()
    }

    // [measure] gives the width of a text at a size, both in printer dots.
    fun layout(lines: List<String>, width: Float, spec: LabelSpec, measure: (String, Float) -> Float): Rows {
        val top = spec.mmToDots(1.5).toFloat()
        val bottom = spec.heightDots - spec.mmToDots(1.5).toFloat()
        val height = bottom - top
        val minSize = spec.mmToDots(MIN_TEXT_MM).toFloat()
        // VIN and ID are only useful whole, so they never wrap or get cut; the text shrinks until
        // they fit. Other long lines wrap onto a second row, then get cut with "…".
        val exact = lines.filter { it.startsWith("VIN ") || it.startsWith("ID ") }.toSet()
        var size = height / lines.size / LINE
        var rows: List<String>
        while (true) {
            val m = { t: String -> measure(t, size) }
            rows = lines.flatMap { if (it in exact) listOf(it) else wrap(it, m, width) }
            val exactFits = exact.all { m(it) <= width }
            if ((exactFits && rows.size * size * LINE <= height) || size <= minSize) break
            size = maxOf(minSize, size * 0.94f)
        }
        val m = { t: String -> measure(t, size) }
        if (exact.any { m(it) > width }) {
            // Never print a cut-off VIN or ID: leave it off; the QR code still carries it.
            rows = rows.filter { it !in exact || m(it) <= width }
        }
        // Still too tall at the smallest size: drop detail rows from the end, but always keep the ID.
        while (rows.size > 2 && rows.size * size * LINE > height) rows = rows.dropLast(2) + rows.last()
        // Centre the block of text beside the QR code.
        return Rows(rows, size, top + (height - rows.size * size * LINE) / 2 + size)
    }

    // The rows that will print beside the QR code, or null when the tag doesn't fit at all.
    fun printedRows(content: LabelContent, spec: LabelSpec, box: String?, measure: (String, Float) -> Float): List<String>? {
        val qr = Label.placeQr(Label.qr(content), spec).getOrNull() ?: return null
        val width = textWidthFor(qr, spec)
        if (width <= 0) return emptyList()
        return layout(linesWithBox(content, box), width.toFloat(), spec, measure).rows
    }

    // Splits a line at spaces onto at most two rows; whatever still doesn't fit is cut with "…".
    private fun wrap(text: String, measure: (String) -> Float, width: Float): List<String> {
        if (measure(text) <= width) return listOf(text)
        val words = text.split(' ')
        if (words.size == 1) return listOf(ellipsize(text, measure, width))
        var firstEnd = words.size - 1
        while (firstEnd > 1 && measure(words.take(firstEnd).joinToString(" ")) > width) firstEnd--
        val first = words.take(firstEnd).joinToString(" ")
        val rest = words.drop(firstEnd).joinToString(" ")
        return if (rest.isEmpty()) listOf(ellipsize(first, measure, width)) else listOf(ellipsize(first, measure, width), ellipsize(rest, measure, width))
    }

    private fun ellipsize(text: String, measure: (String) -> Float, width: Float): String {
        if (measure(text) <= width) return text
        var end = text.length
        while (end > 1 && measure(text.substring(0, end) + "…") > width) end--
        return text.substring(0, end) + "…"
    }
}
