package nl.giejay.android.tv.immich.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import nl.giejay.android.tv.immich.shared.prefs.AppPreferences
import nl.giejay.android.tv.immich.shared.prefs.CHECK_FOR_UPDATES
import nl.giejay.android.tv.immich.shared.prefs.SKIPPED_UPDATE
import java.util.concurrent.TimeUnit
import javax.inject.Inject

// The app often stays open for days on a TV, so starting it can't be the only moment to check
private val CHECK_INTERVAL_MS = TimeUnit.HOURS.toMillis(12)

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val preferences: AppPreferences,
) : ViewModel() {

    private val mutableState = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = mutableState.asStateFlow()

    private var lastCheck: Long? = null

    /** The release the user answered "later" to: not proposed again until the app restarts. */
    private var postponedTag: String? = null

    fun checkIfDue(now: Long = System.currentTimeMillis()) {
        val checkedRecently = lastCheck?.let { now - it < CHECK_INTERVAL_MS } ?: false
        if (checkedRecently || mutableState.value.release != null || !preferences.get(CHECK_FOR_UPDATES)) return
        lastCheck = now
        viewModelScope.launch {
            // A failed check stays silent: it says nothing about the photos the user came for
            val release = repository.findUpdate().getOrNull() ?: return@launch
            if (release.tag != postponedTag && release.tag != preferences.get(SKIPPED_UPDATE)) {
                mutableState.value = UpdateUiState(release)
            }
        }
    }

    fun download() {
        val release = mutableState.value.release ?: return
        if (mutableState.value.step is UpdateStep.Downloading) return
        setStep(UpdateStep.Downloading(0))
        viewModelScope.launch {
            repository.download(release) { percent -> setStep(UpdateStep.Downloading(percent)) }
                .fold({ setStep(UpdateStep.Failed) }, { setStep(UpdateStep.Ready(it)) })
        }
    }

    fun onInstallerMissing() = setStep(UpdateStep.Failed)

    fun postpone() {
        postponedTag = mutableState.value.release?.tag
        mutableState.value = UpdateUiState()
    }

    fun skip() {
        mutableState.value.release?.let { preferences.save(SKIPPED_UPDATE, it.tag) }
        mutableState.value = UpdateUiState()
    }

    private fun setStep(step: UpdateStep) = mutableState.update { it.copy(step = step) }
}
