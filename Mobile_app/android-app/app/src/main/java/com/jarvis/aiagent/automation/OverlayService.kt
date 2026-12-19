package com.jarvis.aiagent.automation

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.jarvis.aiagent.R
import com.jarvis.aiagent.agent.AgentCoordinator
import com.jarvis.aiagent.ui.MainActivity
import kotlin.math.abs

class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: HoloBubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var quickPanel: LinearLayout? = null
    private var rippleView: TapRippleView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var panelExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        runCatching { AgentCoordinator.get(this).setOverlayActive(true) }
        startForegroundOverlay()
        attachBubble()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        runCatching { AgentCoordinator.get(this).setOverlayActive(false) }
        detachPanel()
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        rippleView?.let { runCatching { windowManager?.removeView(it) } }
        bubbleView = null
        rippleView = null
        super.onDestroy()
    }

    private fun startForegroundOverlay() {
        val channelId = "jarvis_overlay_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Jarvis Floating Assistant",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("JARVIS Floating Core Active")
            .setContentText("Tap holographic bubble for quick commands")
            .setSmallIcon(R.drawable.jarvis_logo)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachBubble() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val size = (58 * density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (14 * density).toInt()
            y = (160 * density).toInt()
        }
        bubbleParams = params

        val view = HoloBubbleView(this)
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - event.rawX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        moved = true
                        params.x = (initialX + dx).coerceAtLeast(4)
                        params.y = (initialY + dy).coerceAtLeast(40)
                        runCatching { wm.updateViewLayout(view, params) }
                        if (panelExpanded) detachPanel()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleQuickPanel()
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        runCatching { wm.addView(view, params) }
    }

    private fun toggleQuickPanel() {
        if (panelExpanded) {
            detachPanel()
        } else {
            attachQuickPanel()
        }
    }

    private fun attachQuickPanel() {
        val wm = windowManager ?: return
        val bParams = bubbleParams ?: return
        if (quickPanel != null) detachPanel()

        val density = resources.displayMetrics.density
        val bg = GradientDrawable().apply {
            setColor(Color.argb(242, 12, 20, 36)) // #0C1424
            cornerRadius = 16f * density
            setStroke((1.2f * density).toInt(), Color.parseColor("#6600D9FF"))
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }

        val header = TextView(this).apply {
            text = "JARVIS CORE"
            setTextColor(Color.parseColor("#00D9FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            letterSpacing = 0.16f
            setPadding((6 * density).toInt(), (2 * density).toInt(), (6 * density).toInt(), (8 * density).toInt())
        }
        panel.addView(header)

        fun addAction(label: String, accentHex: String, onClick: () -> Unit) {
            val btnBg = GradientDrawable().apply {
                setColor(Color.parseColor("#142238"))
                cornerRadius = 10f * density
                setStroke((1f * density).toInt(), Color.parseColor(accentHex))
            }
            val tv = TextView(this).apply {
                text = label
                setTextColor(Color.parseColor("#F2F7FF"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                background = btnBg
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (14 * density).toInt(),
                    (9 * density).toInt(),
                    (14 * density).toInt(),
                    (9 * density).toInt()
                )
                setOnClickListener {
                    detachPanel()
                    onClick()
                }
            }
            val lp = LinearLayout.LayoutParams(
                (164 * density).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (6 * density).toInt()
            }
            panel.addView(tv, lp)
        }

        addAction("Voice Command", "#FF36B8") {
            AgentCoordinator.get(this).startSingleVoiceCommand()
        }
        addAction("Open JARVIS", "#00D9FF") {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            )
        }
        addAction("Minimize Panel", "#268BFF") {
            // Already minimized on click
        }
        addAction("Close Overlay", "#FF526B") {
            stopSelf()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = bParams.x
            y = bParams.y + (64 * density).toInt()
        }

        quickPanel = panel
        panelExpanded = true
        runCatching { wm.addView(panel, params) }
    }

    private fun detachPanel() {
        quickPanel?.let { runCatching { windowManager?.removeView(it) } }
        quickPanel = null
        panelExpanded = false
    }

    fun showTapRipple(x: Float, y: Float) {
        handler.post {
            val wm = windowManager ?: return@post
            rippleView?.let { runCatching { wm.removeView(it) } }
            val density = resources.displayMetrics.density
            val boxSize = (54 * density).toInt()
            val params = WindowManager.LayoutParams(
                boxSize,
                boxSize,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = (x - boxSize / 2f).toInt()
                this.y = (y - boxSize / 2f).toInt()
            }
            val ripple = TapRippleView(this)
            rippleView = ripple
            runCatching { wm.addView(ripple, params) }
            handler.postDelayed({
                if (rippleView === ripple) {
                    runCatching { wm.removeView(ripple) }
                    rippleView = null
                }
            }, 460L)
        }
    }

    private class HoloBubbleView(context: android.content.Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private val logoBitmap: Bitmap? = runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.jarvis_logo)
        }.getOrNull()

        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(65, 0, 217, 255)
        }
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#050812")
        }
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
            color = Color.parseColor("#00D9FF")
        }
        private val accentArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#FF36B8")
        }
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val shaderMatrix = Matrix()
        private val arcRect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val outerR = width.coerceAtMost(height) / 2f

            // Subtle cyan outer glow
            canvas.drawCircle(cx, cy, outerR * 0.96f, glowPaint)
            // Dark core disc
            val coreR = outerR * 0.78f
            canvas.drawCircle(cx, cy, coreR, bgPaint)

            // Circular masked Jarvis logo
            logoBitmap?.let { bmp ->
                val diameter = coreR * 1.82f
                val scale = diameter / bmp.width.coerceAtMost(bmp.height).toFloat()
                shaderMatrix.reset()
                shaderMatrix.setScale(scale, scale)
                shaderMatrix.postTranslate(cx - (bmp.width * scale) / 2f, cy - (bmp.height * scale) / 2f)
                val shader = BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                shader.setLocalMatrix(shaderMatrix)
                imagePaint.shader = shader
                canvas.drawCircle(cx, cy, coreR * 0.9f, imagePaint)
            }

            // Primary cyan ring
            canvas.drawCircle(cx, cy, coreR, ringPaint)

            // Subtle magenta HUD arc accent
            val arcR = outerR * 0.90f
            arcRect.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR)
            canvas.drawArc(arcRect, -55f, 75f, false, accentArcPaint)
        }
    }

    private class TapRippleView(context: android.content.Context) : View(context) {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = Color.parseColor("#FF36B8")
        }
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#8800D9FF")
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#00D9FF")
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, width * 0.44f, outerPaint)
            canvas.drawCircle(cx, cy, width * 0.30f, ringPaint)
            canvas.drawCircle(cx, cy, width * 0.12f, dotPaint)
        }
    }

    companion object {
        const val ACTION_STOP = "com.jarvis.aiagent.overlay.STOP"

        @Volatile
        private var instance: OverlayService? = null

        fun isRunning(): Boolean = instance != null

        fun pulseTap(x: Float, y: Float) {
            instance?.showTapRipple(x, y)
        }
    }
}
