package nl.giejay.android.tv.immich.update

import arrow.core.Either
import java.io.File

interface UpdateRepository {
    /** The published release when it isn't the one running, null when the app is up to date. */
    suspend fun findUpdate(): Either<String, AppRelease?>

    suspend fun download(release: AppRelease, onProgress: (percent: Int) -> Unit): Either<String, File>
}
