package com.example.platform

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.countryatv.core.Label
import com.countryatv.core.LabelContent
import com.countryatv.core.LabelSpec
import com.countryatv.core.MonoImage
import com.example.label.LabelLayout

actual typealias TagImage = Bitmap

actual fun TagImage.toImageBitmap(): ImageBitmap = asImageBitmap()

// Draws a whole tag at the printer's resolution: the QR code on the left, the details in words on
// the right. The result is pure black and white, ready for a thermal printer or for sharing.
actual object LabelRenderer {
    actual fun render(content: LabelContent, spec: LabelSpec, box: String?): Result<Bitmap> {
        val (qrImage, qr) = Label.drawQr(content, spec).getOrElse { return Result.failure(it) }
        val bitmap = Bitmap.createBitmap(spec.widthDots, spec.heightDots, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        for (y in 0 until qrImage.height) for (x in 0 until qrImage.width) {
            if (qrImage[x, y]) bitmap.setPixel(x, y, Color.BLACK)
        }

        val textLeft = LabelLayout.textLeft(qr)
        val textWidth = LabelLayout.textWidthFor(qr, spec)
        val lines = LabelLayout.linesWithBox(content, box)
        if (textWidth > 0) {
            val layout = layoutText(lines, textWidth.toFloat(), spec)
            val canvas = Canvas(bitmap)
            var baseline = layout.firstBaseline
            for (row in layout.rows) {
                canvas.drawText(row, textLeft.toFloat(), baseline, layout.paint)
                baseline += layout.textSize * LabelLayout.LINE
            }
        }
        return Result.success(threshold(bitmap))
    }

    actual fun printedRows(content: LabelContent, spec: LabelSpec, box: String?): List<String>? =
        LabelLayout.printedRows(content, spec, box, measurer())

    class TextLayout(val rows: List<String>, val textSize: Float, val firstBaseline: Float, val paint: Paint)

    // Where the words go: the rows as printed and their size. Separate from drawing so tests can check it.
    fun layoutText(lines: List<String>, width: Float, spec: LabelSpec): TextLayout {
        val paint = newPaint()
        val rows = LabelLayout.layout(lines, width, spec) { text, size -> paint.textSize = size; paint.measureText(text) }
        paint.textSize = rows.textSize
        return TextLayout(rows.rows, rows.textSize, rows.firstBaseline, paint)
    }

    private fun newPaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }

    private fun measurer(): (String, Float) -> Float {
        val paint = newPaint()
        return { text, size -> paint.textSize = size; paint.measureText(text) }
    }

    // Thermal printers print dots, not greys: anything darker than mid-grey becomes a dot.
    private fun threshold(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val pixels = IntArray(w * bitmap.height)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, bitmap.height)
        for (i in pixels.indices) {
            val p = pixels[i]
            val lum = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
            pixels[i] = if (lum < 128) Color.BLACK else Color.WHITE
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, bitmap.height)
        return bitmap
    }

    // The same tag as printer dots (true = black), for printer drivers.
    fun toMono(bitmap: Bitmap): MonoImage {
        val image = MonoImage(bitmap.width, bitmap.height)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        for (i in pixels.indices) image[i % bitmap.width, i / bitmap.width] = pixels[i] == Color.BLACK
        return image
    }
}
