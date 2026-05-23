package com.example.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.content.Intent
import android.util.Log
import com.example.data.AppDatabase
import com.example.data.AppRepository
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class WebAccessibilityService : AccessibilityService() {

    private val serviceJob = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + serviceJob)
    private lateinit var repository: AppRepository

    private var lastDetectedShortsTime: Long = 0L
    private var lastTrackingTime: Long = 0L
    private var trackingJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getDatabase(this)
        repository = AppRepository(db.appDao())
        startTrackingLoop()
    }

    private fun startTrackingLoop() {
        lastTrackingTime = System.currentTimeMillis()
        trackingJob = scope.launch {
            while (isActive) {
                delay(1500)
                val now = System.currentTimeMillis()
                val elapsed = now - lastTrackingTime
                lastTrackingTime = now

                try {
                    if (repository.isShortsBlockEnabledSync()) {
                        val limitMinutes = repository.getShortsLimitMinutes()
                        // Check if they are actively viewing Shorts/Reels (detected within last 4 seconds)
                        if (now - lastDetectedShortsTime < 4000L) {
                            val todayStr = getTodayDateString()
                            var usedTodayMs = repository.getShortsUsedTodayMs()
                            val lastDate = repository.getShortsLastUpdatedDate()

                            // Reset at midnight / date change
                            if (lastDate != todayStr) {
                                usedTodayMs = 0L
                                repository.setShortsLastUpdatedDate(todayStr)
                            }

                            usedTodayMs += elapsed
                            repository.setShortsUsedTodayMs(usedTodayMs)

                            val limitMs = limitMinutes * 60 * 1000L
                            val unlockTime = repository.getShortsUnlockTime()

                            // Block if limit is exceeded and not currently within a bypass session
                            if (usedTodayMs >= limitMs && now > unlockTime) {
                                withContext(Dispatchers.Main) {
                                    launchBlockActivity("Browser & Content Shorts Shield limit reached", "shorts_block")
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in tracking loop", e)
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {

            val packageName = event.packageName?.toString() ?: ""
            
            scope.launch {
                try {
                    if (repository.isShortsBlockEnabledSync()) {
                        val rootNode = rootInActiveWindow
                        if (rootNode != null) {
                            val isDetected = checkNodeTree(rootNode, packageName)
                            rootNode.recycle()
                            if (isDetected) {
                                lastDetectedShortsTime = System.currentTimeMillis()

                                // Force instantaneous block if the limit is exceeded right when they try to open/scroll it
                                val now = System.currentTimeMillis()
                                val unlockTime = repository.getShortsUnlockTime()
                                if (now > unlockTime) {
                                    val limitMinutes = repository.getShortsLimitMinutes()
                                    var usedTodayMs = repository.getShortsUsedTodayMs()
                                    val lastDate = repository.getShortsLastUpdatedDate()
                                    val todayStr = getTodayDateString()

                                    if (lastDate != todayStr) {
                                        usedTodayMs = 0L
                                    }

                                    if (usedTodayMs >= limitMinutes * 60 * 1000L) {
                                        launchBlockActivity("Browser & Content Shorts Shield limit reached", "shorts_block")
                                    }
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error in accessibility event processing", e)
                }
            }
        }
    }

    private fun checkNodeTree(node: AccessibilityNodeInfo, packageName: String): Boolean {
        try {
            // Safe check for node text & content description
            val text = node.text?.toString()?.lowercase() ?: ""
            val contentDescription = node.contentDescription?.toString()?.lowercase() ?: ""
            val viewId = node.viewIdResourceName?.lowercase() ?: ""

            val isBrowser = packageName.contains("chrome") || 
                            packageName.contains("firefox") || 
                            packageName.contains("browser") || 
                            packageName.contains("opera") || 
                            packageName.contains("msedge") || 
                            packageName.contains("brave") || 
                            packageName.contains("android.browser")

            if (isBrowser) {
                // Check browser URL bar input/text
                if (viewId.contains("url") || viewId.contains("address") || viewId.contains("search") || viewId.contains("com.android.chrome:id/url") || viewId.contains("url_bar")) {
                    if (text.contains("/shorts") || 
                        text.contains("/reels") || 
                        text.contains("youtube.com/shorts") || 
                        text.contains("instagram.com/reels") ||
                        text.contains("instagram.com/p/")) {
                        return true
                    }
                }
                
                // Also inspect general page text/link elements for shorts or reels URLs
                if (text.contains("youtube.com/shorts") || 
                    text.contains("instagram.com/reels") || 
                    (text.contains("youtube.com") && text.contains("shorts")) || 
                    (text.contains("instagram.com") && text.contains("reels"))) {
                    return true
                }
            } else if (packageName == "com.google.android.youtube") {
                // Native YouTube Shorts detection
                if (text == "shorts" || contentDescription == "shorts" || viewId.contains("shorts") || text.contains("shorts, ") || contentDescription.contains("shorts, ")) {
                    return true
                }
            } else if (packageName == "com.instagram.android") {
                // Native Instagram Reels detection
                if (text == "reels" || contentDescription == "reels" || viewId.contains("reel") || text.contains("reel player") || contentDescription.contains("reel player")) {
                    return true
                }
            } else if (packageName == "com.snapchat.android") {
                // Native Snapchat Spotlight / Video detection
                if (text == "spotlight" || contentDescription == "spotlight" || text.contains("spotlight") || contentDescription.contains("spotlight")) {
                    return true
                }
            }

            // Recursively inspect children with guaranteed cleanup
            val childCount = node.childCount
            for (i in 0 until childCount) {
                var child: AccessibilityNodeInfo? = null
                try {
                    child = node.getChild(i)
                    if (child != null) {
                        val found = checkNodeTree(child, packageName)
                        if (found) {
                            return true
                        }
                    }
                } catch (e: Exception) {
                    // Ignore transient child access exceptions
                } finally {
                    try {
                        child?.recycle()
                    } catch (e: Exception) {
                        // Ignore recycling errors
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during checkNodeTree traversal", e)
        }
        return false
    }

    private fun launchBlockActivity(appName: String, limitPackage: String) {
        val blockIntent = Intent(this, BlockOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra(BlockOverlayActivity.EXTRA_APP_NAME, appName)
            putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, limitPackage)
        }
        startActivity(blockIntent)
    }

    private fun getTodayDateString(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return dateFormat.format(Date())
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        trackingJob?.cancel()
        serviceJob.cancel()
    }

    companion object {
        private const val TAG = "WebAccessibilityS"
    }
}
