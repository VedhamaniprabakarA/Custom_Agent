package com.jarvis.aiagent.automation

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.jarvis.aiagent.R
import com.jarvis.aiagent.ui.MainActivity

class OverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: ImageView? = null
    private var rippleView: TapRippleView? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        startForegroundOverlay()
        attachBubble()
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        rippleView?.let { runCatching { windowManager?.removeView(it) } }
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
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("Jarvis AI Agent active")
            .setContentText("Tap floating logo to open Jarvis")
            .setSmallIcon(R.drawable.jarvis_logo)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(101, notification)
        }
    }

    private fun attachBubble() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val density = resources.displayMetrics.density
        val size = (50 * density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (14 * density).toInt()
            y = (140 * density).toInt()
        }

        val view = ImageView(this).apply {
            setImageResource(R.drawable.jarvis_logo)
            setBackgroundColor(Color.BLACK)
            setPadding(4, 4, 4, 4)
            setOnClickListener {
                startActivity(
                    Intent(this@OverlayService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
        }
        bubbleView = view
        runCatching { wm.addView(view, params) }
    }

    fun showTapRipple(x: Float, y: Float) {
        handler.post {
            val wm = windowManager ?: return@post
            rippleView?.let { runCatching { wm.removeView(it) } }
            val density = resources.displayMetrics.density
            val boxSize = (48 * density).toInt()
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
            }, 450L)
        }
    }

    private class TapRippleView(context: android.content.Context) : View(context) {
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = Color.parseColor("#FC1D95")
        }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#00A3FE")
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawCircle(cx, cy, width * 0.38f, ringPaint)
            canvas.drawCircle(cx, cy, width * 0.14f, dotPaint)
        }
    }

    companion object {
        @Volatile
        private var instance: OverlayService? = null

        fun pulseTap(x: Float, y: Float) {
            instance?.showTapRipple(x, y)
        }
    }
}
