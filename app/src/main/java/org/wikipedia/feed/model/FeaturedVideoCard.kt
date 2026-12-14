package org.wikipedia.feed.model

import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.video.FeedVideo
import org.wikipedia.settings.homefeed.CommunityModuleType

class FeaturedVideoCard(
    val video: FeedVideo,
    val age: Int,
    wiki: WikiSite
) : WikiSiteCard(wiki) {

    override fun moduleKey(): String {
        return CommunityModuleType.FEATURED_VIDEO.name
    }

    override fun dismissHashCode(): Int {
        return video.fileTitle.hashCode()
    }
}
