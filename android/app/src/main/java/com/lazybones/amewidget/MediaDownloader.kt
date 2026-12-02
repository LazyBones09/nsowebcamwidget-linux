package com.lazybones.amewidget

import android.content.Context
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * Downloads the original widget's media (the same archive the Linux scripts use)
 * and unpacks only its contents/media folder. Files are staged in a temporary
 * folder first, so a failed download never leaves a half-installed media folder.
 */
object MediaDownloader {
    private const val ARCHIVE_URL =
        "https://github.com/incognitoman032/nsowebcamwidget/archive/refs/heads/main.zip"
    private val MEDIA_ENTRY = Regex("^[^/]+/contents/media/(.+)$")

    /** Blocking. Call from a background thread. [onFile] gets the number of files unpacked so far. */
    @Throws(IOException::class)
    fun download(ctx: Context, onFile: (Int) -> Unit) {
        val target = AmeMedia.root(ctx)
        val staging = File(ctx.filesDir, "media.tmp")
        staging.deleteRecursively()
        staging.mkdirs()

        val connection = URL(ARCHIVE_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("the server answered ${connection.responseCode}")
            }
            val stagingPath = staging.canonicalPath + File.separator
            var count = 0
            ZipInputStream(BufferedInputStream(connection.inputStream)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val match = if (entry.isDirectory) null else MEDIA_ENTRY.matchEntire(entry.name)
                    if (match != null) {
                        val out = File(staging, match.groupValues[1])
                        if (!out.canonicalPath.startsWith(stagingPath)) {
                            throw IOException("the archive contains an unsafe path")
                        }
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { zip.copyTo(it) }
                        count++
                        onFile(count)
                    }
                    entry = zip.nextEntry
                }
            }

            val hasSprites = File(staging, "ame_sprites").listFiles()
                ?.any { it.name.endsWith(".gif", ignoreCase = true) } == true
            if (!hasSprites) {
                throw IOException("the original project's media folder was not found in the archive")
            }

            // Keep the user's optional second track if one was added earlier.
            val oldSecond = AmeMedia.secondTrack(ctx)
            if (oldSecond.isFile) {
                val newSecond = File(staging, "other/internet_angel.mp3")
                newSecond.parentFile?.mkdirs()
                oldSecond.copyTo(newSecond, overwrite = true)
            }

            target.deleteRecursively()
            if (!staging.renameTo(target)) {
                throw IOException("could not move the media into place")
            }
        } finally {
            connection.disconnect()
            staging.deleteRecursively()
        }
    }
}
