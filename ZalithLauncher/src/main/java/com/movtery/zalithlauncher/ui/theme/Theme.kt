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

import com.movtery.zalithlauncher.ui.components.PressScaleIndication
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.graphics.luminance
import android.os.Build
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.isLauncherInDarkTheme
import com.movtery.zalithlauncher.ui.theme.components.activeMaskView
import com.movtery.zalithlauncher.utils.festival.Festival
import com.movtery.zalithlauncher.utils.festival.LocalFestivals
import com.movtery.zalithlauncher.viewmodel.BackgroundViewModel
import com.movtery.zalithlauncher.viewmodel.LocalBackgroundViewModel
import top.yukonga.miuix.kmp.utils.MiuixOverscrollFactory

/** Fixed colour themes, generated from their seed colour */
fun presetColorScheme(theme: ColorThemeType, isDark: Boolean): ColorScheme {
    val dark = isDark || theme == ColorThemeType.SUPER_BLACK
    val style = when (theme) {
        ColorThemeType.LIGHT_GRAY, ColorThemeType.GRAY,
        ColorThemeType.BLACK, ColorThemeType.SUPER_BLACK -> PaletteStyle.Monochrome
        else -> PaletteStyle.Fidelity
    }
    val scheme = dynamicColorScheme(primary = Color(theme.seed), isDark = dark, style = style)
    // monochrome ignores the seed, so the neutrals set their own primary to stay distinct
    return when (theme) {
        ColorThemeType.LIGHT_GRAY -> scheme.neutral(if (dark) 0xFFE0E0E0 else 0xFF8A8A8A)
        ColorThemeType.GRAY -> scheme.neutral(if (dark) 0xFFA6A6A6 else 0xFF5F5F5F)
        ColorThemeType.BLACK -> scheme.neutral(if (dark) 0xFF757575 else 0xFF000000)
        ColorThemeType.SUPER_BLACK -> scheme.neutral(0xFFFFFFFF).copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceDim = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color.Black,
            surfaceContainer = Color(0xFF080808),
            surfaceContainerHigh = Color(0xFF101010),
            surfaceContainerHighest = Color(0xFF181818)
        )
        else -> scheme
    }
}

private fun ColorScheme.neutral(argb: Long): ColorScheme {
    val color = Color(argb)
    return copy(primary = color, onPrimary = if (color.luminance() > 0.4f) Color.Black else Color.White)
}

private fun customLight(
    color: Color,
    style: PaletteStyle,
): ColorScheme {
    return dynamicColorScheme(
        primary = color,
        isDark = false,
        style = style,
    )
}

private fun customDark(
    color: Color,
    style: PaletteStyle,
): ColorScheme {
    return dynamicColorScheme(
        primary = color,
        isDark = true,
        style = style,
    )
}

@Composable
fun ZalithLauncherTheme(
    darkTheme: Boolean = isLauncherInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    backgroundViewModel: BackgroundViewModel? = null,
    festivals: List<Festival> = emptyList(),
    content: @Composable () -> Unit
) {
    val colorTheme = LauncherSettings.launcherColorTheme.state
    val customColorInt = LauncherSettings.launcherCustomColor.state
    val customColor = Color(customColorInt)
    val customPaletteStyle = LauncherSettings.launcherCustomPaletteStyle.state

    val context = LocalContext.current

    val font = LauncherSettings.launcherFont.state
    val typography = remember(font) { appTypography(font) }

    val targetColorScheme = remember(darkTheme, dynamicColor, colorTheme, customColor, customPaletteStyle) {
        when {
            dynamicColor && colorTheme == ColorThemeType.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }

            colorTheme == ColorThemeType.CUSTOM ->
                if (darkTheme) customDark(customColor, customPaletteStyle)
                else customLight(customColor, customPaletteStyle)

            // DYNAMIC below Android 12 has no system colours
            else -> presetColorScheme(
                theme = if (colorTheme == ColorThemeType.DYNAMIC) ColorThemeType.RED else colorTheme,
                isDark = darkTheme
            )
        }
    }

    var currentDarkTheme by remember { mutableStateOf(darkTheme) }
    var currentDisplayScheme by remember { mutableStateOf(targetColorScheme) }

    LaunchedEffect(darkTheme, targetColorScheme) {
        if (darkTheme != currentDarkTheme) {
            context.activeMaskView(
                maskComplete = {
                    currentDarkTheme = darkTheme
                    currentDisplayScheme = targetColorScheme
                },
                maskAnimFinish = {

                }
            )
        } else {
            currentDarkTheme = darkTheme
            currentDisplayScheme = targetColorScheme
        }
    }

    CompositionLocalProvider(
        LocalBackgroundViewModel provides backgroundViewModel,
        LocalFestivals provides festivals,
        LocalOverscrollFactory provides MiuixOverscrollFactory,
    ) {
        MaterialExpressiveTheme(
            colorScheme = currentDisplayScheme,
            motionScheme = MotionScheme.expressive(),
            typography = typography,
        ) {
            // inside the theme so it replaces the default ripple
            CompositionLocalProvider(LocalIndication provides PressScaleIndication, content = content)
        }
    }
}
