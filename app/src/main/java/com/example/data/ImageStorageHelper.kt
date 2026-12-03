package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ImageStorageHelper(private val context: Context) {

    private val dataUrlCache = ConcurrentHashMap<String, String>()

    private val imagesDir: File
        get() = File(context.filesDir, "custom_images").apply {
            if (!exists()) mkdirs()
        }

    private val bgPatchesDir: File
        get() = File(context.filesDir, "bg_patches").apply {
            if (!exists()) mkdirs()
        }

    suspend fun copyAndOptimizeImage(sourceUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val maxDimension = 1080
            var sampleSize = 1
            val longest = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (longest > maxDimension) {
                while (longest / sampleSize > maxDimension * 2) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val rotated = applyExifRotationIfNeeded(sourceUri, decoded)
            val finalBitmap = scaleDownIfNeeded(rotated, maxDimension)
            if (rotated !== decoded) decoded.recycle()
            if (finalBitmap !== rotated) rotated.recycle()

            val targetFile = File(imagesDir, "img_${UUID.randomUUID()}.jpg")
            FileOutputStream(targetFile).use { out ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
            }
            finalBitmap.recycle()
            targetFile.absolutePath
        }.getOrNull()
    }

    /**
     * Reconstructs the background inside [rect] by bilinearly interpolating
     * the untouched pixels immediately outside its four edges.
     * Prevents solid black boxes on gradients, wallpapers, or colored bubbles.
     */
    fun createEdgeInpaintedPatch(screenBitmap: Bitmap, rect: Rect): String? {
        val sw = screenBitmap.width
        val sh = screenBitmap.height
        val rw = rect.width().coerceIn(8, 720)
        val rh = rect.height().coerceIn(8, 720)
        if (sw < 16 || sh < 16) return null

        return runCatching {
            // Downscale patch canvas up to 160px on long side for fast, smooth interpolation
            val scale = minOf(1f, 160f / maxOf(rw, rh).toFloat())
            val pw = (rw * scale).toInt().coerceAtLeast(8)
            val ph = (rh * scale).toInt().coerceAtLeast(8)

            val pad = 4
            val topY = (rect.top - pad).coerceIn(0, sh - 1)
            val bottomY = (rect.bottom + pad).coerceIn(0, sh - 1)
            val leftX = (rect.left - pad).coerceIn(0, sw - 1)
            val rightX = (rect.right + pad).coerceIn(0, sw - 1)

            val topRow = IntArray(pw)
            val bottomRow = IntArray(pw)
            for (px in 0 until pw) {
                val sx = (rect.left + (px.toFloat() / (pw - 1).coerceAtLeast(1)) * rect.width())
                    .toInt().coerceIn(0, sw - 1)
                topRow[px] = screenBitmap.getPixel(sx, topY)
                bottomRow[px] = screenBitmap.getPixel(sx, bottomY)
            }

            val leftCol = IntArray(ph)
            val rightCol = IntArray(ph)
            for (py in 0 until ph) {
                val sy = (rect.top + (py.toFloat() / (ph - 1).coerceAtLeast(1)) * rect.height())
                    .toInt().coerceIn(0, sh - 1)
                leftCol[py] = screenBitmap.getPixel(leftX, sy)
                rightCol[py] = screenBitmap.getPixel(rightX, sy)
            }

            val pixels = IntArray(pw * ph)
            for (py in 0 until ph) {
                val v = py.toFloat() / (ph - 1).coerceAtLeast(1)
                val cLeft = leftCol[py]
                val cRight = rightCol[py]
                for (px in 0 until pw) {
                    val u = px.toFloat() / (pw - 1).coerceAtLeast(1)
                    val cTop = topRow[px]
                    val cBottom = bottomRow[px]

                    // Vertical + horizontal edge blend weighted by proximity to nearest edge
                    val wV = 1f - kotlin.math.abs(v - 0.5f) * 2f
                    val wH = 1f - kotlin.math.abs(u - 0.5f) * 2f
                    val vWeight = (1f - wV + 0.1f)
                    val hWeight = (1f - wH + 0.1f)
                    val totalW = vWeight + hWeight

                    val vertR = Color.red(cTop) * (1f - v) + Color.red(cBottom) * v
                    val vertG = Color.green(cTop) * (1f - v) + Color.green(cBottom) * v
                    val vertB = Color.blue(cTop) * (1f - v) + Color.blue(cBottom) * v

                    val horizR = Color.red(cLeft) * (1f - u) + Color.red(cRight) * u
                    val horizG = Color.green(cLeft) * (1f - u) + Color.green(cRight) * u
                    val horizB = Color.blue(cLeft) * (1f - u) + Color.blue(cRight) * u

                    val r = ((vertR * vWeight + horizR * hWeight) / totalW).toInt().coerceIn(0, 255)
                    val g = ((vertG * vWeight + horizG * hWeight) / totalW).toInt().coerceIn(0, 255)
                    val b = ((vertB * vWeight + horizB * hWeight) / totalW).toInt().coerceIn(0, 255)

                    pixels[py * pw + px] = Color.argb(255, r, g, b)
                }
            }

            val patchBitmap = Bitmap.createBitmap(pixels, pw, ph, Bitmap.Config.ARGB_8888)
            val file = File(bgPatchesDir, "bg_${UUID.randomUUID()}.png")
            FileOutputStream(file).use { out ->
                patchBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            patchBitmap.recycle()
            file.absolutePath
        }.getOrNull()
    }

    private fun applyExifRotationIfNeeded(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap

        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val newW = (w * ratio).toInt().coerceAtLeast(1)
        val newH = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun fileToDataUrl(path: String): String? {
        if (path.isBlank()) return null
        dataUrlCache[path]?.let { return it }
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$encoded".also { dataUrlCache[path] = it }
        }.getOrNull()
    }

    fun deleteImageFile(path: String) {
        if (path.isBlank()) return
        dataUrlCache.remove(path)
        runCatching {
            val file = File(path)
            val parent = file.parentFile?.absolutePath
            if (file.exists() && (parent == imagesDir.absolutePath || parent == bgPatchesDir.absolutePath)) {
                file.delete()
            }
        }
    }
}
