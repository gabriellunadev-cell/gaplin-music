package com.gaplin.music.playback

import android.content.Context
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.gaplin.music.AudioEqualizerController
import com.gaplin.music.PlaybackSessionKeys
import com.gaplin.music.RemotePlaybackKeys
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Uses the app-wide MediaSession player for local media and remote previews alike.
 * Remote preview headers travel with MediaItem request metadata, so closing the
 * Downloads screen never destroys the playback engine or its current stream.
 */
@UnstableApi
private class GaplinMediaSourceFactory(context: Context) : MediaSource.Factory {
    private val appContext = context.applicationContext
    private val fallback = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(appContext)
    private var drmProvider: DrmSessionManagerProvider? = null
    private var loadErrorPolicy: LoadErrorHandlingPolicy? = null

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val extras = mediaItem.requestMetadata.extras
        val names = extras?.getStringArrayList(RemotePlaybackKeys.HEADER_NAMES).orEmpty()
        val values = extras?.getStringArrayList(RemotePlaybackKeys.HEADER_VALUES).orEmpty()
        val headers = names.zip(values).filter { it.first.isNotBlank() }.toMap()
        if (headers.isEmpty()) return fallback.createMediaSource(mediaItem)

        val userAgent = headers.entries.firstOrNull {
            it.key.equals("User-Agent", ignoreCase = true)
        }?.value ?: "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
        val requestHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(requestHeaders)
        val sourceFactory = ProgressiveMediaSource.Factory(DefaultDataSource.Factory(appContext, httpFactory))
        drmProvider?.let(sourceFactory::setDrmSessionManagerProvider)
        loadErrorPolicy?.let(sourceFactory::setLoadErrorHandlingPolicy)
        return sourceFactory.createMediaSource(mediaItem)
    }

    override fun getSupportedTypes(): IntArray =
        (fallback.supportedTypes + C.CONTENT_TYPE_OTHER).distinct().toIntArray()

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory {
        drmProvider = provider
        fallback.setDrmSessionManagerProvider(provider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory {
        loadErrorPolicy = policy
        fallback.setLoadErrorHandlingPolicy(policy)
        return this
    }
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val renderersFactory = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(GaplinMediaSourceFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                AudioEqualizerController.attach(applicationContext, audioSessionId)
                mediaSession?.setSessionExtras(
                    Bundle().apply {
                        putInt(PlaybackSessionKeys.AUDIO_SESSION_ID, audioSessionId)
                    }
                )
            }
        })

        mediaSession = MediaSession.Builder(this, player)
            .setSessionExtras(
                Bundle().apply {
                    putInt(PlaybackSessionKeys.AUDIO_SESSION_ID, 0)
                }
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onDestroy() {
        mediaSession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaSession = null
        AudioEqualizerController.release()
        super.onDestroy()
    }
}
