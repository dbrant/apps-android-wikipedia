package org.wikipedia.feed.video

import kotlinx.serialization.Serializable
import org.wikipedia.Constants
import org.wikipedia.gallery.ImageInfo
import org.wikipedia.gallery.ImageLicense

/**
 * A video that can be played inline in a feed. [width] and [height] are those of the video itself,
 * and let the feed reserve the right amount of space before the video has loaded.
 */
@Serializable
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

        /**
         * The video described by the info of its file on Commons, which must include its size, or null
         * if the file has no transcode to play: never the original file, whose downloads Commons
         * rate-limits heavily. [description] takes the place of the file's own description.
         */
        fun fromVideoInfo(fileTitle: String, info: ImageInfo, description: String = ""): FeedVideo? {
            val derivative = info.getBestDerivativeForSize(Constants.PREFERRED_GALLERY_IMAGE_SIZE) ?: return null
            val metadata = info.metadata
            return FeedVideo(
                fileTitle = fileTitle,
                videoUrl = derivative.src,
                thumbnailUrl = info.thumbUrl,
                width = info.width,
                height = info.height,
                durationMillis = (info.duration * 1000).toLong(),
                description = description.ifEmpty { metadata?.imageDescription().orEmpty() },
                artist = metadata?.artist().orEmpty(),
                credit = metadata?.credit().orEmpty(),
                // The readable name (e.g. "CC BY-SA 4.0") goes first, which is how the feed's API gives the Picture of the day's license.
                license = metadata?.let { ImageLicense(it.licenseShortName(), it.license(), it.licenseUrl()) }
            )
        }
    }
}
