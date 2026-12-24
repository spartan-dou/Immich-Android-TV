package nl.giejay.android.tv.immich.shared.util

import nl.giejay.android.tv.immich.api.model.Asset

private val RAW_EXTENSIONS = setOf(
    "3fr", "arw", "cr2", "cr3", "crw", "dcr", "dng", "erf", "iiq", "kdc", "mos", "mrw",
    "nef", "nrw", "orf", "pef", "raf", "raw", "rw2", "rwl", "sr2", "srf", "srw", "x3f",
)

fun Asset.isRawPhoto(): Boolean =
    (originalFileName ?: originalPath)?.substringAfterLast('.', "")?.lowercase() in RAW_EXTENSIONS

/** RAW files usually duplicate a JPEG and are the heaviest files to fetch and render. */
fun List<Asset>.withoutRawPhotos(exclude: Boolean): List<Asset> =
    if (exclude) filterNot { it.isRawPhoto() } else this
