package com.fitzy.audily.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitzy.audily.R

/** The Contour theme from the voting card. */
object Contour {
    val canvas = Color(0xFF0E1013)
    val surface = Color(0xFF17191E)
    val line = Color(0xFF2B2F36)
    val text = Color(0xFFF2F2EF)
    val muted = Color(0xFFA0A4AB)
    val gold = Color(0xFFE0BC5A)
    val active = Color(0xFF35C48D)
    val corner = 24.dp
}

private val inter = FontFamily(Font(R.font.inter_regular), Font(R.font.inter_semibold, FontWeight.SemiBold))

object Type {
    val title = TextStyle(Contour.text, 32.sp, fontFamily = FontFamily(Font(R.font.space_grotesk_semibold)))
    val label = TextStyle(Contour.text, 20.sp, FontWeight.SemiBold, fontFamily = inter)
    val body = TextStyle(Contour.muted, 18.sp, fontFamily = inter, lineHeight = 26.sp)
    val metric = TextStyle(Contour.text, 18.sp, fontFamily = FontFamily(Font(R.font.jetbrains_mono_regular)))
}
