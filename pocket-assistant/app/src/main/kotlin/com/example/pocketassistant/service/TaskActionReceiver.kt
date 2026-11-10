package com.example.pocketassistant.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class TaskActionReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "TaskActionReceiver"
        const val ACTION_STOP_TASK = "com.example.pocketassistant.ACTION_STOP_TASK"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_STOP_TASK) {
            Log.i(TAG, "Received ACTION_STOP_TASK from notification action button")
            TaskStateHub.requestCancel()
            TaskMonitorService.cancelTask(context)
        }
    }
}

