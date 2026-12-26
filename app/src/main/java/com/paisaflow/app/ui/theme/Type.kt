package com.paisaflow.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.paisaflow.app.R

/**
 * Calibri-metric-compatible humanist sans-serif font family (Carlito, open-source).
 * Tuned to normal, comfortable reading sizes across all screens.
 */
val CalibriFontFamily = FontFamily(
    Font(R.font.calibri_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.calibri_regular, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.calibri_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.calibri_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.calibri_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.calibri_bold, FontWeight.ExtraBold, FontStyle.Normal)
)

val PaisaFlowTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp
    ),
    titleLarge = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleMedium = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = CalibriFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)
