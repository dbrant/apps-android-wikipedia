package org.wikipedia.feed.model

import kotlinx.serialization.Serializable
import org.wikipedia.feed.video.FeedVideo
import org.wikipedia.page.PageTitle

/** A creator's video about [relatedPage], the article that the video links to. */
@Serializable
class CreatorVideoCard(
    val video: FeedVideo,
    val relatedPage: PageTitle
) : ForYouCard() {
    override fun dismissHashCode(): Int {
        return dismissHashCode(video.fileTitle)
    }

    companion object {
        /** Lets a video be left out by its file title alone, before its card exists. */
        fun hideKeyFor(fileTitle: String): String {
            return dismissHashCode(fileTitle).toString()
        }

        private fun dismissHashCode(fileTitle: String): Int {
            return fileTitle.hashCode()
        }
    }
}
