package nl.giejay.android.tv.immich.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import timber.log.Timber
import java.io.File

/**
 * Hands the APK to Android's installer, which asks the user to confirm (and to allow installs from
 * this app the first time). Returns false when the device has no installer.
 */
fun openInstaller(context: Context, apk: File): Boolean {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Timber.e(e, "No package installer on this device")
        false
    }
}
