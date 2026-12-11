package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.LiveSessionState
import com.example.data.model.OverlayStyle
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationRegion
import com.example.data.model.TranslatorSettings
import com.example.engine.ScreenTranslationCoordinator
import kotlin.math.abs

class OverlayHudController(
    private val context: Context,
    private val onTogglePause: () -> Unit,
    private val onForceScan: () -> Unit,
    private val onToggleStyle: () -> Unit,
    private val onStopService: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var translationView: TranslationCanvasView? = null
    private var pillView: LinearLayout? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var statusDotView: View? = null
    private var latencyTextView: TextView? = null
    private var pauseButton: ImageButton? = null

    private var isAttached = false

    fun attach() {
        if (isAttached || !Settings.canDrawOverlays(context)) return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // 1. Non-touchable full-screen translation overlay layer
        val canvasView = TranslationCanvasView(context)
        val canvasParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        // 2. Draggable floating control pill
        val pill = buildFloatingPill()
        val pParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(120)
        }

        try {
            windowManager.addView(canvasView, canvasParams)
            windowManager.addView(pill, pParams)
            translationView = canvasView
            pillView = pill
            pillParams = pParams
            isAttached = true
            updatePillExclusion()
        } catch (_: Exception) {
            detach()
        }
    }

    fun render(state: LiveSessionState, settings: TranslatorSettings) {
        if (!isAttached) {
            if (Settings.canDrawOverlays(context)) {
                attach()
            } else {
                return
            }
        }

        translationView?.updateData(state, settings)

        val dotBg = statusDotView?.background as? GradientDrawable
        val dotColor = when {
            state.isPaused -> Color.parseColor("#FBBF24")
            state.isTranslating -> Color.parseColor("#38BDF8")
            else -> Color.parseColor("#10E5B2")
        }
        dotBg?.setColor(dotColor)

        latencyTextView?.text = when {
            state.isPaused -> "موقوف"
            state.isTranslating -> "جاري..."
            state.lastLatencyMs > 0L -> "${state.lastLatencyMs}ms"
            else -> "AI جاهز"
        }

        pauseButton?.setImageResource(
            if (state.isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause
        )
    }

    fun detach() {
        isAttached = false
        ScreenTranslationCoordinator.updatePillExclusionRect(null)
        translationView?.let { runCatching { windowManager.removeView(it) } }
        pillView?.let { runCatching { windowManager.removeView(it) } }
        translationView = null
        pillView = null
        pillParams = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildFloatingPill(): LinearLayout {
        val cairo = ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(10), dp(8))
            elevation = dp(10).toFloat()
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(Color.argb(235, 13, 19, 32))
                setStroke(dp(1), Color.parseColor("#2E3D55"))
            }
        }

        val dot = View(context).apply {
            val size = dp(10)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#10E5B2"))
            }
        }
        statusDotView = dot

        val label = TextView(context).apply {
            text = "AI جاهز"
            setTextColor(Color.parseColor("#F1F5F9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = cairo
            setPadding(0, 0, dp(8), 0)
        }
        latencyTextView = label

        val scanBtn = createPillIconButton(android.R.drawable.ic_menu_rotate, "ترجمة فورية الآن") {
            onForceScan()
        }
        val pauseBtn = createPillIconButton(android.R.drawable.ic_media_pause, "إيقاف أو استئناف") {
            onTogglePause()
        }
        pauseButton = pauseBtn

        val styleBtn = createPillIconButton(android.R.drawable.ic_menu_agenda, "تبديل نمط العرض") {
            onToggleStyle()
        }
        val closeBtn = createPillIconButton(android.R.drawable.ic_menu_close_clear_cancel, "إغلاق المترجم") {
            onStopService()
        }

        container.addView(dot)
        container.addView(label)
        container.addView(scanBtn)
        container.addView(pauseBtn)
        container.addView(styleBtn)
        container.addView(closeBtn)

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var dragging = false

        container.setOnTouchListener { _, event ->
            val params = pillParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 6 || abs(dy) > 6) {
                        dragging = true
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { windowManager.updateViewLayout(container, params) }
                        updatePillExclusion()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> dragging
                else -> false
            }
        }

        return container
    }

    private fun createPillIconButton(
        iconRes: Int,
        description: String,
        onClick: () -> Unit
    ): ImageButton {
        return ImageButton(context).apply {
            val size = dp(34)
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginStart = dp(2)
            }
            setImageResource(iconRes)
            setColorFilter(Color.parseColor("#E2E8F0"))
            contentDescription = description
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(60, 56, 189, 248))
            }
            scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(6), dp(6), dp(6), dp(6))
            setOnClickListener { onClick() }
        }
    }

    private fun updatePillExclusion() {
        val params = pillParams ?: return
        val pill = pillView ?: return
        pill.post {
            val w = pill.width.coerceAtLeast(dp(220))
            val h = pill.height.coerceAtLeast(dp(48))
            ScreenTranslationCoordinator.updatePillExclusionRect(
                Rect(params.x - dp(8), params.y - dp(8), params.x + w + dp(8), params.y + h + dp(8))
            )
        }
    }

    private fun dp(value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private class TranslationCanvasView(context: Context) : View(context) {
        private var regions: List<TranslationRegion> = emptyList()
        private var visionText: String = ""
        private var settings: TranslatorSettings = TranslatorSettings()
        private var isPaused: Boolean = false
        private var captureWidth: Int = 1080
        private var captureHeight: Int = 2400

        private val cairoTypeface: Typeface =
            ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            typeface = cairoTypeface
        }
        private val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#10E5B2")
            typeface = cairoTypeface
            textSize = 12f * context.resources.displayMetrics.scaledDensity
        }

        fun updateData(state: LiveSessionState, newSettings: TranslatorSettings) {
            regions = state.activeRegions
            visionText = state.liveVisionText
            isPaused = state.isPaused
            captureWidth = state.captureWidth.coerceAtLeast(1)
            captureHeight = state.captureHeight.coerceAtLeast(1)
            settings = newSettings
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (isPaused) return

            val showDock = settings.overlayStyle == OverlayStyle.FLOATING_DOCK ||
                settings.engineMode == TranslationEngineMode.VISION_AI_DIRECT

            if (showDock) {
                drawFloatingDock(canvas)
            } else {
                drawInPlaceBadges(canvas)
            }
        }

        private fun drawInPlaceBadges(canvas: Canvas) {
            if (regions.isEmpty()) return
            val scaleX = width.toFloat() / captureWidth.toFloat()
            val scaleY = height.toFloat() / captureHeight.toFloat()
            val alpha = (settings.overlayOpacity * 255).toInt().coerceIn(110, 250)
            val density = context.resources.displayMetrics.density
            val pad = (6 * density).toInt()

            for (region in regions) {
                if (region.translatedText.isBlank()) continue
                val left = region.bounds.left * scaleX
                val top = region.bounds.top * scaleY
                val right = region.bounds.right * scaleX
                val bottom = region.bounds.bottom * scaleY

                val boxWidth = (right - left).coerceAtLeast(110f * density)
                val boxHeight = (bottom - top).coerceAtLeast(28f * density)

                val estSize = (boxHeight * 0.42f).coerceIn(11f * density, 18f * density)
                textPaint.textSize = estSize

                val textWidth = (boxWidth - pad * 2).toInt().coerceAtLeast(90)
                val layout = StaticLayout.Builder
                    .obtain(region.translatedText, 0, region.translatedText.length, textPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setIncludePad(false)
                    .build()

                val finalHeight = maxOf(boxHeight, layout.height + pad * 2f)
                val rectF = RectF(
                    left.coerceIn(4f, (width - boxWidth - 4f).coerceAtLeast(4f)),
                    top.coerceIn(4f, (height - finalHeight - 4f).coerceAtLeast(4f)),
                    (left + boxWidth).coerceAtMost(width - 4f),
                    (top + finalHeight).coerceAtMost(height - 4f)
                )

                bgPaint.color = Color.argb(alpha, 10, 16, 28)
                borderPaint.color = if (region.fromCache) {
                    Color.argb(210, 56, 189, 248)
                } else {
                    Color.argb(220, 16, 229, 178)
                }

                val radius = 10f * density
                canvas.drawRoundRect(rectF, radius, radius, bgPaint)
                canvas.drawRoundRect(rectF, radius, radius, borderPaint)

                canvas.save()
                canvas.translate(rectF.left + pad, rectF.top + pad)
                layout.draw(canvas)
                canvas.restore()
            }
        }

        private fun drawFloatingDock(canvas: Canvas) {
            val content = if (settings.engineMode == TranslationEngineMode.VISION_AI_DIRECT) {
                visionText
            } else {
                regions.filter { !it.isPending && it.translatedText != "..." }
                    .joinToString("\n") { "• ${it.translatedText}" }
            }
            if (content.isBlank()) return

            val density = context.resources.displayMetrics.density
            val margin = 16f * density
            val pad = (14 * density).toInt()
            val dockWidth = (width - margin * 2).toInt().coerceAtLeast(200)
            val textWidth = (dockWidth - pad * 2).coerceAtLeast(150)

            textPaint.textSize = 15f * context.resources.displayMetrics.scaledDensity
            val layout = StaticLayout.Builder
                .obtain(content, 0, content.length, textPaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(4f * density, 1.0f)
                .build()

            val headerHeight = (22f * density)
            val maxDockHeight = height * 0.42f
            val dockHeight = (layout.height + pad * 2 + headerHeight).coerceAtMost(maxDockHeight)
            val top = height - dockHeight - (72f * density)
            val rectF = RectF(margin, top, width - margin, top + dockHeight)

            val alpha = (settings.overlayOpacity * 255).toInt().coerceIn(140, 250)
            bgPaint.color = Color.argb(alpha, 10, 15, 26)
            borderPaint.color = Color.argb(225, 16, 229, 178)

            val radius = 18f * density
            canvas.drawRoundRect(rectF, radius, radius, bgPaint)
            canvas.drawRoundRect(rectF, radius, radius, borderPaint)

            val title = "ترجمان AI — بث مباشر"
            canvas.drawText(title, rectF.right - pad - headerPaint.measureText(title), rectF.top + pad + 12f * density, headerPaint)

            canvas.save()
            canvas.clipRect(rectF.left + pad, rectF.top + pad + headerHeight, rectF.right - pad, rectF.bottom - pad)
            canvas.translate(rectF.left + pad, rectF.top + pad + headerHeight)
            layout.draw(canvas)
            canvas.restore()
        }
    }
}
