package com.example.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PbrSurfaceMapGeneratorTest {
    private fun rgb(
        r: Int,
        g: Int,
        b: Int,
    ): Int = (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    @Test
    fun flatTextureProducesNeutralNormalAndBaseRoughness() {
        val w = 8
        val h = 8
        val src = IntArray(w * h) { rgb(120, 120, 120) }

        val out =
            PbrSurfaceMapGenerator.generateSurfacePixels(
                argbPixels = src,
                width = w,
                height = h,
                normalStrength = 2.2f,
                baseRoughness = 0.34f,
                roughnessScale = 3.1f,
            )

        for (px in out) {
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            assertTrue("Flat surface normal X should be neutral (~128), got $r", r in 127..128)
            assertTrue("Flat surface normal Y should be neutral (~128), got $g", g in 127..128)
            val expectedRoughByte = (0.34f * 255f + 0.5f).toInt()
            assertEquals("Flat surface roughness should match baseRoughness", expectedRoughByte, b)
        }
    }

    @Test
    fun horizontalLuminanceStepProducesDirectionalNormalAndElevatedRoughness() {
        val w = 8
        val h = 8
        // Left half dark (20), right half bright (235)
        val src =
            IntArray(w * h) { idx ->
                val x = idx % w
                if (x < 4) rgb(20, 20, 20) else rgb(235, 235, 235)
            }

        val out = PbrSurfaceMapGenerator.generateSurfacePixels(src, w, h)

        // At x = 3 (just left of rising edge x=3->4), gx > 0 -> nx < 0 -> R < 128
        val edgePixel = out[4 * w + 3]
        val edgeR = (edgePixel ushr 16) and 0xFF
        val edgeG = (edgePixel ushr 8) and 0xFF
        val edgeRough = edgePixel and 0xFF

        // Interior flat pixel at x = 1
        val flatPixel = out[4 * w + 1]
        val flatRough = flatPixel and 0xFF

        assertTrue("Rising X step should tilt normal X negative (R < 100), got $edgeR", edgeR < 100)
        assertTrue("Pure horizontal step should keep normal Y neutral (~128), got $edgeG", edgeG in 127..128)
        assertTrue(
            "High-variance edge pixel roughness ($edgeRough) should exceed flat region roughness ($flatRough)",
            edgeRough > flatRough + 40,
        )
    }

    @Test
    fun verticalLuminanceStepProducesVerticalNormalOffset() {
        val w = 8
        val h = 8
        // Top half dark, bottom half bright
        val src =
            IntArray(w * h) { idx ->
                val y = idx / w
                if (y < 4) rgb(30, 30, 30) else rgb(220, 220, 220)
            }

        val out = PbrSurfaceMapGenerator.generateSurfacePixels(src, w, h)
        val edgePixel = out[3 * w + 4]
        val edgeR = (edgePixel ushr 16) and 0xFF
        val edgeG = (edgePixel ushr 8) and 0xFF

        assertTrue("Pure vertical step should keep normal X neutral (~128), got $edgeR", edgeR in 127..128)
        assertTrue("Rising Y step should tilt normal Y negative (G < 100), got $edgeG", edgeG < 100)
    }
}
