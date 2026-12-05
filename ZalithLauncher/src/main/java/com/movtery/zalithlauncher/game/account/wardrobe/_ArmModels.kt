package com.movtery.zalithlauncher.game.account.wardrobe

import android.graphics.Bitmap
import com.movtery.petlib.ArmModel

/**
 * 皮肤模型类型到 PetLib 臂型的映射
 */
fun SkinModelType.toArmModel(): ArmModel? = when (this) {
    SkinModelType.STEVE -> ArmModel.Classic
    SkinModelType.ALEX -> ArmModel.Slim
    SkinModelType.NONE -> null
}

/**
 * 64x32 skins often fill the unused hat area with solid black (Notch does). As in the game,
 * such a legacy hat counts only when the right half of the texture has some transparency.
 */
fun Bitmap.hasVisibleHat(): Boolean = height * 2 != width ||
        (width / 2 until width).any { x -> (0 until height).any { y -> (getPixel(x, y) ushr 24) < 128 } }
