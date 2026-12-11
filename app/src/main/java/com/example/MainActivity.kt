package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.ScreenTranslatorService
import com.example.ui.TranslatorViewModel
import com.example.ui.TurjumanMainScreen
import com.example.ui.theme.TurjumanTheme

class MainActivity : ComponentActivity() {

    private val viewModel: TranslatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current

            val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val labState by viewModel.labState.collectAsStateWithLifecycle()

            var hasOverlayPermission by remember {
                mutableStateOf(Settings.canDrawOverlays(context))
            }
            var hasNotificationPermission by remember {
                mutableStateOf(checkNotificationPermission(context))
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasOverlayPermission = Settings.canDrawOverlays(context)
                        hasNotificationPermission = checkNotificationPermission(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                hasNotificationPermission = granted || checkNotificationPermission(context)
            }

            val overlaySettingsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
            }

            val screenCaptureLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    ScreenTranslatorService.start(context, result.resultCode, result.data!!)
                }
            }

            val photoPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    viewModel.translatePickedImage(uri)
                }
            }

            fun openOverlayPermissionSettings() {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
                overlaySettingsLauncher.launch(intent)
            }

            fun launchScreenShare() {
                if (!Settings.canDrawOverlays(context)) {
                    openOverlayPermissionSettings()
                    return
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !checkNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                val mpManager =
                    context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                screenCaptureLauncher.launch(mpManager.createScreenCaptureIntent())
            }

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TurjumanTheme(darkTheme = settings.darkTheme) {
                    TurjumanMainScreen(
                        sessionState = sessionState,
                        settings = settings,
                        labState = labState,
                        hasOverlayPermission = hasOverlayPermission,
                        hasNotificationPermission = hasNotificationPermission,
                        onRequestOverlayPermission = ::openOverlayPermissionSettings,
                        onRequestNotificationPermission = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            }
                        },
                        onStartScreenShare = ::launchScreenShare,
                        onStopScreenShare = { ScreenTranslatorService.stop(context) },
                        onTogglePause = { ScreenTranslatorService.togglePause(context) },
                        onForceScan = { ScreenTranslatorService.scanNow(context) },
                        onPickImage = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onQuickInputChange = viewModel::updateQuickInput,
                        onTranslateQuickText = viewModel::translateQuickText,
                        onSpeakArabic = viewModel::speakArabic,
                        onSelectModel = viewModel::updateModelId,
                        onSelectEngineMode = viewModel::updateEngineMode,
                        onSelectOverlayStyle = viewModel::updateOverlayStyle,
                        onSelectArabicStyle = viewModel::updateArabicStyle,
                        onToggleAutoScan = viewModel::updateAutoScanEnabled,
                        onScanIntervalChange = viewModel::updateScanIntervalMs,
                        onOverlayOpacityChange = viewModel::updateOverlayOpacity,
                        onToggleDarkTheme = viewModel::updateDarkTheme,
                        onClearCache = viewModel::clearCache,
                        onClearLogs = viewModel::clearLogs
                    )
                }
            }
        }
    }

    private fun checkNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
