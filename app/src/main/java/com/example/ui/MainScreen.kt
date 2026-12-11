package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ScreenShare
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ArabicStyle
import com.example.data.model.LiveSessionState
import com.example.data.model.OpenRouterModelOption
import com.example.data.model.OverlayStyle
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationLogEntry
import com.example.data.model.TranslatorSettings
import kotlin.math.roundToInt

enum class AppTab(
    val titleAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    LIVE("البث المباشر", Icons.Filled.ScreenShare, Icons.Outlined.ScreenShare, "tab_live"),
    LAB("ترجمة الصور والنص", Icons.Filled.Image, Icons.Outlined.Image, "tab_lab"),
    SETTINGS("النماذج والإعدادات", Icons.Filled.Tune, Icons.Outlined.Tune, "tab_settings")
}

@Composable
fun TurjumanMainScreen(
    sessionState: LiveSessionState,
    settings: TranslatorSettings,
    labState: LabUiState,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onTogglePause: () -> Unit,
    onForceScan: () -> Unit,
    onPickImage: () -> Unit,
    onQuickInputChange: (String) -> Unit,
    onTranslateQuickText: () -> Unit,
    onSpeakArabic: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectEngineMode: (TranslationEngineMode) -> Unit,
    onSelectOverlayStyle: (OverlayStyle) -> Unit,
    onSelectArabicStyle: (ArabicStyle) -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onScanIntervalChange: (Long) -> Unit,
    onOverlayOpacityChange: (Float) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onClearLogs: () -> Unit
) {
    var activeTab by remember { mutableStateOf(AppTab.LIVE) }

    if (activeTab != AppTab.LIVE) {
        BackHandler { activeTab = AppTab.LIVE }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        modifier = Modifier.navigationBarsPadding(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.titleAr
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.titleAr,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Spacer(Modifier.height(24.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                modifier = Modifier.testTag(tab.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.titleAr
                                    )
                                },
                                label = { Text(tab.titleAr) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)

                    when (activeTab) {
                        AppTab.LIVE -> LiveScreenTab(
                            modifier = contentModifier,
                            sessionState = sessionState,
                            settings = settings,
                            hasOverlayPermission = hasOverlayPermission,
                            hasNotificationPermission = hasNotificationPermission,
                            onRequestOverlayPermission = onRequestOverlayPermission,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onStartScreenShare = onStartScreenShare,
                            onStopScreenShare = onStopScreenShare,
                            onTogglePause = onTogglePause,
                            onForceScan = onForceScan,
                            onSelectEngineMode = onSelectEngineMode,
                            onSelectOverlayStyle = onSelectOverlayStyle,
                            onSpeakArabic = onSpeakArabic,
                            onClearLogs = onClearLogs,
                            onOpenModels = { activeTab = AppTab.SETTINGS }
                        )

                        AppTab.LAB -> InstantLabTab(
                            modifier = contentModifier,
                            labState = labState,
                            settings = settings,
                            onPickImage = onPickImage,
                            onQuickInputChange = onQuickInputChange,
                            onTranslateQuickText = onTranslateQuickText,
                            onSpeakArabic = onSpeakArabic
                        )

                        AppTab.SETTINGS -> SettingsTab(
                            modifier = contentModifier,
                            isApiKeyConfigured = sessionState.isApiKeyConfigured,
                            settings = settings,
                            onSelectModel = onSelectModel,
                            onSelectEngineMode = onSelectEngineMode,
                            onSelectOverlayStyle = onSelectOverlayStyle,
                            onSelectArabicStyle = onSelectArabicStyle,
                            onToggleAutoScan = onToggleAutoScan,
                            onScanIntervalChange = onScanIntervalChange,
                            onOverlayOpacityChange = onOverlayOpacityChange,
                            onToggleDarkTheme = onToggleDarkTheme,
                            onClearCache = onClearCache
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveScreenTab(
    modifier: Modifier = Modifier,
    sessionState: LiveSessionState,
    settings: TranslatorSettings,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onTogglePause: () -> Unit,
    onForceScan: () -> Unit,
    onSelectEngineMode: (TranslationEngineMode) -> Unit,
    onSelectOverlayStyle: (OverlayStyle) -> Unit,
    onSpeakArabic: (String) -> Unit,
    onClearLogs: () -> Unit,
    onOpenModels: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Banner Card
        item {
            HeroLiveCard(
                sessionState = sessionState,
                settings = settings,
                onStartScreenShare = onStartScreenShare,
                onStopScreenShare = onStopScreenShare,
                onTogglePause = onTogglePause,
                onForceScan = onForceScan,
                onOpenModels = onOpenModels
            )
        }

        // OpenRouter API Key Notice if missing
        if (!sessionState.isApiKeyConfigured) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "تنبيه المفتاح",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "مطلوب مفتاح OpenRouter API",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "أضف OPENROUTER_API_KEY في لوحة الأسرار (Secrets) في AI Studio لتفعيل الترجمة الفورية بالذكاء الاصطناعي.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }
        }

        // Error banner if any
        sessionState.errorMessage?.let { err ->
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = "خطأ",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // Permissions setup checklist (when needed)
        if (!hasOverlayPermission || !hasNotificationPermission) {
            item {
                PermissionsChecklistCard(
                    hasOverlayPermission = hasOverlayPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission
                )
            }
        }

        // Real-Time Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Bolt,
                    value = if (sessionState.lastLatencyMs > 0) "${sessionState.lastLatencyMs}ms" else "--",
                    label = "سرعة الاستجابة",
                    accent = MaterialTheme.colorScheme.primary
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Cached,
                    value = "${sessionState.cacheHits}",
                    label = "ترجمة 0ms",
                    accent = MaterialTheme.colorScheme.secondary
                )
                MetricTile(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.AutoAwesome,
                    value = "${sessionState.aiTranslations}",
                    label = "بث OpenRouter",
                    accent = MaterialTheme.colorScheme.tertiary
                )
            }
        }

        // Quick Engine & Overlay Selectors
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "محرك الترجمة وطريقة العرض",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TranslationEngineMode.entries.forEach { mode ->
                            val selected = settings.engineMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectEngineMode(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("engine_${mode.name.lowercase()}"),
                                label = {
                                    Text(
                                        text = if (mode == TranslationEngineMode.HYBRID_OCR_STREAM) {
                                            "هجين فوري"
                                        } else {
                                            "رؤية AI شاملة"
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }

                    Text(
                        text = settings.engineMode.subtitleAr,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OverlayStyle.entries.forEach { style ->
                            val selected = settings.overlayStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectOverlayStyle(style) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("overlay_${style.name.lowercase()}"),
                                label = {
                                    Text(
                                        text = style.titleAr,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Live Vision or Regions Feed Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "سجل الترجمة المباشرة",
                    style = MaterialTheme.typography.titleLarge
                )
                if (sessionState.recentLogs.isNotEmpty()) {
                    IconButton(
                        onClick = onClearLogs,
                        modifier = Modifier.testTag("clear_logs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "مسح السجل",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (sessionState.recentLogs.isEmpty() && sessionState.liveVisionText.isBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "ستظهر هنا النصوص المترجمة فورياً",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "اضغط «بدء مشاركة الشاشة» ثم انتقل لأي تطبيق أو لعبة أو موقع أجنبي.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            if (sessionState.liveVisionText.isNotBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "بث الرؤية الذكية الحالي",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = sessionState.liveVisionText,
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            items(sessionState.recentLogs, key = { it.id }) { entry ->
                TranslationLogCard(
                    entry = entry,
                    onCopy = { copyToClipboard(context, entry.arabicText) },
                    onSpeak = { onSpeakArabic(entry.arabicText) }
                )
            }
        }
    }
}

@Composable
private fun HeroLiveCard(
    sessionState: LiveSessionState,
    settings: TranslatorSettings,
    onStartScreenShare: () -> Unit,
    onStopScreenShare: () -> Unit,
    onTogglePause: () -> Unit,
    onForceScan: () -> Unit,
    onOpenModels: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            !sessionState.isRunning -> MaterialTheme.colorScheme.onSurfaceVariant
            sessionState.isPaused -> MaterialTheme.colorScheme.tertiary
            sessionState.isTranslating -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.primary
        },
        label = "status_color"
    )

    ElevatedCard(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_hero_banner),
                contentDescription = "خلفية ترجمان AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(MaterialTheme.shapes.extraLarge)
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC090D16),
                                Color(0xEE0D1422),
                                Color(0xFA0F172A)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .scale(if (sessionState.isRunning && !sessionState.isPaused) pulseScale else 1f)
                                .background(statusColor, CircleShape)
                        )
                        Text(
                            text = "ترجمان AI",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                    }

                    Surface(
                        onClick = onOpenModels,
                        shape = RoundedCornerShape(50),
                        color = Color(0x3310E5B2),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("hero_model_chip")
                    ) {
                        Text(
                            text = settings.modelId.substringAfter('/'),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = sessionState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFD1DCEB)
                )

                AnimatedVisibility(visible = sessionState.isTranslating) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.15f)
                    )
                }

                if (!sessionState.isRunning) {
                    Button(
                        onClick = onStartScreenShare,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_screen_share_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenShare,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "بدء مشاركة وترجمة الشاشة",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onTogglePause,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pause_resume_button")
                        ) {
                            Icon(
                                imageVector = if (sessionState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (sessionState.isPaused) "استئناف" else "إيقاف مؤقت")
                        }

                        FilledTonalButton(
                            onClick = onForceScan,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("force_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "ترجمة فورية الآن"
                            )
                        }

                        Button(
                            onClick = onStopScreenShare,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_screen_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.StopScreenShare,
                                contentDescription = "إيقاف البث"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsChecklistCard(
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "أذونات العرض المباشر فوق التطبيقات",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            if (!hasOverlayPermission) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "الظهور فوق التطبيقات الأخرى",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onRequestOverlayPermission,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grant_overlay_button")
                    ) {
                        Text("تفعيل")
                    }
                }
            }
            if (!hasNotificationPermission) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "إشعار التحكم السريع أثناء البث",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("grant_notifications_button")
                    ) {
                        Text("سماح")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    value: String,
    label: String,
    accent: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TranslationLogCard(
    entry: TranslationLogEntry,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.latencyMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row {
                    IconButton(
                        onClick = onSpeak,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "نطق الترجمة",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "نسخ الترجمة",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = entry.arabicText,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = entry.sourceText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InstantLabTab(
    modifier: Modifier = Modifier,
    labState: LabUiState,
    settings: TranslatorSettings,
    onPickImage: () -> Unit,
    onQuickInputChange: (String) -> Unit,
    onTranslateQuickText: () -> Unit,
    onSpeakArabic: (String) -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "مختبر الترجمة الفورية",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "جرّب ترجمة أي لقطة شاشة أو نص فوري عبر ${settings.modelId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Photo / Screenshot Picker Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ترجمة لقطة شاشة أو صورة",
                            style = MaterialTheme.typography.titleMedium
                        )
                        FilledTonalButton(
                            onClick = onPickImage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("pick_image_button")
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("اختر صورة")
                        }
                    }

                    AnimatedVisibility(visible = labState.isImageTranslating) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    labState.imageError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (labState.selectedImageUri != null) {
                        val aspect = (labState.selectedImageWidth.toFloat() /
                            labState.selectedImageHeight.coerceAtLeast(1).toFloat())
                            .coerceIn(0.45f, 2.0f)

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            AsyncImage(
                                model = labState.selectedImageUri,
                                contentDescription = "الصورة المختارة للترجمة",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )

                            val pxWidth = constraints.maxWidth.toFloat()
                            val pxHeight = constraints.maxHeight.toFloat()
                            val scaleX = pxWidth / labState.selectedImageWidth.coerceAtLeast(1)
                            val scaleY = pxHeight / labState.selectedImageHeight.coerceAtLeast(1)

                            labState.imageRegions.forEach { region ->
                                val x = (region.bounds.left * scaleX).roundToInt()
                                val y = (region.bounds.top * scaleY).roundToInt()
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(x.coerceAtLeast(0), y.coerceAtLeast(0)) }
                                        .background(
                                            Color(0xD90A101C),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = region.translatedText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (labState.imageVisionText.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = labState.imageVisionText,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else if (labState.imageRegions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            labState.imageRegions.forEach { reg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .clickable { copyToClipboard(context, reg.translatedText) }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = reg.translatedText,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = reg.originalText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "نسخ",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Text Streaming Translator
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "اختبار البث الفوري للنصوص",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = labState.quickInputText,
                        onValueChange = onQuickInputChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_text_input"),
                        label = { Text("أدخل أو الصق أي نص أجنبي") },
                        minLines = 3,
                        maxLines = 5,
                        trailingIcon = {
                            if (labState.quickInputText.isNotEmpty()) {
                                IconButton(onClick = { onQuickInputChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "مسح")
                                }
                            }
                        }
                    )

                    Button(
                        onClick = onTranslateQuickText,
                        enabled = labState.quickInputText.isNotBlank() && !labState.isQuickTranslating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("quick_translate_button")
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("ترجم فوراً عبر OpenRouter")
                    }

                    labState.quickError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (labState.quickOutputText.isNotBlank() || labState.isQuickTranslating) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (labState.quickLatencyMs > 0) {
                                            "أول كلمة خلال ${labState.quickLatencyMs}ms"
                                        } else {
                                            "جاري البث..."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Row {
                                        IconButton(
                                            onClick = { onSpeakArabic(labState.quickOutputText) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.VolumeUp,
                                                contentDescription = "نطق",
                                                tint = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                        IconButton(
                                            onClick = { copyToClipboard(context, labState.quickOutputText) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.ContentCopy,
                                                contentDescription = "نسخ",
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = labState.quickOutputText,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTab(
    modifier: Modifier = Modifier,
    isApiKeyConfigured: Boolean,
    settings: TranslatorSettings,
    onSelectModel: (String) -> Unit,
    onSelectEngineMode: (TranslationEngineMode) -> Unit,
    onSelectOverlayStyle: (OverlayStyle) -> Unit,
    onSelectArabicStyle: (ArabicStyle) -> Unit,
    onToggleAutoScan: (Boolean) -> Unit,
    onScanIntervalChange: (Long) -> Unit,
    onOverlayOpacityChange: (Float) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onClearCache: () -> Unit
) {
    var customModelInput by remember(settings.modelId) { mutableStateOf(settings.modelId) }
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "النماذج والأداء",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "اختر نموذج OpenRouter الأسرع والأكثر دقة للترجمة المباشرة",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Connection Status Card (Secrets-based, no API key input field)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (isApiKeyConfigured) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isApiKeyConfigured) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = if (isApiKeyConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                    )
                    Column {
                        Text(
                            text = if (isApiKeyConfigured) {
                                "اتصال OpenRouter مفعّل وآمن"
                            } else {
                                "بانتظار OPENROUTER_API_KEY في Secrets"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "يتم حقن المفتاح تلقائياً عبر BuildConfig من لوحة الأسرار في AI Studio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Curated OpenRouter Models
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "نماذج OpenRouter السريعة",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OpenRouterModelOption.PRESETS.forEach { preset ->
                        val selected = settings.modelId == preset.id
                        Surface(
                            onClick = { onSelectModel(preset.id) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("model_${preset.id.replace('/', '_')}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.displayName,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = preset.id,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                ) {
                                    Text(
                                        text = preset.badgeAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    Text(
                        text = "أو أدخل معرّف نموذج مخصص من OpenRouter",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customModelInput,
                            onValueChange = { customModelInput = it },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_model_input"),
                            singleLine = true,
                            label = { Text("معرّف النموذج") }
                        )
                        FilledTonalButton(
                            onClick = {
                                if (customModelInput.isNotBlank()) {
                                    onSelectModel(customModelInput)
                                    Toast.makeText(context, "تم تفعيل النموذج", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("save_custom_model_button")
                        ) {
                            Text("تطبيق")
                        }
                    }
                }
            }
        }

        // Arabic Style & Timing Controls
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "أسلوب الصياغة العربية",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArabicStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.arabicStyle == style,
                                onClick = { onSelectArabicStyle(style) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize(),
                                label = { Text(style.titleAr) }
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ترجمة تلقائية عند تغير الشاشة", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "يتجاهل الشاشات الثابتة لتقليل استهلاك البيانات",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.autoScanEnabled,
                            onCheckedChange = onToggleAutoScan,
                            modifier = Modifier.testTag("auto_scan_switch")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("تردد التقاط الشاشة", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${settings.scanIntervalMs} ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.scanIntervalMs.toFloat(),
                            onValueChange = { onScanIntervalChange(it.toLong()) },
                            valueRange = 350f..2000f
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("عتامة خلفية الترجمة العائمة", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${(settings.overlayOpacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.overlayOpacity,
                            onValueChange = onOverlayOpacityChange,
                            valueRange = 0.45f..0.98f
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("الوضع الليلي الداكن", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = settings.darkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("dark_theme_switch")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            onClearCache()
                            Toast.makeText(context, "تم مسح الذاكرة الفورية", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("مسح ذاكرة الترجمات المخزنة")
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Turjuman Translation", text))
    Toast.makeText(context, "تم نسخ الترجمة العربية", Toast.LENGTH_SHORT).show()
}
