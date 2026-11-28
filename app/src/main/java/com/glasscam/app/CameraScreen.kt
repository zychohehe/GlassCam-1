package com.glasscam.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Rational
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.View
import android.widget.Toast
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.roundToInt

@SuppressLint("MissingPermission")
@Composable
fun CameraScreen(activity: MainActivity) {
    val ctx = LocalContext.current
    val mainExecutor = remember { ContextCompat.getMainExecutor(ctx) }
    val bgExecutor = remember { Executors.newSingleThreadExecutor() }
    val scope = rememberCoroutineScope()
    val glass = remember { GlassState.load(ctx) }
    val st = remember { CamState() }
    val accent = glass.accentColor

    val previewView = remember {
        PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // TextureView, agar filter live bisa dipakai
        }
    }
    val preview = remember { Preview.Builder().build() }
    val imageCapture = remember(st.maxQuality) {
        ImageCapture.Builder()
            .setCaptureMode(
                if (st.maxQuality) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
            )
            .build()
    }
    val videoCapture = remember(st.videoRes) {
        val q = when (st.videoRes) { 0 -> Quality.HD; 2 -> Quality.UHD; else -> Quality.FHD }
        VideoCapture.withOutput(
            Recorder.Builder()
                .setQualitySelector(QualitySelector.from(q, FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)))
                .build()
        )
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var videoBound by remember { mutableStateOf(true) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var liveRec by remember { mutableStateOf<Recording?>(null) }
    var recSeconds by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var showControls by remember { mutableStateOf(false) }
    var showGlass by remember { mutableStateOf(false) }
    var focusPos by remember { mutableStateOf<Offset?>(null) }
    var blink by remember { mutableStateOf(false) }

    fun toast(msg: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() }
    }

    fun setLast(uri: android.net.Uri?, video: Boolean) {
        if (uri == null) return
        st.lastUri = uri
        st.lastIsVideo = video
        thread { st.thumb = Media.thumbnail(ctx, uri) }
    }

    // Thumbnail awal dari foto terakhir di galeri (jika izin diberikan).
    LaunchedEffect(Unit) {
        thread {
            Media.latestImage(ctx)?.let {
                st.lastUri = it
                st.thumb = Media.thumbnail(ctx, it)
            }
        }
    }

    // ---------- Binding kamera ----------
    fun bindWith(provider: ProcessCameraProvider, selector: CameraSelector, withVideo: Boolean) {
        try {
            val (w, h) = st.ratio
            val vp = ViewPort.Builder(Rational(w, h), Surface.ROTATION_0)
                .setScaleType(ViewPort.FILL_CENTER).build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            val b = UseCaseGroup.Builder().setViewPort(vp).addUseCase(preview).addUseCase(imageCapture)
            if (withVideo) b.addUseCase(videoCapture)
            provider.unbindAll()
            val cam = provider.bindToLifecycle(activity, selector, b.build())
            camera = cam
            videoBound = withVideo
            cam.cameraInfo.zoomState.value?.let {
                st.minZ = it.minZoomRatio
                st.maxZ = it.maxZoomRatio
            }
            st.zoom = 1f.coerceIn(st.minZ, st.maxZ)
            cam.cameraControl.setZoomRatio(st.zoom)
            val es = cam.cameraInfo.exposureState
            st.expMin = es.exposureCompensationRange.lower
            st.expMax = es.exposureCompensationRange.upper
            st.expStep = es.exposureCompensationStep.toFloat()
            st.exposure = st.exposure.coerceIn(st.expMin, st.expMax)
        } catch (e: Exception) {
            toast("Kamera gagal dibuka: ${e.message}")
        }
    }

    DisposableEffect(st.facing, st.mode, st.photoAspect, st.night, st.maxQuality, st.videoRes) {
        val pf = ProcessCameraProvider.getInstance(ctx)
        pf.addListener({
            try {
                val provider = pf.get()
                val base = CameraSelector.Builder().requireLensFacing(st.facing).build()
                if (st.night) {
                    val ef = ExtensionsManager.getInstanceAsync(ctx, provider)
                    ef.addListener({
                        try {
                            val em = ef.get()
                            if (em.isExtensionAvailable(base, ExtensionMode.NIGHT)) {
                                bindWith(provider, em.getExtensionEnabledCameraSelector(base, ExtensionMode.NIGHT), false)
                            } else {
                                toast("Night mode tidak didukung kamera ini")
                                st.night = false
                            }
                        } catch (e: Exception) {
                            toast("Night mode gagal: ${e.message}")
                            st.night = false
                        }
                    }, mainExecutor)
                } else {
                    bindWith(provider, base, true)
                }
            } catch (e: Exception) {
                toast("Kamera gagal dibuka: ${e.message}")
            }
        }, mainExecutor)
        onDispose { }
    }

    // Flash / torch
    LaunchedEffect(st.flash, st.mode, camera, imageCapture) {
        imageCapture.flashMode = st.flash
        camera?.cameraControl?.enableTorch(st.mode == Mode.VIDEO && st.flash == ImageCapture.FLASH_MODE_ON)
    }
    // Eksposur
    LaunchedEffect(st.exposure, camera) {
        try { camera?.cameraControl?.setExposureCompensationIndex(st.exposure) } catch (e: Exception) { }
    }
    // Filter live pada preview
    LaunchedEffect(st.style) {
        val m = Styles.matrix(st.style)
        if (m == null) previewView.setLayerType(View.LAYER_TYPE_NONE, null)
        else previewView.setLayerType(
            View.LAYER_TYPE_HARDWARE,
            Paint().apply { colorFilter = ColorMatrixColorFilter(m) }
        )
    }
    // Timer rekaman
    LaunchedEffect(recording != null) {
        if (recording != null) {
            recSeconds = 0
            while (true) { delay(1000); recSeconds++ }
        }
    }
    LaunchedEffect(focusPos) { if (focusPos != null) { delay(900); focusPos = null } }
    LaunchedEffect(blink) { if (blink) { delay(120); blink = false } }

    fun setZoom(z: Float) {
        val nz = z.coerceIn(st.minZ, st.maxZ)
        st.zoom = nz
        camera?.cameraControl?.setZoomRatio(nz)
    }

    // ---------- Foto ----------
    fun takePhoto() {
        blink = true
        previewView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        val loc = if (st.geotag) Media.lastLocation(ctx) else null
        val cm = Styles.matrix(st.style)
        val mirror = st.mirror && st.facing == CameraSelector.LENS_FACING_FRONT

        if (cm == null) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "GlassCam_${Media.stamp()}")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/GlassCam")
                }
            }
            val meta = ImageCapture.Metadata().apply {
                isReversedHorizontal = mirror
                location = loc
            }
            val opts = ImageCapture.OutputFileOptions.Builder(
                ctx.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ).setMetadata(meta).build()
            imageCapture.takePicture(opts, mainExecutor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    setLast(output.savedUri, false)
                    toast("Foto tersimpan")
                }

                override fun onError(e: ImageCaptureException) {
                    toast("Gagal menyimpan foto: ${e.message}")
                }
            })
        } else {
            // Jalur dengan filter gaya: ambil di memori, proses, simpan sendiri.
            imageCapture.takePicture(bgExecutor, object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val bmp = image.toBitmap()
                        val out = Media.process(bmp, image.cropRect, image.imageInfo.rotationDegrees, mirror, cm)
                        val uri = Media.saveJpeg(ctx, out)
                        setLast(uri, false)
                        toast(if (uri != null) "Foto (${Styles.names[st.style]}) tersimpan" else "Gagal menyimpan foto")
                    } catch (e: Exception) {
                        toast("Gagal memproses foto: ${e.message}")
                    } finally {
                        image.close()
                    }
                }

                override fun onError(e: ImageCaptureException) {
                    toast("Gagal mengambil foto: ${e.message}")
                }
            })
        }
    }

    // ---------- Video ----------
    fun startRecording(live: Boolean): Recording? {
        if (!videoBound) return null
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, (if (live) "LIVE_" else "VID_") + Media.stamp())
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/GlassCam")
            }
        }
        val ob = MediaStoreOutputOptions.Builder(
            ctx.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values)
        val loc = if (st.geotag) Media.lastLocation(ctx) else null
        if (loc != null) ob.setLocation(loc)
        val hasAudio = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        var pending = videoCapture.output.prepareRecording(ctx, ob.build())
        if (hasAudio) pending = pending.withAudioEnabled()
        return pending.start(mainExecutor) { ev ->
            if (ev is VideoRecordEvent.Finalize) {
                if (live) liveRec = null else recording = null
                if (ev.hasError()) {
                    toast("Gagal merekam video")
                } else {
                    setLast(ev.outputResults.outputUri, true)
                    toast(if (live) "Live tersimpan (foto + klip 2 detik)" else "Video tersimpan")
                }
            }
        }
    }

    fun fire() {
        when (st.mode) {
            Mode.VIDEO -> {
                val r = recording
                if (r != null) {
                    r.stop()
                } else if (st.night) {
                    toast("Night mode hanya untuk foto")
                } else {
                    recording = startRecording(false)
                }
            }
            else -> {
                var lr: Recording? = null
                if (st.live && !st.night && liveRec == null) {
                    lr = startRecording(true)
                    liveRec = lr
                }
                takePhoto()
                if (lr != null) scope.launch { delay(2000); lr?.stop() }
            }
        }
    }

    fun onShutter() {
        if (countdownJob != null) {
            countdownJob?.cancel()
            countdownJob = null
            countdown = 0
            return
        }
        val stopping = st.mode == Mode.VIDEO && recording != null
        if (st.timer > 0 && !stopping) {
            countdownJob = scope.launch {
                for (t in st.timer downTo 1) {
                    countdown = t
                    delay(1000)
                }
                countdown = 0
                countdownJob = null
                fire()
            }
        } else {
            fire()
        }
    }

    // Tombol volume = shutter
    SideEffect { activity.volumeHandler = { onShutter() } }
    DisposableEffect(Unit) { onDispose { activity.volumeHandler = null } }

    fun openGallery() {
        try {
            val uri = st.lastUri
            val i = if (uri != null) {
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, if (st.lastIsVideo) "video/*" else "image/*")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            }
            ctx.startActivity(i)
        } catch (e: Exception) {
            toast("Tidak ada aplikasi galeri")
        }
    }

    // =============== UI ===============
    val (rw, rh) = st.ratio
    val blinkAlpha by animateFloatAsState(if (blink) 1f else 0f, tween(80), label = "blink")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Viewfinder
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 52.dp)
                .fillMaxWidth()
                .aspectRatio(rw.toFloat() / rh.toFloat())
        ) {
            AndroidView({ previewView }, Modifier.fillMaxSize())

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(camera) {
                        detectTransformGestures { _, _, z, _ -> setZoom(st.zoom * z) }
                    }
                    .pointerInput(camera) {
                        detectTapGestures { off ->
                            val p = previewView.meteringPointFactory.createPoint(off.x, off.y)
                            camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(p).build())
                            focusPos = off
                        }
                    }
            )

            if (glass.grid) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Color.White.copy(alpha = 0.28f)
                    for (i in 1..2) {
                        val x = size.width * i / 3f
                        val y = size.height * i / 3f
                        drawLine(c, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                        drawLine(c, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                    }
                }
            }

            focusPos?.let { pos ->
                Box(
                    Modifier
                        .offset { IntOffset((pos.x - 36.dp.toPx()).roundToInt(), (pos.y - 36.dp.toPx()).roundToInt()) }
                        .size(72.dp)
                        .border(1.5.dp, accent, CircleShape)
                )
            }

            if (countdown > 0) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Label("$countdown", size = 96.sp, bold = false)
                }
            }

            if (recording != null) {
                GlassSurface(glass, Modifier.align(Alignment.TopCenter).padding(top = 10.dp).height(34.dp), CircleShape) {
                    Row(
                        Modifier.align(Alignment.Center).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF3B30)))
                        Spacer(Modifier.width(8.dp))
                        Label("%02d:%02d".format(recSeconds / 60, recSeconds % 60))
                    }
                }
            }

            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = blinkAlpha)))
        }

        // Ikon atas (seperti iOS)
        GlassSurface(
            glass,
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 6.dp).height(40.dp),
            CircleShape,
        ) {
            Row(
                Modifier.align(Alignment.Center).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                @Composable
                fun TopIcon(glyph: String, active: Boolean, onClick: () -> Unit) {
                    Box(Modifier.size(38.dp).tap(onClick), contentAlignment = Alignment.Center) {
                        Label(glyph, size = 17.sp, color = if (active) accent else Color.White)
                    }
                }
                TopIcon("⚡", st.flash != ImageCapture.FLASH_MODE_OFF) {
                    st.flash = when (st.flash) {
                        ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        else -> ImageCapture.FLASH_MODE_OFF
                    }
                }
                TopIcon("◉", st.live) { st.live = !st.live }
                TopIcon(if (st.timer == 0) "⏱" else "⏱${st.timer}", st.timer != 0) {
                    st.timer = when (st.timer) { 0 -> 3; 3 -> 10; else -> 0 }
                }
                TopIcon("☾", st.night) { st.night = !st.night }
                TopIcon("▦", glass.grid) { glass.grid = !glass.grid }
            }
        }

        // Panel bawah
        GlassSurface(
            glass,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp).navigationBarsPadding(),
            RoundedCornerShape(36.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.width(44.dp).height(4.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.5f)).tap { showControls = true }
                )
                Spacer(Modifier.height(10.dp))
                ZoomChips(st, glass) { setZoom(it) }
                Spacer(Modifier.height(12.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GalleryThumb(st, glass) { openGallery() }
                    Shutter(st.mode == Mode.VIDEO, recording != null) { onShutter() }
                    GlassCircle(glass, "⟲", diameter = 52) {
                        if (recording == null) {
                            st.facing = if (st.facing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Mode.values().forEach { m ->
                        val sel = st.mode == m
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(if (sel) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                                .tap { if (recording == null) st.mode = m }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Label(m.label, color = if (sel) accent else Color.White.copy(alpha = 0.8f), spacing = 1.sp, size = 12.sp)
                        }
                    }
                }
            }
        }

        // Sheet: kontrol & pengaturan glass
        AnimatedVisibility(showControls || showGlass, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f))
                    .tap { showControls = false; showGlass = false }
            )
        }
        AnimatedVisibility(
            showControls && !showGlass,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            ControlsPanel(st, glass, onGlass = { showGlass = true }, onClose = { showControls = false })
        }
        AnimatedVisibility(
            showGlass,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            SettingsSheet(glass) { showGlass = false }
        }
    }

    LaunchedEffect(glass.style, glass.tint, glass.accent, glass.grid) { glass.save() }
}
