package com.tvtimer.app

import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.service.dreams.DreamService
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.widget.TextView

class SleepTimerDreamService : DreamService() {
    private var timeTickReceiver: BroadcastReceiver? = null
    
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Screensaver should be non-interactive so any key/touch exits automatically
        isInteractive = false
        // Fullscreen content
        isFullscreen = true
        // Set the layout when window is attached (per DreamService docs)
        setContentView(R.layout.screensaver_layout)
        
        // Handle click to exit
        findViewById<View>(R.id.screensaver_overlay).setOnClickListener {
            finish()
        }
        
        // Add fade-in animation for the clock
        val clockView = findViewById<View>(R.id.digital_clock)
        clockView.alpha = 0f
        clockView.animate()
            .alpha(1f)
            .setDuration(1000)
            .start()
        // Update dynamic background initially
        updateScreensaverBackground()
    }
    
    override fun onDreamingStarted() {
        super.onDreamingStarted()
        // Fetch weather for screensaver when dreaming actually starts
        val weatherView = findViewById<TextView>(R.id.screensaver_weather)
        val locationView = findViewById<TextView>(R.id.screensaver_location)
        try {
            val prefs = getSharedPreferences("SleepTimerPrefs", MODE_PRIVATE)
            val customLocation = prefs.getString("default_location", "Corfu, Greece")
            WeatherService.fetchCurrent(this, customLocation) { result ->
                val text = if (result != null) {
                    val t = result.temperatureC?.let { String.format("%.0f°C", it) } ?: "--°C"
                    val d = result.description ?: "--"
                    "$t • $d"
                } else "--°C • --"
                weatherView.text = text
                val locationName = result?.location ?: "Current Location"
                locationView.text = locationName
            }
        } catch (_: Exception) { }

        // Register time tick receiver to update background hourly
        if (timeTickReceiver == null) {
            timeTickReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: android.content.Context?, intent: Intent?) {
                    if (Intent.ACTION_TIME_TICK == intent?.action) {
                        updateScreensaverBackground()
                    }
                }
            }
        }
        registerReceiver(timeTickReceiver, IntentFilter(Intent.ACTION_TIME_TICK))
    }

    override fun onDreamingStopped() {
        super.onDreamingStopped()
        try {
            if (timeTickReceiver != null) unregisterReceiver(timeTickReceiver)
        } catch (_: Exception) {}
    }
    
    private fun updateScreensaverBackground() {
        try {
            val calendar = java.util.Calendar.getInstance()
            val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)

            val bgRes = when {
                hour in 0..3 -> R.drawable.dynamic_bg_midnight
                hour in 4..5 -> R.drawable.dynamic_bg_predawn
                hour in 6..7 -> R.drawable.dynamic_bg_sunrise
                hour in 8..11 -> R.drawable.dynamic_bg_morning
                hour in 12..16 -> R.drawable.dynamic_bg_afternoon
                hour in 17..18 -> R.drawable.dynamic_bg_sunset
                hour in 19..20 -> R.drawable.dynamic_bg_dusk
                else -> R.drawable.dynamic_bg_night // 21-23
            }

            findViewById<View>(R.id.screensaver_background).setBackgroundResource(bgRes)
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error updating screensaver background", e)
        }
    }
} 