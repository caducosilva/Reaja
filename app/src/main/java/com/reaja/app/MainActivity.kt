package com.reaja.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import com.reaja.app.ui.TipografiaReaja
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.reaja.app.recording.CameraFacing
import com.reaja.app.recording.ReactionSessionConfig
import com.reaja.app.recording.ReactionViewModel
import com.reaja.app.ui.CameraPickScreen
import com.reaja.app.ui.DonateScreen
import com.reaja.app.ui.HomeScreen
import com.reaja.app.ui.ReactionScreen
import com.reaja.app.ui.UpdateDialog
import com.reaja.app.update.ApkInstaller
import com.reaja.app.update.AppRelease
import com.reaja.app.update.UpdateChecker
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val reactionViewModel: ReactionViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ReactionViewModel(application) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // O app é sempre escuro, então os ícones do sistema ficam sempre claros.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFF87171),
                    background = Color(0xFF121014),
                    surface = Color(0xFF1D1A20)
                ),
                typography = TipografiaReaja
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ReajaApp(
                        reactionViewModel = reactionViewModel,
                        launchIntent = intent,
                        hasPermission = { permission ->
                            ContextCompat.checkSelfPermission(this, permission) ==
                                PackageManager.PERMISSION_GRANTED
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
private fun ReajaApp(
    reactionViewModel: ReactionViewModel,
    launchIntent: Intent?,
    hasPermission: (String) -> Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var importingVideo by remember { mutableStateOf(false) }

    var updateRelease by remember { mutableStateOf<AppRelease?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var updateError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result.values.all { it }
        if (granted) {
            pendingAction?.invoke()
        } else {
            Toast.makeText(
                context,
                "Preciso de câmera, microfone e acesso a vídeos.",
                Toast.LENGTH_LONG
            ).show()
        }
        pendingAction = null
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* opcional */ }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val release = updateRelease ?: return@rememberLauncherForActivityResult
        if (ApkInstaller.canRequestPackageInstalls(context)) {
            scope.launch { downloadAndInstall(context, release, { downloading = it }, { downloadProgress = it }, { updateError = it }) }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
        }
        importingVideo = true
        scope.launch {
            try {
                val localUri = com.reaja.app.util.VideoImportHelper.importToCache(context, uri)
                pendingVideoUri = localUri
                navController.navigate("camera_pick")
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.message ?: "Falha ao importar o vídeo",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                importingVideo = false
            }
        }
    }

    fun requiredPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list += Manifest.permission.READ_MEDIA_VIDEO
        } else {
            list += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return list.toTypedArray()
    }

    fun withPermissions(action: () -> Unit) {
        val missing = requiredPermissions().filterNot(hasPermission)
        if (missing.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    fun presentUpdate(release: AppRelease) {
        updateRelease = release
        updateError = null
        showUpdateDialog = true
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasPermission(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val fromNotification = launchIntent?.getBooleanExtra(UpdateChecker.EXTRA_UPDATE_AVAILABLE, false) == true
        if (fromNotification) {
            val apkUrl = launchIntent?.getStringExtra(UpdateChecker.EXTRA_APK_URL)
            val versionName = launchIntent?.getStringExtra(UpdateChecker.EXTRA_VERSION_NAME) ?: ""
            val notes = launchIntent?.getStringExtra(UpdateChecker.EXTRA_RELEASE_NOTES).orEmpty()
            val htmlUrl = launchIntent?.getStringExtra(UpdateChecker.EXTRA_HTML_URL).orEmpty()
            if (!apkUrl.isNullOrBlank()) {
                presentUpdate(
                    AppRelease(
                        tagName = versionName,
                        versionCode = UpdateChecker.parseVersionCode(versionName) ?: 0,
                        versionName = versionName,
                        body = notes,
                        apkDownloadUrl = apkUrl,
                        htmlUrl = htmlUrl
                    )
                )
            }
        }

        val release = UpdateChecker.checkForUpdate(context) ?: return@LaunchedEffect
        if (UpdateChecker.isNewer(release)) {
            UpdateChecker.notifyUpdateAvailable(context, release)
            if (!showUpdateDialog) {
                presentUpdate(release)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(navController = navController, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    onPickVideo = {
                        withPermissions {
                            videoPicker.launch(arrayOf("video/*"))
                        }
                    },
                    onDonate = { navController.navigate("donate") }
                )
            }

            composable("donate") {
                DonateScreen(
                    pixKey = AppConstants.PIX_KEY,
                    onCopied = {
                        Toast.makeText(context, "Chave Pix copiada", Toast.LENGTH_SHORT).show()
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable("camera_pick") {
                CameraPickScreen(
                    onFront = {
                        val uri = pendingVideoUri ?: return@CameraPickScreen
                        reactionViewModel.resetForNewTake()
                        reactionViewModel.configure(
                            ReactionSessionConfig(uri, CameraFacing.FRONT)
                        )
                        navController.navigate("reaction") {
                            popUpTo("home")
                        }
                    },
                    onBack = {
                        val uri = pendingVideoUri ?: return@CameraPickScreen
                        reactionViewModel.resetForNewTake()
                        reactionViewModel.configure(
                            ReactionSessionConfig(uri, CameraFacing.BACK)
                        )
                        navController.navigate("reaction") {
                            popUpTo("home")
                        }
                    },
                    onBackNav = { navController.popBackStack() }
                )
            }

            composable("reaction") {
                ReactionScreen(
                    viewModel = reactionViewModel,
                    onDoneHome = {
                        navController.navigate("home") {
                            popUpTo("home") { inclusive = true }
                        }
                    }
                )
            }
        }

        if (importingVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE6121014)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFFF87171))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Importando vídeo...",
                        color = Color(0xFFF6F2EF),
                        fontSize = 16.sp
                    )
                }
            }
        }

        if (showUpdateDialog && updateRelease != null) {
            val release = updateRelease!!
            UpdateDialog(
                versionName = release.versionName,
                notes = release.body,
                downloading = downloading,
                progress = downloadProgress,
                errorMessage = updateError,
                onUpdate = {
                    if (!ApkInstaller.canRequestPackageInstalls(context) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ) {
                        Toast.makeText(
                            context,
                            "Permita instalar apps deste app e volte.",
                            Toast.LENGTH_LONG
                        ).show()
                        installPermissionLauncher.launch(
                            Intent(
                                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } else {
                        scope.launch {
                            downloadAndInstall(
                                context,
                                release,
                                { downloading = it },
                                { downloadProgress = it },
                                { updateError = it }
                            )
                        }
                    }
                },
                onDismiss = { showUpdateDialog = false }
            )
        }
    }
}

private suspend fun downloadAndInstall(
    context: android.content.Context,
    release: AppRelease,
    setDownloading: (Boolean) -> Unit,
    setProgress: (Int) -> Unit,
    setError: (String?) -> Unit
) {
    setDownloading(true)
    setError(null)
    setProgress(0)
    try {
        val file = ApkInstaller.downloadApk(context, release.apkDownloadUrl) { setProgress(it) }
        ApkInstaller.installApk(context, file)
    } catch (e: Exception) {
        setError(e.message ?: "Falha ao baixar atualização")
    } finally {
        setDownloading(false)
    }
}
