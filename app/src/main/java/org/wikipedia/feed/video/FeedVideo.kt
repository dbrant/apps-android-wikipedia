package org.wikipedia.feed.video

import org.wikipedia.gallery.ImageLicense

/**
 * A video that can be played inline in a feed. [width] and [height] are those of the video itself,
 * and let the feed reserve the right amount of space before the video has loaded.
 */
class FeedVideo(
    val fileTitle: String,
    val videoUrl: String,
    val thumbnailUrl: String,
    val width: Int,
    val height: Int,
    val durationMillis: Long,
    val description: String = "",
    val artist: String = "",
    val credit: String = "",
    val license: ImageLicense? = null
) {
    val aspectRatio get() = if (width > 0 && height > 0) width.toFloat() / height else DEFAULT_ASPECT_RATIO

    companion object {
        private const val DEFAULT_ASPECT_RATIO = 16f / 9f
    }
}
