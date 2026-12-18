package com.example.label

import com.countryatv.core.LabelSpec
import com.example.platform.Settings

// The label stock this phone prints on. Kept per phone, since each phone pairs with its own printer.
// Stored in "label_settings" (the Android preferences file it always used).
class LabelSettings(private val prefs: Settings) {
    fun load(): LabelSpec = LabelSpec(
        widthMm = prefs.float(KEY_WIDTH, LabelSpec.DEFAULT.widthMm.toFloat()).toDouble(),
        heightMm = prefs.float(KEY_HEIGHT, LabelSpec.DEFAULT.heightMm.toFloat()).toDouble(),
        dpi = prefs.int(KEY_DPI, LabelSpec.DEFAULT.dpi)
    )

    fun save(spec: LabelSpec) {
        prefs.edit {
            putFloat(KEY_WIDTH, spec.widthMm.toFloat())
            putFloat(KEY_HEIGHT, spec.heightMm.toFloat())
            putInt(KEY_DPI, spec.dpi)
        }
    }

    companion object {
        const val PREFS_NAME = "label_settings"
        private const val KEY_WIDTH = "width_mm"
        private const val KEY_HEIGHT = "height_mm"
        private const val KEY_DPI = "dpi"
    }
}
