package nl.giejay.android.tv.immich.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nl.giejay.android.tv.immich.R
import nl.giejay.android.tv.immich.ui.components.TvPillButton
import nl.giejay.android.tv.immich.ui.theme.ImmichTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val DIALOG_WIDTH = 560.dp

/** Checks for an update whenever the screen comes back, and proposes the one it finds. */
@Composable
fun UpdateRoute(viewModel: UpdateViewModel) {
    LifecycleResumeEffect(viewModel) {
        viewModel.checkIfDue()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val release = state.release ?: return
    val context = LocalContext.current
    val install = { step: UpdateStep.Ready ->
        if (!openInstaller(context, step.apk)) viewModel.onInstallerMissing()
    }
    val step = state.step
    LaunchedEffect(step) {
        if (step is UpdateStep.Ready) install(step)
    }
    UpdateDialog(
        release = release,
        step = step,
        onInstall = { if (step is UpdateStep.Ready) install(step) else viewModel.download() },
        onLater = viewModel::postpone,
        onSkip = viewModel::skip,
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun UpdateDialog(
    release: AppRelease,
    step: UpdateStep,
    onInstall: () -> Unit,
    onLater: () -> Unit,
    onSkip: () -> Unit,
) {
    Dialog(onDismissRequest = onLater, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .width(DIALOG_WIDTH)
                // A dialog is its own window: opt in again so e2e tests find the tags below
                .semantics { testTagsAsResourceId = true }
                .testTag("update_dialog"),
            color = ImmichTheme.colors.surface,
            shape = ImmichTheme.shapes.dialog,
        ) {
            Column(
                Modifier.padding(ImmichTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(ImmichTheme.spacing.md),
            ) {
                Text(
                    stringResource(R.string.update_available),
                    style = ImmichTheme.typography.display,
                    color = ImmichTheme.colors.onSurface,
                )
                Text(
                    listOfNotNull(release.name, release.publishedAt?.let { formatDate(it) }).joinToString(" · "),
                    style = ImmichTheme.typography.body,
                    color = ImmichTheme.colors.onSurface,
                )
                Text(
                    stepMessage(step),
                    style = ImmichTheme.typography.body,
                    color = if (step == UpdateStep.Failed) ImmichTheme.colors.danger else ImmichTheme.colors.muted,
                )
                UpdateButtons(step, onInstall, onLater, onSkip)
            }
        }
    }
}

@Composable
private fun UpdateButtons(step: UpdateStep, onInstall: () -> Unit, onLater: () -> Unit, onSkip: () -> Unit) {
    val installFocus = remember { FocusRequester() }
    // The dialog's window gets the focus a moment after it is shown: a request made before is lost
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(windowFocused) { if (windowFocused) installFocus.requestFocus() }
    Row(horizontalArrangement = Arrangement.spacedBy(ImmichTheme.spacing.sm)) {
        TvPillButton(
            // Stays enabled while downloading (where it does nothing), so it keeps the focus
            stringResource(if (step == UpdateStep.Failed) R.string.update_retry else R.string.update_install),
            onInstall,
            Modifier.focusRequester(installFocus).testTag("update_install"),
            emphasized = true,
        )
        TvPillButton(stringResource(R.string.update_later), onLater, Modifier.testTag("update_later"))
        TvPillButton(stringResource(R.string.update_skip), onSkip, Modifier.testTag("update_skip"))
    }
}

@Composable
private fun stepMessage(step: UpdateStep): String = when (step) {
    UpdateStep.Offered -> stringResource(R.string.update_offer)
    is UpdateStep.Downloading -> stringResource(R.string.update_downloading, step.percent)
    is UpdateStep.Ready -> stringResource(R.string.update_ready)
    UpdateStep.Failed -> stringResource(R.string.update_failed)
}

private fun formatDate(instant: Instant): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).format(instant.atZone(ZoneId.systemDefault()))
