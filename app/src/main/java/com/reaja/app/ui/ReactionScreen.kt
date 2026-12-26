package com.reaja.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicExternalOn
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.reaja.app.AppConstants
import com.reaja.app.recording.CaptureMode
import com.reaja.app.recording.ReactionViewModel
import kotlin.math.ceil
import java.util.Locale
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.camera.view.PreviewView

private val Accent = Color(0xFFF87171)
private val Danger = Color(0xFFFF6B62)
private val TextPrimary = Color(0xFFF6F2EF)
private val TextMuted = Color(0xFFABA4AE)

@Composable
fun ReactionScreen(
    viewModel: ReactionViewModel,
    onDoneHome: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    LaunchedEffect(Unit) {
        viewModel.preparePlayer()
        viewModel.refreshMicStatus()
    }

    LaunchedEffect(previewViewRef) {
        val preview = previewViewRef ?: return@LaunchedEffect
        viewModel.bindCamera(lifecycleOwner, preview)
    }

    // Se travar em "preparando", tenta de novo sozinho apos 4s
    LaunchedEffect(state.cameraReady, previewViewRef) {
        if (!state.cameraReady && previewViewRef != null && !state.isExporting && !state.finished) {
            kotlinx.coroutines.delay(4_000)
            if (!viewModel.uiState.value.cameraReady) {
                viewModel.retryCamera(lifecycleOwner, previewViewRef)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Mantem a camera viva; esconde de verdade no modo video (Surface ignora alpha)
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    previewViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { preview ->
                // INVISIBLE (nao GONE): esconde o preview sem destruir a surface da CameraX
                preview.visibility = if (state.mode == CaptureMode.CAMERA) {
                    android.view.View.VISIBLE
                } else {
                    android.view.View.INVISIBLE
                }
                preview.alpha = if (state.mode == CaptureMode.CAMERA) 1f else 0f
            }
        )

        if (state.mode == CaptureMode.VIDEO) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setBackgroundColor(android.graphics.Color.BLACK)
                        player = viewModel.player()
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { playerView ->
                    val p = viewModel.player()
                    if (playerView.player != p) {
                        playerView.player = p
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeBadge(
                            text = if (state.mode == CaptureMode.CAMERA) "CÂMERA" else "VÍDEO",
                            recording = false
                        )
                        if (state.isRecording) {
                            RecordingIndicator(
                                paused = state.isPaused,
                                elapsedMs = state.elapsedMs
                            )
                        }
                    }
                    if (state.endingCountdownMs != null) {
                        Text(
                            text = "Final ${ceil((state.endingCountdownMs ?: 0) / 1000.0).toInt()}s",
                            color = Accent,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (state.mode == CaptureMode.CAMERA && state.zoomRatio > 1.05f) {
                        OutlinedButton(
                            onClick = { viewModel.resetZoom() },
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1fx", state.zoomRatio),
                                color = TextPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                MicBadge(
                    label = state.micLabel,
                    external = state.micExternal,
                    muted = state.micMuted,
                    onClick = { viewModel.toggleMicMute() }
                )

                if (state.mode == CaptureMode.CAMERA && !state.isExporting && !state.finished) {
                    Text(
                        text = "Use dois dedos para aproximar",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }
            }

            // Area central: pinch-to-zoom sem cobrir os botoes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(
                        if (state.mode == CaptureMode.CAMERA) {
                            Modifier.pointerInput(Unit) {
                                detectTransformGestures { _, _, zoom, _ ->
                                    viewModel.onPinchZoom(zoom)
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            )

            when {
                state.isExporting -> {
                    CenterCard {
                        CircularProgressIndicator(color = Accent)
                        Spacer(Modifier.height(16.dp))
                        Text(state.exportProgressMessage, color = TextPrimary, textAlign = TextAlign.Center)
                    }
                }

                state.finished -> {
                    CenterCard {
                        Text("Pronto!", color = Accent, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Vídeo salvo em Downloads/${AppConstants.APP_FOLDER}",
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(20.dp))
                        Button(
                            onClick = {
                                viewModel.resetForNewTake()
                                onDoneHome()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Accent,
                                contentColor = Color(0xFF0C0A0E)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Voltar ao início", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        state.errorMessage?.let {
                            Text(
                                text = it,
                                color = Danger,
                                modifier = Modifier.padding(bottom = 12.dp),
                                textAlign = TextAlign.Center
                            )
                        }

                        if (!state.isRecording && state.errorMessage == null) {
                            Text(
                                if (state.cameraReady) {
                                    "Toque em Gravar para começar pela câmera.\nDepois use Alternar para ir ao vídeo e voltar."
                                } else {
                                    "Preparando câmera..."
                                },
                                color = TextMuted,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(bottom = 16.dp)
                            )
                            if (!state.cameraReady) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.retryCamera(lifecycleOwner, previewViewRef)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Tentar de novo", color = TextPrimary)
                                }
                            }
                            Button(
                                onClick = { viewModel.startRecording() },
                                enabled = state.cameraReady,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Danger,
                                    contentColor = Color.White,
                                    disabledContainerColor = Danger.copy(alpha = 0.4f)
                                )
                            ) {
                                Text("Gravar", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        } else {
                            if (state.isPaused) {
                                Text(
                                    text = "Gravação pausada (pode Alternar mesmo assim)",
                                    color = Danger,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                            }
                            Button(
                                onClick = { viewModel.toggleMode() },
                                enabled = !state.isFinalizing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Accent,
                                    contentColor = Color(0xFF0C0A0E),
                                    disabledContainerColor = Accent.copy(alpha = 0.4f)
                                )
                            ) {
                                Icon(Icons.Default.Cameraswitch, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.mode == CaptureMode.CAMERA) {
                                        "Alternar para o vídeo"
                                    } else {
                                        "Alternar para a câmera"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { viewModel.toggleMicMute() },
                                enabled = !state.isFinalizing && state.mode == CaptureMode.CAMERA,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF2A262E),
                                    contentColor = TextPrimary,
                                    disabledContainerColor = Color(0xFF2A262E).copy(alpha = 0.4f)
                                )
                            ) {
                                Icon(
                                    imageVector = if (state.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = if (state.micMuted) Danger else TextPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.micMuted) "Ativar microfone" else "Mutar microfone",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = { viewModel.togglePause() },
                                enabled = !state.isFinalizing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF2A262E),
                                    contentColor = TextPrimary,
                                    disabledContainerColor = Color(0xFF2A262E).copy(alpha = 0.4f)
                                )
                            ) {
                                Icon(
                                    imageVector = if (state.isPaused) {
                                        Icons.Default.PlayArrow
                                    } else {
                                        Icons.Default.Pause
                                    },
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (state.isPaused) "Retomar" else "Pausar",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { viewModel.stopManually() },
                                enabled = !state.isFinalizing,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, tint = TextPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Finalizar agora", color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingIndicator(paused: Boolean, elapsedMs: Long) {
    val transition = rememberInfiniteTransition(label = "recBlink")
    val animatedAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "recAlpha"
    )
    val blinkAlpha = if (paused) 1f else animatedAlpha
    val timeText = formatElapsed(elapsedMs)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xCC1A0000))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(blinkAlpha)
                .clip(CircleShape)
                .background(Danger)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (paused) "PAUSADO" else "REC",
            color = Danger,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.alpha(blinkAlpha)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = timeText,
            color = TextPrimary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        )
    }
}

private fun formatElapsed(elapsedMs: Long): String {
    val totalSec = (elapsedMs / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

@Composable
private fun MicBadge(
    label: String,
    external: Boolean,
    muted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x99000000))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = when {
                muted -> Icons.Default.MicOff
                external -> Icons.Default.MicExternalOn
                else -> Icons.Default.Mic
            },
            contentDescription = null,
            tint = when {
                muted -> Danger
                external -> Accent
                else -> TextMuted
            },
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = when {
                muted -> Danger
                external -> Accent
                else -> TextMuted
            },
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ModeBadge(text: String, recording: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x99000000))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (recording) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Danger)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun CenterCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xF21D1A20))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = { content() }
    )
}
