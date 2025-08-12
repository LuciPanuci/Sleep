package com.tvtimer.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        Log.d("SleepTimer", "TimerReceiver: Timer completed, executing action")
        
        context?.let { ctx ->
            val prefs = ctx.getSharedPreferences("SleepTimerPrefs", Context.MODE_PRIVATE)
            val selectedAction = prefs.getInt("selected_action", 2) // Default to screensaver
            
            Log.d("SleepTimer", "TimerReceiver: Executing action $selectedAction")
            
            // Execute the selected action
            when (selectedAction) {
                0 -> executeShutdown(ctx)
                1 -> executeSleep(ctx)
                2 -> executeScreensaver(ctx)
            }
            
            // Clear saved timer state
            prefs.edit()
                .remove("timer_end_time")
                .remove("selected_action")
                .remove("timer_duration")
                .apply()
                
            Log.d("SleepTimer", "TimerReceiver: Action executed, state cleared")
        }
    }
    
    private fun executeShutdown(context: Context) {
        Log.d("SleepTimer", "TimerReceiver: Attempting to shutdown TV")
        try {
            val intent = Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN")
            intent.putExtra("android.intent.extra.KEY_CONFIRM", false)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("SleepTimer", "TimerReceiver: Shutdown failed, trying alternative", e)
            try {
                val process = Runtime.getRuntime().exec("input keyevent 26")
                process.waitFor()
            } catch (e2: Exception) {
                Log.e("SleepTimer", "TimerReceiver: All shutdown attempts failed", e2)
            }
        }
    }
    
    private fun executeSleep(context: Context) {
        Log.d("SleepTimer", "TimerReceiver: Attempting to enter sleep mode")
        try {
            val process = Runtime.getRuntime().exec("input keyevent 223")
            process.waitFor()
        } catch (e: Exception) {
            Log.e("SleepTimer", "TimerReceiver: Sleep mode failed", e)
        }
    }
    
    private fun executeScreensaver(context: Context) {
        Log.d("SleepTimer", "TimerReceiver: Attempting to activate screensaver")
        try {
            val intent = Intent(context, SleepTimerDreamService::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("SleepTimer", "TimerReceiver: Screensaver failed", e)
            // Fallback to custom screensaver
            try {
                val intent = Intent(context, ScreensaverActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            } catch (e2: Exception) {
                Log.e("SleepTimer", "TimerReceiver: All screensaver attempts failed", e2)
            }
        }
    }
} 