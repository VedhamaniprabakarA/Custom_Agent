package com.jarvis.aiagent.voice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.jarvis.aiagent.R
import com.jarvis.aiagent.agent.AgentCoordinator
import com.jarvis.aiagent.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class JarvisVoiceService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null
    private var windowManager: WindowManager? = null
    private var floatingPill: LinearLayout? = null
    private var pillStatusText: TextView? = null
    private var pillBackground: GradientDrawable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AgentCoordinator.get(this).setWakeVoiceActive(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val micGranted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
            stopSelf()
            return START_NOT_STICKY
        }

        promoteToForeground()
        attachFloatingPillIfAllowed()

        val coordinator = AgentCoordinator.get(this)
        coordinator.setWakeVoiceActive(true)
        observeVoiceState(coordinator)
        return START_STICKY
    }

    override fun onDestroy() {
        collectJob?.cancel()
        scope.cancel()
        detachFloatingPill()
        AgentCoordinator.get(this).setWakeVoiceActive(false)
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val channelId = "jarvis_voice_wake_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "Jarvis Wake Voice Service",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }

        val openPending = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getService(
            this,
            2,
            Intent(this, JarvisVoiceService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("Jarvis Voice Active")
            .setContentText("Say \"Hey Jarvis\" from your Home screen or any app")
            .setSmallIcon(R.drawable.jarvis_logo)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
            startForeground(NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun observeVoiceState(coordinator: AgentCoordinator) {
        collectJob?.cancel()
        collectJob = scope.launch {
            coordinator.uiState.collectLatest { state ->
                val active = state.voiceState != VoiceState.IDLE || state.busy
                val label = when {
                    state.busy -> "Jarvis…"
                    state.voiceState == VoiceState.SPEAKING_GREETING -> "Yes Boss"
                    state.voiceState == VoiceState.LISTENING_COMMAND -> "Listening…"
                    state.voiceState == VoiceState.SPEAKING_RESPONSE -> "Speaking…"
                    else -> "Hey Jarvis"
                }
                pillStatusText?.text = label
                val borderColor = if (
                    state.voiceState == VoiceState.SPEAKING_GREETING ||
                    state.voiceState == VoiceState.LISTENING_COMMAND ||
                    state.busy
                ) {
                    Color.parseColor("#FF36B8")
                } else {
                    Color.parseColor("#00D9FF")
                }
                pillBackground?.setStroke(3, borderColor)
                pillStatusText?.setTextColor(if (active) borderColor else Color.parseColor("#F2F7FF"))
            }
        }
    }

    private fun attachFloatingPillIfAllowed() {
        if (floatingPill != null || !Settings.canDrawOverlays(this)) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val density = resources.displayMetrics.density

        val bg = GradientDrawable().apply {
            setColor(Color.argb(238, 12, 20, 36))
            cornerRadius = 24f * density
            setStroke((1.5f * density).toInt(), Color.parseColor("#00D9FF"))
        }
        pillBackground = bg

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(
                (8 * density).toInt(),
                (6 * density).toInt(),
                (12 * density).toInt(),
                (6 * density).toInt()
            )
            setOnClickListener {
                startActivity(
                    Intent(this@JarvisVoiceService, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                )
            }
        }

        val icon = ImageView(this).apply {
            setImageResource(R.drawable.jarvis_logo)
            val iconSize = (24 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }

        val label = TextView(this).apply {
            text = "Hey Jarvis"
            textSize = 11f
            setTextColor(Color.parseColor("#00D9FF"))
            setPadding((6 * density).toInt(), 0, 0, 0)
        }
        pillStatusText = label

        container.addView(icon)
        container.addView(label)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = (12 * density).toInt()
            y = (76 * density).toInt()
        }

        floatingPill = container
        runCatching { wm.addView(container, params) }
    }

    private fun detachFloatingPill() {
        floatingPill?.let { runCatching { windowManager?.removeView(it) } }
        floatingPill = null
        pillStatusText = null
        pillBackground = null
    }

    companion object {
        private const val NOTIFICATION_ID = 202
        const val ACTION_STOP = "com.jarvis.aiagent.voice.STOP"

        fun start(context: Context) {
            val intent = Intent(context, JarvisVoiceService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, JarvisVoiceService::class.java))
        }
    }
}
