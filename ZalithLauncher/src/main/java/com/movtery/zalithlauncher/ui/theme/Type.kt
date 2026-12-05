/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.enums.LauncherFont

val AppTypography = Typography()

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(resId, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }
)

private fun LauncherFont.fontFamily(): FontFamily? = when (this) {
    LauncherFont.DEFAULT -> null
    LauncherFont.MINECRAFT -> FontFamily(Font(R.font.monocraft))
    LauncherFont.POPPINS -> FontFamily(
        Font(R.font.poppins),
        Font(R.font.poppins_medium, FontWeight.Medium),
        Font(R.font.poppins_bold, FontWeight.Bold)
    )
    LauncherFont.NUNITO -> variableFamily(R.font.nunito)
    LauncherFont.COMFORTAA -> variableFamily(R.font.comfortaa)
    LauncherFont.JETBRAINS_MONO -> variableFamily(R.font.jetbrains_mono)
}

fun appTypography(font: LauncherFont): Typography {
    val family = font.fontFamily() ?: return AppTypography
    fun TextStyle.withFont() = copy(fontFamily = family)
    return with(AppTypography) {
        copy(
            displayLarge = displayLarge.withFont(),
            displayMedium = displayMedium.withFont(),
            displaySmall = displaySmall.withFont(),
            headlineLarge = headlineLarge.withFont(),
            headlineMedium = headlineMedium.withFont(),
            headlineSmall = headlineSmall.withFont(),
            titleLarge = titleLarge.withFont(),
            titleMedium = titleMedium.withFont(),
            titleSmall = titleSmall.withFont(),
            bodyLarge = bodyLarge.withFont(),
            bodyMedium = bodyMedium.withFont(),
            bodySmall = bodySmall.withFont(),
            labelLarge = labelLarge.withFont(),
            labelMedium = labelMedium.withFont(),
            labelSmall = labelSmall.withFont()
        )
    }
}
