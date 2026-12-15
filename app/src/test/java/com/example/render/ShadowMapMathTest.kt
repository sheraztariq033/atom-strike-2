package com.example.render

import com.example.game.TerrainHeightfield
import org.junit.Assert.assertTrue
import org.junit.Test

class ShadowMapMathTest {
    private fun transformPoint(
        m: FloatArray,
        x: Float,
        y: Float,
        z: Float,
    ): FloatArray {
        val cx = m[0] * x + m[4] * y + m[8] * z + m[12]
        val cy = m[1] * x + m[5] * y + m[9] * z + m[13]
        val cz = m[2] * x + m[6] * y + m[10] * z + m[14]
        val cw = m[3] * x + m[7] * y + m[11] * z + m[15]
        return floatArrayOf(cx / cw, cy / cw, cz / cw)
    }

    @Test
    fun computeLightViewProj_coversAllPlayableBoundsAcrossAllSunDirections() {
        val sunDirections =
            listOf(
                floatArrayOf(0.42f, 0.76f, 0.49f), // CANYON_NOON
                floatArrayOf(-0.68f, 0.34f, -0.64f), // CRIMSON_DUSK
                floatArrayOf(0.32f, 0.62f, 0.71f), // SANDSTORM
                floatArrayOf(-0.35f, 0.78f, 0.51f), // TACTICAL_NIGHT
                floatArrayOf(0f, 1f, 0f), // Zenith edge case
            )

        val view = FloatArray(16)
        val proj = FloatArray(16)
        val viewProj = FloatArray(16)

        val testPoints =
            listOf(
                floatArrayOf(TerrainHeightfield.SILO_X, 0f, TerrainHeightfield.SILO_Z),
                floatArrayOf(TerrainHeightfield.PLAYABLE_MIN_X, 0f, TerrainHeightfield.PLAYABLE_MIN_Z),
                floatArrayOf(TerrainHeightfield.PLAYABLE_MAX_X, 0f, TerrainHeightfield.PLAYABLE_MIN_Z),
                floatArrayOf(TerrainHeightfield.PLAYABLE_MIN_X, 0f, TerrainHeightfield.PLAYABLE_MAX_Z),
                floatArrayOf(TerrainHeightfield.PLAYABLE_MAX_X, 0f, TerrainHeightfield.PLAYABLE_MAX_Z),
                floatArrayOf(0f, 18f, -15f), // Tall skyscraper roof inside playable corridor
            )

        for (sun in sunDirections) {
            ShadowMapMath.computeLightViewProj(sun[0], sun[1], sun[2], view, proj, viewProj)

            for (v in viewProj) {
                assertTrue("Light view-proj matrix must be finite", v.isFinite())
            }

            for (pt in testPoints) {
                val ndc = transformPoint(viewProj, pt[0], pt[1], pt[2])
                assertTrue("NDC X (${ndc[0]}) must be inside [-1, 1]", ndc[0] in -1.0f..1.0f)
                assertTrue("NDC Y (${ndc[1]}) must be inside [-1, 1]", ndc[1] in -1.0f..1.0f)
                assertTrue("NDC Z (${ndc[2]}) must be inside [-1, 1]", ndc[2] in -1.0f..1.0f)
            }
        }
    }
}
