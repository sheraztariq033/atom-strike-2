package com.example.render

import android.graphics.Bitmap
import kotlin.math.sqrt

/**
 * Runtime procedural PBR surface-map synthesizer executed on the background PbrTexDecoder thread.
 *
 * Packs derived tangent-space normal XY offsets (via 3x3 wrap-around Sobel filter) and microsurface
 * roughness (via 3x3 local luminance standard deviation) into an RGB bitmap:
 * - R: tangent-space normal X mapped from [-1, 1] -> [0, 255]
 * - G: tangent-space normal Y mapped from [-1, 1] -> [0, 255]
 * - B: surface roughness mapped from [0, 1] -> [0, 255]
 */
object PbrSurfaceMapGenerator {
    private const val MAX_SURFACE_DIM = 256

    fun generateSurfaceBitmap(
        source: Bitmap,
        normalStrength: Float = 2.2f,
        baseRoughness: Float = 0.34f,
        roughnessScale: Float = 3.1f,
    ): Bitmap {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)

        val targetW: Int
        val targetH: Int
        val working: Bitmap
        val createdScaled: Boolean
        if (srcW > MAX_SURFACE_DIM || srcH > MAX_SURFACE_DIM) {
            val scale = MAX_SURFACE_DIM.toFloat() / maxOf(srcW, srcH).toFloat()
            targetW = (srcW * scale).toInt().coerceAtLeast(1)
            targetH = (srcH * scale).toInt().coerceAtLeast(1)
            working = Bitmap.createScaledBitmap(source, targetW, targetH, true)
            createdScaled = working !== source
        } else {
            targetW = srcW
            targetH = srcH
            working = source
            createdScaled = false
        }

        val pixelCount = targetW * targetH
        val srcPixels = IntArray(pixelCount)
        working.getPixels(srcPixels, 0, targetW, 0, 0, targetW, targetH)
        if (createdScaled) {
            working.recycle()
        }

        val outPixels = IntArray(pixelCount)
        generateSurfacePixels(
            argbPixels = srcPixels,
            width = targetW,
            height = targetH,
            normalStrength = normalStrength,
            baseRoughness = baseRoughness,
            roughnessScale = roughnessScale,
            outPixels = outPixels,
        )

        val surfaceBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        surfaceBitmap.setPixels(outPixels, 0, targetW, 0, 0, targetW, targetH)
        return surfaceBitmap
    }

    /**
     * Pure JVM-testable pixel kernel: derives RGB surface pixels from ARGB diffuse pixels.
     */
    fun generateSurfacePixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        normalStrength: Float = 2.2f,
        baseRoughness: Float = 0.34f,
        roughnessScale: Float = 3.1f,
        outPixels: IntArray = IntArray(width * height),
    ): IntArray {
        val count = width * height
        val luma = FloatArray(count)
        for (i in 0 until count) {
            val px = argbPixels[i]
            val r = ((px ushr 16) and 0xFF) * (1f / 255f)
            val g = ((px ushr 8) and 0xFF) * (1f / 255f)
            val b = (px and 0xFF) * (1f / 255f)
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
        }

        for (y in 0 until height) {
            val yPrev = if (y == 0) height - 1 else y - 1
            val yNext = if (y == height - 1) 0 else y + 1
            val rowPrev = yPrev * width
            val rowCurr = y * width
            val rowNext = yNext * width

            for (x in 0 until width) {
                val xPrev = if (x == 0) width - 1 else x - 1
                val xNext = if (x == width - 1) 0 else x + 1

                val l00 = luma[rowPrev + xPrev]
                val l10 = luma[rowPrev + x]
                val l20 = luma[rowPrev + xNext]
                val l01 = luma[rowCurr + xPrev]
                val l11 = luma[rowCurr + x]
                val l21 = luma[rowCurr + xNext]
                val l02 = luma[rowNext + xPrev]
                val l12 = luma[rowNext + x]
                val l22 = luma[rowNext + xNext]

                // 3x3 Sobel gradients
                val gx = (-l00 + l20) + (-2f * l01 + 2f * l21) + (-l02 + l22)
                val gy = (-l00 - 2f * l10 - l20) + (l02 + 2f * l12 + l22)

                // Normalize tangent-space normal vector (nx, ny, 1.0)
                val rawX = -gx * normalStrength
                val rawY = -gy * normalStrength
                val invLen = 1f / sqrt(rawX * rawX + rawY * rawY + 1f)
                val nx = (rawX * invLen).coerceIn(-1f, 1f)
                val ny = (rawY * invLen).coerceIn(-1f, 1f)

                // Local 3x3 luminance variance -> roughness
                val mean = (l00 + l10 + l20 + l01 + l11 + l21 + l02 + l12 + l22) * (1f / 9f)
                val d00 = l00 - mean
                val d10 = l10 - mean
                val d20 = l20 - mean
                val d01 = l01 - mean
                val d11 = l11 - mean
                val d21 = l21 - mean
                val d02 = l02 - mean
                val d12 = l12 - mean
                val d22 = l22 - mean
                val variance =
                    (
                        d00 * d00 + d10 * d10 + d20 * d20 +
                            d01 * d01 + d11 * d11 + d21 * d21 +
                            d02 * d02 + d12 * d12 + d22 * d22
                    ) * (1f / 9f)
                val stdDev = sqrt(variance)
                val roughness = (baseRoughness + stdDev * roughnessScale).coerceIn(0.14f, 0.96f)

                val rByte = ((nx * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val gByte = ((ny * 0.5f + 0.5f) * 255f + 0.5f).toInt().coerceIn(0, 255)
                val bByte = (roughness * 255f + 0.5f).toInt().coerceIn(0, 255)

                outPixels[rowCurr + x] = (0xFF shl 24) or (rByte shl 16) or (gByte shl 8) or bByte
            }
        }
        return outPixels
    }
}
