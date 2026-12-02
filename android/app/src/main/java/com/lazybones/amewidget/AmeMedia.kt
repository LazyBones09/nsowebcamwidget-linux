package com.lazybones.amewidget

import android.content.Context
import java.io.File

/**
 * Where Ame's artwork and sounds live on the phone. They are downloaded from the
 * original project on first use and stored privately in this app's files folder;
 * nothing from the original media folder is bundled in this app.
 */
object AmeMedia {
    fun root(ctx: Context): File = File(ctx.filesDir, "media")

    fun spriteFiles(ctx: Context): List<File> =
        File(root(ctx), "ame_sprites")
            .listFiles { f -> f.isFile && f.name.endsWith(".gif", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?: emptyList()

    fun headpatSprite(ctx: Context): File = File(root(ctx), "ame_sprites/ame_content.gif")

    fun patSound(ctx: Context): File = File(root(ctx), "other/nadenade_1.wav")

    /** The optional second track, same file name the Linux port uses. */
    fun secondTrack(ctx: Context): File = File(root(ctx), "other/internet_angel.mp3")

    /** Tracks that actually exist. The second one is optional. */
    fun musicTracks(ctx: Context): List<File> =
        listOf(File(root(ctx), "other/mainloop_normal.ogg"), secondTrack(ctx))
            .filter { it.isFile && it.length() > 0 }

    fun isReady(ctx: Context): Boolean =
        spriteFiles(ctx).isNotEmpty() && patSound(ctx).isFile
}
