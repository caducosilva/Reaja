package com.reaja.app.ui

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.reaja.app.R

private val Texto = FontFamily(
    Font(R.font.texto, FontWeight.Normal),
    Font(R.font.texto_forte, FontWeight.SemiBold)
)

/** Tamanhos do Material 3 com a fonte do aplicativo. */
val TipografiaReaja = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Texto),
        displayMedium = displayMedium.copy(fontFamily = Texto),
        displaySmall = displaySmall.copy(fontFamily = Texto),
        headlineLarge = headlineLarge.copy(fontFamily = Texto),
        headlineMedium = headlineMedium.copy(fontFamily = Texto),
        headlineSmall = headlineSmall.copy(fontFamily = Texto),
        titleLarge = titleLarge.copy(fontFamily = Texto),
        titleMedium = titleMedium.copy(fontFamily = Texto),
        titleSmall = titleSmall.copy(fontFamily = Texto),
        bodyLarge = bodyLarge.copy(fontFamily = Texto),
        bodyMedium = bodyMedium.copy(fontFamily = Texto),
        bodySmall = bodySmall.copy(fontFamily = Texto),
        labelLarge = labelLarge.copy(fontFamily = Texto),
        labelMedium = labelMedium.copy(fontFamily = Texto),
        labelSmall = labelSmall.copy(fontFamily = Texto)
    )
}
