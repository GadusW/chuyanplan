package com.stillune.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performTouchInput
import com.stillune.app.ui.spotlight
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import com.stillune.app.ui.GlassMaterial
import com.stillune.app.ui.GlassScene
import com.stillune.app.ui.glassPanel
import com.stillune.app.ui.rememberGlassBackdrop
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

@SdkSuppress(minSdkVersion = 33)
class MiniPlayerGlassUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun auroraMovesOnlyWhilePlayingWithoutAudioPermission() {
        val playing = mutableStateOf(false)
        val cover = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        cover.eraseColor(android.graphics.Color.RED)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            GlassScene(cover, aurora = true, playing = playing.value) {
                Box(Modifier.fillMaxSize().testTag("sky"))
            }
        }
        fun sample(): List<Color> {
            val pixels = compose.onNodeWithTag("sky").captureToImage().toPixelMap()
            return (1..9).flatMap { x -> (1..9).map { y -> pixels[x * pixels.width / 10, y * pixels.height / 10] } }
        }
        compose.waitUntil(5000) {
            compose.mainClock.advanceTimeByFrame()
            sample().any { it.red - it.green > .2f }
        }
        compose.mainClock.advanceTimeBy(1000)
        val still = sample()
        compose.mainClock.advanceTimeBy(1000)
        assertTrue(still == sample())
        compose.runOnIdle { playing.value = true }
        compose.mainClock.advanceTimeBy(3200)
        val moving = sample()
        assertTrue(still.zip(moving).count { (a,b) -> abs(a.blue - b.blue) > .02f } > 3)
    }

    @Test fun lightFollowsTouchAndReleases() {
        compose.setContent {
            Box(Modifier.size(240.dp, 80.dp).testTag("light").background(Color.DarkGray).spotlight())
        }
        val node = compose.onNodeWithTag("light")
        fun red(): Float {
            val pixels = node.captureToImage().toPixelMap()
            return pixels[pixels.width / 4, pixels.height / 2].red
        }
        val base = red()
        node.performTouchInput { down(center.copy(x = center.x / 2)) }
        compose.waitForIdle()
        assertTrue(red() > base + .08f)
        node.performTouchInput { moveTo(center.copy(x = center.x * 1.5f)) }
        compose.waitForIdle()
        assertTrue(abs(red() - base) < .03f)
        node.performTouchInput { up() }
        compose.waitForIdle()
        assertTrue(abs(red() - base) < .03f)
    }

    @Test fun straightEdgesBlendIntoTheBackdropWhileTheFaceStillFollowsIt() {
        val blue = Color(0xFF536B83)
        val green = Color(0xFF507B60)
        val backdropColor = mutableStateOf(blue)
        compose.setContent {
            GlassScene(null) {
                val foreground = rememberGlassBackdrop()
                Box(foreground.capture(Modifier.fillMaxSize()).background(backdropColor.value))
                Box(Modifier.align(Alignment.Center).size(260.dp, 60.dp).testTag("mini-player-glass")
                    .glassPanel(material = GlassMaterial.MiniPlayer, foregroundBackdrop = foreground))
            }
        }
        fun readPanel() = compose.onNodeWithTag("mini-player-glass").captureToImage().toPixelMap()
        fun difference(observed: Color, expected: Color): Float {
            val color = observed.convert(ColorSpaces.Srgb)
            return maxOf(abs(color.red - expected.red), abs(color.green - expected.green), abs(color.blue - expected.blue))
        }

        val first = readPanel()
        val x = first.width / 2
        val nearEdge = (first.height * .04f).toInt().coerceAtLeast(1)
        assertTrue("Top edge should blend into the backdrop", difference(first[x, nearEdge], blue) < .09f)
        assertTrue("Bottom edge should blend into the backdrop", difference(first[x, first.height - 1 - nearEdge], blue) < .09f)
        assertTrue("The center should retain the glass tint", difference(first[x, first.height / 2], blue) > .12f)

        compose.runOnIdle { backdropColor.value = green }
        val second = readPanel()
        assertTrue("The face should sample the updated backdrop", difference(second[x, second.height / 2], first[x, first.height / 2]) > .07f)
        assertTrue("The updated backdrop should also reach the edge", difference(second[x, nearEdge], green) < .09f)
    }
}
