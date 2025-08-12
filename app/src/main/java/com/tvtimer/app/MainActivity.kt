package com.tvtimer.app

import android.app.Activity
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Bundle
import android.os.CountDownTimer
import android.app.AlarmManager
import android.app.PendingIntent
import android.widget.Button
import android.widget.TextView
import android.widget.Spinner
import android.widget.EditText
import android.widget.AutoCompleteTextView
import android.view.View
import android.view.KeyEvent
import android.util.Log
import android.widget.Toast
import android.app.AlertDialog
import android.content.SharedPreferences
import android.provider.Settings
import android.net.Uri
import android.os.Build


class MainActivity : Activity() {
    private lateinit var timerDisplay: TextView
    private lateinit var cancelButton: Button
    private lateinit var add10MinButton: Button
    private lateinit var actionSpinner: Spinner

    private lateinit var manualScreensaverButton: Button
    private lateinit var settingsButton: Button
    private lateinit var floatingWidgetButton: Button

    private lateinit var timerContainer: View
    private lateinit var dynamicBackground: View

    private lateinit var prefs: SharedPreferences
    private lateinit var alarmManager: AlarmManager
    private var countDownTimer: CountDownTimer? = null
    private var isTimerRunning = false
    private var timerEndTime: Long = 0
    private var selectedAction: Int = 0
    private var debugMode: Boolean = false // Set to false for production
    private var currentTimerDuration: Long = 0
    private var timeTickReceiver: BroadcastReceiver? = null
    private var timerPendingIntent: PendingIntent? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        timerDisplay = findViewById(R.id.timer_display)
        cancelButton = findViewById(R.id.cancel_button)
        add10MinButton = findViewById(R.id.add_10_min_button)
        actionSpinner = findViewById(R.id.action_spinner)

        manualScreensaverButton = findViewById(R.id.manual_screensaver_button)
        settingsButton = findViewById(R.id.settings_button)
        floatingWidgetButton = findViewById(R.id.floating_widget_button)

        timerContainer = findViewById(R.id.timer_container)
        dynamicBackground = findViewById(R.id.dynamic_background)

        prefs = getSharedPreferences("SleepTimerPrefs", MODE_PRIVATE)
        alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager

        setupActionSpinner()
        setupButtons()

        loadSettings()
        fetchAndShowWeather()

        // Register broadcast receiver for timer events from floating widget
        val filter = IntentFilter().apply {
            addAction("TIMER_STARTED")
            addAction("TIMER_CANCELLED")
            addAction("TIMER_FINISHED")
            addAction("TIMER_UPDATED")
        }
        registerReceiver(timerEventReceiver, filter)

        // Restore timer if it was running
        checkForRunningTimer()
    }

    override fun onResume() {
        super.onResume()
        Log.d("SleepTimer", "MainActivity resumed")
        
        // Check if timer is still running when app comes back to foreground
        checkForRunningTimer()
        
        // Listen for time changes to refresh dynamic background
        if (timeTickReceiver == null) {
            timeTickReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: android.content.Context?, intent: Intent?) {
                    if (Intent.ACTION_TIME_TICK == intent?.action) {
                        if (timerContainer.visibility == View.VISIBLE) {
                            updateDynamicBackground()
                        }
                    }
                }
            }
        }
        registerReceiver(timeTickReceiver, IntentFilter(Intent.ACTION_TIME_TICK))
    }

    override fun onPause() {
        super.onPause()
        try {
            if (timeTickReceiver != null) unregisterReceiver(timeTickReceiver)
        } catch (_: Exception) {}
    }
    
    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(timerEventReceiver)
        } catch (_: Exception) {}
    }
    
    // Broadcast receiver for timer events from floating widget
    private val timerEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            when (intent?.action) {
                "TIMER_STARTED" -> {
                    val remainingTime = intent.getLongExtra("remaining_time", 0)
                    val endTime = intent.getLongExtra("end_time", 0)
                    if (endTime > 0) {
                        timerEndTime = endTime
                        val savedAction = prefs.getInt("selected_action", 2)
                        selectedAction = savedAction
                        actionSpinner.setSelection(selectedAction)
                        
                        // Show timer UI
                        findViewById<View>(R.id.main_content).visibility = View.GONE
                        timerContainer.visibility = View.VISIBLE
                        
                        Log.d("SleepTimer", "Timer started from floating widget, end time: $timerEndTime")
                    }
                }
                "TIMER_CANCELLED" -> {
                    Log.d("SleepTimer", "Timer cancelled from floating widget")
                    // Timer was cancelled by floating widget, update UI
                    findViewById<View>(R.id.main_content).visibility = View.VISIBLE
                    timerContainer.visibility = View.GONE
                }
                "TIMER_FINISHED" -> {
                    Log.d("SleepTimer", "Timer finished from floating widget")
                    // Timer finished in floating widget, execute action
                    val savedAction = prefs.getInt("selected_action", 2)
                    selectedAction = savedAction
                    executeSelectedAction()
                }
                "TIMER_UPDATED" -> {
                    val remainingTime = intent.getLongExtra("remaining_time", 0)
                    val endTime = intent.getLongExtra("end_time", 0)
                    if (endTime > 0) {
                        timerEndTime = endTime
                        Log.d("SleepTimer", "Timer updated from floating widget, end time: $timerEndTime")
                    }
                }
            }
        }
    }

    private fun checkForRunningTimer() {
        Log.d("SleepTimer", "Checking for running timer...")
        
        // Restore from prefs first in case Activity was recreated
        val savedEndTime = prefs.getLong("timer_end_time", 0L)
        val savedAction = prefs.getInt("selected_action", 2) // Default to screensaver
        val savedDuration = prefs.getLong("timer_duration", 0L)
        
        Log.d("SleepTimer", "Saved end time: $savedEndTime, current time: ${System.currentTimeMillis()}")
        
        if (savedEndTime > System.currentTimeMillis()) {
            // Timer is still running, restore it
            timerEndTime = savedEndTime
            selectedAction = savedAction
            currentTimerDuration = savedDuration
            val remainingTime = savedEndTime - System.currentTimeMillis()
            
            Log.d("SleepTimer", "Restoring timer with $remainingTime ms remaining")
            
            // Restore the alarm
            setAlarm(timerEndTime)
            
            // Start UI timer for display
            countDownTimer?.cancel()
            countDownTimer = object : CountDownTimer(remainingTime, 1000) {
                override fun onTick(millisUntilFinished: Long) {
                    val minutesLeft = millisUntilFinished / 60000
                    val secondsLeft = (millisUntilFinished % 60000) / 1000
                    timerDisplay.text = String.format("%02d:%02d", minutesLeft, secondsLeft)
                }

                override fun onFinish() {
                    Log.d("SleepTimer", "UI timer finished after restore")
                    timerEndTime = 0
                    isTimerRunning = false
                    findViewById<View>(R.id.main_content).visibility = View.VISIBLE
                    timerContainer.visibility = View.GONE
                }
            }.start()
            
            isTimerRunning = true
            findViewById<View>(R.id.main_content).visibility = View.GONE
            timerContainer.visibility = View.VISIBLE
            
            // Update UI to show timer is running
            actionSpinner.setSelection(selectedAction)
            return
        } else if (savedEndTime > 0 && System.currentTimeMillis() >= savedEndTime) {
            // Timer finished while app was in background
            Log.d("SleepTimer", "Timer finished while app was in background, executing action")
            selectedAction = savedAction
            executeSelectedAction()
            return
        }

        // No running timer found
        Log.d("SleepTimer", "No running timer found")
        timerEndTime = 0
        isTimerRunning = false
    }

    private fun startTimerWithRemainingTime(remainingMillis: Long) {
        Log.d("SleepTimer", "Starting timer with remaining time: $remainingMillis ms")
        
        // Cancel any existing alarm
        cancelAlarm()
        
        // Cancel the UI countdown timer
        countDownTimer?.cancel()

        // Set the system alarm that will survive app kills
        setAlarm(timerEndTime)

        // Start UI countdown timer for display purposes
        countDownTimer = object : CountDownTimer(remainingMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val minutesLeft = millisUntilFinished / 60000
                val secondsLeft = (millisUntilFinished % 60000) / 1000
                timerDisplay.text = String.format("%02d:%02d", minutesLeft, secondsLeft)
            }

            override fun onFinish() {
                Log.d("SleepTimer", "UI timer finished in MainActivity")
                // Don't execute action here - let the AlarmManager handle it
                timerEndTime = 0
                isTimerRunning = false
                findViewById<View>(R.id.main_content).visibility = View.VISIBLE
                timerContainer.visibility = View.GONE
            }
        }.start()

        isTimerRunning = true
        
        // Hide main content and show full-screen timer
        findViewById<View>(R.id.main_content).visibility = View.GONE
        timerContainer.visibility = View.VISIBLE
    }
    
    private fun setAlarm(endTime: Long) {
        try {
            val intent = Intent("com.tvtimer.app.TIMER_COMPLETED")
            val pendingIntent = PendingIntent.getBroadcast(
                this, 
                0, 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            timerPendingIntent = pendingIntent
            
            // Use setExactAndAllowWhileIdle for precise timing that survives doze mode
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                endTime,
                pendingIntent
            )
            
            Log.d("SleepTimer", "Alarm set for: $endTime (${endTime - System.currentTimeMillis()} ms from now)")
        } catch (e: Exception) {
            Log.e("SleepTimer", "Failed to set alarm", e)
        }
    }
    
    private fun cancelAlarm() {
        try {
            timerPendingIntent?.let { pendingIntent ->
                alarmManager.cancel(pendingIntent)
                Log.d("SleepTimer", "Alarm cancelled")
            }
        } catch (e: Exception) {
            Log.e("SleepTimer", "Failed to cancel alarm", e)
        }
    }

    private fun setupActionSpinner() {
        val actions = arrayOf("Shutdown TV", "Sleep Mode", "Screensaver")
        val adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_item, actions)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        actionSpinner.adapter = adapter
        actionSpinner.setSelection(2) // Default to screensaver
    }
    

    
    private fun loadSettings() {
        val savedAction = prefs.getInt("default_action", 2) // 2 = Screensaver
        actionSpinner.setSelection(savedAction)
    }
    
    private fun showSettingsDialog() {
        val dialogView = layoutInflater.inflate(R.layout.settings_dialog, null)
        val dialogLocationInput = dialogView.findViewById<EditText>(R.id.settings_location_input)
        val dialogActionSpinner = dialogView.findViewById<Spinner>(R.id.settings_action_spinner)
        val dialogWeatherText = dialogView.findViewById<TextView>(R.id.settings_weather_text)
        val dialogLocationText = dialogView.findViewById<TextView>(R.id.settings_location_text)
        
        // Set current values
        val savedLocation = prefs.getString("default_location", "Corfu, Greece")
        dialogLocationInput.setText(savedLocation)
        
        // Setup action spinner
        val actions = arrayOf("Shutdown TV", "Sleep Mode", "Screensaver")
        val adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_item, actions)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        dialogActionSpinner.adapter = adapter
        dialogActionSpinner.setSelection(actionSpinner.selectedItemPosition)
        
        // Fetch and display current weather in settings
        val customLocation = dialogLocationInput.text.toString().takeIf { !it.isBlank() }
        WeatherService.fetchCurrent(this, customLocation) { result ->
            runOnUiThread {
                val text = if (result != null) {
                    val t = result.temperatureC?.let { String.format("%.0f°C", it) } ?: "--°C"
                    val d = result.description ?: "--"
                    "$t • $d"
                } else "--°C • --"
                dialogWeatherText.text = text
                
                val locationName = result?.location ?: "Current Location"
                dialogLocationText.text = locationName
            }
        }
        
        val dialog = AlertDialog.Builder(this)
            .setView(dialogView)
            .setCancelable(true)
            .create()
        
        dialogView.findViewById<Button>(R.id.save_settings_button).setOnClickListener {
            val newLocation = dialogLocationInput.text.toString()
            val newAction = dialogActionSpinner.selectedItemPosition
            
            // Save to preferences
            prefs.edit()
                .putString("default_location", newLocation)
                .putInt("default_action", newAction)
                .apply()
            
            // Update UI
            actionSpinner.setSelection(newAction)
            
            // Refresh weather with new location
            fetchAndShowWeather()
            
            dialog.dismiss()
            Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show()
        }
        
        // Background test buttons in settings
        dialogView.findViewById<Button>(R.id.settings_test_midnight).setOnClickListener { testBackgroundFromSettings(0, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_predawn).setOnClickListener { testBackgroundFromSettings(4, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_sunrise).setOnClickListener { testBackgroundFromSettings(6, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_morning).setOnClickListener { testBackgroundFromSettings(8, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_afternoon).setOnClickListener { testBackgroundFromSettings(12, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_sunset).setOnClickListener { testBackgroundFromSettings(17, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_dusk).setOnClickListener { testBackgroundFromSettings(19, dialogView) }
        dialogView.findViewById<Button>(R.id.settings_test_night).setOnClickListener { testBackgroundFromSettings(21, dialogView) }
        
        dialogView.findViewById<Button>(R.id.cancel_settings_button).setOnClickListener {
            dialog.dismiss()
        }
        
        // Support button click handler
        dialogView.findViewById<Button>(R.id.support_button).setOnClickListener {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/lucipanuc"))
                startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(this, "Could not open support page", Toast.LENGTH_SHORT).show()
                Log.e("SleepTimer", "Error opening support page", e)
            }
        }
        
        dialog.show()
    }

    private fun setupButtons() {
        val buttons = mapOf(
            R.id.btn_15 to 15,
            R.id.btn_30 to 30,
            R.id.btn_45 to 45,
            R.id.btn_60 to 60,
            R.id.btn_90 to 90
        )

        buttons.forEach { (buttonId, minutes) ->
            findViewById<Button>(buttonId).setOnClickListener {
                try {
                    Log.d("SleepTimer", "Button clicked for $minutes minutes")
                    startTimer(minutes)
                } catch (e: Exception) {
                    Log.e("SleepTimer", "Error starting timer", e)
                    Toast.makeText(this, "Error starting timer", Toast.LENGTH_SHORT).show()
                }
            }
        }

        cancelButton.setOnClickListener {
            try {
                cancelTimer()
            } catch (e: Exception) {
                Log.e("SleepTimer", "Error cancelling timer", e)
                Toast.makeText(this, "Error cancelling timer", Toast.LENGTH_SHORT).show()
            }
        }
        
        add10MinButton.setOnClickListener {
            try {
                add10Minutes()
            } catch (e: Exception) {
                Log.e("SleepTimer", "Error adding 10 minutes", e)
                Toast.makeText(this, "Error adding 10 minutes", Toast.LENGTH_SHORT).show()
            }
        }
        
        manualScreensaverButton.setOnClickListener {
            try {
                showScreensaverOverlay()
            } catch (e: Exception) {
                Log.e("SleepTimer", "Error starting manual screensaver", e)
                Toast.makeText(this, "Error starting screensaver", Toast.LENGTH_SHORT).show()
            }
        }
        
        settingsButton.setOnClickListener {
            showSettingsDialog()
        }
        
        floatingWidgetButton.setOnClickListener {
            toggleFloatingWidget()
        }
        
        // Debug: Test DreamService if needed
        if (debugMode) {
            Log.d("SleepTimer", "Debug mode enabled - DreamService can be tested")
        }
        

        

        
        // Add debug button for quick testing (10 seconds)
        if (debugMode) {
            val debugButton = Button(this)
            debugButton.text = "Test (10s)"
            debugButton.setOnClickListener {
                try {
                    startTimer(10) // 10 seconds for testing
                } catch (e: Exception) {
                    Log.e("SleepTimer", "Error starting debug timer", e)
                    Toast.makeText(this, "Error starting debug timer", Toast.LENGTH_SHORT).show()
                }
            }
            // Add to layout if needed
        }
    }

    private fun startTimer(minutes: Int) {
        try {
            selectedAction = actionSpinner.selectedItemPosition
            val durationMillis = if (debugMode) minutes * 1000L else minutes * 60 * 1000L // Debug: seconds instead of minutes
            currentTimerDuration = durationMillis
            timerEndTime = System.currentTimeMillis() + durationMillis

            // CRITICAL FIX: Save timer state to SharedPreferences
            prefs.edit()
                .putLong("timer_end_time", timerEndTime)
                .putInt("selected_action", selectedAction)
                .putLong("timer_duration", durationMillis)
                .apply()

            Log.d("SleepTimer", "Starting timer for ${if (debugMode) minutes else minutes * 60} seconds, end time: $timerEndTime")
            startTimerWithRemainingTime(durationMillis)
            updateDynamicBackground()
            fetchAndShowWeather()
            
            // Notify floating widget
            val intent = Intent("TIMER_STARTED")
            intent.putExtra("remaining_time", durationMillis)
            intent.putExtra("end_time", timerEndTime)
            sendBroadcast(intent)
            
            // Auto-show floating widget when timer starts
            if (Settings.canDrawOverlays(this)) {
                showFloatingWidget()
            }

            // Keep app visible for 3 seconds, then allow backgrounding but timer continues
            //timerDisplay.postDelayed({
              //  moveTaskToBack(true)
            //}, 3000)
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error in startTimer", e)
            Toast.makeText(this, "Error starting timer", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun add10Minutes() {
        if (isTimerRunning) {
            try {
                val additionalTime = if (debugMode) 10 * 1000L else 10 * 60 * 1000L
                timerEndTime += additionalTime
                val remaining = timerEndTime - System.currentTimeMillis()
                currentTimerDuration = remaining
                
                // CRITICAL FIX: Update saved timer state
                prefs.edit()
                    .putLong("timer_end_time", timerEndTime)
                    .putLong("timer_duration", remaining)
                    .apply()
                
                // Update the alarm with new end time
                setAlarm(timerEndTime)
                
                // Restart UI timer with remaining time
                countDownTimer?.cancel()
                countDownTimer = object : CountDownTimer(remaining, 1000) {
                    override fun onTick(millisUntilFinished: Long) {
                        val minutesLeft = millisUntilFinished / 60000
                        val secondsLeft = (millisUntilFinished % 60000) / 1000
                        timerDisplay.text = String.format("%02d:%02d", minutesLeft, secondsLeft)
                    }

                    override fun onFinish() {
                        Log.d("SleepTimer", "UI timer finished after adding time")
                        timerEndTime = 0
                        isTimerRunning = false
                        findViewById<View>(R.id.main_content).visibility = View.VISIBLE
                        timerContainer.visibility = View.GONE
                    }
                }.start()
                
                // Notify floating widget about timer update
                val intent = Intent("TIMER_UPDATED")
                intent.putExtra("remaining_time", remaining)
                intent.putExtra("end_time", timerEndTime)
                sendBroadcast(intent)
                
                Log.d("SleepTimer", "Added 10 minutes to timer, new end time: $timerEndTime")
                Toast.makeText(this, "+10 minutes added", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e("SleepTimer", "Error adding 10 minutes", e)
                Toast.makeText(this, "Error adding 10 minutes", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    private fun updateDynamicBackground() {
        try {
            val calendar = java.util.Calendar.getInstance()
            val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
            Log.d("SleepTimer", "Current hour: $hour")

            // Choose background drawable with 8 stages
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
            Log.d("SleepTimer", "Selected background: $bgRes")

            // Update the main root background
            findViewById<View>(R.id.root_container).setBackgroundResource(bgRes)
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error updating dynamic background", e)
        }
    }

    private fun fetchAndShowWeather() {
        try {
            val savedLocation = prefs.getString("default_location", "Corfu, Greece")
            Log.d("SleepTimer", "Fetching weather for location: $savedLocation")
            // Weather is now only displayed in settings dialog
            // This method is kept for future use or debugging
        } catch (e: Exception) {
            Log.e("SleepTimer", "Weather update failed", e)
        }
    }
    
    private fun createGradient(startColor: String, endColor: String): android.graphics.drawable.GradientDrawable {
        return android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                android.graphics.Color.parseColor(startColor),
                android.graphics.Color.parseColor(endColor)
            )
        )
    }

    private fun cancelTimer() {
        Log.d("SleepTimer", "Cancelling timer")
        
        countDownTimer?.cancel()
        cancelAlarm()
        isTimerRunning = false
        timerEndTime = 0
        currentTimerDuration = 0
        
        // CRITICAL FIX: Clear saved timer state from SharedPreferences
        prefs.edit()
            .remove("timer_end_time")
            .remove("selected_action")
            .remove("timer_duration")
            .apply()
        
        // Show main content and hide timer
        findViewById<View>(R.id.main_content).visibility = View.VISIBLE
        timerContainer.visibility = View.GONE
        
        // Reset background to default
        try {
            dynamicBackground.background = findViewById<View>(R.id.dynamic_background).background
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error resetting background", e)
        }
        
        // Notify floating widget
        sendBroadcast(Intent("TIMER_CANCELLED"))
        
        Log.d("SleepTimer", "Timer cancelled successfully")
    }

    private fun executeSelectedAction() {
        Log.d("SleepTimer", "Executing selected action: $selectedAction")
        
        val actionNames = arrayOf("Shutdown TV", "Sleep Mode", "Screensaver")
        val actionName = actionNames[selectedAction]
        
        try {
            when (selectedAction) {
                0 -> shutdownTV()
                1 -> sleepMode()
                2 -> activateScreensaver()
            }
            Log.d("SleepTimer", "Successfully executed: $actionName")
            Toast.makeText(this, "Timer completed: $actionName", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e("SleepTimer", "Failed to execute action: $actionName", e)
            Toast.makeText(this, "Failed to execute: $actionName", Toast.LENGTH_LONG).show()
        }
        
        // CRITICAL FIX: Clear saved timer state after execution
        prefs.edit()
            .remove("timer_end_time")
            .remove("selected_action")
            .remove("timer_duration")
            .apply()
        
        // Reset timer state
        timerEndTime = 0
        isTimerRunning = false
        currentTimerDuration = 0
        timerContainer.visibility = View.GONE
        
        Log.d("SleepTimer", "Timer execution completed, state cleared")
    }

    private fun shutdownTV() {
        Log.d("SleepTimer", "Attempting to shutdown TV")
        
        try {
            // Try the official shutdown intent first
            val intent = Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN")
            intent.putExtra("android.intent.extra.KEY_CONFIRM", false)
            startActivity(intent)
            Log.d("SleepTimer", "Shutdown intent sent successfully")
        } catch (e: Exception) {
            Log.w("SleepTimer", "Shutdown intent failed, trying alternative methods", e)
            
            // Try MiTV specific shutdown commands
            val shutdownCommands = arrayOf(
                "am start -a android.intent.action.ACTION_REQUEST_SHUTDOWN",
                "input keyevent 26", // KEYCODE_POWER
                "am start -a android.intent.action.SCREEN_OFF",
                "am start -a android.intent.action.STANDBY"
            )
            
            for (command in shutdownCommands) {
                try {
                    val process = Runtime.getRuntime().exec(command)
                    val exitCode = process.waitFor()
                    if (exitCode == 0) {
                        Log.d("SleepTimer", "Shutdown command successful: $command")
                        return
                    }
                } catch (e2: Exception) {
                    Log.w("SleepTimer", "Command failed: $command", e2)
                }
            }
            
            // If all shutdown attempts fail, try sleep mode
            Log.w("SleepTimer", "All shutdown attempts failed, falling back to sleep mode")
            sleepMode()
        }
    }

    private fun sleepMode() {
        Log.d("SleepTimer", "Attempting to enter sleep mode")
        
        try {
            // Try multiple sleep methods for MiTV compatibility (optimized for Mi TV)
            val sleepCommands = arrayOf(
                "input keyevent 223", // KEYCODE_SLEEP (works on Mi TV - gentle sleep)
                "am start -a android.intent.action.MAIN -c android.intent.category.HOME", // Go to home (safest fallback)
                "input keyevent 26" // KEYCODE_POWER (last resort - aggressive)
            )
            
            for (command in sleepCommands) {
                try {
                    Log.d("SleepTimer", "Trying sleep command: $command")
                    val process = Runtime.getRuntime().exec(command)
                    
                    // Use simple waitFor() for Android 6.0.1 compatibility
                    val exitCode = process.waitFor()
                    if (exitCode == 0) {
                        Log.d("SleepTimer", "Sleep command successful: $command")
                        if (command.contains("HOME")) {
                            moveTaskToBack(true)
                        }
                        if (command.contains("26")) {
                            Log.w("SleepTimer", "WARNING: Using aggressive POWER keycode - may require unplugging to wake")
                        }
                        return
                    } else {
                        Log.w("SleepTimer", "Command failed with exit code: $exitCode - $command")
                    }
                } catch (e: Exception) {
                    Log.w("SleepTimer", "Command failed: $command", e)
                }
            }
            
            // Fallback to home screen and minimize
            val homeIntent = Intent(Intent.ACTION_MAIN)
            homeIntent.addCategory(Intent.CATEGORY_HOME)
            homeIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(homeIntent)
            moveTaskToBack(true)
            Log.d("SleepTimer", "Fallback: returned to home screen")
            
        } catch (e: Exception) {
            Log.e("SleepTimer", "All sleep mode attempts failed", e)
            Toast.makeText(this, "Sleep mode not supported on this device", Toast.LENGTH_LONG).show()
            throw e
        }
    }

    private fun activateScreensaver() {
        Log.d("SleepTimer", "Attempting to activate screensaver")
        
        if (isDreamServiceAvailable()) {
            try {
                // Try to start our DreamService as the system screensaver
                val intent = Intent(this, SleepTimerDreamService::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                Log.d("SleepTimer", "DreamService screensaver activated successfully")
                return
            } catch (e: Exception) {
                Log.w("SleepTimer", "DreamService failed, falling back to custom overlay", e)
            }
        } else {
            Log.d("SleepTimer", "DreamService not available, using custom overlay")
        }
        
        // Fallback to custom screensaver
        try {
            showScreensaverOverlay()
        } catch (e: Exception) {
            Log.e("SleepTimer", "All screensaver attempts failed", e)
            throw e
        }
    }

    private fun showScreensaverOverlay() {
        val intent = Intent(this, ScreensaverActivity::class.java)
        val savedLocation = prefs.getString("default_location", "Corfu, Greece")
        intent.putExtra("location", savedLocation)
        startActivity(intent)
        finish()
    }
    
    private fun isDreamServiceAvailable(): Boolean {
        return try {
            val intent = Intent("android.service.dreams.DreamService")
            intent.setClassName(packageName, "${packageName}.SleepTimerDreamService")
            packageManager.resolveActivity(intent, 0) != null
        } catch (e: Exception) {
            false
        }
    }
    
    private fun toggleFloatingWidget() {
        var prompted = false
        if (!Settings.canDrawOverlays(this)) {
            // Request permission but still attempt to start; service will show a toast if blocked
            val permIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(permIntent)
            prompted = true
        }
        val svcIntent = Intent(this, FloatingTimerService::class.java)
        svcIntent.action = "TOGGLE"
        try { startService(svcIntent) } catch (_: Exception) {}
        if (prompted) {
            Toast.makeText(this, "Enable 'Display over other apps' and return", Toast.LENGTH_LONG).show()
        }
    }
    
    private fun showFloatingWidget() {
        val intent = Intent(this, FloatingTimerService::class.java)
        intent.action = "SHOW"
        startService(intent)
    }
    
    private fun hideFloatingWidget() {
        val intent = Intent(this, FloatingTimerService::class.java)
        intent.action = "HIDE"
        startService(intent)
    }
    
    private fun testDreamService() {
        try {
            Log.d("SleepTimer", "Testing DreamService directly")
            val intent = Intent(this, SleepTimerDreamService::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            Toast.makeText(this, "DreamService test started", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Log.e("SleepTimer", "DreamService test failed", e)
            Toast.makeText(this, "DreamService test failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                // Handle center/enter key
                val focusedView = currentFocus
                when (focusedView?.id) {
                    R.id.btn_15 -> {
                        startTimer(15)
                        true
                    }
                    R.id.btn_30 -> {
                        startTimer(30)
                        true
                    }
                    R.id.btn_45 -> {
                        startTimer(45)
                        true
                    }
                    R.id.btn_60 -> {
                        startTimer(60)
                        true
                    }
                    R.id.btn_90 -> {
                        startTimer(90)
                        true
                    }
                    R.id.cancel_button -> {
                        cancelTimer()
                        true
                    }
                    R.id.add_10_min_button -> {
                        add10Minutes()
                        true
                    }
                    R.id.manual_screensaver_button -> {
                        showScreensaverOverlay()
                        true
                    }
                    R.id.settings_button -> {
                        showSettingsDialog()
                        true
                    }

                    else -> super.onKeyDown(keyCode, event)
                }
            }
            KeyEvent.KEYCODE_BACK -> {
                if (timerContainer.visibility == View.VISIBLE) {
                    cancelTimer()
                    true
                } else {
                    super.onKeyDown(keyCode, event)
                }
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onBackPressed() {
        if (timerContainer.visibility == View.VISIBLE) {
            cancelTimer()
            return
        }
        super.onBackPressed()
    }
    
    // Debug method to test timer completion
    fun testTimerCompletion() {
        Log.d("SleepTimer", "Testing timer completion")
        executeSelectedAction()
    }
    
    // Debug method to test focus navigation
    fun testFocusNavigation() {
        Log.d("SleepTimer", "Testing focus navigation")
        // Try to focus the manual screensaver button
        findViewById<Button>(R.id.manual_screensaver_button).requestFocus()
        Toast.makeText(this, "Focus moved to screensaver button", Toast.LENGTH_SHORT).show()
    }
    
    // Debug method to test specific backgrounds
    private fun testBackground(hour: Int) {
        try {
            Log.d("SleepTimer", "Testing background for hour: $hour")
            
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
            
            // Update the main root background
            findViewById<View>(R.id.root_container).post {
                findViewById<View>(R.id.root_container).setBackgroundResource(bgRes)
                findViewById<View>(R.id.root_container).invalidate()
            }
            
            val timeNames = mapOf(
                0 to "Midnight", 4 to "Pre-Dawn", 6 to "Sunrise", 8 to "Morning",
                12 to "Afternoon", 17 to "Sunset", 19 to "Dusk", 21 to "Night"
            )
            
            val timeName = timeNames[hour] ?: "Unknown"
            Toast.makeText(this, "Testing $timeName background", Toast.LENGTH_SHORT).show()
            
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error testing background", e)
            Toast.makeText(this, "Error testing background", Toast.LENGTH_SHORT).show()
        }
    }
    
    // Debug method to test backgrounds from settings dialog
    private fun testBackgroundFromSettings(hour: Int, dialogView: View) {
        try {
            Log.d("SleepTimer", "Testing background from settings for hour: $hour")
            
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
            
            // Update the main root background
            findViewById<View>(R.id.root_container).post {
                findViewById<View>(R.id.root_container).setBackgroundResource(bgRes)
                findViewById<View>(R.id.root_container).invalidate()
            }
            
            // Also update timer background if visible
            if (timerContainer.visibility == View.VISIBLE) {
                timerContainer.post {
                    timerContainer.setBackgroundResource(bgRes)
                    timerContainer.invalidate()
                }
            }
            
            val timeNames = mapOf(
                0 to "Midnight", 4 to "Pre-Dawn", 6 to "Sunrise", 8 to "Morning",
                12 to "Afternoon", 17 to "Sunset", 19 to "Dusk", 21 to "Night"
            )
            
            val timeName = timeNames[hour] ?: "Unknown"
            Toast.makeText(this, "Testing $timeName background", Toast.LENGTH_SHORT).show()
            
        } catch (e: Exception) {
            Log.e("SleepTimer", "Error testing background from settings", e)
            Toast.makeText(this, "Error testing background", Toast.LENGTH_SHORT).show()
        }
    }
    
    // Debug method to test location services
    private fun testLocationServices() {
        try {
            val lm = getSystemService(LOCATION_SERVICE) as android.location.LocationManager
            val providers = lm.getProviders(true)
            
            val sb = StringBuilder()
            sb.append("Location Providers:\n")
            for (provider in providers) {
                sb.append("- $provider\n")
            }
            
            // Try to get last known location
            var bestLocation: android.location.Location? = null
            for (provider in providers) {
                try {
                    val location = lm.getLastKnownLocation(provider)
                    if (location != null && (bestLocation == null || location.accuracy < bestLocation!!.accuracy)) {
                        bestLocation = location
                    }
                } catch (e: SecurityException) {
                    sb.append("No permission for $provider\n")
                }
            }
            
            if (bestLocation != null) {
                sb.append("\nBest Location:\n")
                sb.append("Lat: ${bestLocation.latitude}\n")
                sb.append("Lon: ${bestLocation.longitude}\n")
                sb.append("Accuracy: ${bestLocation.accuracy}m\n")
                sb.append("Provider: ${bestLocation.provider}\n")
            } else {
                sb.append("\nNo location available\n")
            }
            
            Log.d("SleepTimer", "Location debug: $sb")
            Toast.makeText(this, "Location debug logged", Toast.LENGTH_LONG).show()
            
        } catch (e: Exception) {
            Log.e("SleepTimer", "Location debug failed", e)
            Toast.makeText(this, "Location debug failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    
    // Debug method to test weather services
    private fun testWeatherServices() {
        try {
            Log.d("SleepTimer", "Testing weather services")
            
            // Test Open-Meteo geocoding
            val testLocation = "Corfu, Greece"
            WeatherService.fetchCurrent(this, testLocation) { result ->
                runOnUiThread {
                    if (result != null) {
                        val message = "Weather OK: ${result.temperatureC}°C, ${result.description}"
                        Log.d("SleepTimer", message)
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                    } else {
                        Log.w("SleepTimer", "Weather test failed")
                        Toast.makeText(this@MainActivity, "Weather test failed", Toast.LENGTH_LONG).show()
                    }
                }
            }
            
        } catch (e: Exception) {
            Log.e("SleepTimer", "Weather debug failed", e)
            Toast.makeText(this, "Weather debug failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

class ScreensaverActivity : Activity() {
    private var timeTickReceiver: BroadcastReceiver? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Hide system UI for fullscreen experience
        window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )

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
            
        // Update dynamic background
        updateScreensaverBackground()

        // Fetch weather for screensaver
        val weatherView = findViewById<TextView>(R.id.screensaver_weather)
        val locationView = findViewById<TextView>(R.id.screensaver_location)
        try {
            // Get location from intent extras
            val customLocation = intent.getStringExtra("location")
            WeatherService.fetchCurrent(this, customLocation) { result ->
                runOnUiThread {
                    val text = if (result != null) {
                        val t = result.temperatureC?.let { String.format("%.0f°C", it) } ?: "--°C"
                        val d = result.description ?: "--"
                        "$t • $d"
                    } else "--°C • --"
                    weatherView.text = text
                    
                    val locationName = result?.location ?: "Current Location"
                    locationView.text = locationName
                }
            }
        } catch (_: Exception) { }
    }

    override fun onResume() {
        super.onResume()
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

    override fun onPause() {
        super.onPause()
        try { if (timeTickReceiver != null) unregisterReceiver(timeTickReceiver) } catch (_: Exception) {}
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        finish()
        return true
    }
    
    override fun onBackPressed() {
        finish()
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
    
    // Removed programmatic gradients in favor of themed drawable resources
}