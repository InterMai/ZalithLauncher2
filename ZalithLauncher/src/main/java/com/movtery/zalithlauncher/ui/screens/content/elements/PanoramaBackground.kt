package com.movtery.zalithlauncher.ui.screens.content.elements

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.utils.GSON
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val TAG = "PanoramaBackground"
private const val TILES = 8
private const val MAX_FACE_SIZE = 1024
private const val DEGREES_PER_SECOND = 2f
private const val PITCH_DEGREES = 10f
private const val VERTICAL_FOV_DEGREES = 85f

/**
 * 读取版本客户端 jar 中的主菜单全景图（0~3 为水平四面，4 为顶，5 为底）
 * @return 版本没有全景图或读取失败时返回 null
 */
fun loadPanorama(version: Version): List<Bitmap>? = runCatching {
    val manifest = File(version.getVersionPath(), "${version.getVersionName()}.json")
    val inheritsFrom = GSON.fromJson(manifest.readText(), com.google.gson.JsonObject::class.java)
        .get("inheritsFrom")?.asString
    val jar = version.getInheritedClientJar(inheritsFrom) ?: version.getClientJar()

    ZipFile(jar).use { zip ->
        List(6) { face ->
            val entry = zip.getEntry("assets/minecraft/textures/gui/title/background/panorama_$face.png")
                ?: return@runCatching null
            val bytes = zip.getInputStream(entry).use { it.readBytes() }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > MAX_FACE_SIZE) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return@runCatching null
        }
    }
}.onFailure {
    Logger.warning(TAG, "Failed to load the panorama of ${version.getVersionName()}", it)
}.getOrNull()

/**
 * 将立方体某一面上的点投影到屏幕
 * @param u 面内横坐标 0~1
 * @param v 面内纵坐标 0~1
 * @param yaw 相机向右转动的弧度
 * @param pitch 相机向下俯视的弧度
 * @param out 写入相对屏幕中心、焦距为 1 的投影坐标
 * @return 点位于相机后方时返回 false
 */
internal fun projectPanoramaPoint(
    face: Int, u: Float, v: Float,
    yaw: Float, pitch: Float,
    out: FloatArray, offset: Int = 0
): Boolean {
    val a = 2f * u - 1f
    val b = 2f * v - 1f
    val x: Float
    val y: Float
    val z: Float
    when (face) {
        0 -> { x = a; y = b; z = 1f }
        1 -> { x = 1f; y = b; z = -a }
        2 -> { x = -a; y = b; z = -1f }
        3 -> { x = -1f; y = b; z = a }
        4 -> { x = a; y = -1f; z = b }
        else -> { x = a; y = 1f; z = -b }
    }
    val rx = x * cos(yaw) - z * sin(yaw)
    val yawZ = x * sin(yaw) + z * cos(yaw)
    val ry = y * cos(pitch) - yawZ * sin(pitch)
    val rz = y * sin(pitch) + yawZ * cos(pitch)
    if (rz < 0.05f) return false
    out[offset] = rx / rz
    out[offset + 1] = ry / rz
    return true
}

/**
 * 缓慢旋转的全景背景：每个面切成小块，逐块做透视变换绘制
 */
@Composable
fun PanoramaBackground(
    faces: List<Bitmap>,
    modifier: Modifier = Modifier
) {
    var yawDegrees by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                yawDegrees = (yawDegrees + (now - last) / 1e9f * DEGREES_PER_SECOND) % 360f
                last = now
            }
        }
    }

    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val matrix = remember { Matrix() }
    val source = remember { FloatArray(8) }
    val target = remember { FloatArray(8) }
    val sourceRect = remember { Rect() }

    Canvas(modifier = modifier) {
        val yaw = Math.toRadians(yawDegrees.toDouble()).toFloat()
        val pitch = Math.toRadians(PITCH_DEGREES.toDouble()).toFloat()
        val focal = size.height / 2f / tan(Math.toRadians(VERTICAL_FOV_DEGREES / 2.0)).toFloat()

        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            faces.forEachIndexed { face, bitmap ->
                for (row in 0 until TILES) {
                    for (column in 0 until TILES) {
                        sourceRect.set(
                            column * bitmap.width / TILES,
                            row * bitmap.height / TILES,
                            (column + 1) * bitmap.width / TILES,
                            (row + 1) * bitmap.height / TILES
                        )
                        //左上、右上、右下、左下
                        var visible = true
                        for (corner in 0 until 4) {
                            val right = corner == 1 || corner == 2
                            val bottom = corner >= 2
                            val px = if (right) sourceRect.right else sourceRect.left
                            val py = if (bottom) sourceRect.bottom else sourceRect.top
                            source[corner * 2] = px.toFloat()
                            source[corner * 2 + 1] = py.toFloat()
                            visible = projectPanoramaPoint(
                                face, px.toFloat() / bitmap.width, py.toFloat() / bitmap.height,
                                yaw, pitch, target, corner * 2
                            )
                            if (!visible) break
                            target[corner * 2] = target[corner * 2] * focal + size.width / 2f
                            target[corner * 2 + 1] = target[corner * 2 + 1] * focal + size.height / 2f
                        }
                        if (!visible || !matrix.setPolyToPoly(source, 0, target, 0, 4)) continue

                        native.save()
                        native.concat(matrix)
                        native.drawBitmap(bitmap, sourceRect, sourceRect, paint)
                        native.restore()
                    }
                }
            }
        }
    }
}
