package org.wikipedia.feed.video

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.listen
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.lifecycle.rememberPooledPlayer
import androidx.media3.ui.compose.state.rememberProgressStateWithTickCount
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import org.wikipedia.R
import org.wikipedia.compose.components.FadeInAsyncImage
import org.wikipedia.compose.theme.BaseTheme
import org.wikipedia.compose.theme.WikipediaTheme
import org.wikipedia.dataclient.WikiSite
import org.wikipedia.extensions.getString
import org.wikipedia.feed.readaloud.formatPlaybackTime
import org.wikipedia.gallery.GalleryActivity
import org.wikipedia.theme.Theme
import org.wikipedia.views.imageservice.ImageService

private const val TIME_REMAINING_TICK_MILLIS = 1_000L
private val overlayColor = Color.Black.copy(alpha = 0.6f)
private val SEEK_BAR_HEIGHT = 3.dp
private val SEEK_BAR_SCRUBBING_HEIGHT = 5.dp
private val SEEK_BAR_THUMB_RADIUS = 7.dp
// Taller than the bar itself, so that it's easy to grab.
private val SEEK_BAR_TOUCH_HEIGHT = 20.dp

/**
 * A video that plays in place within a feed, as directed by the feed's [playbackState]: it starts
 * on its own, muted, once it's the video most in view, and pauses once it scrolls away. Tapping it
 * pauses or resumes it, and its full-screen button hands it over to the gallery, which plays it on
 * from the same point and hands it back the same way. Until the first frame of the video is ready,
 * its thumbnail stands in.
 *
 * @param videoKey Identifies this video among all the videos in the feed, and so must be unique
 *   within the feed even if the same video appears in it more than once.
 * @param modifier Sizes the video, such as to its own [FeedVideo.aspectRatio], or to fill a whole
 *   module, in which case [contentScale] can crop the video to fill it.
 * @param controlsPadding Keeps the controls along the bottom of the video clear of whatever the
 *   feed lays over that part of it.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlineFeedVideo(
    video: FeedVideo,
    videoKey: String,
    playbackState: FeedVideoPlaybackState,
    wikiSite: WikiSite,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    controlsPadding: PaddingValues = PaddingValues(),
    contentDescription: String? = null
) {
    val context = LocalContext.current
    val mediaItem = remember(video.videoUrl) { MediaItem.fromUri(video.videoUrl) }
    val player = playbackState.playerPool?.let { pool ->
        rememberPooledPlayer(
            mediaItem = mediaItem,
            playerPool = pool,
            playerSetup = { playbackState.attachPlayer(videoKey, it, mediaItem) },
            playerTeardown = { playbackState.detachPlayer(videoKey, it) }
        )
    }
    val playerStatus = rememberPlayerStatus(player)
    val shouldPlay = playbackState.shouldPlay(videoKey)
    var scrubFraction by remember(player) { mutableStateOf<Float?>(null) }

    // The gallery takes over playback in full screen, and hands the video back where it left off.
    val fullscreenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            Activity.RESULT_OK -> result.data?.getLongExtra(GalleryActivity.EXTRA_VIDEO_POSITION, -1L)
                ?.takeIf { it >= 0 }
                ?.let { playbackState.seekTo(videoKey, it) }
            GalleryActivity.ACTIVITY_RESULT_PAGE_SELECTED -> result.data?.let { context.startActivity(it) }
        }
    }

    DisposableEffect(videoKey) {
        onDispose { playbackState.onVideoRemoved(videoKey) }
    }

    LaunchedEffect(player, shouldPlay) {
        if (player == null) {
            return@LaunchedEffect
        }
        if (shouldPlay) {
            // A video that failed to load is retried only when the user taps it, and not every
            // time it scrolls into view, which could keep hitting a server that's turning us away.
            if (player.playerError == null) {
                player.playIfPossible()
            }
        } else {
            player.pause()
        }
    }

    // Waiting on the player itself, or on the video to buffer, as opposed to paused.
    val isLoading = shouldPlay && !playerStatus.hasError &&
            (player == null || (playerStatus.playWhenReady && !playerStatus.isPlaying))
    val showPlayButton = !playerStatus.hasError && !isLoading && !playerStatus.isPlaying

    val clickLabel = context.getString(wikiSite.languageCode, when {
        playerStatus.hasError -> R.string.feed_video_retry
        playerStatus.isPlaying || isLoading -> R.string.feed_video_pause
        else -> R.string.feed_video_play
    })

    Box(
        modifier = modifier
            .background(Color.Black)
            .reportFeedVideoVisibility(playbackState, videoKey)
            .then(if (playerStatus.isPlaying && !playbackState.isMuted) Modifier.keepScreenOn() else Modifier)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .clickable(onClickLabel = clickLabel, role = Role.Button) {
                if (playerStatus.isPlaying || isLoading) {
                    playbackState.pause(videoKey)
                } else {
                    playbackState.play(videoKey)
                    // Also resumes a video that the player paused by itself, such as when another
                    // app took audio focus, in which case shouldPlay was true all along.
                    player?.playIfPossible()
                }
            }
    ) {
        ContentFrame(
            player = player,
            // Before API 31, a SurfaceView makes itself visible by clearing everything inside the
            // current clip, which Compose doesn't limit to the view's bounds the way a ViewGroup
            // does. Without this clip, it erases the rest of the feed around the video.
            modifier = Modifier.fillMaxSize().clipToBounds(),
            contentScale = contentScale,
            shutter = {
                FadeInAsyncImage(
                    model = ImageService.getRequest(context, url = video.thumbnailUrl),
                    placeholder = ColorPainter(Color.Black),
                    error = ColorPainter(Color.Black),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )

        when {
            playerStatus.hasError -> ErrorOverlay(wikiSite)
            isLoading -> CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(40.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.3f)
            )
            showPlayButton -> Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(56.dp)
                    .background(overlayColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play_arrow_black_24dp),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }

        Box(modifier = Modifier.matchParentSize().padding(controlsPadding)) {
            TimeRemainingBadge(
                player = player,
                fallbackDurationMillis = video.durationMillis,
                scrubFraction = scrubFraction,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 16.dp)
            )

            // Raised above the seek bar's touch area, so that they don't compete for the same touches.
            Row(modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp)) {
                OverlayIconButton(
                    iconRes = R.drawable.ic_baseline_fullscreen_24,
                    contentDescription = context.getString(wikiSite.languageCode, R.string.feed_video_fullscreen),
                    onClick = {
                        val positionMillis = playbackState.positionOf(videoKey)
                        player?.pause()
                        fullscreenLauncher.launch(GalleryActivity.newIntentForVideo(context, video.fileTitle, wikiSite, positionMillis))
                    }
                )
                OverlayIconButton(
                    iconRes = if (playbackState.isMuted) R.drawable.volume_off_24dp else R.drawable.volume_up_24dp,
                    contentDescription = context.getString(wikiSite.languageCode,
                        if (playbackState.isMuted) R.string.feed_video_unmute else R.string.feed_video_mute),
                    onClick = { playbackState.toggleMute() }
                )
            }

            if (player != null && !playerStatus.hasError) {
                PlaybackSeekBar(
                    player = player,
                    scrubFraction = scrubFraction,
                    onScrubFractionChange = { scrubFraction = it },
                    contentDescription = context.getString(wikiSite.languageCode, R.string.feed_video_seek),
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun OverlayIconButton(@DrawableRes iconRes: Int, contentDescription: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Box(
            modifier = Modifier.size(32.dp).background(overlayColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun BoxScope.ErrorOverlay(wikiSite: WikiSite) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .matchParentSize()
            .background(overlayColor)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_replay_black_24dp),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(32.dp)
        )
        Text(
            modifier = Modifier.padding(top = 8.dp),
            text = context.getString(wikiSite.languageCode, R.string.gallery_error_video_failed),
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Counts down the time left in the video, as most video feeds do, starting from the duration that
 * the feed already knows of while the player has yet to learn it. While the user scrubs, it shows
 * the time the video will resume from instead.
 */
@OptIn(UnstableApi::class)
@Composable
private fun TimeRemainingBadge(player: Player?, fallbackDurationMillis: Long, scrubFraction: Float?, modifier: Modifier = Modifier) {
    val progressState = rememberProgressStateWithTickInterval(player, TIME_REMAINING_TICK_MILLIS)
    val durationMillis = progressState.durationMs.takeIf { it != C.TIME_UNSET && it > 0 } ?: fallbackDurationMillis
    if (durationMillis <= 0) {
        return
    }
    Text(
        text = if (scrubFraction != null) {
            "${formatPlaybackTime((scrubFraction * durationMillis).toLong())} / ${formatPlaybackTime(durationMillis)}"
        } else {
            formatPlaybackTime(durationMillis - progressState.currentPositionMs)
        },
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier
            .background(overlayColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

/**
 * A thin bar along the bottom of the video, updated once per pixel of progress rather than on every
 * frame, which matters for long videos. Tapping it seeks to that spot, and dragging it sideways
 * scrubs, seeking once the finger lifts so that dragging doesn't keep the player busy seeking.
 * A drag that starts out vertical is left to scroll the feed.
 */
@OptIn(UnstableApi::class)
@Composable
private fun PlaybackSeekBar(
    player: Player,
    scrubFraction: Float?,
    onScrubFractionChange: (Float?) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableIntStateOf(0) }
    val progressState = rememberProgressStateWithTickCount(player, totalTickCount = widthPx)
    if (progressState.durationMs == C.TIME_UNSET) {
        return
    }
    val currentOnScrubFractionChange by rememberUpdatedState(onScrubFractionChange)
    val isScrubbing = scrubFraction != null
    val fraction = scrubFraction ?: progressState.currentPositionProgress.coerceIn(0f, 1f)
    val barHeight by animateDpAsState(if (isScrubbing) SEEK_BAR_SCRUBBING_HEIGHT else SEEK_BAR_HEIGHT)
    val trackColor = Color.White.copy(alpha = 0.3f)
    val progressColor = WikipediaTheme.colors.progressiveColor

    fun seekToFraction(target: Float) {
        if (player.duration != C.TIME_UNSET) {
            player.seekTo((target.coerceIn(0f, 1f) * player.duration).toLong())
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(SEEK_BAR_TOUCH_HEIGHT)
            .onSizeChanged { widthPx = it.width }
            .semantics {
                this.contentDescription = contentDescription
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { target ->
                    seekToFraction(target)
                    true
                }
            }
            .pointerInput(player) {
                // Consuming the tap keeps it from also pausing or resuming the video.
                detectTapGestures { offset -> seekToFraction(offset.x / size.width) }
            }
            .pointerInput(player) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                    } ?: return@awaitEachGesture
                    var draggedFraction = (drag.position.x / size.width).coerceIn(0f, 1f)
                    currentOnScrubFractionChange(draggedFraction)
                    val isDragFinished = horizontalDrag(drag.id) { change ->
                        change.consume()
                        draggedFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        currentOnScrubFractionChange(draggedFraction)
                    }
                    // A drag that was cancelled, rather than lifted, leaves the video where it was.
                    if (isDragFinished) {
                        seekToFraction(draggedFraction)
                    }
                    currentOnScrubFractionChange(null)
                }
            }
            .drawBehind {
                val barHeightPx = barHeight.toPx()
                val top = size.height - barHeightPx
                drawRect(trackColor, topLeft = Offset(0f, top), size = Size(size.width, barHeightPx))
                drawRect(progressColor, topLeft = Offset(0f, top), size = Size(size.width * fraction, barHeightPx))
                if (isScrubbing) {
                    drawCircle(progressColor, radius = SEEK_BAR_THUMB_RADIUS.toPx(), center = Offset(size.width * fraction, top + barHeightPx / 2))
                }
            }
    )
}

/** What the overlays need to know of the player, kept up to date from the player's own events. */
@Stable
private class PlayerStatus {
    var isPlaying by mutableStateOf(false)
    var playWhenReady by mutableStateOf(false)
    var hasError by mutableStateOf(false)

    fun update(player: Player) {
        isPlaying = player.isPlaying
        playWhenReady = player.playWhenReady
        hasError = player.playerError != null
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberPlayerStatus(player: Player?): PlayerStatus {
    val status = remember(player) { PlayerStatus().apply { player?.let { update(it) } } }
    LaunchedEffect(player) {
        player?.listen { status.update(this) }
    }
    return status
}

/** Starts playback, first preparing the player if it was never prepared or if it failed. */
private fun Player.playIfPossible() {
    if (playbackState == Player.STATE_IDLE) {
        prepare()
    }
    play()
}

@Preview(showBackground = true)
@Composable
private fun InlineFeedVideoPreview() {
    BaseTheme(currentTheme = Theme.LIGHT) {
        InlineFeedVideo(
            video = FeedVideo(
                fileTitle = "File:Example.webm",
                videoUrl = "",
                thumbnailUrl = "",
                width = 1920,
                height = 1080,
                durationMillis = 95_000
            ),
            videoKey = "preview",
            playbackState = rememberFeedVideoPlaybackState(),
            wikiSite = WikiSite.preview(),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
    }
}
