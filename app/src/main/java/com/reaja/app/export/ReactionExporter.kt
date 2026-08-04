package com.reaja.app.export

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.reaja.app.AppConstants
import com.reaja.app.recording.ReactionSegment
import com.reaja.app.util.StorageHelper
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@OptIn(UnstableApi::class)
class ReactionExporter(private val context: Context) {

    suspend fun export(
        sourceVideoUri: Uri,
        segments: List<ReactionSegment>,
        sessionDir: File
    ): Uri {
        val valid = segments.mapNotNull { segment ->
            when (segment) {
                is ReactionSegment.CameraClip -> {
                    if (segment.file.exists() && segment.file.length() > 0) segment else null
                }
                is ReactionSegment.SourceClip -> {
                    val duration = segment.endMs - segment.startMs
                    if (duration >= AppConstants.MIN_SEGMENT_MS) segment else null
                }
            }
        }

        require(valid.isNotEmpty()) { "Nenhum segmento válido para exportar." }

        // Tudo preenche o quadro 9:16 (corta laterais/topo se precisar).
        // Evita o efeito de "video la no fundo" com barras enormes.
        val fillPresentation = Presentation.createForWidthAndHeight(
            AppConstants.EXPORT_WIDTH,
            AppConstants.EXPORT_HEIGHT,
            Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
        )

        val editedItems = valid.map { segment ->
            when (segment) {
                is ReactionSegment.CameraClip -> {
                    val item = MediaItem.fromUri(Uri.fromFile(segment.file))
                    EditedMediaItem.Builder(item)
                        .setEffects(Effects(emptyList(), listOf(fillPresentation)))
                        .build()
                }
                is ReactionSegment.SourceClip -> {
                    val item = MediaItem.Builder()
                        .setUri(sourceVideoUri)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(segment.startMs)
                                .setEndPositionMs(segment.endMs)
                                .build()
                        )
                        .build()
                    EditedMediaItem.Builder(item)
                        .setEffects(Effects(emptyList(), listOf(fillPresentation)))
                        .build()
                }
            }
        }

        val composition = Composition.Builder(
            EditedMediaItemSequence.Builder(editedItems).build()
        ).build()

        val tempOut = StorageHelper.newExportTempFile(sessionDir)
        if (tempOut.exists()) tempOut.delete()

        runTransformer(composition, tempOut.absolutePath)

        val saved = StorageHelper.saveToDownloads(context, tempOut)
            ?: throw IllegalStateException("Falha ao salvar em Downloads/${AppConstants.APP_FOLDER}")

        return saved
    }

    private suspend fun runTransformer(composition: Composition, outputPath: String) {
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (!cont.isActive) return
                        val detail = exportException.message ?: exportException.errorCodeName
                        cont.resumeWithException(
                            IllegalStateException("Asset load / export: $detail", exportException)
                        )
                    }
                })
                .build()

            cont.invokeOnCancellation {
                transformer.cancel()
            }

            transformer.start(composition, outputPath)
        }
    }
}
