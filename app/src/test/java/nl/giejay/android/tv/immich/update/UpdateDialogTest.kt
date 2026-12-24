package nl.giejay.android.tv.immich.update

import android.app.Application
import android.content.Intent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.google.common.truth.Truth.assertThat
import nl.giejay.android.tv.immich.ui.theme.ImmichTvTheme
import nl.giejay.android.tv.immich.ui.theme.ThemeRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Instant

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w960dp-h540dp-xhdpi")
class UpdateDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val release = AppRelease(
        "new", "Immich TV 8.1.0 (spartan)", Instant.parse("2026-12-24T12:00:00Z"), "https://example.com/a.apk", 1, null,
    )
    private val clicks = mutableListOf<String>()

    private fun show(step: UpdateStep) = composeRule.setContent {
        ImmichTvTheme(theme = ThemeRegistry.resolve()) {
            UpdateDialog(release, step, { clicks += "install" }, { clicks += "later" }, { clicks += "skip" })
        }
    }

    @Test
    fun everyAnswerIsReachableWithTheRemote() {
        show(UpdateStep.Offered)
        // Robolectric never gives a dialog's window the focus, which Android does once it is shown
        composeRule.runOnIdle {
            val window = requireNotNull(ShadowDialog.getLatestDialog().window)
            window.setLocalFocus(true, false)
            window.decorView.dispatchWindowFocusChanged(true)
        }
        composeRule.onNodeWithTag("update_install").assertIsFocused()
        composeRule.onNodeWithTag("update_dialog").captureRoboImage("src/test/screenshots/bento_update_dialog.png")

        composeRule.onNodeWithTag("update_install").performKeyInput {
            pressKey(Key.DirectionCenter)
            pressKey(Key.DirectionRight)
        }
        composeRule.onNodeWithTag("update_later").assertIsFocused().performKeyInput {
            pressKey(Key.DirectionCenter)
            pressKey(Key.DirectionRight)
        }
        composeRule.onNodeWithTag("update_skip").assertIsFocused().performKeyInput { pressKey(Key.DirectionCenter) }

        assertThat(clicks).containsExactly("install", "later", "skip").inOrder()
    }

    @Test
    fun showsTheDownloadProgress() {
        show(UpdateStep.Downloading(42))
        composeRule.onNodeWithText("Téléchargement… 42 %").assertExists()
    }

    @Test
    fun handsTheApkToTheSystemInstaller() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val apk = File(app.cacheDir, "updates/new.apk").apply {
            parentFile?.mkdirs()
            writeText("apk")
        }

        assertThat(openInstaller(app, apk)).isTrue()

        val intent = shadowOf(app).nextStartedActivity
        assertThat(intent.type).isEqualTo("application/vnd.android.package-archive")
        assertThat(intent.data?.scheme).isEqualTo("content")
        assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
    }
}
