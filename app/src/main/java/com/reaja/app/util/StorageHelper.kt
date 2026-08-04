package com.reaja.app.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.reaja.app.AppConstants
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StorageHelper {

    fun createCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "reaction_session")
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.deleteRecursively() }
        }
        dir.mkdirs()
        return dir
    }

    fun newCameraSegmentFile(sessionDir: File): File {
        return File(sessionDir, "cam_${System.currentTimeMillis()}.mp4")
    }

    fun newExportTempFile(sessionDir: File): File {
        return File(sessionDir, "export_${System.currentTimeMillis()}.mp4")
    }

    fun saveToDownloads(context: Context, sourceFile: File): Uri? {
        val name = "reaja_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.mp4"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + AppConstants.APP_FOLDER
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val uri = resolver.insert(collection, values) ?: return null

            resolver.openOutputStream(uri)?.use { output ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(output)
                }
            }

            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        }

        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val folder = File(downloads, AppConstants.APP_FOLDER)
        if (!folder.exists()) folder.mkdirs()
        val dest = File(folder, name)
        sourceFile.copyTo(dest, overwrite = true)
        return Uri.fromFile(dest)
    }
}
