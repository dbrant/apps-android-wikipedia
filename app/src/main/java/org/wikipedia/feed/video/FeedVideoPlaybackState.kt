package org.wikipedia.feed.video

import android.animation.ValueAnimator
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutBoundsHolder
import androidx.compose.ui.layout.layoutBounds
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlayerPool
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import org.wikipedia.dataclient.okhttp.OkHttpConnectionFactory
import org.wikipedia.settings.Prefs
import java.io.File

// Each pooled player holds on to a hardware decoder, of which devices only have a few.
private const val PLAYER_POOL_CAPACITY = 2

// A video starts once this much of it has been in view for MIN_VISIBLE_MILLIS_TO_START, so that
// flinging past it doesn't start it, and keeps playing until less than MIN_FRACTION_TO_KEEP_PLAYING
// of it is in view.
private const val MIN_FRACTION_TO_START = 0.6f
private const val MIN_VISIBLE_MILLIS_TO_START = 300L
private const val MIN_FRACTION_TO_KEEP_PLAYING = 0.3f

// Feed videos are short looks rather than full viewings, so they buffer far less than the player's
// defaults, which would otherwise download most of a minute of video the user may never watch.
private const val MIN_BUFFER_MILLIS = 5_000
private const val MAX_BUFFER_MILLIS = 15_000
private const val BUFFER_FOR_PLAYBACK_MILLIS = 1_000
private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MILLIS = 2_000

private const val HTTP_TOO_MANY_REQUESTS = 429

private const val CACHE_DIRECTORY = "feed_videos"
private const val CACHE_MAX_BYTES = 128L * 1024 * 1024

/**
 * Coordinates the inline videos of one feed, in the way of social media feeds: at most one video
 * plays at a time, which is the one that is most in view, and only while the feed is resumed.
 * Videos start muted, and the user's choice to unmute applies to every video in the feed.
 *
 * Each [InlineFeedVideo] takes a player from [playerPool] for as long as it is composed, so a video
 * is already buffered by the time it scrolls into view. The scrolling container that holds the
 * videos must be marked with [feedVideoViewport], against which their visibility is measured.
 */
@OptIn(UnstableApi::class)
@Stable
class FeedVideoPlaybackState internal constructor(isMuted: Boolean = true) {
    internal val viewportBounds = LayoutBoundsHolder()

    internal var playerPool by mutableStateOf<PlayerPool<ExoPlayer>?>(null)

    internal var isHostResumed by mutableStateOf(false)

    // False when the user asked for less data use or less motion, in which case a video plays only
    // once the user taps it.
    var isAutoplayEnabled by mutableStateOf(true)
        internal set

    var isMuted by mutableStateOf(isMuted)
        private set

    var activeVideoKey by mutableStateOf<String?>(null)
        private set

    // Ordered by when each video crossed the threshold, so that among several videos equally in
    // view, the one that got there first keeps playing.
    private val videosToStart = linkedSetOf<String>()
    private val videosToKeepPlaying = linkedSetOf<String>()

    // Users' explicit choices for each video, which outrank autoplay for the life of the feed.
    private val videosPausedByUser = mutableStateSetOf<String>()
    private val videosStartedByUser = mutableStateSetOf<String>()

    private val attachedPlayers = mutableMapOf<String, ExoPlayer>()
    private val savedPositions = mutableMapOf<String, Long>()

    fun shouldPlay(videoKey: String): Boolean {
        return isHostResumed && activeVideoKey == videoKey &&
                videoKey !in videosPausedByUser &&
                (isAutoplayEnabled || videoKey in videosStartedByUser)
    }

    fun play(videoKey: String) {
        videosPausedByUser -= videoKey
        videosStartedByUser += videoKey
        activeVideoKey = videoKey
    }

    fun pause(videoKey: String) {
        videosPausedByUser += videoKey
    }

    /** Where the video is, or was when it last had a player. */
    fun positionOf(videoKey: String): Long {
        return attachedPlayers[videoKey]?.currentPosition ?: savedPositions[videoKey] ?: 0L
    }

    /**
     * Moves the video to a point that it reached elsewhere, such as in a full-screen player, whether
     * or not it has a player at the moment.
     */
    fun seekTo(videoKey: String, positionMillis: Long) {
        savedPositions[videoKey] = positionMillis
        attachedPlayers[videoKey]?.seekTo(positionMillis)
    }

    fun toggleMute() {
        isMuted = !isMuted
        attachedPlayers.values.forEach { it.applyMuted(isMuted) }
    }

    internal fun onVisibilityChanged(videoKey: String, isVisibleEnoughToStart: Boolean? = null, isVisibleEnoughToKeepPlaying: Boolean? = null) {
        isVisibleEnoughToStart?.let { if (it) videosToStart += videoKey else videosToStart -= videoKey }
        isVisibleEnoughToKeepPlaying?.let { if (it) videosToKeepPlaying += videoKey else videosToKeepPlaying -= videoKey }
        updateActiveVideo()
    }

    internal fun onVideoRemoved(videoKey: String) {
        videosToStart -= videoKey
        videosToKeepPlaying -= videoKey
        updateActiveVideo()
    }

    private fun updateActiveVideo() {
        val current = activeVideoKey
        activeVideoKey = when {
            current != null && current in videosToStart -> current
            videosToStart.isNotEmpty() -> videosToStart.first()
            current != null && current in videosToKeepPlaying -> current
            else -> null
        }
    }

    /**
     * Readies a newly acquired player for the given video, resuming from wherever the video was
     * when its previous player was given up. The video is only buffered ahead of time when it may
     * autoplay; otherwise nothing is downloaded until the user taps it.
     */
    internal fun attachPlayer(videoKey: String, player: ExoPlayer, mediaItem: MediaItem) {
        attachedPlayers[videoKey] = player
        player.setMediaItem(mediaItem, savedPositions[videoKey] ?: 0L)
        player.applyMuted(isMuted)
        if (isAutoplayEnabled || videoKey in videosStartedByUser) {
            player.prepare()
        }
    }

    internal fun detachPlayer(videoKey: String, player: ExoPlayer) {
        if (attachedPlayers[videoKey] === player) {
            attachedPlayers -= videoKey
            savedPositions[videoKey] = player.currentPosition
        }
    }

    internal fun releasePlayers() {
        attachedPlayers.forEach { (videoKey, player) -> savedPositions[videoKey] = player.currentPosition }
        attachedPlayers.clear()
        playerPool?.release()
        playerPool = null
    }

    companion object {
        internal val Saver = Saver<FeedVideoPlaybackState, Boolean>(
            save = { it.isMuted },
            restore = { FeedVideoPlaybackState(isMuted = it) }
        )
    }
}

/**
 * Remembers the [FeedVideoPlaybackState] of a feed. Its players exist only while the feed is
 * started, so a feed in the background doesn't hold on to video decoders that other apps need.
 */
@OptIn(UnstableApi::class)
@Composable
fun rememberFeedVideoPlaybackState(): FeedVideoPlaybackState {
    val context = LocalContext.current
    val state = rememberSaveable(saver = FeedVideoPlaybackState.Saver) { FeedVideoPlaybackState() }

    // Previews have no players, and show each video's thumbnail.
    if (LocalInspectionMode.current) {
        return state
    }

    LifecycleStartEffect(state) {
        val appContext = context.applicationContext
        state.playerPool = PlayerPool(PLAYER_POOL_CAPACITY) { buildFeedVideoPlayer(appContext) }
        onStopOrDispose { state.releasePlayers() }
    }

    // Requiring the resumed state also stops playback while the feed is in a tab that's not shown.
    LifecycleResumeEffect(state) {
        state.isAutoplayEnabled = isFeedVideoAutoplayAllowed(context)
        state.isHostResumed = true
        onPauseOrDispose { state.isHostResumed = false }
    }

    return state
}

/**
 * Marks the scrolling container of a feed whose videos are coordinated by [state], so that each
 * video's visibility is measured within that container rather than within the whole window.
 */
fun Modifier.feedVideoViewport(state: FeedVideoPlaybackState): Modifier {
    return layoutBounds(state.viewportBounds)
}

internal fun Modifier.reportFeedVideoVisibility(state: FeedVideoPlaybackState, videoKey: String): Modifier {
    return onVisibilityChanged(
        minDurationMs = MIN_VISIBLE_MILLIS_TO_START,
        minFractionVisible = MIN_FRACTION_TO_START,
        viewportBounds = state.viewportBounds
    ) {
        state.onVisibilityChanged(videoKey, isVisibleEnoughToStart = it)
    }.onVisibilityChanged(
        minFractionVisible = MIN_FRACTION_TO_KEEP_PLAYING,
        viewportBounds = state.viewportBounds
    ) {
        state.onVisibilityChanged(videoKey, isVisibleEnoughToKeepPlaying = it)
    }
}

private fun isFeedVideoAutoplayAllowed(context: Context): Boolean {
    if (!Prefs.isImageDownloadEnabled) {
        return false
    }
    val connectivityManager = context.getSystemService<ConnectivityManager>()
    if (connectivityManager != null && connectivityManager.isActiveNetworkMetered &&
        connectivityManager.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) {
        return false
    }
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
}

private val feedVideoAudioAttributes = AudioAttributes.Builder()
    .setUsage(C.USAGE_MEDIA)
    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
    .build()

/**
 * A muted video doesn't take audio focus, so that it doesn't interrupt whatever else the user is
 * listening to while scrolling the feed.
 */
private fun ExoPlayer.applyMuted(isMuted: Boolean) {
    volume = if (isMuted) 0f else 1f
    setAudioAttributes(feedVideoAudioAttributes, !isMuted)
    setHandleAudioBecomingNoisy(!isMuted)
}

@OptIn(UnstableApi::class)
private fun buildFeedVideoPlayer(context: Context): ExoPlayer {
    val upstreamDataSourceFactory = OkHttpDataSource.Factory(OkHttpConnectionFactory.mediaClient)
    val cacheDataSourceFactory = CacheDataSource.Factory()
        .setCache(FeedVideoCache.get(context))
        .setUpstreamDataSourceFactory(upstreamDataSourceFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(MIN_BUFFER_MILLIS, MAX_BUFFER_MILLIS, BUFFER_FOR_PLAYBACK_MILLIS, BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MILLIS)
        .build()
    // Some hardware decoders fail to initialize for formats they claim to support, in which case
    // falling back to the next decoder, usually a software one, lets the video play anyway.
    val renderersFactory = DefaultRenderersFactory(context)
        .setEnableDecoderFallback(true)
    return ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory).setLoadErrorHandlingPolicy(FeedVideoLoadErrorHandlingPolicy()))
        .setLoadControl(loadControl)
        .build()
        .apply { repeatMode = Player.REPEAT_MODE_ONE }
}

/**
 * Gives up at once when the server says there have been too many requests, since retrying right
 * away only adds to them. The video shows its error, from which the user can try again.
 */
@OptIn(UnstableApi::class)
private class FeedVideoLoadErrorHandlingPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val exception = loadErrorInfo.exception
        if (exception is HttpDataSource.InvalidResponseCodeException && exception.responseCode == HTTP_TOO_MANY_REQUESTS) {
            return C.TIME_UNSET
        }
        return super.getRetryDelayMsFor(loadErrorInfo)
    }
}

/**
 * Disk cache of feed videos, shared by all feed players, so that scrolling back to a video doesn't
 * download it again. Only one [SimpleCache] may use a given directory, hence the single instance.
 */
@OptIn(UnstableApi::class)
private object FeedVideoCache {
    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.cacheDir, CACHE_DIRECTORY),
                LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES),
                StandaloneDatabaseProvider(context)
            ).also { cache = it }
        }
    }
}
