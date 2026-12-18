package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.countryatv.core.LabelSpec

private data class Preset(val name: String, val spec: LabelSpec)

private val PRESETS = listOf(
    Preset("50 × 30 mm, 203 dpi", LabelSpec(50.0, 30.0, 203)),
    Preset("40 × 30 mm, 203 dpi", LabelSpec(40.0, 30.0, 203)),
    // Brother PT-P910BT: 36 mm tape prints a 32 mm tall area, at 360 dpi (checkin-ui-spec.md 2).
    Preset("36 mm tape, 70 mm long, 360 dpi", LabelSpec(70.0, 32.0, 360)),
    Preset("62 × 29 mm, 300 dpi", LabelSpec(62.0, 29.0, 300))
)

@Composable
fun LabelSizeDialog(current: LabelSpec, onSave: (LabelSpec) -> Unit, onDismiss: () -> Unit) {
    var width by remember { mutableStateOf(current.widthMm.toString()) }
    var height by remember { mutableStateOf(current.heightMm.toString()) }
    var dpi by remember { mutableStateOf(current.dpi.toString()) }
    val parsed = run {
        val w = width.toDoubleOrNull(); val h = height.toDoubleOrNull(); val d = dpi.toIntOrNull()
        if (w != null && h != null && d != null && w in 10.0..200.0 && h in 6.0..200.0 && d in 100..600) LabelSpec(w, h, d) else null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Label size") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Match the labels loaded in this phone's printer. The resolution is in the printer's specs.", style = MaterialTheme.typography.bodySmall)
                PRESETS.forEach { p ->
                    FilterChip(
                        selected = parsed == p.spec,
                        onClick = { width = p.spec.widthMm.toString(); height = p.spec.heightMm.toString(); dpi = p.spec.dpi.toString() },
                        label = { Text(p.name) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(width, { width = it }, label = { Text("Width mm") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(height, { height = it }, label = { Text("Height mm") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(dpi, { dpi = it }, label = { Text("dpi") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                if (parsed == null) Text("Width 10–200 mm, height 6–200 mm, 100–600 dpi.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onSave) }, enabled = parsed != null) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

