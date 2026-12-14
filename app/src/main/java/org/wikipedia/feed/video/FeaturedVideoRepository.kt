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
        videoUrl = "https://upload.wikimedia.org/wikipedia/commons/5/5f/Steamboat_Willie_%281928%29_by_Walt_Disney.webm?utm_source=commons.wikimedia.org&utm_campaign=index&utm_content=original",
        thumbnailUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/5/5f/Steamboat_Willie_%281928%29_by_Walt_Disney.webm/1280px-Steamboat_Willie_%281928%29_by_Walt_Disney.webm.jpg",
        width = 1920,
        height = 1080,
        durationMillis = 1_654_429,
        description = "Steamboat Willie (1928) by Walt Disney",
        artist = "<a href=\"https://commons.wikimedia.org/wiki/Category:Photographs_by_Don_Ramey_Logan\">Don Ramey Logan</a>",
        credit = "Own work",
        license = ImageLicense(
            licenseName = "CC BY-SA 4.0",
            licenseShortName = "cc-by-sa-4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0"
        )
    )

    fun getMediaOfTheDay(date: LocalDate): FeedVideo? {
        return if (date == LocalDate.now()) placeholderVideo else null
    }
}
