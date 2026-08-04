package com.reaja.app.recording

import android.net.Uri
import java.io.File

sealed class ReactionSegment {
    data class CameraClip(val file: File) : ReactionSegment()
    data class SourceClip(val startMs: Long, val endMs: Long) : ReactionSegment()
}

enum class CaptureMode {
    CAMERA,
    VIDEO
}

enum class CameraFacing {
    FRONT,
    BACK
}

data class ReactionSessionConfig(
    val sourceVideoUri: Uri,
    val cameraFacing: CameraFacing
)
