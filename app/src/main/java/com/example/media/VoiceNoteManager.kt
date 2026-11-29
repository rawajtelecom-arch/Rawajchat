package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VoiceRecordingState(
    val isRecording: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitudeRatio: Float = 0f
)

data class AudioPlaybackState(
    val activeMessageId: String? = null,
    val isPlaying: Boolean = false,
    val isPreparing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class VoiceNoteRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onAutoStopReached: (ProcessedMedia) -> Unit = {},
    private val onError: (String) -> Unit = {}
) {
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startTimeMs: Long = 0L
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(VoiceRecordingState())
    val state: StateFlow<VoiceRecordingState> = _state.asStateFlow()

    fun startRecording(): Result<Unit> {
        if (_state.value.isRecording) return Result.success(Unit)
        return runCatching {
            val audioDir = File(context.cacheDir, "rawj_audio").apply { mkdirs() }
            val file = File(audioDir, "voice_${System.currentTimeMillis()}.m4a")
            @Suppress("DEPRECATION")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context.applicationContext)
            } else {
                MediaRecorder()
            }
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(64_000)
                setAudioSamplingRate(44_100)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            mediaRecorder = recorder
            outputFile = file
            startTimeMs = System.currentTimeMillis()
            _state.value = VoiceRecordingState(isRecording = true, elapsedMs = 0L, amplitudeRatio = 0f)
            startTicker()
        }.onFailure { err ->
            cleanupRecorder(deleteFile = true)
            onError(err.localizedMessage ?: "تعذر بدء التسجيل من الميكروفون")
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch(Dispatchers.Main) {
            while (isActive && _state.value.isRecording) {
                val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
                val maxAmp = runCatching { mediaRecorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                val normalized = (maxAmp / 18_000f).coerceIn(0.08f, 1f)
                _state.value = VoiceRecordingState(
                    isRecording = true,
                    elapsedMs = elapsed,
                    amplitudeRatio = normalized
                )
                if (elapsed >= MAX_DURATION_MS) {
                    stopRecording().onSuccess(onAutoStopReached)
                    break
                }
                delay(100L)
            }
        }
    }

    fun stopRecording(): Result<ProcessedMedia> {
        tickerJob?.cancel()
        tickerJob = null
        val recorder = mediaRecorder ?: return Result.failure(IllegalStateException("لا يوجد تسجيل نشط"))
        val file = outputFile ?: return Result.failure(IllegalStateException("ملف التسجيل غير متاح"))
        val elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)

        mediaRecorder = null
        _state.value = VoiceRecordingState()

        return try {
            recorder.stop()
            recorder.release()

            val measuredMs = resolveAudioDurationMs(file, fallbackMs = elapsedMs)
            if (measuredMs < MIN_DURATION_MS || !file.exists() || file.length() <= 0L) {
                runCatching { file.delete() }
                outputFile = null
                return Result.failure(IllegalStateException("التسجيل قصير جداً، حاول التسجيل لمدة ثانية على الأقل."))
            }

            val kb = max(1, (file.length() / 1024.0).roundToInt())
            val durationLabel = MediaProcessor.formatDuration(measuredMs)
            outputFile = null
            Result.success(
                ProcessedMedia(
                    mediaType = MediaType.AUDIO,
                    payloadBase64 = "",
                    width = 0,
                    height = 0,
                    durationMs = measuredMs,
                    sizeLabel = "رسالة صوتية • $durationLabel • $kb كيلوبايت",
                    localMediaUri = Uri.fromFile(file).toString()
                )
            )
        } catch (_: Exception) {
            runCatching { recorder.release() }
            runCatching { file.delete() }
            outputFile = null
            Result.failure(IllegalStateException("التسجيل قصير جداً، حاول التسجيل لمدة ثانية على الأقل."))
        }
    }

    fun cancelRecording() {
        cleanupRecorder(deleteFile = true)
    }

    fun release() {
        cleanupRecorder(deleteFile = false)
    }

    private fun cleanupRecorder(deleteFile: Boolean) {
        tickerJob?.cancel()
        tickerJob = null
        mediaRecorder?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        mediaRecorder = null
        if (deleteFile) {
            outputFile?.let { f -> runCatching { f.delete() } }
            outputFile = null
        }
        _state.value = VoiceRecordingState()
    }

    private fun resolveAudioDurationMs(file: File, fallbackMs: Long): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
                ?: fallbackMs
        } catch (_: Exception) {
            fallbackMs
        } finally {
            runCatching { retriever.release() }
        }
    }

    companion object {
        private const val MIN_DURATION_MS = 650L
        private const val MAX_DURATION_MS = 180_000L
    }
}

class VoiceNotePlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onError: (String) -> Unit = {}
) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    fun togglePlayPause(
        messageId: String,
        sourceUriOrUrl: String,
        fallbackDurationMs: Long
    ) {
        if (sourceUriOrUrl.isBlank()) {
            onError("ملف الصوت غير متوفر للتشغيل")
            return
        }
        val current = _state.value
        val existingPlayer = mediaPlayer
        if (current.activeMessageId == messageId && existingPlayer != null && !current.isPreparing) {
            if (current.isPlaying) {
                runCatching { existingPlayer.pause() }
                progressJob?.cancel()
                _state.value = current.copy(
                    isPlaying = false,
                    positionMs = runCatching { existingPlayer.currentPosition.toLong() }.getOrDefault(current.positionMs)
                )
            } else {
                runCatching { existingPlayer.start() }
                _state.value = current.copy(isPlaying = true)
                startProgressLoop(messageId, fallbackDurationMs)
            }
            return
        }

        // Start playing a new voice message
        stop()
        _state.value = AudioPlaybackState(
            activeMessageId = messageId,
            isPlaying = false,
            isPreparing = true,
            positionMs = 0L,
            durationMs = fallbackDurationMs
        )

        val player = MediaPlayer()
        mediaPlayer = player
        runCatching {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            if (sourceUriOrUrl.startsWith("http://") || sourceUriOrUrl.startsWith("https://")) {
                player.setDataSource(sourceUriOrUrl)
            } else {
                player.setDataSource(context.applicationContext, Uri.parse(sourceUriOrUrl))
            }
            player.setOnPreparedListener { mp ->
                if (mediaPlayer !== mp) return@setOnPreparedListener
                val actualDuration = mp.duration.takeIf { it > 0 }?.toLong() ?: fallbackDurationMs
                mp.start()
                _state.value = AudioPlaybackState(
                    activeMessageId = messageId,
                    isPlaying = true,
                    isPreparing = false,
                    positionMs = 0L,
                    durationMs = actualDuration
                )
                startProgressLoop(messageId, actualDuration)
            }
            player.setOnCompletionListener { mp ->
                if (mediaPlayer !== mp) return@setOnCompletionListener
                progressJob?.cancel()
                val total = mp.duration.takeIf { it > 0 }?.toLong() ?: fallbackDurationMs
                runCatching { mp.seekTo(0) }
                _state.value = AudioPlaybackState(
                    activeMessageId = messageId,
                    isPlaying = false,
                    isPreparing = false,
                    positionMs = 0L,
                    durationMs = total
                )
            }
            player.setOnErrorListener { mp, _, _ ->
                if (mediaPlayer === mp) {
                    stop()
                    onError("تعذر تشغيل الملاحظة الصوتية")
                }
                true
            }
            player.prepareAsync()
        }.onFailure { err ->
            stop()
            onError(err.localizedMessage ?: "تعذر تحميل الملاحظة الصوتية")
        }
    }

    fun seekTo(messageId: String, positionMs: Long) {
        val current = _state.value
        val player = mediaPlayer
        if (current.activeMessageId == messageId && player != null && !current.isPreparing) {
            val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(1L))
            runCatching { player.seekTo(clamped.toInt()) }
            _state.value = current.copy(positionMs = clamped)
        }
    }

    private fun startProgressLoop(messageId: String, totalDurationMs: Long) {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val player = mediaPlayer ?: break
                val current = _state.value
                if (current.activeMessageId != messageId || !current.isPlaying) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(current.positionMs)
                val dur = runCatching { player.duration.toLong() }.getOrNull()?.takeIf { it > 0L }
                    ?: totalDurationMs
                _state.value = current.copy(
                    positionMs = pos.coerceIn(0L, dur.coerceAtLeast(1L)),
                    durationMs = dur
                )
                delay(120L)
            }
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        _state.value = AudioPlaybackState()
    }
}
