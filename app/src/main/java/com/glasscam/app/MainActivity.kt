package com.glasscam.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private var granted by mutableStateOf(false)

    /** Tombol volume dipakai sebagai shutter (diisi oleh CameraScreen). */
    var volumeHandler: (() -> Unit)? = null

    private fun has(p: String) =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun allPermissions(): List<String> {
        val l = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= 33) {
            l += Manifest.permission.READ_MEDIA_IMAGES
            l += Manifest.permission.READ_MEDIA_VIDEO
            l += Manifest.permission.POST_NOTIFICATIONS
        } else {
            l += Manifest.permission.READ_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= 28) l += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        return l
    }

    private val launcher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted = has(Manifest.permission.CAMERA) }

    private fun requestMissing() {
        val missing = allPermissions().filter { !has(it) }
        if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT),
        )
        granted = has(Manifest.permission.CAMERA)
        requestMissing()

        setContent {
            if (granted) {
                CameraScreen(this@MainActivity)
            } else {
                Column(
                    Modifier.fillMaxSize().background(Color.Black).padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Izin kamera diperlukan", color = Color.White)
                    Button(onClick = { requestMissing() }, modifier = Modifier.padding(top = 16.dp)) {
                        Text("Berikan izin")
                    }
                    Button(onClick = {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(Uri.fromParts("package", packageName, null))
                        )
                    }, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Buka pengaturan aplikasi")
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        granted = has(Manifest.permission.CAMERA)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            volumeHandler != null
        ) {
            if (event.repeatCount == 0) volumeHandler?.invoke()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
