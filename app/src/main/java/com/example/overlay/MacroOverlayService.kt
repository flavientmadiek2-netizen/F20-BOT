package com.example.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import com.example.MainActivity
import com.example.R
import com.example.data.BotRunStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class MacroOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var windowManager: WindowManager? = null
    private var rootView: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private lateinit var badgeView: TextView
    private lateinit var conditionPill: TextView
    private lateinit var statsView: TextView
    private lateinit var lastValidatedView: TextView
    private lateinit var delayChip: TextView
    private lateinit var sparklineView: OverlaySparklineView
    private lateinit var tickerView: TextView
    private lateinit var toggleBtn: TextView
    private lateinit var miniToggleBtn: TextView
    private lateinit var stopBtn: TextView
    private lateinit var backBtn: TextView
    private lateinit var captureBtn: TextView
    private lateinit var splitBtn: TextView
    private lateinit var openAppBtn: TextView
    private lateinit var minBtn: TextView
    private lateinit var expandedBody: LinearLayout

    companion object {
        private const val CHANNEL_ID = "f20_overlay_channel"
        private const val NOTIFICATION_ID = 4201
        const val ACTION_START_OVERLAY = "com.example.overlay.START"
        const val ACTION_STOP_OVERLAY = "com.example.overlay.STOP"

        fun start(context: Context) {
            val intent = Intent(context, MacroOverlayService::class.java).apply {
                action = ACTION_START_OVERLAY
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, MacroOverlayService::class.java).apply {
                action = ACTION_STOP_OVERLAY
            }
            runCatching { context.startService(intent) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForegroundCompat()

        if (!Settings.canDrawOverlays(this)) {
            OverlayBotEngine.setOverlayVisible(false)
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        createOverlayWindow()
        OverlayBotEngine.setOverlayVisible(true)

        stateJob = serviceScope.launch {
            OverlayBotEngine.state.collect { state ->
                renderState(state)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_OVERLAY) {
            OverlayBotEngine.requestStop()
            OverlayBotEngine.setOverlayVisible(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        stateJob?.cancel()
        serviceScope.cancel()
        rootView?.let { view ->
            runCatching { windowManager?.removeView(view) }
        }
        rootView = null
        OverlayBotEngine.setOverlayVisible(false)
    }

    private fun startForegroundCompat() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MacroOverlayService::class.java).apply { action = ACTION_STOP_OVERLAY },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("F20 BOT • Superposition active")
            .setContentText("Prêt sur Chrome (TurboAbonnes / pr.social • 60 tâches/h)")
            .setSmallIcon(R.drawable.ic_notification_audio)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Fermer", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "F20 BOT Superposition",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Contrôle flottant F20 BOT au-dessus de Chrome, TikTok et Instagram"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun roundedBg(fillColor: Int, strokeColor: Int? = null, radiusDp: Int = 12): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(fillColor)
            if (strokeColor != null) {
                setStroke(dp(1), strokeColor)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOverlayWindow() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            dp(326),
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(10)
            y = dp(76)
        }
        layoutParams = params

        val touchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false

        val container = object : LinearLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = params.x
                        initialY = params.y
                        touchX = ev.rawX
                        touchY = ev.rawY
                        isDragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = kotlin.math.abs(ev.rawX - touchX)
                        val dy = kotlin.math.abs(ev.rawY - touchY)
                        if (dx > touchSlop || dy > touchSlop) {
                            isDragging = true
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isDragging = false
                    }
                }
                return super.onInterceptTouchEvent(ev)
            }

            override fun onTouchEvent(ev: MotionEvent): Boolean {
                val lp = this@MacroOverlayService.layoutParams ?: return super.onTouchEvent(ev)
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        initialX = lp.x
                        initialY = lp.y
                        touchX = ev.rawX
                        touchY = ev.rawY
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val maxX = (resources.displayMetrics.widthPixels - width).coerceAtLeast(0)
                        val maxY = (resources.displayMetrics.heightPixels - height).coerceAtLeast(0)
                        lp.x = (initialX + (ev.rawX - touchX).toInt()).coerceIn(0, maxX)
                        lp.y = (initialY + (ev.rawY - touchY).toInt()).coerceIn(0, maxY)
                        runCatching { windowManager?.updateViewLayout(this, lp) }
                        return true
                    }
                }
                return super.onTouchEvent(ev)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBg(Color.parseColor("#CCFFFFFF"), Color.parseColor("#D9D0F5"), 14)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            elevation = dp(10).toFloat()
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val interBoldTypeface = runCatching {
            ResourcesCompat.getFont(this, R.font.inter_700)
        }.getOrNull() ?: Typeface.DEFAULT_BOLD

        val titleView = TextView(this).apply {
            text = "⋮⋮ ⚡ F20 BOT"
            textSize = 11.5f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E1B4B"))
        }

        badgeView = TextView(this).apply {
            text = "PRÊT"
            textSize = 9f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setPadding(dp(6), dp(2), dp(6), dp(2))
            background = roundedBg(Color.parseColor("#F1F5F9"), null, 6)
            setTextColor(Color.parseColor("#475569"))
        }

        conditionPill = TextView(this).apply {
            text = "TikTok • 0/60"
            textSize = 9f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setPadding(dp(5), dp(2), dp(5), dp(2))
            background = roundedBg(Color.parseColor("#F3EEFF"), null, 6)
            setTextColor(Color.parseColor("#5B21B6"))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }

        miniToggleBtn = TextView(this).apply {
            text = "▶"
            textSize = 11.5f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#7C3AED"), null, 6)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            visibility = View.GONE
            setOnClickListener {
                when (OverlayBotEngine.state.value.runStatus) {
                    BotRunStatus.ACTIVE -> OverlayBotEngine.requestPause()
                    BotRunStatus.PAUSED, BotRunStatus.STOPPED -> OverlayBotEngine.requestStart()
                }
            }
        }

        minBtn = TextView(this).apply {
            text = "□"
            textSize = 13f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#5B5576"))
            setPadding(dp(6), dp(2), dp(6), dp(2))
            setOnClickListener { OverlayBotEngine.toggleMinimized() }
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 12f
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#991B1B"))
            setPadding(dp(6), dp(2), dp(4), dp(2))
            setOnClickListener {
                OverlayBotEngine.requestStop()
                OverlayBotEngine.setOverlayVisible(false)
                stopSelf()
            }
        }

        headerRow.addView(titleView)
        headerRow.addView(gapView(5))
        headerRow.addView(badgeView)
        headerRow.addView(gapView(5))
        headerRow.addView(conditionPill)
        headerRow.addView(spacer)
        headerRow.addView(miniToggleBtn)
        headerRow.addView(gapView(3))
        headerRow.addView(minBtn)
        headerRow.addView(closeBtn)

        expandedBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val telemetryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }

        statsView = TextView(this).apply {
            text = "Faites: 0  •  Validées: 0/60  •  ⏱ 60m"
            textSize = 10f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E1B4B"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        sparklineView = OverlaySparklineView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(46), dp(22))
            background = roundedBg(Color.parseColor("#FBF9FF"), Color.parseColor("#E7DDFB"), 6)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }

        delayChip = TextView(this).apply {
            text = "0.4s"
            textSize = 10f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#4C1D95"))
            background = roundedBg(Color.parseColor("#F3EEFF"), Color.parseColor("#D6C7FA"), 7)
            setPadding(dp(6), dp(4), dp(6), dp(4))
            setOnClickListener { OverlayBotEngine.cycleTaskDelay() }
        }

        telemetryRow.addView(statsView)
        telemetryRow.addView(sparklineView)
        telemetryRow.addView(gapView(5))
        telemetryRow.addView(delayChip)

        lastValidatedView = TextView(this).apply {
            text = "Suivi validées : Aucune tâche validée"
            textSize = 9.5f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#047857"))
            background = roundedBg(Color.parseColor("#ECFDF5"), Color.parseColor("#A7F3D0"), 7)
            setPadding(dp(8), dp(3), dp(8), dp(3))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        tickerView = TextView(this).apply {
            text = "Aucune commande • Prêt"
            textSize = 10.5f
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E1B4B"))
            background = roundedBg(Color.parseColor("#F6F4FC"), Color.parseColor("#E3DCF7"), 8)
            setPadding(dp(9), dp(5), dp(9), dp(5))
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }

        backBtn = TextView(this).apply {
            text = "↩"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#5B5576"))
            background = roundedBg(Color.parseColor("#F8F7FC"), Color.parseColor("#E3DCF7"), 8)
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f)
            setOnClickListener { OverlayBotEngine.requestManualReturnToChrome() }
        }

        captureBtn = TextView(this).apply {
            text = "📷"
            textSize = 11.5f
            gravity = Gravity.CENTER
            background = roundedBg(Color.parseColor("#F8F7FC"), Color.parseColor("#E3DCF7"), 8)
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f)
            setOnClickListener { OverlayBotEngine.requestTakeScreenshot() }
        }

        splitBtn = TextView(this).apply {
            text = "⧉"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#5B5576"))
            background = roundedBg(Color.parseColor("#F8F7FC"), Color.parseColor("#E3DCF7"), 8)
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f)
            setOnClickListener { OverlayBotEngine.requestToggleSplitScreen() }
        }

        openAppBtn = TextView(this).apply {
            text = "⚙"
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#5B5576"))
            background = roundedBg(Color.parseColor("#F8F7FC"), Color.parseColor("#E3DCF7"), 8)
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.72f)
            setOnClickListener {
                val intent = Intent(this@MacroOverlayService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
                runCatching { startActivity(intent) }
            }
        }

        stopBtn = TextView(this).apply {
            text = "■"
            textSize = 11f
            gravity = Gravity.CENTER
            setTypeface(Typeface.DEFAULT_BOLD)
            setTextColor(Color.parseColor("#5B21B6"))
            background = roundedBg(Color.parseColor("#F6F2FF"), Color.parseColor("#D8CCFA"), 8)
            setPadding(dp(4), dp(6), dp(4), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f)
            setOnClickListener { OverlayBotEngine.requestStop() }
        }

        toggleBtn = TextView(this).apply {
            text = "▶ START"
            textSize = 10f
            gravity = Gravity.CENTER
            setTypeface(interBoldTypeface, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = roundedBg(Color.parseColor("#7C3AED"), Color.parseColor("#7C3AED"), 8)
            setPadding(dp(6), dp(6), dp(6), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.55f)
            setOnClickListener {
                when (OverlayBotEngine.state.value.runStatus) {
                    BotRunStatus.ACTIVE -> OverlayBotEngine.requestPause()
                    BotRunStatus.PAUSED, BotRunStatus.STOPPED -> OverlayBotEngine.requestStart()
                }
            }
        }

        btnRow.addView(backBtn)
        btnRow.addView(gapView(4))
        btnRow.addView(captureBtn)
        btnRow.addView(gapView(4))
        btnRow.addView(splitBtn)
        btnRow.addView(gapView(4))
        btnRow.addView(openAppBtn)
        btnRow.addView(gapView(4))
        btnRow.addView(stopBtn)
        btnRow.addView(gapView(4))
        btnRow.addView(toggleBtn)

        expandedBody.addView(telemetryRow)
        expandedBody.addView(lastValidatedView)
        expandedBody.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(4)) })
        expandedBody.addView(tickerView)
        expandedBody.addView(btnRow)

        container.addView(headerRow)
        container.addView(expandedBody)

        val added = runCatching {
            windowManager?.addView(container, params)
            true
        }.getOrDefault(false)
        if (added) {
            rootView = container
        } else {
            OverlayBotEngine.setOverlayVisible(false)
            stopSelf()
        }
    }

    private fun gapView(widthDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1)
    }

    private fun renderState(state: OverlayBotState) {
        if (rootView == null) return

        when (state.runStatus) {
            BotRunStatus.ACTIVE -> {
                badgeView.text = "ACTIF"
                badgeView.background = roundedBg(Color.parseColor("#E0E7FF"), null, 6)
                badgeView.setTextColor(Color.parseColor("#3730A3"))
                toggleBtn.text = "PAUSE"
                toggleBtn.background = roundedBg(Color.WHITE, Color.parseColor("#D6D3E5"), 8)
                toggleBtn.setTextColor(Color.parseColor("#1E1B4B"))
                miniToggleBtn.text = "❚❚"
            }
            BotRunStatus.PAUSED -> {
                badgeView.text = "PAUSE"
                badgeView.background = roundedBg(Color.parseColor("#FEF3C7"), null, 6)
                badgeView.setTextColor(Color.parseColor("#B45309"))
                toggleBtn.text = "▶ REPRENDRE"
                toggleBtn.background = roundedBg(Color.parseColor("#7C3AED"), Color.parseColor("#7C3AED"), 8)
                toggleBtn.setTextColor(Color.WHITE)
                miniToggleBtn.text = "▶"
            }
            BotRunStatus.STOPPED -> {
                badgeView.text = "PRÊT"
                badgeView.background = roundedBg(Color.parseColor("#F1F5F9"), null, 6)
                badgeView.setTextColor(Color.parseColor("#475569"))
                toggleBtn.text = "▶ START"
                toggleBtn.background = roundedBg(Color.parseColor("#7C3AED"), Color.parseColor("#7C3AED"), 8)
                toggleBtn.setTextColor(Color.WHITE)
                miniToggleBtn.text = "▶"
            }
        }

        val remMin = OverlayBotEngine.remainingSessionMinutes()
        conditionPill.text = if (state.isMinimized) {
            "F:${state.completedCount} | ✓${state.verifiedCount}"
        } else {
            "${state.currentNetwork} • ${state.verifiedCount}/${state.targetTasksGoal}"
        }
        val avgTxt = state.avgTaskDurationSec?.let { String.format(Locale.US, " ~%.0fs", it) } ?: ""
        statsView.text = "Faites: ${state.completedCount}  •  Validées: ${state.verifiedCount}  •  ⏱ ${remMin}m$avgTxt"
        lastValidatedView.text = "Dernière validée : ${state.lastValidatedLabel}"
        delayChip.text = String.format(Locale.US, "%.1fs", state.taskClickDelayMs / 1000f)
        tickerView.text = state.statusMessage
        sparklineView.updatePoints(state.waveformPoints, state.runStatus == BotRunStatus.ACTIVE)

        miniToggleBtn.visibility = if (state.isMinimized) View.VISIBLE else View.GONE
        expandedBody.visibility = if (state.isMinimized) View.GONE else View.VISIBLE
        minBtn.text = if (state.isMinimized) "↗" else "□"
    }

    private class OverlaySparklineView(context: Context) : View(context) {
        private var points: List<Float> = List(20) { 0.16f }
        private var isActive: Boolean = false

        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density * 1.6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        private val linePath = Path()
        private val fillPath = Path()

        fun updatePoints(newPoints: List<Float>, active: Boolean) {
            points = newPoints
            isActive = active
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (points.size < 2) return
            val w = (width - paddingLeft - paddingRight).toFloat().coerceAtLeast(1f)
            val h = (height - paddingTop - paddingBottom).toFloat().coerceAtLeast(1f)
            val ox = paddingLeft.toFloat()
            val oy = paddingTop.toFloat()
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            val color = if (isActive) Color.parseColor("#7C3AED") else Color.parseColor("#9CA3AF")
            strokePaint.color = color
            fillPaint.shader = LinearGradient(
                0f, oy, 0f, oy + h,
                Color.argb(64, Color.red(color), Color.green(color), Color.blue(color)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )

            linePath.reset()
            fillPath.reset()

            var prevX = ox
            var prevY = oy + h - (points.first().coerceIn(0.05f, 1f) * (h * 0.86f)) - h * 0.07f
            linePath.moveTo(prevX, prevY)
            fillPath.moveTo(prevX, oy + h)
            fillPath.lineTo(prevX, prevY)

            for (i in 1 until points.size) {
                val currX = ox + i * stepX
                val currY = oy + h - (points[i].coerceIn(0.05f, 1f) * (h * 0.86f)) - h * 0.07f
                val midX = (prevX + currX) * 0.5f
                linePath.cubicTo(midX, prevY, midX, currY, currX, currY)
                fillPath.cubicTo(midX, prevY, midX, currY, currX, currY)
                prevX = currX
                prevY = currY
            }
            fillPath.lineTo(ox + w, oy + h)
            fillPath.close()

            canvas.drawPath(fillPath, fillPaint)
            canvas.drawPath(linePath, strokePaint)
        }
    }
}
