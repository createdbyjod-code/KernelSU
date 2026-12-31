package me.weishu.kernelsu.ui.component

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import me.weishu.kernelsu.R

@Immutable
data class BgmAudioController(
    val isMuted: Boolean = true,
    val onToggleMute: () -> Unit = {},
)

val LocalBgmAudioController = staticCompositionLocalOf { BgmAudioController() }

/**
 * Plays res/raw/bgm.mp4 full-screen behind the app UI using center-crop matrix scaling.
 * Pauses cleanly on ON_PAUSE and releases MediaPlayer on dispose.
 */
@Composable
fun VideoBackgroundContainer(
    isMuted: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val videoUri = remember(context) {
        Uri.parse("android.resource://${context.packageName}/${R.raw.bgm}")
    }

    var videoSize by remember { mutableStateOf(0 to 0) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var isPrepared by remember { mutableStateOf(false) }

    LaunchedEffect(videoUri) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, videoUri)
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            videoSize = if (rot == 90 || rot == 270) (h to w) else (w to h)
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun applyCenterCrop(view: TextureView, vw: Int, vh: Int) {
        val viewWidth = view.width.toFloat()
        val viewHeight = view.height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f || vw <= 0 || vh <= 0) return

        val videoAspect = vw.toFloat() / vh.toFloat()
        val viewAspect = viewWidth / viewHeight

        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        }

        // Extra 1.18x top-anchored crop pushes the bottom DEOXY watermark completely off-screen
        val extraZoom = 1.18f
        val matrix = Matrix()
        matrix.setScale(scaleX * extraZoom, scaleY * extraZoom, viewWidth / 2f, 0f)
        view.setTransform(matrix)
    }

    LaunchedEffect(isMuted, mediaPlayerRef, isPrepared) {
        if (isPrepared) {
            val vol = if (isMuted) 0f else 1f
            runCatching { mediaPlayerRef?.setVolume(vol, vol) }
        }
    }

    LaunchedEffect(videoSize, textureViewRef) {
        val view = textureViewRef ?: return@LaunchedEffect
        applyCenterCrop(view, videoSize.first, videoSize.second)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mp = mediaPlayerRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (isPrepared) runCatching { if (!mp.isPlaying) mp.start() }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (isPrepared) runCatching { if (mp.isPlaying) mp.pause() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
            isPrepared = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF05050A))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        applyCenterCrop(v as TextureView, videoSize.first, videoSize.second)
                    }
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture, width: Int, height: Int) {
                            applyCenterCrop(this@apply, videoSize.first, videoSize.second)
                            runCatching { mediaPlayerRef?.release() }
                            isPrepared = false
                            val surface = Surface(surfaceTexture)
                            val player = MediaPlayer()
                            mediaPlayerRef = player
                            runCatching {
                                player.setSurface(surface)
                                player.setDataSource(ctx, videoUri)
                                player.isLooping = true
                                player.setOnVideoSizeChangedListener { _, w, h ->
                                    if (w > 0 && h > 0) {
                                        videoSize = w to h
                                        applyCenterCrop(this@apply, w, h)
                                    }
                                }
                                player.setOnPreparedListener { mp ->
                                    isPrepared = true
                                    val vol = if (isMuted) 0f else 1f
                                    runCatching { mp.setVolume(vol, vol) }
                                    applyCenterCrop(this@apply, mp.videoWidth, mp.videoHeight)
                                    runCatching { mp.start() }
                                }
                                player.prepareAsync()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                            applyCenterCrop(this@apply, videoSize.first, videoSize.second)
                        }

                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                            isPrepared = false
                            runCatching { mediaPlayerRef?.stop() }
                            runCatching { mediaPlayerRef?.release() }
                            mediaPlayerRef = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                    textureViewRef = this
                }
            },
        )

        // Subtle gothic obsidian vignette scrim so glass UI stays ultra-readable over any video frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF04040A).copy(alpha = 0.62f),
                            Color(0xFF070712).copy(alpha = 0.48f),
                            Color(0xFF04040A).copy(alpha = 0.72f),
                        )
                    )
                )
        )

        content()
    }
}
