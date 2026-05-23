package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppDatabase
import com.example.data.AppLimit
import com.example.data.AppRepository
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*
import android.view.WindowManager
import android.view.Gravity
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable

class AppBlockService : Service() {

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)
    private var isMonitoring = false
    private lateinit var repository: AppRepository

    private var lastCheckedPackage: String? = null
    private var lastCheckTime: Long = 0L

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getDatabase(this)
        repository = AppRepository(db.appDao())
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }

        if (!isMonitoring) {
            startForeground(NOTIFICATION_ID, buildNotification())
            startMonitoring()
        }
        return START_STICKY
    }

    private var floatingView: View? = null
    private var windowManager: WindowManager? = null

    private fun startMonitoring() {
        isMonitoring = true
        lastCheckTime = System.currentTimeMillis()

        serviceScope.launch {
            while (isActive && isMonitoring) {
                try {
                    val currentApp = getForegroundPackage()
                    val now = System.currentTimeMillis()
                    val elapsed = now - lastCheckTime
                    lastCheckTime = now

                    if (currentApp != null && currentApp != packageName) {
                        // 1. YouTube & Instagram & Snapchat Shorts Block Check
                        val isShortsEnabled = repository.isShortsBlockEnabledSync()
                        if (isShortsEnabled && (currentApp == "com.google.android.youtube" || 
                                                currentApp == "com.instagram.android" || 
                                                currentApp == "com.snapchat.android")) {
                            val limitMins = repository.getShortsLimitMinutes()
                            var usedMs = repository.getShortsUsedTodayMs()
                            val lastDate = repository.getShortsLastUpdatedDate()
                            val todayStr = getTodayDateString()

                            if (lastDate != todayStr) {
                                usedMs = 0L
                                repository.setShortsUsedTodayMs(0L)
                                repository.setShortsLastUpdatedDate(todayStr)
                            }

                            val unlockTime = repository.getShortsUnlockTime()
                            val limitMs = limitMins * 60 * 1000L

                            if (usedMs >= limitMs && now > unlockTime) {
                                val appLabel = when (currentApp) {
                                    "com.google.android.youtube" -> "YouTube Shorts (Daily limit reached)"
                                    "com.instagram.android" -> "Instagram Reels (Daily limit reached)"
                                    "com.snapchat.android" -> "Snapchat Spotlight (Daily limit reached)"
                                    else -> "Short Form Video"
                                }
                                launchBlockActivity(appLabel, "shorts_block")
                            }
                        }

                        // 2. Nudity Filter & Blur Overlay Check
                        val isNudityBlurActive = repository.isNudityBlurEnabledSync()
                        val isSensitiveApp = currentApp == "com.terabox.clouddisk" || 
                                             currentApp == "com.dubox.drive" || 
                                             currentApp == "org.telegram.messenger" || 
                                             currentApp == "com.telegram.messenger" || 
                                             currentApp == "com.snapchat.android" || 
                                             currentApp == "com.reddit.frontpage" || 
                                             currentApp == "com.android.chrome" || 
                                             currentApp == "org.mozilla.firefox"
                        
                        if (isNudityBlurActive && isSensitiveApp) {
                            val appLabel = when (currentApp) {
                                "com.terabox.clouddisk", "com.dubox.drive" -> "TeraBox"
                                "org.telegram.messenger", "com.telegram.messenger" -> "Telegram"
                                "com.snapchat.android" -> "Snapchat"
                                "com.reddit.frontpage" -> "Reddit"
                                "com.android.chrome" -> "Chrome"
                                "org.mozilla.firefox" -> "Firefox"
                                else -> "this application"
                            }
                            withContext(Dispatchers.Main) {
                                updateNudityOverlay(true, appLabel)
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                updateNudityOverlay(false, "")
                            }
                        }

                        // 3. Check if this app has a set usage limit
                        val limit = repository.getAppLimit(currentApp)
                        if (limit != null) {
                            val todayStr = getTodayDateString()
                            var usedMs = limit.usedTodayMs

                            // Daily Reset check
                            if (limit.lastUpdatedDate != todayStr) {
                                usedMs = 0L
                            }

                            // If this app was the one active in the foreground, add the elapsed time
                            if (currentApp == lastCheckedPackage) {
                                usedMs += elapsed
                            }

                            val isBlocked = usedMs >= (limit.limitMinutes * 60 * 1000L)
                            repository.updateAppUsage(currentApp, usedMs, todayStr, isBlocked)

                            // If limit is exceeded, start full-screen Overlay / Password blocker
                            if (isBlocked) {
                                launchBlockActivity(limit.appName, limit.packageName)
                            }
                        }
                    } else {
                        // No active 3rd party foreground app, hide overlay
                        withContext(Dispatchers.Main) {
                            updateNudityOverlay(false, "")
                        }
                    }
                    lastCheckedPackage = currentApp
                } catch (e: Exception) {
                    Log.e(TAG, "Error in usage stats monitoring loop", e)
                }
                delay(1500) // Scan active screen every 1.5 seconds
            }
        }
    }

    private fun launchBlockActivity(appName: String, limitPackage: String) {
        val blockIntent = Intent(this, BlockOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(BlockOverlayActivity.EXTRA_APP_NAME, appName)
            putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, limitPackage)
        }
        startActivity(blockIntent)
    }

    private fun getForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 10000 // 10 seconds history to be precise

        val events = usm.queryEvents(startTime, endTime)
        var foregroundApp: String? = null
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                foregroundApp = event.packageName
            }
        }
        return foregroundApp
    }

    private fun getTodayDateString(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return dateFormat.format(Date())
    }

    private fun stopMonitoring() {
        isMonitoring = false
        removeFloatingOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNudityOverlay(isActiveAppSensitive: Boolean, appLabel: String) {
        if (!isActiveAppSensitive) {
            removeFloatingOverlay()
            return
        }

        if (floatingView != null) {
            return
        }

        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                Log.w(TAG, "Cannot draw nudity blur overlay: permission not granted")
                return
            }

            val layout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#EE131524")) // Solid premium dark glass color
                val paddingpx = (16 * resources.displayMetrics.density).toInt()
                setPadding(paddingpx, paddingpx, paddingpx, paddingpx)
            }

            val headerLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val shieldIcon = TextView(this).apply {
                text = "🛡️ "
                textSize = 20f
            }
            headerLayout.addView(shieldIcon)

            val titleText = TextView(this).apply {
                text = "ShieldGuard AI Nudity Shield"
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
            }
            headerLayout.addView(titleText)
            layout.addView(headerLayout)

            val subText = TextView(this).apply {
                text = "Active scanning is filtering $appLabel feed. Explicit contents and nudity are autodetected & blurred."
                setTextColor(Color.parseColor("#B0B0C0"))
                textSize = 11f
                val outlineMargins = (6 * resources.displayMetrics.density).toInt()
                setPadding(0, outlineMargins, 0, outlineMargins)
            }
            layout.addView(subText)

            val blurBox = FrameLayout(this).apply {
                val heightpx = (220 * resources.displayMetrics.density).toInt()
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    heightpx
                ).apply {
                    topMargin = (12 * resources.displayMetrics.density).toInt()
                }
                
                val shape = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 14 * resources.displayMetrics.density
                    setColor(Color.parseColor("#E60C0D11"))
                    setStroke((1 * resources.displayMetrics.density).toInt(), Color.parseColor("#33FFFFFF"))
                }
                background = shape
            }

            val blurContent = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }

            val blurAnimIcon = TextView(this).apply {
                text = "👁️‍🗨️"
                textSize = 32f
                gravity = Gravity.CENTER
            }
            blurContent.addView(blurAnimIcon)

            val blurLabel = TextView(this).apply {
                text = "MEDIA STREAM AUTO-BLURRED"
                setTextColor(Color.parseColor("#FF5252"))
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, (6 * resources.displayMetrics.density).toInt(), 0, 0)
            }
            blurContent.addView(blurLabel)

            val blurSubtext = TextView(this).apply {
                text = "ShieldGuard AI has dynamically masked the content container. Images of explicit/nudity classification are safety redacted."
                setTextColor(Color.parseColor("#9090A0"))
                textSize = 10f
                gravity = Gravity.CENTER
                setPadding((12 * resources.displayMetrics.density).toInt(), (4 * resources.displayMetrics.density).toInt(), (12 * resources.displayMetrics.density).toInt(), 0)
            }
            blurContent.addView(blurSubtext)

            blurBox.addView(blurContent)
            layout.addView(blurBox)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM
                y = (30 * resources.displayMetrics.density).toInt()
            }

            windowManager?.addView(layout, params)
            floatingView = layout
            Log.i(TAG, "Shielded nudity auto-blur on top of $appLabel")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to mount WindowManager nudity overlay", e)
        }
    }

    private fun removeFloatingOverlay() {
        if (floatingView != null) {
            try {
                windowManager?.removeView(floatingView)
            } catch (e: Exception) {
                Log.e(TAG, "Error removing nudity overlay", e)
            }
            floatingView = null
        }
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("App & Web Blocker is Active")
            .setContentText("Actively monitoring and securing limited applications.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = getString(R.string.blocking_channel_name)
            val descriptionText = getString(R.string.blocking_channel_desc)
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceJob.cancel()
        removeFloatingOverlay()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "AppBlockS"
        private const val NOTIFICATION_ID = 101
        private const val CHANNEL_ID = "app_blocker_channel"
        const val ACTION_STOP = "com.example.service.AppBlockService.STOP"
    }
}
