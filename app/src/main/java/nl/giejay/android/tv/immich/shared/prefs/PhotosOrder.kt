package nl.giejay.android.tv.immich.shared.prefs

import androidx.annotation.StringRes
import nl.giejay.android.tv.immich.R
import nl.giejay.android.tv.immich.api.model.Asset
import nl.giejay.android.tv.immich.shared.util.Utils.compareToNullSafe

// The server can only page by date, so the other orders need the whole album client-side
enum class PhotosOrder(
    @StringRes override val titleRes: Int,
    val sort: Comparator<Asset>,
    val isDateOrder: Boolean = false,
) : EnumWithTitle {
    NEWEST_OLDEST(
        R.string.order_newest_oldest,
        { a1, a2 ->
            (a2.exifInfo?.dateTimeOriginal ?: a2.fileModifiedAt)?.compareToNullSafe(
                a1.exifInfo?.dateTimeOriginal ?: a1.fileModifiedAt,
            ) ?: 1
        },
        isDateOrder = true,
    ),
    OLDEST_NEWEST(
        R.string.order_oldest_newest,
        { a1, a2 ->
            (a1.exifInfo?.dateTimeOriginal ?: a1.fileModifiedAt)?.compareToNullSafe(
                a2.exifInfo?.dateTimeOriginal ?: a2.fileModifiedAt,
            ) ?: 1
        },
        isDateOrder = true,
    ),
    FILENAME_A_Z(
        R.string.order_filename_az,
        compareBy(String.CASE_INSENSITIVE_ORDER) { it.originalFileName.orEmpty() },
    ),
    FILENAME_Z_A(R.string.order_filename_za, FILENAME_A_Z.sort.reversed()),
    FAVORITES_FIRST(
        R.string.order_favorites_first,
        compareByDescending<Asset> { it.isFavorite }
            .thenByDescending { (it.exifInfo?.dateTimeOriginal ?: it.fileModifiedAt)?.time ?: 0L },
    ),
    // Keeps the order in which assets arrive (sortedWith is stable). Only meaningful for sources that
    // deliver assets in random order themselves, e.g. album details via RandomAlbumAssetLoader.
    RANDOM(R.string.random, { _, _ -> 0 }),
    ;

    companion object {
        fun valueOfSafe(name: String, default: PhotosOrder): PhotosOrder =
            entries.find { it.toString() == name } ?: default
    }
}
