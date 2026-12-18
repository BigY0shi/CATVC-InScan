package com.example.ui.inscan

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.example.shared.R

actual val Barlow: FontFamily = FontFamily(Font(R.font.barlow_semi_condensed_bold, FontWeight.Bold))
actual val Atkinson: FontFamily = FontFamily(
    Font(R.font.atkinson_next_regular, FontWeight.Normal),
    Font(R.font.atkinson_next_medium, FontWeight.Medium),
    Font(R.font.atkinson_next_semibold, FontWeight.SemiBold),
    Font(R.font.atkinson_next_bold, FontWeight.Bold),
)
actual val AtkinsonMono: FontFamily = FontFamily(
    Font(R.font.atkinson_mono_medium, FontWeight.Medium),
    Font(R.font.atkinson_mono_bold, FontWeight.Bold),
)
