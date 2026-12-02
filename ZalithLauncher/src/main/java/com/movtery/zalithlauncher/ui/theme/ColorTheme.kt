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

enum class ColorThemeType(val seed: Long = 0) {
    DYNAMIC,
    RED(0xFFD32F2F),
    BLUE(0xFF1E4FD8),
    LIGHT_BLUE(0xFF29B6F6),
    CYAN(0xFF00BCD4),
    GREEN(0xFF2E7D32),
    LIME(0xFFAEEA00),
    YELLOW(0xFFFFD600),
    ORANGE(0xFFF57C00),
    PINK(0xFFF06292),
    MAGENTA(0xFFE000E0),
    PURPLE(0xFF7B1FA2),
    LIGHT_GRAY(0xFFBDBDBD),
    GRAY(0xFF757575),
    BLACK(0xFF000000),
    SUPER_BLACK(0xFF000000),
    CUSTOM
}
