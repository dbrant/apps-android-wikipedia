package org.wikipedia.feed.creatorvideos

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.feed.CardVariation
import org.wikipedia.feed.ForYouCardContent
import org.wikipedia.feed.ForYouModule
import org.wikipedia.feed.ForYouModulePager
import org.wikipedia.feed.image.CommonsAttribution
import org.wikipedia.feed.model.Card
import org.wikipedia.feed.model.CreatorVideoCard
import org.wikipedia.feed.model.ForYouCard
import org.wikipedia.feed.video.FeedVideo
import org.wikipedia.feed.video.FeedVideoPlaybackState
import org.wikipedia.feed.video.InlineFeedVideo
import org.wikipedia.feed.video.rememberFeedVideoPlaybackState
import org.wikipedia.gallery.ImageLicense
import org.wikipedia.history.HistoryEntry
import org.wikipedia.page.PageTitle
import org.wikipedia.theme.Theme
import org.wikipedia.util.StringUtil

/**
 * A creator's video that fills the module and plays like the feed's other videos, with the article
 * that it's about laid over it, which opens when tapped.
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
    resolveSavedState: suspend (PageTitle) -> Boolean = { false },
    onPageClick: (card: Card, historyEntry: HistoryEntry) -> Unit = { _, _ -> },
    onPageBookmarkClick: (card: Card, historyEntry: HistoryEntry) -> Unit = { _, _ -> },
    onPageShareClick: (card: Card, historyEntry: HistoryEntry) -> Unit = { _, _ -> },
    onHideCardClick: (module: ForYouModule, card: ForYouCard) -> Unit = { _, _ -> },
    onHideModuleClick: () -> Unit = {},
    onCardInView: (card: Card) -> Unit = {},
    onCustomizeClick: (card: Card) -> Unit = {}
) {
    val context = LocalContext.current

    ForYouModulePager(
        modifier = modifier,
        module = module,
        onCardInView = onCardInView
    ) { page ->
        val card = module.cards[page] as CreatorVideoCard
        val historyEntry = HistoryEntry(card.relatedPage, HistoryEntry.SOURCE_FEED_CREATOR_VIDEOS)
        ForYouCardContent(
            wikiSite = wikiSite,
            title = card.relatedPage,
            resolveSavedState = resolveSavedState,
            background = { bottomPanelHeight ->
                InlineFeedVideo(
                    video = card.video,
                    videoKey = "$videoKey-$page",
                    playbackState = playbackState,
                    wikiSite = wikiSite,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    controlsPadding = PaddingValues(bottom = bottomPanelHeight),
                    contentDescription = StringUtil.fromHtml(card.relatedPage.displayText).toString()
                )
            },
            variation = CardVariation.VARIATION_IMAGE_WITH_DESCRIPTION,
            module = module,
            card = card,
            footerIcon = painterResource(R.drawable.ic_play_circle),
            footerText = context.getString(wikiSite.languageCode, R.string.home_feed_settings_creator_videos_title),
            footerContent = {
                // The videos' license requires crediting their creators.
                CommonsAttribution(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    artist = card.video.artist,
                    credit = "",
                    license = card.video.license,
                    color = Color.White
                )
            },
            onPageClick = { onPageClick(card, historyEntry) },
            onShareClick = { onPageShareClick(card, historyEntry) },
            onSaveClick = { onPageBookmarkClick(card, historyEntry) },
            onHideCardClick = onHideCardClick,
            onHideModuleClick = onHideModuleClick,
            onCustomizeClick = { onCustomizeClick(card) }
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
                durationMillis = 43_000,
                artist = "Jane Doe for the Wikimedia Foundation",
                license = ImageLicense("CC BY-SA 4.0", "cc-by-sa-4.0", "https://creativecommons.org/licenses/by-sa/4.0")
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
