package com.system.soloblocker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.core.app.NotificationCompat

class AppBlockerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val checkIntervalMs = 700L
    private var windowManager: WindowManager? = null
    private var popupView: View? = null

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                handler.postDelayed({
                    showSystemUnlockPopupIfNeeded()
                }, 350L)
            }
        }
    }

    private val monitorRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, checkIntervalMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForegroundNotification()

        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(unlockReceiver, filter)
        }

        handler.post(monitorRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(monitorRunnable)
        removeSystemPopup()
        try {
            unregisterReceiver(unlockReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun showSystemUnlockPopupIfNeeded() {
        if (!Settings.canDrawOverlays(this)) return
        if (popupView != null) return

        val allQuests = QuestRepository.getQuests(this)
        val incomplete = allQuests.filter { !it.completed }
        if (incomplete.isEmpty()) return

        // Prioritize Stage 1 (DAILY_NECESSARY) at the top, followed by Stage 2 (TEMP_NECESSARY)
        val ordered = incomplete.sortedBy {
            if (it.category == QuestCategory.DAILY_NECESSARY) 0 else 1
        }

        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.view_system_popup, null)

        val tvPlayer = view.findViewById<TextView>(R.id.tvPopupPlayer)
        val tvTaskList = view.findViewById<TextView>(R.id.tvPopupTaskList)
        val btnDismiss = view.findViewById<Button>(R.id.btnPopupDismiss)
        val btnOpenApp = view.findViewById<Button>(R.id.btnPopupOpenApp)

        tvPlayer.text = "PLAYER: ${QuestRepository.PLAYER_NAME.uppercase()}"

        val taskLines = ordered.joinToString("\n") { q ->
            val tag = if (q.category == QuestCategory.DAILY_NECESSARY) "DAILY" else "TEMP"
            "• [$tag • ${q.rank}] ${q.title}"
        }
        tvTaskList.text = taskLines

        btnDismiss.setOnClickListener {
            removeSystemPopup()
        }

        btnOpenApp.setOnClickListener {
            removeSystemPopup()
            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(openIntent)
        }

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        try {
            windowManager?.addView(view, params)
            popupView = view
        } catch (_: Exception) {
            popupView = null
        }
    }

    private fun removeSystemPopup() {
        val current = popupView ?: return
        try {
            windowManager?.removeView(current)
        } catch (_: Exception) {
        }
        popupView = null
    }

    private fun checkForegroundApp() {
        if (!QuestRepository.hasIncompleteQuests(this)) return

        val currentApp = getForegroundPackageName() ?: return
        if (currentApp == packageName) return

        val blocked = QuestRepository.getBlockedPackages(this)
        if (blocked.contains(currentApp)) {
            removeSystemPopup()
            val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("BLOCKED_PACKAGE", currentApp)
            }
            startActivity(lockIntent)
        }
    }

    private fun getForegroundPackageName(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 4000L
        val events = usm.queryEvents(startTime, endTime)
        val event = UsageEvents.Event()
        var lastForegroundPkg: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                lastForegroundPkg = event.packageName
            }
        }
        return lastForegroundPkg
    }

    private fun startForegroundNotification() {
        val channelId = "solo_system_guard"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "System Quest Guard",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("SYSTEM // PLAYER: ${QuestRepository.PLAYER_NAME.uppercase()}")
            .setContentText("Quest Barrier & Unlock Hologram active.")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()

        startForeground(1001, notification)
    }
}
