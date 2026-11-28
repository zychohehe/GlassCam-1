package com.glasscam.app

import androidx.camera.core.ImageCapture
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private val ZOOM_STEPS = listOf(0.6f, 1f, 2f, 3f, 5f)

@Composable
fun ZoomChips(st: CamState, glass: GlassState, onZoom: (Float) -> Unit) {
    val accent = glass.accentColor
    val steps = ZOOM_STEPS.filter { it >= st.minZ - 0.01f && it <= st.maxZ + 0.01f }
    if (steps.size < 2) return
    GlassSurface(glass, shape = CircleShape) {
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val nearest = steps.minByOrNull { abs(it - st.zoom) }
            steps.forEach { z ->
                val sel = z == nearest && abs(z - st.zoom) < 0.2f
                val base = if (z < 1f) "0.6" else z.roundToInt().toString()
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (sel) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                        .tap { onZoom(z) },
                    contentAlignment = Alignment.Center,
                ) {
                    Label(if (sel) base + "x" else base, color = if (sel) accent else Color.White)
                }
            }
        }
    }
}

@Composable
fun Shutter(videoMode: Boolean, recording: Boolean, onClick: () -> Unit) {
    val inner by animateDpAsState(if (recording) 28.dp else 62.dp, label = "inner")
    val corner by animateDpAsState(if (recording) 8.dp else 40.dp, label = "corner")
    Box(
        Modifier.size(82.dp).border(3.dp, Color.White, CircleShape).tap(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(inner)
                .clip(RoundedCornerShape(corner))
                .background(if (videoMode) Color(0xFFFF3B30) else Color.White)
        )
    }
}

/** Thumbnail media terakhir (kiri bawah, seperti iOS). */
@Composable
fun GalleryThumb(st: CamState, glass: GlassState, onClick: () -> Unit) {
    GlassSurface(glass, Modifier.size(52.dp).tap(onClick), RoundedCornerShape(14.dp)) {
        val b = st.thumb
        if (b != null) {
            Image(
                b.asImageBitmap(), null,
                Modifier.size(52.dp),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(Modifier.align(Alignment.Center)) { Label("▣", size = 20.sp) }
        }
    }
}

private class Tile(
    val label: String,
    val glyph: String,
    val value: String,
    val active: Boolean,
    val onClick: () -> Unit,
)

/** Panel kontrol grid ala iOS: Flash, Live, Aspect, Timer, Exposure, Styles, Night, Format... */
@Composable
fun ControlsPanel(st: CamState, glass: GlassState, onGlass: () -> Unit, onClose: () -> Unit) {
    val accent = glass.accentColor
    var sub by remember { mutableStateOf("") }

    val tiles = listOf(
        Tile("FLASH", "⚡",
            when (st.flash) { ImageCapture.FLASH_MODE_ON -> "On"; ImageCapture.FLASH_MODE_AUTO -> "Auto"; else -> "Off" },
            st.flash != ImageCapture.FLASH_MODE_OFF
        ) {
            st.flash = when (st.flash) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                else -> ImageCapture.FLASH_MODE_OFF
            }
        },
        Tile("LIVE", "◉", if (st.live) "On" else "Off", st.live) { st.live = !st.live },
        Tile("ASPECT", "▭", st.ratioName, false) {
            if (st.mode != Mode.PHOTO) st.mode = Mode.PHOTO else st.photoAspect = (st.photoAspect + 1) % 3
        },
        Tile("TIMER", "⏱", if (st.timer == 0) "Off" else "${st.timer}s", st.timer != 0) {
            st.timer = when (st.timer) { 0 -> 3; 3 -> 10; else -> 0 }
        },
        Tile("EXPOSURE", "±", "%+.1f".format(st.exposure * st.expStep), st.exposure != 0 || sub == "exp") {
            sub = if (sub == "exp") "" else "exp"
        },
        Tile("STYLES", "◐", Styles.names[st.style], st.style != 0 || sub == "style") {
            sub = if (sub == "style") "" else "style"
        },
        Tile("NIGHT", "☾", if (st.night) "On" else "Off", st.night) { st.night = !st.night },
        Tile("FORMAT", "▤", if (st.maxQuality) "Maks" else "Cepat", st.maxQuality) { st.maxQuality = !st.maxQuality },
        Tile("VIDEO", "▶", listOf("HD", "FHD", "4K")[st.videoRes], false) { st.videoRes = (st.videoRes + 1) % 3 },
        Tile("LOKASI", "⌖", if (st.geotag) "On" else "Off", st.geotag) { st.geotag = !st.geotag },
        Tile("MIRROR", "⇋", if (st.mirror) "On" else "Off", st.mirror) { st.mirror = !st.mirror },
        Tile("GLASS", "✦", "Atur", false) { onGlass() },
    )

    GlassSurface(
        glass,
        Modifier.fillMaxWidth().padding(10.dp).navigationBarsPadding().tap { },
        RoundedCornerShape(36.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.width(44.dp).height(4.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.5f)).tap(onClose)
            )
            Label("KONTROL", size = 12.sp, spacing = 3.sp)

            tiles.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t ->
                        GlassSurface(
                            glass,
                            Modifier.weight(1f).height(78.dp).tap(t.onClick),
                            RoundedCornerShape(22.dp),
                        ) {
                            Column(
                                Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Label(t.glyph, color = if (t.active) accent else Color.White, size = 22.sp)
                                Label(t.label, size = 9.sp, spacing = 1.sp, color = Color.White.copy(alpha = 0.8f))
                                Label(t.value, size = 10.sp, color = if (t.active) accent else Color.White.copy(alpha = 0.65f))
                            }
                        }
                    }
                }
            }

            if (sub == "exp") {
                if (st.expMax > st.expMin) {
                    Slider(
                        value = st.exposure.toFloat(),
                        onValueChange = { st.exposure = it.roundToInt() },
                        valueRange = st.expMin.toFloat()..st.expMax.toFloat(),
                        steps = (st.expMax - st.expMin - 1).coerceAtLeast(0),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                } else {
                    Label("Eksposur tidak didukung kamera ini", color = Color.White.copy(alpha = 0.7f), size = 12.sp)
                }
            }
            if (sub == "style") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Styles.names.forEachIndexed { i, n ->
                        val sel = st.style == i
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(if (sel) Color.White.copy(alpha = 0.2f) else Color.Transparent)
                                .tap { st.style = i }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Label(n, size = 10.sp, color = if (sel) accent else Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSheet(glass: GlassState, onClose: () -> Unit) {
    val accent = glass.accentColor
    GlassSurface(
        glass,
        Modifier.fillMaxWidth().padding(10.dp).navigationBarsPadding().tap { },
        RoundedCornerShape(36.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.width(44.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                GlassCircle(glass, "‹", Modifier.align(Alignment.CenterStart), 40) { onClose() }
                Label("LIQUID GLASS", size = 13.sp, spacing = 3.sp)
            }

            GlassSurface(glass, Modifier.fillMaxWidth(), RoundedCornerShape(24.dp)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Slider(
                        value = glass.tint,
                        onValueChange = { glass.tint = it },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White.copy(alpha = 0.9f),
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                        ),
                    )
                    val pct = (glass.tint * 100).roundToInt()
                    val name = if (pct < 50) "Clear" else "Tinted"
                    Label(
                        "$name ($pct%) · Clear lebih transparan, Tinted menambah kontras",
                        color = Color.White.copy(alpha = 0.75f), size = 11.sp, bold = false,
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    GlassStyle.LIQUID to "Liquid Glass",
                    GlassStyle.BLUR to "Blur",
                    GlassStyle.OFF to "OFF",
                ).forEach { (style, name) ->
                    val sel = glass.style == style
                    GlassSurface(
                        glass,
                        Modifier.weight(1f).height(44.dp).tap { glass.style = style },
                        CircleShape,
                    ) {
                        Label(name, Modifier.align(Alignment.Center), color = if (sel) accent else Color.White)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label("Accent")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ACCENTS.forEachIndexed { i, c ->
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(c)
                                .border(if (i == glass.accent) 2.5.dp else 0.dp, Color.White, CircleShape)
                                .tap { glass.accent = i }
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label("Grid")
                Switch(
                    checked = glass.grid,
                    onCheckedChange = { glass.grid = it },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = accent,
                        checkedThumbColor = Color.White,
                    ),
                )
            }
        }
    }
}
