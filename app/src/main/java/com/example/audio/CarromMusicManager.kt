package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.sin

object CarromMusicManager {
    private const val TAG = "CarromMusicManager"

    // MediaPlayer for local file playback
    private var mediaPlayer: MediaPlayer? = null
    
    // AudioTrack for the built-in pure audio synthesizer beat option
    private var audioTrack: AudioTrack? = null
    private var synthJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    // Flow states for the UI
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _currentTrackName = MutableStateFlow("Ambience Synthesizer")
    val currentTrackName = _currentTrackName.asStateFlow()

    private val _streamVolume = MutableStateFlow(0.7f) // 0f to 1f
    val streamVolume = _streamVolume.asStateFlow()

    private var activeLocalUri: Uri? = null

    /**
     * Initializes the player and starts the default ambient synthesizer beat
     */
    fun startDefaultMusic(context: Context) {
        if (_isPlaying.value) return
        playSynthesizerLoop()
    }

    /**
     * Set playback volume
     */
    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _streamVolume.value = clamped
        
        // Apply volume to active player
        try {
            mediaPlayer?.setVolume(clamped, clamped)
        } catch (e: Exception) {
            Log.e(TAG, "Error adjusting mediaPlayer volume", e)
        }
    }

    /**
     * Toggles play/pause state of current audio mode
     */
    fun togglePlayPause(context: Context) {
        if (_isPlaying.value) {
            pauseAll()
        } else {
            val uri = activeLocalUri
            if (uri != null) {
                playLocalFile(context, uri)
            } else {
                playSynthesizerLoop()
            }
        }
    }

    /**
     * Pause all audio tracks
     */
    fun pauseAll() {
        _isPlaying.value = false
        
        // Stop synthesized beat
        synthJob?.cancel()
        synthJob = null
        try {
            audioTrack?.apply {
                if (playState == AudioTrack.PLAYSTATE_PLAYING) {
                    stop()
                }
                release()
            }
            audioTrack = null
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping audioTrack", e)
        }

        // Stop media player
        try {
            mediaPlayer?.apply {
                if (isPlaying) {
                    pause()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error pausing mediaPlayer", e)
        }
    }

    /**
     * Stops everything and clean resources
     */
    fun releaseAll() {
        pauseAll()
        mediaPlayer?.release()
        mediaPlayer = null
    }

    /**
     * Stream a chosen local music file using Android MediaPlayer
     */
    fun playLocalFile(context: Context, uri: Uri) {
        pauseAll()
        activeLocalUri = uri
        
        // Detect display name from uri
        val fileName = getFileName(context, uri)
        _currentTrackName.value = fileName

        scope.launch(Dispatchers.Main) {
            try {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(context, uri)
                    isLooping = true
                    prepareAsync()
                    setOnPreparedListener { mp ->
                        val vol = _streamVolume.value
                        mp.setVolume(vol, vol)
                        mp.start()
                        _isPlaying.value = true
                    }
                    setOnErrorListener { _, what, extra ->
                        Log.e(TAG, "MediaPlayer error: what=$what extra=$extra")
                        _isPlaying.value = false
                        false
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load local audio file: $uri", e)
                _isPlaying.value = false
                _currentTrackName.value = "Error loading song file"
            }
        }
    }

    /**
     * Play synthesized BGM option
     */
    fun playSynthesizerLoop() {
        pauseAll()
        activeLocalUri = null
        _currentTrackName.value = "Ambience Synthesizer"
        _isPlaying.value = true

        synthJob = scope.launch {
            val sampleRate = 22050
            val minBufSize = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            track.play()

            // Play continuous relaxing chord notes sequence over buffer streams (rhythmic ambient sound)
            val baseScale = listOf(146.83f, 164.81f, 196.00f, 220.00f, 293.66f) // Soft minor D chord frequency tones
            var chordIndex = 0

            val shortBuffer = ShortArray(4000)
            var phase = 0.0

            while (_isPlaying.value) {
                val currentFreq = baseScale[chordIndex]
                val volumeFactor = _streamVolume.value * 0.15f // Keep it very gentle

                for (i in shortBuffer.indices) {
                    // Soft sine oscillator wave with slow volume envelope
                    val envelope = 1.0 - (i.toDouble() / shortBuffer.size)
                    val value = sin(phase) * 32767.0 * volumeFactor * envelope
                    shortBuffer[i] = value.toInt().toShort()
                    phase += 2.0 * Math.PI * currentFreq / sampleRate
                    if (phase > 2.0 * Math.PI) {
                        phase -= 2.0 * Math.PI
                    }
                }

                track.write(shortBuffer, 0, shortBuffer.size)

                // Advance pattern chord note slowly to simulate deep board ambience
                chordIndex = (chordIndex + 1) % baseScale.size
                delay(180) // slow melodic progression spacing
            }
        }
    }

    private fun getFileName(context: Context, uri: Uri): String {
        return try {
            val path = uri.path ?: ""
            val lastSegment = path.substringAfterLast('/')
            if (lastSegment.isNotEmpty()) {
                lastSegment.lowercase(java.util.Locale.getDefault()).let {
                    if (it.endsWith(".mp3") || it.endsWith(".ogg") || it.endsWith(".wav")) {
                        lastSegment
                    } else {
                        "Custom Local Song"
                    }
                }
            } else {
                "Custom Local Track"
            }
        } catch (_: Exception) {
            "Custom Local Track"
        }
    }
}
