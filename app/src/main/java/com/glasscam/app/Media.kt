package com.glasscam.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Gaya foto ala "Photographic Styles" iOS. */
object Styles {
    val names = listOf("Standard", "Vibrant", "Warm", "Cool", "B&W", "Contrast")

    fun matrix(i: Int): ColorMatrix? = when (i) {
        1 -> ColorMatrix().apply { setSaturation(1.4f) }
        2 -> ColorMatrix(
            floatArrayOf(
                1.08f, 0f, 0f, 0f, 6f,
                0f, 1.0f, 0f, 0f, 0f,
                0f, 0f, 0.9f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        3 -> ColorMatrix(
            floatArrayOf(
                0.92f, 0f, 0f, 0f, -4f,
                0f, 1.0f, 0f, 0f, 0f,
                0f, 0f, 1.1f, 0f, 8f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        4 -> ColorMatrix().apply { setSaturation(0f) }
        5 -> {
            val c = 1.25f
            val t = (1f - c) * 128f
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
        }
        else -> null
    }
}

object Media {
    fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    @SuppressLint("MissingPermission")
    fun lastLocation(ctx: Context): Location? {
        val fine = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED && coarse != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        return try {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.getProviders(true).mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }
        } catch (e: Exception) {
            null
        }
    }

    fun thumbnail(ctx: Context, uri: Uri): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= 29) {
            ctx.contentResolver.loadThumbnail(uri, Size(192, 192), null)
        } else {
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 8 })
            }
        }
    } catch (e: Exception) {
        null
    }

    fun latestImage(ctx: Context): Uri? = try {
        ctx.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID),
            null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { c ->
            if (c.moveToFirst())
                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
            else null
        }
    } catch (e: Exception) {
        null
    }

    /** Crop -> rotasi -> mirror -> filter warna. */
    fun process(src: Bitmap, crop: Rect?, rotation: Int, mirror: Boolean, cm: ColorMatrix?): Bitmap {
        var b = src
        if (crop != null && crop.width() > 0 && crop.height() > 0 &&
            (crop.width() != b.width || crop.height() != b.height) &&
            crop.left >= 0 && crop.top >= 0 && crop.right <= b.width && crop.bottom <= b.height
        ) {
            b = Bitmap.createBitmap(b, crop.left, crop.top, crop.width(), crop.height())
        }
        val m = Matrix()
        if (rotation != 0) m.postRotate(rotation.toFloat())
        if (mirror) m.postScale(-1f, 1f)
        var out = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        if (cm != null) {
            val o = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(cm) }
            Canvas(o).drawBitmap(out, 0f, 0f, paint)
            out = o
        }
        return out
    }

    fun saveJpeg(ctx: Context, bmp: Bitmap): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "GlassCam_${stamp()}")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/GlassCam")
            }
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return null
        ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        return uri
    }
}
