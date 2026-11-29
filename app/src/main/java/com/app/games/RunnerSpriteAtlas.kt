package com.app.games

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * Holds pre-processed, alpha-keyed, auto-cropped AAA 3D Unreal-Engine-style obstacle & coin sprites.
 * Loaded once asynchronously on Dispatchers.Default and cached for 60 FPS zero-allocation Canvas drawing.
 */
data class RunnerSpriteAtlas(
    val subwayTrain: ImageBitmap? = null,
    val barricade: ImageBitmap? = null,
    val tireStack: ImageBitmap? = null,
    val laserGantry: ImageBitmap? = null,
    val goldCoin: ImageBitmap? = null
)

object RunnerSpriteAtlasLoader {

    @Volatile
    private var cachedAtlas: RunnerSpriteAtlas? = null

    suspend fun loadOrGet(context: Context): RunnerSpriteAtlas {
        cachedAtlas?.let { return it }
        return withContext(Dispatchers.Default) {
            cachedAtlas?.let { return@withContext it }
            val appCtx = context.applicationContext
            val atlas = RunnerSpriteAtlas(
                subwayTrain = decodeTransparentSprite(
                    appCtx,
                    R.drawable.img_obs_subway_train_3d_1795909447025,
                    maxDim = 420
                ),
                barricade = decodeTransparentSprite(
                    appCtx,
                    R.drawable.img_obs_barricade_3d_1795909449067,
                    maxDim = 380
                ),
                tireStack = decodeTransparentSprite(
                    appCtx,
                    R.drawable.img_obs_tire_stack_3d_1795909452011,
                    maxDim = 360
                ),
                laserGantry = decodeTransparentSprite(
                    appCtx,
                    R.drawable.img_obs_laser_gantry_3d_1795909452509,
                    maxDim = 420
                ),
                goldCoin = decodeTransparentSprite(
                    appCtx,
                    R.drawable.img_coin_gold_3d_1795909452890,
                    maxDim = 180
                )
            )
            cachedAtlas = atlas
            atlas
        }
    }

    /**
     * Decodes a studio white-background 3D render, runs a fast 4-connected border flood-fill to
     * strip ONLY exterior white studio pixels (preserving interior white stripes & glossy speculars!),
     * performs anti-aliased edge de-fringing to eliminate white halos, and auto-crops tightly
     * so every 3D prop sits flush on the ground track.
     */
    private fun decodeTransparentSprite(
        context: Context,
        @DrawableRes resId: Int,
        maxDim: Int
    ): ImageBitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, resId, boundsOpts)
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while ((srcW / sampleSize) > maxDim * 2 || (srcH / sampleSize) > maxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            val decoded = BitmapFactory.decodeResource(context.resources, resId, decodeOpts) ?: return null

            // Scale cleanly to target maxDim for fast pixel processing & crisp GPU filtering
            val largest = max(decoded.width, decoded.height)
            val working = if (largest > maxDim) {
                val ratio = maxDim.toFloat() / largest.toFloat()
                val nw = (decoded.width * ratio).toInt().coerceAtLeast(16)
                val nh = (decoded.height * ratio).toInt().coerceAtLeast(16)
                val scaled = Bitmap.createScaledBitmap(decoded, nw, nh, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                if (decoded.isMutable) decoded else decoded.copy(Bitmap.Config.ARGB_8888, true).also { decoded.recycle() }
            }

            val w = working.width
            val h = working.height
            val pixels = IntArray(w * h)
            working.getPixels(pixels, 0, w, 0, 0, w, h)

            val visited = BooleanArray(w * h)
            val isBg = BooleanArray(w * h)
            val queue = IntArray(w * h)
            var qHead = 0
            var qTail = 0

            fun isPureWhiteStudioBg(argb: Int): Boolean {
                val r = (argb ushr 16) and 0xFF
                val g = (argb ushr 8) and 0xFF
                val b = argb and 0xFF
                val minC = min(r, min(g, b))
                val maxC = max(r, max(g, b))
                return minC >= 224 && (maxC - minC) <= 28
            }

            fun enqueueIfBg(x: Int, y: Int) {
                val idx = y * w + x
                if (visited[idx]) return
                if (isPureWhiteStudioBg(pixels[idx])) {
                    visited[idx] = true
                    isBg[idx] = true
                    queue[qTail++] = idx
                }
            }

            // Seed BFS from all 4 outer borders (reaches under-gantry & under-barricade cavities too!)
            for (x in 0 until w) {
                enqueueIfBg(x, 0)
                enqueueIfBg(x, h - 1)
            }
            for (y in 0 until h) {
                enqueueIfBg(0, y)
                enqueueIfBg(w - 1, y)
            }

            while (qHead < qTail) {
                val cur = queue[qHead++]
                val cx = cur % w
                val cy = cur / w
                if (cx > 0) enqueueIfBg(cx - 1, cy)
                if (cx + 1 < w) enqueueIfBg(cx + 1, cy)
                if (cy > 0) enqueueIfBg(cx, cy - 1)
                if (cy + 1 < h) enqueueIfBg(cx, cy + 1)
            }

            // Clear exterior background pixels to fully transparent
            for (i in pixels.indices) {
                if (isBg[i]) {
                    pixels[i] = 0x00000000
                }
            }

            // Anti-aliased edge de-fringing pass (removes bright white 1-2px studio rim halo cleanly!)
            for (y in 1 until h - 1) {
                val rowOff = y * w
                for (x in 1 until w - 1) {
                    val idx = rowOff + x
                    if (isBg[idx]) continue
                    val touchesBg = isBg[idx - 1] || isBg[idx + 1] || isBg[idx - w] || isBg[idx + w]
                    if (touchesBg) {
                        val argb = pixels[idx]
                        val r = (argb ushr 16) and 0xFF
                        val g = (argb ushr 8) and 0xFF
                        val b = argb and 0xFF
                        val minC = min(r, min(g, b))
                        val maxC = max(r, max(g, b))
                        val sat = maxC - minC
                        if (minC >= 180 && sat <= 38) {
                            val lum = (r + g + b) / 3
                            val newAlpha = ((250 - lum) * 3.6f).toInt().coerceIn(0, 230)
                            val dr = (r * 0.72f).toInt().coerceIn(0, 255)
                            val dg = (g * 0.72f).toInt().coerceIn(0, 255)
                            val db = (b * 0.72f).toInt().coerceIn(0, 255)
                            pixels[idx] = (newAlpha shl 24) or (dr shl 16) or (dg shl 8) or db
                        }
                    }
                }
            }

            working.setPixels(pixels, 0, w, 0, 0, w, h)

            // Tight non-transparent bounding box crop so ground contact sits flush at groundY
            var minX = w
            var minY = h
            var maxX = 0
            var maxY = 0
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    val a = (pixels[rowOff + x] ushr 24) and 0xFF
                    if (a > 24) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            val finalBitmap = if (maxX > minX && maxY > minY) {
                val cropped = Bitmap.createBitmap(working, minX, minY, (maxX - minX + 1), (maxY - minY + 1))
                if (cropped !== working) working.recycle()
                cropped
            } else {
                working
            }

            finalBitmap.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }
}
