package org.wikipedia.feed.image

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.wikipedia.R
import org.wikipedia.compose.components.HtmlText
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.gallery.ImageLicense
import org.wikipedia.theme.Theme

/**
 * The author and license of a file from Wikimedia Commons, as shown under or over the file in the
 * feed. [artist] and [credit] may contain HTML.
 */
@Composable
fun CommonsAttribution(
    artist: String,
    credit: String,
    license: ImageLicense?,
    color: Color,
    modifier: Modifier = Modifier
) {
    val linkStyle = TextLinkStyles(style = SpanStyle(color = color, textDecoration = TextDecoration.Underline))
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_user_avatar),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp).padding(2.dp)
            )
            HtmlText(
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                text = if (credit.isEmpty()) artist else "$artist - $credit",
                color = color,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                linkStyle = linkStyle
            )
        }
        Row(
            modifier = Modifier.padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(license?.licenseIcon() ?: R.drawable.ic_info_outline_black_24dp),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp)
            )
            HtmlText(
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                text = "<a href=\"${license?.licenseUrl.orEmpty()}\">${license?.licenseName.orEmpty()}</a>",
                color = color,
                style = MaterialTheme.typography.bodySmall,
                linkStyle = linkStyle
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CommonsAttributionPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        CommonsAttribution(
            artist = "<a href=\"#\">Jane Doe</a>",
            credit = "Own work",
            license = ImageLicense("CC BY-SA 4.0", "cc-by-sa-4.0", "https://creativecommons.org/licenses/by-sa/4.0"),
            color = WikipediaTheme.colors.secondaryColor
        )
    }
}
