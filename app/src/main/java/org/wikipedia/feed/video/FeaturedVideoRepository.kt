package org.wikipedia.feed.video

import org.wikipedia.gallery.ImageLicense
import java.time.LocalDate

/**
 * Provides the Media of the day from Wikimedia Commons. This is a fixed placeholder video for now,
 * offered for today only, as the feed's API doesn't serve the Media of the day.
 */
object FeaturedVideoRepository {
    private val placeholderVideo = FeedVideo(
        fileTitle = "File:Steamboat_Willie_(1928)_by_Walt_Disney.webm",
        // A transcode rather than the original file, which Wikimedia rate-limits heavily.
        videoUrl = "https://upload.wikimedia.org/wikipedia/commons/transcoded/5/5f/Steamboat_Willie_%281928%29_by_Walt_Disney.webm/Steamboat_Willie_%281928%29_by_Walt_Disney.webm.480p.vp9.webm",
        thumbnailUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/5/5f/Steamboat_Willie_%281928%29_by_Walt_Disney.webm/1280px-Steamboat_Willie_%281928%29_by_Walt_Disney.webm.jpg",
        width = 1296,
        height = 1080,
        durationMillis = 460_528,
        description = "The full <i>Steamboat Willie</i> (1928) short film directed by Walt Disney &amp; Ub Iwerks.",
        artist = "<a href=\"https://en.wikipedia.org/wiki/Walt_Disney\">Walt Disney</a> / <a href=\"https://en.wikipedia.org/wiki/Ub_Iwerks\">Ub Iwerks</a>",
        credit = "<a href=\"https://video.disney.com/watch/steamboat-willie-4ea9de5180b375f7476ada2c\">Steamboat Willie - Disney</a>",
        license = ImageLicense(
            licenseName = "Public domain",
            licenseShortName = "pd"
        )
    )

    fun getMediaOfTheDay(date: LocalDate): FeedVideo? {
        return if (date == LocalDate.now()) placeholderVideo else null
    }
}
