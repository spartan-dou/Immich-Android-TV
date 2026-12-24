package nl.giejay.android.tv.immich.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.time.Instant

/** A release of this app newer than the one running. [sha256] is null when GitHub doesn't give it. */
data class AppRelease(
    val tag: String,
    val name: String,
    val publishedAt: Instant?,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?,
)

sealed interface UpdateStep {
    data object Offered : UpdateStep
    data class Downloading(val percent: Int) : UpdateStep
    data class Ready(val apk: File) : UpdateStep
    data object Failed : UpdateStep
}

/** [release] is null when there is nothing to propose. */
data class UpdateUiState(val release: AppRelease? = null, val step: UpdateStep = UpdateStep.Offered)

@Serializable
internal data class GitHubRelease(
    @SerialName("tag_name") val tag: String,
    val name: String? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
internal data class GitHubAsset(
    val name: String,
    val size: Long,
    val digest: String? = null,
    @SerialName("browser_download_url") val url: String,
)
