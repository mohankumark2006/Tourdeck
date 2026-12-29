package app.tourdeck.os

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.net.Uri
import android.util.LruCache
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** The picture of a song. Only what the music app hands over on this phone; nothing is downloaded. */
internal object SongArt {
    /** The largest place for it is about this many pixels. More only costs memory. */
    const val MOST_PX = 640

    private val kept = LruCache<String, Bitmap>(6)

    fun bitmap(data: MediaMetadata?) = BITMAPS.firstNotNullOfOrNull { data?.getBitmap(it)?.takeIf { art -> !art.isRecycled } }

    /** A picture that lies on this phone. Web addresses are left alone. */
    fun address(data: MediaMetadata?) = ADDRESSES.firstNotNullOfOrNull { key ->
        data?.getString(key)?.takeIf { it.startsWith("content://") || it.startsWith("android.resource://") }
    }

    fun tooLarge(art: Bitmap) = max(art.width, art.height) > MOST_PX

    /** Not for the main thread. */
    fun shrink(art: Bitmap): Bitmap {
        val by = MOST_PX.toFloat() / max(art.width, art.height)
        if (by >= 1) return art
        return Bitmap.createScaledBitmap(
            art, (art.width * by).roundToInt().coerceAtLeast(1), (art.height * by).roundToInt().coerceAtLeast(1), true
        )
    }

    /** Not for the main thread. Null when the music app does not let others read it. */
    fun load(context: Context, address: String): Bitmap? {
        kept.get(address)?.let { return it }
        return try {
            val uri = Uri.parse(address)
            val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, size) }
            // Never the whole of a huge picture in memory, only a half, a quarter, an eighth of it.
            var part = 1
            while (max(size.outWidth, size.outHeight) / (part * 2) >= MOST_PX) part *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = part })
            }?.let(::shrink)?.also { kept.put(address, it) }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // Not allowed, or any mistake of the other app. A picture is not worth a crash.
            null
        }
    }

    private val BITMAPS = listOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON
    )
    private val ADDRESSES = listOf(
        MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
    )
}
