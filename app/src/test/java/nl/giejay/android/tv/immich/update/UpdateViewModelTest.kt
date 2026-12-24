package nl.giejay.android.tv.immich.update

import arrow.core.Either
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import nl.giejay.android.tv.immich.coroutines.CoroutinesTestRule
import nl.giejay.android.tv.immich.shared.prefs.CHECK_FOR_UPDATES
import nl.giejay.android.tv.immich.shared.prefs.FakeAppPreferences
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateViewModelTest {

    @get:Rule
    val coroutinesRule = CoroutinesTestRule()

    private class FakeUpdateRepository : UpdateRepository {
        var checks = 0
        var download: Either<String, File> = Either.Right(File("update.apk"))

        override suspend fun findUpdate(): Either<String, AppRelease?> {
            checks++
            return Either.Right(AppRelease("new", "Immich TV", null, "https://example.com/a.apk", 1, null))
        }

        override suspend fun download(
            release: AppRelease,
            onProgress: (percent: Int) -> Unit,
        ): Either<String, File> = download
    }

    private val repository = FakeUpdateRepository()
    private val preferences = FakeAppPreferences()
    private val viewModel = UpdateViewModel(repository, preferences)
    private val nextDay = TimeUnit.DAYS.toMillis(1)

    @Test
    fun postponedReleaseComesBackOnlyAfterARestart() {
        viewModel.checkIfDue(now = 0)
        assertThat(viewModel.state.value.release?.tag).isEqualTo("new")
        viewModel.postpone()

        viewModel.checkIfDue(now = nextDay)
        assertThat(viewModel.state.value.release).isNull()

        val restarted = UpdateViewModel(repository, preferences)
        restarted.checkIfDue(now = nextDay)
        assertThat(restarted.state.value.release?.tag).isEqualTo("new")
    }

    @Test
    fun skippedReleaseIsNeverOfferedAgain() {
        viewModel.checkIfDue(now = 0)
        viewModel.skip()

        val restarted = UpdateViewModel(repository, preferences)
        restarted.checkIfDue(now = 0)
        assertThat(restarted.state.value.release).isNull()
    }

    @Test
    fun checksAtMostTwiceADay() {
        viewModel.checkIfDue(now = 0)
        viewModel.postpone()
        viewModel.checkIfDue(now = TimeUnit.HOURS.toMillis(1))
        assertThat(repository.checks).isEqualTo(1)
        viewModel.checkIfDue(now = nextDay)
        assertThat(repository.checks).isEqualTo(2)
    }

    @Test
    fun doesNotCheckWhenTurnedOff() {
        preferences.save(CHECK_FOR_UPDATES, false)
        viewModel.checkIfDue(now = 0)
        assertThat(repository.checks).isEqualTo(0)
    }

    @Test
    fun failedDownloadCanBeRetried() {
        viewModel.checkIfDue(now = 0)
        repository.download = Either.Left("no network")
        viewModel.download()
        assertThat(viewModel.state.value.step).isEqualTo(UpdateStep.Failed)

        repository.download = Either.Right(File("update.apk"))
        viewModel.download()
        assertThat(viewModel.state.value.step).isEqualTo(UpdateStep.Ready(File("update.apk")))
    }
}
