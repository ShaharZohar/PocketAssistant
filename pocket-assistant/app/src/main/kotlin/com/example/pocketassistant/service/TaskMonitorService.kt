package com.example.pocketassistant.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.pocketassistant.MainActivity
import com.example.pocketassistant.R

/**
 * Android Foreground Service that runs during background tasks and builds
 * (Claude Code execution, Ollama generations, Gradle builds, unit tests),
 * keeping the system network/CPU active and displaying an interactive ongoing notification.
 */
class TaskMonitorService : Service() {

    companion object {
        const val ONGOING_CHANNEL_ID = "devops_tasks_ongoing"
        const val COMPLETION_CHANNEL_ID = "devops_tasks_completed"
        const val ONGOING_NOTIFICATION_ID = 2001
        const val COMPLETION_NOTIFICATION_ID = 2002

        const val ACTION_START = "com.example.pocketassistant.service.ACTION_START"
        const val ACTION_UPDATE = "com.example.pocketassistant.service.ACTION_UPDATE"
        const val ACTION_FINISH = "com.example.pocketassistant.service.ACTION_FINISH"
        const val ACTION_CANCEL = "com.example.pocketassistant.service.ACTION_CANCEL"

        const val EXTRA_PROMPT = "extra_prompt"
        const val EXTRA_MODEL = "extra_model"
        const val EXTRA_SESSION_ID = "extra_session_id"
        const val EXTRA_ACTIVE_TOOL = "extra_active_tool"
        const val EXTRA_ACTIVE_STEP = "extra_active_step"
        const val EXTRA_ELAPSED_SECS = "extra_elapsed_secs"
        const val EXTRA_SUMMARY = "extra_summary"
        const val EXTRA_IS_SUCCESS = "extra_is_success"

        fun startTask(context: Context, prompt: String, model: String = "Claude Code", sessionId: String = "") {
            if (AppLifecycleTracker.isAppInForeground) {
                return
            }
            val intent = Intent(context, TaskMonitorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PROMPT, prompt)
                putExtra(EXTRA_MODEL, model)
                putExtra(EXTRA_SESSION_ID, sessionId)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {}
        }

        fun updateProgress(context: Context, tool: String, step: String, elapsedSeconds: Int = 0) {
            if (AppLifecycleTracker.isAppInForeground) {
                return
            }
            val intent = Intent(context, TaskMonitorService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_ACTIVE_TOOL, tool)
                putExtra(EXTRA_ACTIVE_STEP, step)
                putExtra(EXTRA_ELAPSED_SECS, elapsedSeconds)
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun finishTask(context: Context, summary: String, isSuccess: Boolean = true) {
            if (AppLifecycleTracker.isAppInForeground) {
                cancelTask(context)
                return
            }
            val intent = Intent(context, TaskMonitorService::class.java).apply {
                action = ACTION_FINISH
                putExtra(EXTRA_SUMMARY, summary)
                putExtra(EXTRA_IS_SUCCESS, isSuccess)
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun cancelTask(context: Context) {
            val intent = Intent(context, TaskMonitorService::class.java).apply {
                action = ACTION_CANCEL
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }

        fun cancelAllNotifications(context: Context) {
            cancelTask(context)
            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.cancel(ONGOING_NOTIFICATION_ID)
                notificationManager?.cancel(COMPLETION_NOTIFICATION_ID)
            } catch (_: Exception) {}
        }
    }

    private var currentPrompt: String = "Running Task"
    private var currentModel: String = "Claude Code"
    private var currentSessionId: String = ""
    private var activeTool: String = "Initializing"
    private var activeStep: String = "Starting..."
    private var elapsedSecs: Int = 0

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                currentPrompt = intent.getStringExtra(EXTRA_PROMPT) ?: "Running Task"
                currentModel = intent.getStringExtra(EXTRA_MODEL) ?: "Claude Code"
                currentSessionId = intent.getStringExtra(EXTRA_SESSION_ID) ?: ""
                activeTool = "Initializing"
                activeStep = "Starting..."
                elapsedSecs = 0

                val notification = buildOngoingNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        ONGOING_NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } else {
                    startForeground(ONGOING_NOTIFICATION_ID, notification)
                }
            }
            ACTION_UPDATE -> {
                if (AppLifecycleTracker.isAppInForeground) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                intent.getStringExtra(EXTRA_ACTIVE_TOOL)?.let { activeTool = it }
                intent.getStringExtra(EXTRA_ACTIVE_STEP)?.let { activeStep = it }
                elapsedSecs = intent.getIntExtra(EXTRA_ELAPSED_SECS, elapsedSecs)

                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification())
            }
            ACTION_FINISH -> {
                val summary = intent.getStringExtra(EXTRA_SUMMARY) ?: "Task completed."
                val isSuccess = intent.getBooleanExtra(EXTRA_IS_SUCCESS, true)

                // 1. Demote and cancel ongoing notification
                stopForeground(STOP_FOREGROUND_REMOVE)

                // 2. Post heads-up completion alert notification ONLY when app is in background
                if (!AppLifecycleTracker.isAppInForeground) {
                    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    notificationManager?.notify(COMPLETION_NOTIFICATION_ID, buildCompletionNotification(summary, isSuccess))
                }

                // 3. Stop service
                stopSelf()
            }
            ACTION_CANCEL -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                notificationManager?.cancel(ONGOING_NOTIFICATION_ID)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildOngoingNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, TaskActionReceiver::class.java).apply {
            action = TaskActionReceiver.ACTION_STOP_TASK
        }
        val stopPendingIntent = PendingIntent.getBroadcast(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val elapsedText = if (elapsedSecs > 0) " • ${elapsedSecs}s" else ""
        val contentText = if (activeStep.isNotBlank() && activeTool.isNotBlank() && activeStep != activeTool) {
            "[$activeTool] $activeStep$elapsedText"
        } else if (activeTool.isNotBlank()) {
            "$activeTool$elapsedText"
        } else {
            currentPrompt.take(80)
        }

        return NotificationCompat.Builder(this, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_task)
            .setContentTitle("⚡ $currentModel (Running)")
            .setContentText(contentText)
            .setSubText(if (currentSessionId.isNotBlank()) "Session: ${currentSessionId.take(8)}" else null)
            .setProgress(0, 0, true) // Indeterminate progress bar
            .setOngoing(true)
            .setContentIntent(openAppPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Task", stopPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()
    }

    private fun buildCompletionNotification(summary: String, isSuccess: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isSuccess) "✅ Task Completed" else "❌ Task Stopped with Error"

        return NotificationCompat.Builder(this, COMPLETION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_task)
            .setContentTitle(title)
            .setContentText(summary.take(160))
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (notificationManager != null) {
                // Ongoing Task Execution (silent, low importance)
                val ongoingChannel = NotificationChannel(
                    ONGOING_CHANNEL_ID,
                    "Active Task Execution",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Displays live progress, active tool, and step while background tasks run"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(ongoingChannel)

                // Task Completion Alerts (high importance, sound/vibration heads-up)
                val completionChannel = NotificationChannel(
                    COMPLETION_CHANNEL_ID,
                    "Task Completion Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifies when background tasks, builds, or tests finish"
                    enableVibration(true)
                    setShowBadge(true)
                }
                notificationManager.createNotificationChannel(completionChannel)
            }
        }
    }
}

