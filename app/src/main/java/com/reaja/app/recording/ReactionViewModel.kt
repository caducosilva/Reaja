package com.reaja.app.recording

import android.app.Application
import android.media.AudioDeviceCallback
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Rational
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.reaja.app.AppConstants
import com.reaja.app.export.ReactionExporter
import com.reaja.app.util.AudioInputHelper
import com.reaja.app.util.StorageHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class ReactionUiState(
    val mode: CaptureMode = CaptureMode.CAMERA,
    val cameraReady: Boolean = false,
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val isFinalizing: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgressMessage: String = "",
    val savedUri: Uri? = null,
    val errorMessage: String? = null,
    val endingCountdownMs: Long? = null,
    val finished: Boolean = false,
    val micLabel: String = "Microfone do celular",
    val micExternal: Boolean = false,
    val micMuted: Boolean = false,
    val zoomRatio: Float = 1f,
    val elapsedMs: Long = 0L
)

class ReactionViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ReactionUiState())
    val uiState: StateFlow<ReactionUiState> = _uiState.asStateFlow()

    private var config: ReactionSessionConfig? = null
    private var sessionDir: File? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var camera: Camera? = null
    private var activeRecording: Recording? = null
    private var currentCameraFile: File? = null
    private var cameraBound = false
    private var boundPreviewView: PreviewView? = null
    private var cameraBinding = false
    private var audioDeviceCallback: AudioDeviceCallback? = null

    private var player: ExoPlayer? = null
    private var sourceClipStartMs: Long? = null
    private val segments = mutableListOf<ReactionSegment>()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var endingRunnable: Runnable? = null
    private var timerRunnable: Runnable? = null
    private val isSwitching = AtomicBoolean(false)

    private var stopContinuation: ((Result<Unit>) -> Unit)? = null
    private var recordingElapsedBeforePauseMs = 0L
    private var recordingSegmentStartedAtMs = 0L

    fun configure(config: ReactionSessionConfig) {
        val uriChanged = this.config?.sourceVideoUri != config.sourceVideoUri
        val facingChanged = this.config?.cameraFacing != config.cameraFacing
        this.config = config
        if (uriChanged) {
            player?.release()
            player = null
        }
        if (facingChanged) {
            forceRebindCamera()
        }
        refreshMicStatus()
        startMicMonitoring()
    }

    fun refreshMicStatus() {
        val mic = AudioInputHelper.preferExternalMic(getApplication())
        _uiState.update {
            it.copy(
                micLabel = if (it.micMuted) "Mic mutado" else mic.label,
                micExternal = mic.isExternal && !it.micMuted
            )
        }
    }

    private fun startMicMonitoring() {
        if (audioDeviceCallback != null) return
        audioDeviceCallback = AudioInputHelper.registerDeviceCallback(getApplication()) {
            refreshMicStatus()
        }
    }

    fun player(): ExoPlayer? = player

    fun preparePlayer() {
        val cfg = config ?: return
        if (player != null) return
        val context = getApplication<Application>()

        player = ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(cfg.sourceVideoUri))
            prepare()
            playWhenReady = false
            volume = 1f
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        onSourceVideoEnded()
                    }
                }

                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    _uiState.update {
                        it.copy(
                            errorMessage = "Erro ao carregar vídeo: ${error.errorCodeName}. Escolha outro vídeo."
                        )
                    }
                }
            })
        }
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        if (cameraBound && boundPreviewView === previewView && videoCapture != null && camera != null) {
            _uiState.update { it.copy(cameraReady = true, errorMessage = null) }
            return
        }
        if (cameraBinding) return
        cameraBinding = true
        _uiState.update { it.copy(cameraReady = false) }

        // Espera o PreviewView ter surface/display validos
        previewView.post {
            doBindCamera(lifecycleOwner, previewView, useViewPort = true)
        }
    }

    fun retryCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView?) {
        forceRebindCamera()
        if (previewView != null) {
            bindCamera(lifecycleOwner, previewView)
        }
    }

    private fun forceRebindCamera() {
        cameraBound = false
        cameraBinding = false
        boundPreviewView = null
        camera = null
        videoCapture = null
        _uiState.update { it.copy(cameraReady = false) }
        try {
            val context = getApplication<Application>()
            // Só espera se a câmera já iniciou: get() antes disso trava a tela.
            val provider = ProcessCameraProvider.getInstance(context)
            if (provider.isDone) provider.get().unbindAll()
        } catch (_: Exception) {
        }
    }

    private fun doBindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useViewPort: Boolean
    ) {
        val cfg = config
        if (cfg == null) {
            cameraBinding = false
            _uiState.update { it.copy(errorMessage = "Sessão sem vídeo. Volte e escolha de novo.") }
            return
        }
        val context = getApplication<Application>()
        val executor = ContextCompat.getMainExecutor(context)

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.fromOrderedList(
                            listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                        )
                    )
                    .build()
                videoCapture = VideoCapture.withOutput(recorder)

                val selector = if (cfg.cameraFacing == CameraFacing.FRONT) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                cameraProvider.unbindAll()

                camera = if (useViewPort) {
                    val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                    val viewPort = ViewPort.Builder(Rational(9, 16), rotation)
                        .setScaleType(ViewPort.FILL_CENTER)
                        .build()
                    val useCaseGroup = UseCaseGroup.Builder()
                        .setViewPort(viewPort)
                        .addUseCase(preview)
                        .addUseCase(videoCapture!!)
                        .build()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, useCaseGroup)
                } else {
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        videoCapture
                    )
                }

                cameraBound = true
                cameraBinding = false
                boundPreviewView = previewView
                camera?.cameraControl?.setZoomRatio(1f)
                _uiState.update { it.copy(cameraReady = true, zoomRatio = 1f, errorMessage = null) }
                refreshMicStatus()
            } catch (e: Exception) {
                if (useViewPort) {
                    // Fallback sem ViewPort (alguns aparelhos travam no bind 9:16)
                    doBindCamera(lifecycleOwner, previewView, useViewPort = false)
                } else {
                    cameraBinding = false
                    cameraBound = false
                    _uiState.update {
                        it.copy(
                            cameraReady = false,
                            errorMessage = "Falha ao abrir câmera. Toque em Tentar de novo."
                        )
                    }
                }
            }
        }, executor)
    }

    fun onPinchZoom(scaleFactor: Float) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value ?: return
        val target = (zoomState.zoomRatio * scaleFactor)
            .coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        cam.cameraControl.setZoomRatio(target)
        _uiState.update { it.copy(zoomRatio = target) }
    }

    fun resetZoom() {
        val cam = camera ?: return
        cam.cameraControl.setZoomRatio(1f)
        _uiState.update { it.copy(zoomRatio = 1f) }
    }

    fun startRecording() {
        if (_uiState.value.isRecording || _uiState.value.isFinalizing) return
        val context = getApplication<Application>()
        sessionDir = StorageHelper.createCacheDir(context)
        segments.clear()
        sourceClipStartMs = null
        recordingElapsedBeforePauseMs = 0L
        recordingSegmentStartedAtMs = System.currentTimeMillis()

        _uiState.update {
            it.copy(
                isRecording = true,
                isPaused = false,
                mode = CaptureMode.CAMERA,
                errorMessage = null,
                finished = false,
                savedUri = null,
                endingCountdownMs = null,
                elapsedMs = 0L
            )
        }
        startTimerTicks()

        viewModelScope.launch {
            try {
                startCameraSegment()
            } catch (e: Exception) {
                stopTimerTicks()
                _uiState.update {
                    it.copy(
                        isRecording = false,
                        errorMessage = e.message ?: "Não foi possível iniciar a gravação"
                    )
                }
            }
        }
    }

    fun toggleMode() {
        if (!_uiState.value.isRecording || _uiState.value.isFinalizing || _uiState.value.isExporting) return
        if (!isSwitching.compareAndSet(false, true)) return

        viewModelScope.launch {
            try {
                val paused = _uiState.value.isPaused
                when (_uiState.value.mode) {
                    CaptureMode.CAMERA -> switchToVideo(paused = paused)
                    CaptureMode.VIDEO -> switchToCamera(paused = paused)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Erro ao alternar modo") }
            } finally {
                isSwitching.set(false)
            }
        }
    }

    fun togglePause() {
        if (!_uiState.value.isRecording || _uiState.value.isFinalizing || _uiState.value.isExporting) return
        if (_uiState.value.isPaused) {
            resumeRecording()
        } else {
            pauseRecording()
        }
    }

    fun toggleMicMute() {
        val willMute = !_uiState.value.micMuted
        _uiState.update {
            it.copy(
                micMuted = willMute,
                micLabel = if (willMute) "Mic mutado" else it.micLabel
            )
        }
        if (!willMute) refreshMicStatus()

        // Se estiver gravando na camera (nao pausado), reinicia o segmento com/sem audio
        val state = _uiState.value
        if (state.isRecording && !state.isPaused && !state.isFinalizing && state.mode == CaptureMode.CAMERA) {
            viewModelScope.launch {
                try {
                    stopCameraSegment()
                    startCameraSegment()
                } catch (e: Exception) {
                    _uiState.update { it.copy(errorMessage = e.message ?: "Erro ao alterar mic") }
                }
            }
        }
    }

    private fun pauseRecording() {
        if (_uiState.value.isPaused) return
        viewModelScope.launch {
            try {
                when (_uiState.value.mode) {
                    CaptureMode.CAMERA -> stopCameraSegment()
                    CaptureMode.VIDEO -> {
                        closeSourceClipIfOpen()
                        player?.pause()
                    }
                }
                recordingElapsedBeforePauseMs +=
                    (System.currentTimeMillis() - recordingSegmentStartedAtMs).coerceAtLeast(0L)
                stopTimerTicks()
                _uiState.update {
                    it.copy(isPaused = true, elapsedMs = recordingElapsedBeforePauseMs)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Erro ao pausar") }
            }
        }
    }

    private fun resumeRecording() {
        if (!_uiState.value.isPaused) return
        viewModelScope.launch {
            try {
                when (_uiState.value.mode) {
                    CaptureMode.CAMERA -> startCameraSegment()
                    CaptureMode.VIDEO -> {
                        val exo = player ?: return@launch
                        sourceClipStartMs = exo.currentPosition.coerceAtLeast(0L)
                        exo.playWhenReady = true
                        exo.play()
                    }
                }
                recordingSegmentStartedAtMs = System.currentTimeMillis()
                _uiState.update { it.copy(isPaused = false, errorMessage = null) }
                startTimerTicks()
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Erro ao retomar") }
            }
        }
    }

    private fun startTimerTicks() {
        stopTimerTicks()
        val tick = object : Runnable {
            override fun run() {
                val state = _uiState.value
                if (!state.isRecording || state.isPaused) return
                val elapsed = recordingElapsedBeforePauseMs +
                    (System.currentTimeMillis() - recordingSegmentStartedAtMs).coerceAtLeast(0L)
                _uiState.update { it.copy(elapsedMs = elapsed) }
                mainHandler.postDelayed(this, 200L)
            }
        }
        timerRunnable = tick
        mainHandler.post(tick)
    }

    private fun stopTimerTicks() {
        timerRunnable?.let { mainHandler.removeCallbacks(it) }
        timerRunnable = null
    }

    private fun currentElapsedMs(): Long {
        return if (_uiState.value.isRecording && !_uiState.value.isPaused) {
            recordingElapsedBeforePauseMs +
                (System.currentTimeMillis() - recordingSegmentStartedAtMs).coerceAtLeast(0L)
        } else {
            recordingElapsedBeforePauseMs
        }
    }

    private suspend fun switchToVideo(paused: Boolean) {
        // Camera ja pode estar parada se estiver pausado
        if (!paused) {
            stopCameraSegment()
        }
        val exo = player ?: return
        if (paused) {
            // So mostra o video parado no ponto atual; nao grava trecho ainda
            exo.pause()
            exo.playWhenReady = false
            sourceClipStartMs = null
        } else {
            sourceClipStartMs = exo.currentPosition.coerceAtLeast(0L)
            exo.playWhenReady = true
            exo.play()
        }
        _uiState.update { it.copy(mode = CaptureMode.VIDEO) }
    }

    private suspend fun switchToCamera(paused: Boolean) {
        if (!paused) {
            closeSourceClipIfOpen()
        }
        player?.pause()
        player?.playWhenReady = false
        _uiState.update { it.copy(mode = CaptureMode.CAMERA) }
        if (!paused) {
            startCameraSegment()
        }
    }

    private fun onSourceVideoEnded() {
        if (!_uiState.value.isRecording || _uiState.value.isPaused || _uiState.value.isFinalizing) return
        if (_uiState.value.mode != CaptureMode.VIDEO) return

        viewModelScope.launch {
            try {
                closeSourceClipIfOpen()
                _uiState.update {
                    it.copy(
                        mode = CaptureMode.CAMERA,
                        isFinalizing = true,
                        endingCountdownMs = AppConstants.FINAL_CAMERA_MS
                    )
                }
                startCameraSegment()
                startEndingCountdown()
            } catch (e: Exception) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Erro ao finalizar") }
            }
        }
    }

    private fun startEndingCountdown() {
        endingRunnable?.let { mainHandler.removeCallbacks(it) }
        val startedAt = System.currentTimeMillis()

        val tick = object : Runnable {
            override fun run() {
                val elapsed = System.currentTimeMillis() - startedAt
                val remaining = (AppConstants.FINAL_CAMERA_MS - elapsed).coerceAtLeast(0L)
                _uiState.update { it.copy(endingCountdownMs = remaining) }
                if (remaining > 0L) {
                    mainHandler.postDelayed(this, 100L)
                } else {
                    viewModelScope.launch { finishSession() }
                }
            }
        }
        endingRunnable = tick
        mainHandler.post(tick)
    }

    fun stopManually() {
        if (!_uiState.value.isRecording || _uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFinalizing = true) }
            finishSession()
        }
    }

    private suspend fun finishSession() {
        endingRunnable?.let { mainHandler.removeCallbacks(it) }
        endingRunnable = null
        val finalElapsed = currentElapsedMs()
        stopTimerTicks()
        recordingElapsedBeforePauseMs = finalElapsed

        try {
            if (_uiState.value.mode == CaptureMode.VIDEO) {
                closeSourceClipIfOpen()
                player?.pause()
            }
            stopCameraSegment()

            _uiState.update {
                it.copy(
                    isRecording = false,
                    isPaused = false,
                    isFinalizing = false,
                    isExporting = true,
                    exportProgressMessage = "Montando seu vídeo de reação...",
                    endingCountdownMs = null,
                    elapsedMs = finalElapsed
                )
            }

            val cfg = config ?: error("Sessão sem configuração")
            val dir = sessionDir ?: error("Pasta de sessão ausente")
            val exporter = ReactionExporter(getApplication())
            val uri = exporter.export(cfg.sourceVideoUri, segments.toList(), dir)

            _uiState.update {
                it.copy(
                    isExporting = false,
                    finished = true,
                    savedUri = uri,
                    exportProgressMessage = "Salvo em Downloads/${AppConstants.APP_FOLDER}"
                )
            }
        } catch (e: Exception) {
            val msg = when {
                e.message?.contains("Asset", ignoreCase = true) == true ->
                    "Erro ao montar o vídeo (asset). Escolha o vídeo de novo e tente outra vez."
                else -> e.message ?: "Falha ao exportar vídeo"
            }
            _uiState.update {
                it.copy(
                    isRecording = false,
                    isFinalizing = false,
                    isExporting = false,
                    errorMessage = msg
                )
            }
        }
    }

    private suspend fun startCameraSegment() {
        val context = getApplication<Application>()
        val capture = videoCapture ?: error("Câmera não pronta. Aguarde o preview.")
        val dir = sessionDir ?: error("Pasta de sessão ausente")
        val file = StorageHelper.newCameraSegmentFile(dir)
        currentCameraFile = file

        val muted = _uiState.value.micMuted
        if (!muted) {
            val mic = AudioInputHelper.preferExternalMic(context)
            _uiState.update { it.copy(micLabel = mic.label, micExternal = mic.isExternal) }
        } else {
            _uiState.update { it.copy(micLabel = "Mic mutado", micExternal = false) }
        }

        val options = FileOutputOptions.Builder(file).build()
        val executor = ContextCompat.getMainExecutor(context)

        suspendCancellableCoroutine { cont ->
            var started = false
            val pending = capture.output.prepareRecording(context, options)
            val recordingWithAudio = if (muted) pending else pending.withAudioEnabled()
            activeRecording = recordingWithAudio
                .start(executor) { event ->
                    when (event) {
                        is VideoRecordEvent.Start -> {
                            if (!started && cont.isActive) {
                                started = true
                                cont.resume(Unit)
                            }
                        }
                        is VideoRecordEvent.Finalize -> {
                            val stopCb = stopContinuation
                            stopContinuation = null
                            if (event.hasError()) {
                                val err = event.cause
                                    ?: IllegalStateException("Erro ao gravar câmera: ${event.error}")
                                if (!started && cont.isActive) {
                                    started = true
                                    cont.resumeWithException(err)
                                } else {
                                    stopCb?.invoke(Result.failure(err))
                                }
                            } else {
                                val out = currentCameraFile ?: file
                                currentCameraFile = null
                                if (out.exists() && out.length() > 0) {
                                    segments.add(ReactionSegment.CameraClip(out))
                                }
                                stopCb?.invoke(Result.success(Unit))
                            }
                            activeRecording = null
                        }
                    }
                }
        }
    }

    private suspend fun stopCameraSegment() {
        val recording = activeRecording ?: return
        suspendCancellableCoroutine { cont ->
            stopContinuation = { result ->
                if (cont.isActive) {
                    result.fold(
                        onSuccess = { cont.resume(Unit) },
                        onFailure = { cont.resumeWithException(it) }
                    )
                }
            }
            recording.stop()
            // Fallback if Finalize never arrives
            mainHandler.postDelayed({
                if (cont.isActive && stopContinuation != null) {
                    stopContinuation = null
                    val file = currentCameraFile
                    currentCameraFile = null
                    activeRecording = null
                    if (file != null && file.exists() && file.length() > 0) {
                        segments.add(ReactionSegment.CameraClip(file))
                    }
                    cont.resume(Unit)
                }
            }, 2_000L)
        }
    }

    private fun closeSourceClipIfOpen() {
        val start = sourceClipStartMs ?: return
        val end = player?.currentPosition?.coerceAtLeast(start) ?: start
        sourceClipStartMs = null
        if (end - start >= AppConstants.MIN_SEGMENT_MS) {
            segments.add(ReactionSegment.SourceClip(start, end))
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun resetForNewTake() {
        endingRunnable?.let { mainHandler.removeCallbacks(it) }
        endingRunnable = null
        stopTimerTicks()
        recordingElapsedBeforePauseMs = 0L
        recordingSegmentStartedAtMs = 0L
        activeRecording?.stop()
        activeRecording = null
        currentCameraFile = null
        stopContinuation = null
        segments.clear()
        sourceClipStartMs = null
        player?.pause()
        player?.seekTo(0)
        forceRebindCamera()
        val mic = AudioInputHelper.detectPreferredMic(getApplication())
        _uiState.value = ReactionUiState(
            micLabel = mic.label,
            micExternal = mic.isExternal
        )
    }

    override fun onCleared() {
        endingRunnable?.let { mainHandler.removeCallbacks(it) }
        stopTimerTicks()
        activeRecording?.stop()
        AudioInputHelper.unregisterDeviceCallback(getApplication(), audioDeviceCallback)
        audioDeviceCallback = null
        AudioInputHelper.clearPreferredMic(getApplication())
        player?.release()
        player = null
        forceRebindCamera()
        super.onCleared()
    }
}
