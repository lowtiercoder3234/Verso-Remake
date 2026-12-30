package com.music.bitchord.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage

/** A small button, top right. Place inside a full-size Box. */
@Composable
internal fun VersoFullLyricsButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    VersoCircle(Icons.Rounded.Fullscreen, "Lirik layar penuh", Color.White, modifier, onClick)
}

@Composable
private fun VersoCircle(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.14f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint) }
}

/** Turns its content a quarter so it reads as landscape on a portrait window. */
private fun Modifier.landscape(): Modifier = layout { measurable, constraints ->
    val w = constraints.maxWidth
    val h = constraints.maxHeight
    if (w >= h) {
        val p = measurable.measure(constraints)
        layout(w, h) { p.place(0, 0) }
    } else {
        val p = measurable.measure(Constraints.fixed(h, w))
        layout(w, h) { p.placeWithLayer((w - h) / 2, (h - w) / 2) { rotationZ = 90f } }
    }
}

/** Flips white to black, keeping transparency, for the white background. */
private fun Modifier.inverted(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        val paint = Paint().apply {
            colorFilter = ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }
        drawIntoCanvas {
            it.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            drawContent()
            it.restore()
        }
    }

@Composable
private fun GradientBalls() {
    val move = rememberInfiniteTransition(label = "balls")
    val colors = listOf(Color(0xFF3A4BFF), Color(0xFFD13CFF), Color(0xFF1FB6A6), Color(0xFFFF5C8A))
    val phases = colors.indices.map { i ->
        move.animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(14000 + i * 3500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "ball$i",
        )
    }
    Canvas(Modifier.fillMaxSize()) {
        colors.forEachIndexed { i, color ->
            val t = phases[i].value
            val x = if (i % 2 == 0) t else 1f - t
            val center = Offset(size.width * x, size.height * (0.15f + 0.23f * i))
            val radius = size.maxDimension * 0.32f
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = 0.25f + 0.35f * t), Color.Transparent), center, radius),
                radius, center,
            )
        }
    }
}

private val backgroundNames = listOf("Hitam", "Putih", "Gradient Ball", "Album Cover")

/**
 * Full screen lyrics with a choice of background. [lyrics] is the player's own
 * lyrics panel, handed in so syncing and seeking work exactly as they do there.
 */
@Composable
internal fun VersoFullLyrics(
    title: String,
    artist: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    lyrics: @Composable (Modifier) -> Unit,
) {
    var background by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val white = background == 1
    val tint = if (white) Color.Black else Color.White
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(if (white) Color.White else Color.Black).landscape()) {
            if (background == 2) GradientBalls()
            if (background == 3 && artworkUrl != null) {
                AsyncImage(artworkUrl, null, Modifier.fillMaxSize().blur(60.dp), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
            }
            Box(Modifier.fillMaxSize().then(if (white) Modifier.inverted() else Modifier)) {
                lyrics(Modifier.fillMaxSize().padding(horizontal = 56.dp))
            }
            Row(Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                VersoCircle(Icons.Rounded.Palette, "Warna latar", tint) { menu = !menu }
                Spacer(Modifier.width(10.dp))
                VersoCircle(Icons.Rounded.Close, "Tutup", tint, onClick = onClose)
            }
            if (menu) {
                Column(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 68.dp, end = 16.dp)
                        .width(280.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xF2242428))
                        .padding(14.dp),
                ) {
                    Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(artist, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        VersoCircle(Icons.Rounded.SkipPrevious, "Sebelumnya", Color.White, onClick = onPrevious)
                        VersoCircle(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            "Putar atau jeda", Color.White, onClick = onPlayPause,
                        )
                        VersoCircle(Icons.Rounded.SkipNext, "Berikutnya", Color.White, onClick = onNext)
                    }
                    backgroundNames.forEachIndexed { i, name ->
                        Row(
                            Modifier.fillMaxWidth().clickable { background = i }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fill = when (i) {
                                0 -> Brush.linearGradient(listOf(Color.Black, Color.Black))
                                1 -> Brush.linearGradient(listOf(Color.White, Color.White))
                                2 -> Brush.linearGradient(listOf(Color(0xFFFF5C8A), Color(0xFF3A8BFF)))
                                else -> Brush.linearGradient(listOf(Color.Gray, Color.DarkGray))
                            }
                            Box(Modifier.size(24.dp).clip(CircleShape).background(fill).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape))
                            Text(name, color = Color.White, modifier = Modifier.weight(1f).padding(start = 12.dp))
                            if (background == i) Text("\u2713", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
