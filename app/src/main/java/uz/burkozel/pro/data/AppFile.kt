package uz.burkozel.pro.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

const val APK_TYPE = "application/vnd.android.package-archive"

/** The installed application as a file with a clear name, or null when there is no room for the copy. */
suspend fun appFile(context: Context): Uri? = withContext(Dispatchers.IO) {
    val from = File(context.applicationInfo.sourceDir)
    val to = File(File(context.cacheDir, "share").apply { mkdirs() }, "Burkozel.apk")
    try {
        from.copyTo(to, overwrite = true)
        FileProvider.getUriForFile(context, context.packageName + ".files", to)
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        // a few phones keep the cache in a place the provider does not accept
        null
    }
}
