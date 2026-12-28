package com.stillune.app.ui

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.stillune.app.immersion.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import kotlin.math.*

internal fun Modifier.spotlight(): Modifier = composed {
    if (!ValueAnimator.areAnimatorsEnabled()) return@composed this
    var point by remember { mutableStateOf(Offset.Zero) }
    var pressed by remember { mutableStateOf(false) }
    val opacity = animateFloatAsState(if (pressed) .33f else 0f, tween(if (pressed) 65 else 250), label = "spot")
    pointerInput(Unit) {
        try {
            awaitPointerEventScope {
                while (true) {
                    val touch = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed }
                    pressed = touch != null && touch.position.x in 0f..size.width.toFloat() &&
                        touch.position.y in 0f..size.height.toFloat()
                    if (pressed) point = touch!!.position
                }
            }
        } finally { pressed = false }
    }.drawWithCache {
        val radius = 88.dp.toPx()
        val glow = Brush.radialGradient(listOf(Color.White, Color.Transparent), Offset.Zero, radius)
        onDrawWithContent {
            drawContent()
            if (opacity.value > 0f) clipRect {
                translate(point.x, point.y) { drawCircle(glow, radius, Offset.Zero, opacity.value) }
            }
        }
    }
}

internal fun Modifier.lyricFocus(distance: Int, enabled: Boolean): Modifier = composed {
    val focus = animateFloatAsState(
        when {
            !enabled || !ValueAnimator.areAnimatorsEnabled() -> 0f
            distance == 0 -> 1f
            abs(distance) >= 2 -> -1f
            else -> 0f
        }, tween(320), label = "lyric-focus")
    val density = androidx.compose.ui.platform.LocalDensity.current
    val blur = remember(density) {
        if (Build.VERSION.SDK_INT >= 31) with(density) {
            val radius = .8.dp.toPx()
            BlurEffect(radius, radius, TileMode.Clamp)
        } else null
    }
    graphicsLayer {
        val amount = focus.value
        scaleX = 1f + .04f * max(0f, amount)
        scaleY = scaleX
        alpha = 1f + .32f * min(0f, amount)
        renderEffect = if (enabled && amount < -.55f) blur else null
    }
}

@Composable
internal fun Aurora(cover: Bitmap, blurred: Bitmap, playing: Boolean, session: Int, modifier: Modifier) {
    val palette by produceState<List<Color>?>(null, cover, blurred) {
        value = withContext(Dispatchers.Default) {
            val colors = artworkColors(cover)
            listOf(colors.primary, colors.secondary, Color(blurred.getPixel(blurred.width / 2, blurred.height / 2)))
        }
    }
    val colors = palette ?: return
    val primary = animateColorAsState(colors[0], tween(850), label = "aurora-primary")
    val secondary = animateColorAsState(colors[1], tween(850), label = "aurora-secondary")
    val center = animateColorAsState(colors[2], tween(850), label = "aurora-center")
    val lights = remember { listOf(primary, secondary, center) }
    val moving = playing && ValueAnimator.areAnimatorsEnabled()
    val listen = moving && session > 0 && LocalContext.current.checkSelfPermission(
        android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val energy = remember(listen, session) {
        if (listen) liveAudioEnergy(session) else flowOf(AudioEnergy())
    }.collectAsStateWithLifecycle(AudioEnergy())
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var phase by remember { mutableFloatStateOf(0f) }
    var bass by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving, lifecycle) {
        if (!moving) { bass = 0f; return@LaunchedEffect }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previous = 0L
            while (isActive) {
                withFrameNanos { now ->
                    val dt = ((now - previous) / 1e9f).coerceIn(0f, .08f)
                    previous = now
                    phase = (phase + dt * .25f) % 6.2831855f
                    val signal = energy.value
                    val low = if (System.nanoTime() - signal.capturedNanos < 350_000_000L) signal.bands.low else 0f
                    bass += (low - bass) * .24f
                }
                delay(40)
            }
        }
    }
    Canvas(modifier.drawWithCache {
        val radius = size.maxDimension * .61f
        val brushes = lights.map { Brush.radialGradient(listOf(it.value, Color.Transparent), Offset.Zero, radius) }
        onDrawBehind {
            brushes.forEachIndexed { index, brush ->
                val t = phase + index * 2.094f
                translate(size.width * (.5f + .44f * cos(t)), size.height * (.5f + .36f * sin(t))) {
                    rotate(36f * sin(t), Offset.Zero) {
                        scale(1f, .32f + .07f * bass, Offset.Zero) {
                            drawCircle(brush, radius, Offset.Zero, .32f + .08f * bass)
                        }
                    }
                }
            }
        }
    }) {}
}
