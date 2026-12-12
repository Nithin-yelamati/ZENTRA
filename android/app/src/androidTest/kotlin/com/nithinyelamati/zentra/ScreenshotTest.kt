package com.nithinyelamati.zentra

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nithinyelamati.zentra.data.Accent
import com.nithinyelamati.zentra.data.CustomButton
import com.nithinyelamati.zentra.data.Settings
import com.nithinyelamati.zentra.data.ThemePref
import com.nithinyelamati.zentra.protocol.Disk
import com.nithinyelamati.zentra.protocol.LinkState
import com.nithinyelamati.zentra.protocol.NamedItem
import com.nithinyelamati.zentra.protocol.PairedPc
import com.nithinyelamati.zentra.protocol.PcConfig
import com.nithinyelamati.zentra.protocol.PcMetrics
import com.nithinyelamati.zentra.ui.DashboardActions
import com.nithinyelamati.zentra.ui.DashboardContent
import com.nithinyelamati.zentra.ui.DashboardUi
import com.nithinyelamati.zentra.ui.ZentraTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.sin

/**
 * Renders the dashboard with FIXTURE data (test-only, never shipped) and saves PNGs so the
 * layout can be reviewed from CI. Run once per device rotation; the file name records it.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val gb = 1_073_741_824L
    private val ui = DashboardUi(
        state = LinkState.Connected("DESKTOP-366EANI"),
        metrics = PcMetrics(
            cpu = 23.0, ramUsed = (5.6 * gb).toLong(), ramTotal = (7.8 * gb).toLong(),
            disks = listOf(
                Disk("C:", 237 * gb, (4.3 * gb).toLong()), Disk("D:", 329 * gb, 239 * gb),
                Disk("E:", 293 * gb, 293 * gb), Disk("F:", 293 * gb, 277 * gb),
            ),
            netRx = 597, netTx = 862, volume = 76, muted = false,
        ),
        config = PcConfig(
            "DESKTOP-366EANI",
            apps = listOf(NamedItem("chrome", "Chrome"), NamedItem("vs-code", "VS Code"), NamedItem("spotify", "Spotify")),
            macros = listOf(NamedItem("focus", "Focus mode"), NamedItem("meeting", "Meeting")),
        ),
        settings = Settings(
            buttons = listOf(
                CustomButton("1", "Play", Accent.CORAL, "media:play_pause"),
                CustomButton("2", "Mute", Accent.BLUE, "mute:toggle"),
                CustomButton("3", "Focus", Accent.VIOLET, "macro:focus"),
            ),
            pc = PairedPc("192.168.1.20", 47800, "a".repeat(64), "DESKTOP-366EANI"),
        ),
        cpuHistory = List(60) { (25 + 15 * sin(it / 5.0)).toFloat() },
        netHistory = List(60) { (600 + 400 * sin(it / 4.0)).toLong().coerceAtLeast(0) to (800 + 300 * sin(it / 6.0)).toLong().coerceAtLeast(0) },
    )

    /**
     * Renders into a phone-sized frame (dp), so landscape and portrait can both be captured on
     * one large-screen emulator without rotating it. 891×411 dp is a Vivo S1 Pro in landscape.
     */
    private fun shoot(name: String, theme: ThemePref, state: LinkState = ui.state, width: Dp = 891.dp, height: Dp = 411.dp) {
        rule.setContent {
            Box(Modifier.size(width, height).testTag("frame")) {
                ZentraTheme(theme) { DashboardContent(ui.copy(state = state), DashboardActions()) }
            }
        }
        rule.waitForIdle()
        Thread.sleep(800) // let gauge animations settle
        rule.waitForIdle()
        val bmp = rule.onNodeWithTag("frame").captureToImage().asAndroidBitmap()
        val orientation = if (bmp.width > bmp.height) "landscape" else "portrait"
        val w = 1200
        val scaled = Bitmap.createScaledBitmap(bmp, w, w * bmp.height / bmp.width, true)
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "screens").apply { mkdirs() }
        File(dir, "$name-$orientation.png").outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun landscapeLight() = shoot("dashboard-light", ThemePref.LIGHT)

    @Test fun landscapeDark() = shoot("dashboard-dark", ThemePref.DARK)

    @Test fun landscapeReconnecting() = shoot("dashboard-reconnecting", ThemePref.DARK, LinkState.Reconnecting("DESKTOP-366EANI", 4000, "Can't reach the PC"))

    @Test fun portraitDark() = shoot("dashboard-dark", ThemePref.DARK, width = 393.dp, height = 780.dp)
}
