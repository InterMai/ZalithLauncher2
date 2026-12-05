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

package com.movtery.zalithlauncher.ui.screens.content.elements

import com.movtery.zalithlauncher.game.account.wardrobe.hasVisibleHat
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.movtery.zalithlauncher.game.account.wardrobe.SkinModelType

/** Flat front view of a whole skin; far cheaper than another 3D renderer */
@Composable
fun SkinFrontPreview(skin: ByteArray, model: SkinModelType, modifier: Modifier = Modifier) {
    val bitmap = remember(skin) { BitmapFactory.decodeByteArray(skin, 0, skin.size) } ?: return
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val hat = remember(bitmap) { bitmap.hasVisibleHat() }
    Canvas(modifier = modifier) {
        val unit = minOf(size.width / 16f, size.height / 32f)
        val left = (size.width - unit * 16f) / 2f
        val top = (size.height - unit * 32f) / 2f
        fun part(u: Int, v: Int, w: Int, h: Int, x: Int, y: Int) = drawImage(
            image = image,
            srcOffset = IntOffset(u, v),
            srcSize = IntSize(w, h),
            dstOffset = IntOffset((left + x * unit).toInt(), (top + y * unit).toInt()),
            dstSize = IntSize((w * unit).toInt(), (h * unit).toInt()),
            filterQuality = FilterQuality.None
        )
        val arm = if (model == SkinModelType.ALEX) 3 else 4
        val dual = image.height == 64
        part(8, 8, 8, 8, 4, 0) //head
        part(20, 20, 8, 12, 4, 8) //body
        part(44, 20, arm, 12, 4 - arm, 8) //right arm
        part(4, 20, 4, 12, 4, 20) //right leg
        //64x32 skins have no left limbs of their own
        part(if (dual) 36 else 44, if (dual) 52 else 20, arm, 12, 12, 8)
        part(if (dual) 20 else 4, if (dual) 52 else 20, 4, 12, 8, 20)
        if (hat) part(40, 8, 8, 8, 4, 0)
        if (dual) {
            part(20, 36, 8, 12, 4, 8)
            part(44, 36, arm, 12, 4 - arm, 8)
            part(52, 52, arm, 12, 12, 8)
            part(4, 36, 4, 12, 4, 20)
            part(4, 52, 4, 12, 8, 20)
        }
    }
}
