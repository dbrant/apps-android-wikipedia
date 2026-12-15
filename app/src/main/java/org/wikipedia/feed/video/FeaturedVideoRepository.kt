package org.wikipedia.feed.video

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.wikipedia.Constants
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.gallery.ImageLicense
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.time.Duration.Companion.hours
import kotlin.time.TimeSource

/**
 * Provides the Media of the day from Wikimedia Commons, based on its RSS feed, which covers only the
 * past several days. Days whose media isn't a video have none.
 */
object FeaturedVideoRepository {
    // Matches how long Commons lets the feed be cached.
    private val FEED_MAX_AGE = 1.hours

    private class CachedFeed(val languageCode: String, val fetchedAt: TimeSource.Monotonic.ValueTimeMark, val videos: Map<LocalDate, FeedVideo>)

    class FeedItem(val date: LocalDate, val fileTitle: String, val caption: String)

    private val mutex = Mutex()
    private var cachedFeed: CachedFeed? = null

    suspend fun getMediaOfTheDay(date: LocalDate, languageCode: String): FeedVideo? {
        return getVideosByDate(languageCode)[date]
    }

    private suspend fun getVideosByDate(languageCode: String): Map<LocalDate, FeedVideo> = mutex.withLock {
        cachedFeed?.takeIf { it.languageCode == languageCode && it.fetchedAt.elapsedNow() < FEED_MAX_AGE }?.let {
            return it.videos
        }
        val service = ServiceFactory.get(Constants.commonsWikiSite)
        val items = parseFeed(service.getMediaOfTheDayFeed(languageCode).string())
        val videos = if (items.isEmpty()) {
            emptyMap()
        } else {
            val videoInfo = service.getVideoInfoWithSize(items.joinToString("|") { it.fileTitle }, languageCode)
            buildVideos(items, videoInfo)
        }
        cachedFeed = CachedFeed(languageCode, TimeSource.Monotonic.markNow(), videos)
        videos
    }

    /** Reads the date, file, and caption of each video in the feed, leaving out other kinds of media. */
    fun parseFeed(rss: String): List<FeedItem> {
        return Jsoup.parse(rss, "", Parser.xmlParser()).select("item").mapNotNull { item ->
            val date = ZonedDateTime.parse(item.selectFirst("pubDate")?.text() ?: return@mapNotNull null, DateTimeFormatter.RFC_1123_DATE_TIME).toLocalDate()
            val content = Jsoup.parse(item.selectFirst("description")?.wholeText().orEmpty(), Constants.commonsWikiSite.url())
            val fileName = content.selectFirst("video[data-mwtitle]")?.attr("data-mwtitle") ?: return@mapNotNull null
            val caption = content.selectFirst(".description")?.let { description ->
                description.select("a[href]").forEach { it.attr("href", it.absUrl("href")) }
                // Commons separates parts of a caption with paragraphs that hold only a line break.
                description.select("p").filter { !it.hasText() }.forEach { it.replaceWith(Element("br")) }
                description.html().trim()
            }.orEmpty()
            FeedItem(date, "File:$fileName", caption)
        }
    }

    /** Combines the feed's items with the details of their files, leaving out any that can't be played in the feed. */
    fun buildVideos(items: List<FeedItem>, videoInfo: MwQueryResponse): Map<LocalDate, FeedVideo> {
        val pagesByTitle = videoInfo.query?.pages.orEmpty().associateBy { it.title }
        return items.mapNotNull { item ->
            val info = pagesByTitle[item.fileTitle.replace('_', ' ')]?.imageInfo() ?: return@mapNotNull null
            // Only a transcode, since Commons rate-limits downloads of original files heavily.
            val derivative = info.getBestDerivativeForSize(Constants.PREFERRED_GALLERY_IMAGE_SIZE) ?: return@mapNotNull null
            item.date to FeedVideo(
                fileTitle = item.fileTitle,
                videoUrl = derivative.src,
                thumbnailUrl = info.thumbUrl,
                width = info.width,
                height = info.height,
                durationMillis = (info.duration * 1000).toLong(),
                description = item.caption.ifEmpty { info.metadata?.imageDescription().orEmpty() },
                artist = info.metadata?.artist().orEmpty(),
                credit = info.metadata?.credit().orEmpty(),
                // The readable name (e.g. "CC BY-SA 4.0") goes first, which is how the feed's API gives the Picture of the day's license.
                license = info.metadata?.let { ImageLicense(it.licenseShortName(), it.license(), it.licenseUrl()) }
            )
        }.toMap()
    }
}
