package org.wikipedia.feed.creatorvideos

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.ForYouModulePager
import org.wikipedia.feed.model.Card
import org.wikipedia.feed.model.CreatorVideoCard
import org.wikipedia.feed.video.FeedVideo
import org.wikipedia.feed.video.FeedVideoPlaybackState
import org.wikipedia.feed.video.InlineFeedVideo
import org.wikipedia.feed.video.rememberFeedVideoPlaybackState
import org.wikipedia.page.PageTitle
import org.wikipedia.theme.Theme
import org.wikipedia.util.StringUtil

/**
 * A creator's video that fills the module, with only its playback controls over it, and that plays
 * like the feed's other videos.
 *
 * @param videoKey Tells this module's videos apart from any others in the feed, as
 *   [InlineFeedVideo] requires.
 */
@Composable
fun CreatorVideosModule(
    modifier: Modifier = Modifier,
    wikiSite: WikiSite,
    module: ForYouModule.CreatorVideos,
    playbackState: FeedVideoPlaybackState,
    videoKey: String,
    onCardInView: (card: Card) -> Unit = {}
) {
    ForYouModulePager(
        modifier = modifier,
        module = module,
        onCardInView = onCardInView
    ) { page ->
        val card = module.cards[page] as CreatorVideoCard
        InlineFeedVideo(
            video = card.video,
            videoKey = "$videoKey-$page",
            playbackState = playbackState,
            wikiSite = wikiSite,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            contentDescription = StringUtil.fromHtml(card.relatedPage.displayText).toString()
        )
    }
}

@Preview
@Composable
private fun CreatorVideosModulePreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        val card = CreatorVideoCard(
            video = FeedVideo(
                fileTitle = "File:Example.webm",
                videoUrl = "",
                thumbnailUrl = "",
                width = 1080,
                height = 1920,
                durationMillis = 43_000
            ),
            relatedPage = PageTitle.preview()
        )
        CreatorVideosModule(
            wikiSite = WikiSite.preview(),
            module = ForYouModule.CreatorVideos(0, 0, listOf(card)),
            playbackState = rememberFeedVideoPlaybackState(),
            videoKey = "preview"
        )
    }
}
