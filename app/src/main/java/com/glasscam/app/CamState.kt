package com.glasscam.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Mode(val label: String) { VIDEO("VIDEO"), PHOTO("PHOTO"), SQUARE("SQUARE") }

/** Seluruh status kamera yang dibaca oleh UI. */
class CamState {
    var mode by mutableStateOf(Mode.PHOTO)
    var facing by mutableIntStateOf(CameraSelector.LENS_FACING_BACK)
    var flash by mutableIntStateOf(ImageCapture.FLASH_MODE_OFF)
    var live by mutableStateOf(false)
    var photoAspect by mutableIntStateOf(0)      // 0 = 4:3, 1 = 16:9, 2 = 1:1
    var timer by mutableIntStateOf(0)            // 0, 3, 10 detik
    var exposure by mutableIntStateOf(0)         // indeks kompensasi eksposur
    var style by mutableIntStateOf(0)            // indeks Styles.names
    var night by mutableStateOf(false)
    var maxQuality by mutableStateOf(false)      // false = cepat, true = kualitas maksimum
    var videoRes by mutableIntStateOf(1)         // 0 = HD, 1 = FHD, 2 = 4K
    var geotag by mutableStateOf(true)
    var mirror by mutableStateOf(false)          // mirror foto kamera depan

    var zoom by mutableFloatStateOf(1f)
    var minZ by mutableFloatStateOf(1f)
    var maxZ by mutableFloatStateOf(1f)
    var expMin by mutableIntStateOf(0)
    var expMax by mutableIntStateOf(0)
    var expStep by mutableFloatStateOf(1f)

    var lastUri by mutableStateOf<Uri?>(null)
    var lastIsVideo by mutableStateOf(false)
    var thumb by mutableStateOf<Bitmap?>(null)

    /** Rasio (lebar, tinggi) untuk mode potret. */
    val ratio: Pair<Int, Int>
        get() = when {
            mode == Mode.VIDEO -> 9 to 16
            mode == Mode.SQUARE -> 1 to 1
            photoAspect == 1 -> 9 to 16
            photoAspect == 2 -> 1 to 1
            else -> 3 to 4
        }

    val ratioName: String
        get() = when (ratio) {
            9 to 16 -> "16:9"
            1 to 1 -> "1:1"
            else -> "4:3"
        }
}
