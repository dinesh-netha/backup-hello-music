package com.music.hellomusic.island

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.hellomusic.data.model.NOTIFICATION_ART_PX
import com.music.hellomusic.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/** A track's cover, and everything the island derives from it. */
internal class IslandArt(
    /** Square, [COVER_PX] a side. */
    val cover: Bitmap,
    /** The cover blurred and darkened to a few dozen pixels, for the open card to stand on. */
    val backdrop: Bitmap,
    /** For the waveform. Legible on black. */
    val accent: Int,
) {
    companion object {
        /** The picture is at most 62dp on screen; this is that on the densest phones. */
        const val COVER_PX = 256
    }
}

/**
 * Loads covers through the app's own image loader, at the size the media
 * session already asks for, so the playing track's is a cache hit and the
 * island adds no download of its own.
 */
internal object IslandArtLoader {

    private val recent = LruCache<String, IslandArt>(4)

    fun peek(url: String?): IslandArt? = url?.let(recent::get)

    /** Null when there is no cover or it can't be had. A failure isn't remembered, so it is retried. */
    suspend fun load(context: Context, url: String?): IslandArt? {
        if (url.isNullOrBlank()) return null
        recent.get(url)?.let { return it }
        val request = ImageRequest.Builder(context)
            .data(url.artworkAt(NOTIFICATION_ART_PX) ?: url)
            .size(NOTIFICATION_ART_PX)
            .allowHardware(false) // the colours are read off its pixels
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val source = (result as? SuccessResult)?.image?.toBitmap() ?: return null
        return withContext(Dispatchers.Default) { derive(source) }.also { recent.put(url, it) }
    }

    private fun derive(source: Bitmap): IslandArt {
        val cover = source.square(IslandArt.COVER_PX)
        // Halved step by step, so every reduction averages whole pixels rather
        // than skipping most of them.
        var small = cover
        while (small.width > BACKDROP_PX) {
            val half = Bitmap.createScaledBitmap(small, small.width / 2, small.height / 2, true)
            if (small !== cover) small.recycle()
            small = half
        }
        val w = small.width
        val h = small.height
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val backdrop = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        backdrop.setPixels(IslandColors.backdrop(pixels, w, h), 0, w, 0, 0, w, h)
        if (small !== cover) small.recycle()
        return IslandArt(cover, backdrop, IslandColors.accent(pixels))
    }

    /** The middle of the picture, as a square. Music video covers are 16:9. */
    private fun Bitmap.square(size: Int): Bitmap {
        val side = min(width, height)
        val left = (width - side) / 2
        val top = (height - side) / 2
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            this,
            Rect(left, top, left + side, top + side),
            Rect(0, 0, size, size),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        return out
    }

    private const val BACKDROP_PX = 32
}
