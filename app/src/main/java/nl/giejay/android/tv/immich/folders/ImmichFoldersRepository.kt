package nl.giejay.android.tv.immich.folders

import arrow.core.Either
import nl.giejay.android.tv.immich.api.ApiClient
import nl.giejay.android.tv.immich.api.model.Asset
import nl.giejay.android.tv.immich.shared.prefs.AppPreferences
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import nl.giejay.android.tv.immich.shared.prefs.EXCLUDE_RAW_PHOTOS
import nl.giejay.android.tv.immich.shared.util.withoutRawPhotos

@Singleton
class ImmichFoldersRepository @Inject constructor(
    private val apiClientProvider: Provider<ApiClient>,
    private val preferences: AppPreferences,
) : FoldersRepository {

    override suspend fun loadFolderPaths(): Either<String, List<String>> = withClient { it.listFolderPaths() }

    override suspend fun loadAssets(fullPath: String): Either<String, List<Asset>> =
        withClient { client ->
            client.listAssetsForFolder(fullPath)
                .map { it.withoutRawPhotos(preferences.get(EXCLUDE_RAW_PHOTOS)) }
        }

    private suspend inline fun <T> withClient(block: (ApiClient) -> Either<String, T>): Either<String, T> {
        if (!preferences.isLoggedIn()) return Either.Left(NOT_SIGNED_IN)
        return block(apiClientProvider.get())
    }

    private companion object {
        const val NOT_SIGNED_IN = "Not signed in"
    }
}
