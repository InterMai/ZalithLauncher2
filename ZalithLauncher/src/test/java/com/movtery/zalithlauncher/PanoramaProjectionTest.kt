package com.movtery.zalithlauncher

import com.movtery.zalithlauncher.ui.screens.content.elements.projectPanoramaPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class PanoramaProjectionTest {
    private fun project(face: Int, u: Float, v: Float, yaw: Float = 0f): FloatArray {
        val out = FloatArray(2)
        assertTrue(projectPanoramaPoint(face, u, v, yaw, 0f, out))
        return out
    }

    @Test
    fun faceCentersFollowTheCamera() {
        assertArrayEquals(floatArrayOf(0f, 0f), project(0, 0.5f, 0.5f), 1e-4f)
        //向右转 90 度后应正对 1 号面
        assertArrayEquals(floatArrayOf(0f, 0f), project(1, 0.5f, 0.5f, (PI / 2).toFloat()), 1e-4f)
        assertFalse(projectPanoramaPoint(2, 0.5f, 0.5f, 0f, 0f, FloatArray(2)))
    }

    @Test
    fun adjacentFacesShareEdges() {
        assertArrayEquals(project(0, 1f, 0.3f), project(1, 0f, 0.3f), 1e-4f)
        assertArrayEquals(project(3, 1f, 0.3f), project(0, 0f, 0.3f), 1e-4f)
        assertArrayEquals(project(0, 0.3f, 0f), project(4, 0.3f, 1f), 1e-4f)
        assertArrayEquals(project(0, 0.3f, 1f), project(5, 0.3f, 0f), 1e-4f)
    }
}
