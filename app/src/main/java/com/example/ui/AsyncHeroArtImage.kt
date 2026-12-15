package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.example.ui.theme.CarbonSurface
import com.example.ui.theme.ObsidianBackdrop
import com.example.ui.theme.WarheadOrange
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private val heroBitmapCache = ConcurrentHashMap<Int, ImageBitmap>()

/**
 * Decodes large key-art drawables off the main thread at downsampled RGB_565 resolution
 * so first-frame Compose layout and SurfaceSyncGroup never stall on JPEG decoding.
 */
@Composable
fun AsyncHeroArtImage(
    @DrawableRes resId: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    maxDimensionPx: Int = 720,
) {
    val context = LocalContext.current.applicationContext
    val imageBitmap =
        produceState<ImageBitmap?>(initialValue = heroBitmapCache[resId], key1 = resId) {
            if (value != null) return@produceState
            val decoded =
                withContext(Dispatchers.IO) {
                    try {
                        val bounds =
                            BitmapFactory.Options().apply {
                                inScaled = false
                                inJustDecodeBounds = true
                            }
                        BitmapFactory.decodeResource(context.resources, resId, bounds)
                        var sample = 1
                        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
                        while (maxDim / sample > maxDimensionPx) {
                            sample *= 2
                        }
                        val opts =
                            BitmapFactory.Options().apply {
                                inScaled = false
                                inSampleSize = sample
                                inPreferredConfig = Bitmap.Config.RGB_565
                            }
                        BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
                    } catch (_: Throwable) {
                        null
                    }
                }
            if (decoded != null) {
                heroBitmapCache[resId] = decoded
                value = decoded
            }
        }.value

    if (imageBitmap != null) {
        Image(
            bitmap = imageBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier =
                modifier.background(
                    Brush.linearGradient(
                        listOf(
                            ObsidianBackdrop,
                            CarbonSurface,
                            WarheadOrange.copy(alpha = 0.28f),
                        ),
                    ),
                ),
        )
    }
}
