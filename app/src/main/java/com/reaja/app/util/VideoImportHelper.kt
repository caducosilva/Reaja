package com.reaja.app.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object VideoImportHelper {

    /**
     * Copia o video escolhido para cache local.
     * Evita Asset load error / perda de permissao com content:// no ExoPlayer e Transformer.
     */
    suspend fun importToCache(context: Context, sourceUri: Uri): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "source_videos")
        if (!dir.exists()) dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }

        val out = File(dir, "source_${System.currentTimeMillis()}.mp4")
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: error("Nao foi possivel abrir o video selecionado.")

        input.use { inp ->
            out.outputStream().use { outStream ->
                inp.copyTo(outStream)
            }
        }

        if (!out.exists() || out.length() < 1024L) {
            error("Falha ao importar o video (arquivo invalido ou muito pequeno).")
        }

        Uri.fromFile(out)
    }

    fun clearCache(context: Context) {
        File(context.cacheDir, "source_videos").listFiles()?.forEach { it.delete() }
    }
}
