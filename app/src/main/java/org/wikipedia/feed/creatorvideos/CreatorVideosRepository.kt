package org.wikipedia.feed.creatorvideos

import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import org.jsoup.Jsoup
import org.wikipedia.Constants
import org.wikipedia.dataclient.Service
import org.wikipedia.dataclient.ServiceFactory
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.dataclient.mwapi.MwQueryResponse
import org.wikipedia.feed.model.CreatorVideoCard
import org.wikipedia.feed.video.FeedVideo
import org.wikipedia.page.PageTitle
import org.wikipedia.util.log.L

/** Videos about Wikipedia articles, made by creators for the Wikimedia Foundation's social media. */
object CreatorVideosRepository {
    private const val CATEGORY = "Category:Wikimedia Foundation social media team videos used in the app Home feed"

    // Looked up together, so that the odd file that can't be shown (such as an image, or a video
    // that links to no article) rarely leaves the module empty.
    private const val MAX_CANDIDATES = 5

    /** The videos are in English, and about English Wikipedia articles. */
    fun isSupported(wikiSite: WikiSite): Boolean {
        return wikiSite.languageCode == "en"
    }

    /** A random video from the category, other than any that the user has hidden, or null if there's none to show. */
    suspend fun getRandomVideo(wikiSite: WikiSite, hiddenCardKeys: Set<String>): CreatorVideoCard? {
        val service = ServiceFactory.get(Constants.commonsWikiSite)
        val candidates = getFileTitles(service)
            .filterNot { hiddenCardKeys.contains(CreatorVideoCard.hideKeyFor(it)) }
            .shuffled()
            .take(MAX_CANDIDATES)
        if (candidates.isEmpty()) {
            return null
        }
        val card = pickVideo(candidates, service.getVideoInfoWithSize(candidates.joinToString("|"), wikiSite.languageCode)) ?: return null
        return CreatorVideoCard(card.video, withSummary(card.relatedPage))
    }

    private suspend fun getFileTitles(service: Service): List<String> {
        val titles = mutableListOf<String>()
        var continueStr: String? = null
        do {
            val response = service.getCategoryFiles(CATEGORY, continueStr)
            titles += response.query?.pages.orEmpty().map { it.title }
            continueStr = response.continuation?.gcmContinuation
        } while (continueStr != null)
        return titles
    }

    /** The first of the [candidates] that can be played in the feed and that links to an article. */
    fun pickVideo(candidates: List<String>, videoInfo: MwQueryResponse): CreatorVideoCard? {
        val pagesByTitle = videoInfo.query?.pages.orEmpty().associateBy { it.title }
        return candidates.firstNotNullOfOrNull { title ->
            val info = pagesByTitle[title]?.imageInfo() ?: return@firstNotNullOfOrNull null
            val video = FeedVideo.fromVideoInfo(title, info) ?: return@firstNotNullOfOrNull null
            findRelatedPage(video.description)?.let { CreatorVideoCard(video, it) }
        }
    }

    /** The Wikipedia article that a video's description links to first, which is what the video is about. */
    fun findRelatedPage(descriptionHtml: String): PageTitle? {
        val link = Jsoup.parse(descriptionHtml, Constants.commonsWikiSite.url()).select("a[href]").firstOrNull {
            val uri = it.absUrl("href").toUri()
            uri.host.orEmpty().endsWith(".wikipedia.org") && uri.path.orEmpty().startsWith("/wiki/")
        } ?: return null
        val uri = link.absUrl("href").toUri()
        return PageTitle.titleForUri(uri, WikiSite(uri)).also { it.displayText = link.text() }
    }

    /** The article with its description and thumbnail, or as it is if they can't be had. */
    private suspend fun withSummary(page: PageTitle): PageTitle {
        return try {
            ServiceFactory.getRest(page.wikiSite).getPageSummary(page.prefixedText).getPageTitle(page.wikiSite)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            L.w(e)
            page
        }
    }
}
