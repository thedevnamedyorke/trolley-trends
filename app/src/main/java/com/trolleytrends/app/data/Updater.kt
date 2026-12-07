package com.trolleytrends.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Installs updates without leaving 50 MB files in Downloads: the new version is fetched
 * into the app's own cache, handed to Android's installer, and deleted on the next start.
 */
object Updater {
    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates")

    /** Removes any downloaded update. Called on every start, so nothing piles up. */
    fun cleanup(ctx: Context) {
        dir(ctx).deleteRecursively()
    }

    /** Android asks once whether Trolley Trends may install its own updates. */
    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Downloads the latest release into the cache. Blocking: call off the main thread. */
    fun download(ctx: Context, onProgress: (Int) -> Unit): File {
        val out = File(dir(ctx).apply { mkdirs() }, "trolley-trends.apk")
        var url = URL(DOWNLOAD_URL)
        // GitHub redirects to its file storage; follow it by hand in case it changes host.
        repeat(5) {
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            val code = c.responseCode
            if (code in 300..399) {
                url = URL(url, c.getHeaderField("Location"))
                c.disconnect()
                return@repeat
            }
            if (code != 200) { c.disconnect(); error("Download failed ($code)") }
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var got = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        got += n
                        if (total > 0) onProgress((got * 100 / total).toInt())
                    }
                }
            }
            c.disconnect()
            return out
        }
        error("Too many redirects")
    }

    fun install(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
