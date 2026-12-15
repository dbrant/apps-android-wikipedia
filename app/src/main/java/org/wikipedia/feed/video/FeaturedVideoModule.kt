package org.wikipedia.feed.video

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.HtmlText
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.feed.CommunityModuleContainer
import org.wikipedia.feed.image.CommonsAttribution
import org.wikipedia.feed.model.FeaturedVideoCard
import org.wikipedia.gallery.ImageLicense
import org.wikipedia.theme.Theme

@Composable
fun FeaturedVideoModule(
    wikiSite: WikiSite,
    card: FeaturedVideoCard,
    playbackState: FeedVideoPlaybackState,
    onHideCardClick: () -> Unit = {},
    onHideModuleClick: () -> Unit = {},
    onCardImpression: () -> Unit = {}
) {
    val video = card.video

    CommunityModuleContainer(
        wikiSite = wikiSite,
        titleResId = R.string.view_featured_video_card_title,
        subTitleResId = R.string.explore_feed_motd_subtitle,
        contextIconResId = R.drawable.ic_commons_logo,
        onHideCardClick = onHideCardClick,
        onHideModuleClick = onHideModuleClick,
        onCardInView = onCardImpression
    ) {
        InlineFeedVideo(
            video = video,
            videoKey = "motd-${card.age}",
            playbackState = playbackState,
            wikiSite = wikiSite,
            modifier = Modifier.fillMaxWidth().aspectRatio(video.aspectRatio),
            contentDescription = video.description
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)
        ) {
            if (video.description.isNotEmpty()) {
                HtmlText(
                    modifier = Modifier.padding(bottom = 8.dp),
                    text = video.description,
                    color = WikipediaTheme.colors.primaryColor,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    linkStyle = TextLinkStyles(
                        style = SpanStyle(
                            color = WikipediaTheme.colors.progressiveColor,
                            textDecoration = TextDecoration.None
                        )
                    )
                )
            }
            CommonsAttribution(
                artist = video.artist,
                credit = video.credit,
                license = video.license,
                color = WikipediaTheme.colors.secondaryColor
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FeaturedVideoModulePreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        FeaturedVideoModule(
            wikiSite = WikiSite.preview(),
            card = FeaturedVideoCard(
                video = FeedVideo(
                    fileTitle = "File:Example.webm",
                    videoUrl = "",
                    thumbnailUrl = "",
                    width = 1920,
                    height = 1080,
                    durationMillis = 95_000,
                    description = "A P-51D Mustang on a training flight.",
                    artist = "<a href=\"#\">Jane Doe</a>",
                    credit = "Own work",
                    license = ImageLicense("CC BY-SA 4.0", "cc-by-sa-4.0", "https://creativecommons.org/licenses/by-sa/4.0")
                ),
                age = 0,
                wiki = WikiSite.preview()
            ),
            playbackState = rememberFeedVideoPlaybackState()
        )
    }
}
