package com.tvtimer.app

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.PixelFormat
import android.os.Build
import android.os.CountDownTimer
import android.os.IBinder
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast

class FloatingTimerService : Service() {
    private lateinit var windowManager: WindowManager
    private var floatingView: View? = null
    private lateinit var timerDisplay: TextView
    private lateinit var add10MinButton: Button
    private lateinit var cancelButton: Button
    private lateinit var expandButton: Button
    private lateinit var btn15: Button
    private lateinit var btn30: Button
    private lateinit var btn60: Button
    
    private lateinit var prefs: SharedPreferences
    private var countDownTimer: CountDownTimer? = null
    private var isTimerRunning = false
    private var timerEndTime: Long = 0
    private var isExpanded = false
    
    private var initialX: Int = 0
    private var initialY: Int = 0
    private var initialTouchX: Float = 0f
    private var initialTouchY: Float = 0f
    
    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = getSharedPreferences("SleepTimerPrefs", MODE_PRIVATE)
        
        // Register broadcast receiver for timer updates from MainActivity
        val filter = IntentFilter().apply {
            addAction("TIMER_STARTED")
            addAction("TIMER_CANCELLED")
            addAction("TIMER_FINISHED")
            addAction("TIMER_UPDATED")
        }
        registerReceiver(timerReceiver, filter)
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "SHOW" -> showFloatingWidget()
            "HIDE" -> hideFloatingWidget()
            "TOGGLE" -> toggleFloatingWidget()
        }
        return START_STICKY
    }
    
    private fun showFloatingWidget() {
        if (floatingView != null) return

        val inflater = getSystemService(Context.LAYOUT_INFLATER_SERVICE) as LayoutInflater
        val newView = inflater.inflate(R.layout.floating_timer_widget, null)

        // Initialize views from the new view instance
        timerDisplay = newView.findViewById(R.id.floating_timer_display)
        add10MinButton = newView.findViewById(R.id.floating_add_10_min)
        cancelButton = newView.findViewById(R.id.floating_cancel_button)
        expandButton = newView.findViewById(R.id.floating_expand_button)
        btn15 = newView.findViewById(R.id.floating_btn_15)
        btn30 = newView.findViewById(R.id.floating_btn_30)
        btn60 = newView.findViewById(R.id.floating_btn_60)

        // Set up listeners on the new view
        setupTouchListener(newView)
        setupButtonListeners()

        // Window type depends on SDK
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // Set window parameters
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 40  // Larger right margin
            y = 100
        }

        // Add view to window
        try {
            windowManager.addView(newView, params)
            // Only set the field after successful attachment
            floatingView = newView
        } catch (e: Exception) {
            Log.e("FloatingTimerService", "Failed to add floating view", e)
            Toast.makeText(this, "Floating widget requires 'Display over other apps' permission", Toast.LENGTH_LONG).show()
            // Ensure we don't keep a dangling reference
            floatingView = null
            return
        }

        // Check for existing timer
        checkForRunningTimer()
    }
    
    private fun hideFloatingWidget() {
        val view = floatingView ?: return
        try {
            windowManager.removeView(view)
        } catch (e: IllegalArgumentException) {
            // View was not attached; ignore
        } catch (t: Throwable) {
            Log.w("FloatingTimerService", "Error removing floating view", t)
        } finally {
            floatingView = null
        }
    }
    
    private fun toggleFloatingWidget() {
        if (floatingView != null) {
            hideFloatingWidget()
        } else {
            showFloatingWidget()
        }
    }
    
    private fun setupTouchListener(viewForTouch: View) {
        viewForTouch.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = (view.layoutParams as WindowManager.LayoutParams).x
                    initialY = (view.layoutParams as WindowManager.LayoutParams).y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val params = view.layoutParams as WindowManager.LayoutParams
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(viewForTouch, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (Math.abs(event.rawX - initialTouchX) < 10 && 
                        Math.abs(event.rawY - initialTouchY) < 10) {
                        // It's a click, toggle expansion
                        toggleExpansion()
                    }
                    true
                }
                else -> false
            }
        }
    }
    
    private fun setupButtonListeners() {
        add10MinButton.setOnClickListener {
            add10Minutes()
        }
        
        cancelButton.setOnClickListener {
            cancelTimer()
        }
        
        expandButton.setOnClickListener {
            toggleExpansion()
        }
        
        btn15.setOnClickListener {
            startQuickTimer(15)
        }
        
        btn30.setOnClickListener {
            startQuickTimer(30)
        }
        
        btn60.setOnClickListener {
            startQuickTimer(60)
        }
    }
    
    private fun toggleExpansion() {
        val view = floatingView ?: return
        isExpanded = !isExpanded
        val expandedLayout = view.findViewById<View>(R.id.floating_expanded_layout)
        val collapsedLayout = view.findViewById<View>(R.id.floating_collapsed_layout)

        if (isExpanded) {
            collapsedLayout.visibility = View.GONE
            expandedLayout.visibility = View.VISIBLE
        } else {
            expandedLayout.visibility = View.GONE
            collapsedLayout.visibility = View.VISIBLE
        }
    }
    
    private fun add10Minutes() {
        if (isTimerRunning) {
            timerEndTime += 10 * 60 * 1000 // Add 10 minutes
            val remainingTime = timerEndTime - System.currentTimeMillis()
            startTimerWithRemainingTime(remainingTime)
            
            // Notify MainActivity
            val intent = Intent("TIMER_UPDATED")
            intent.putExtra("remaining_time", remainingTime)
            sendBroadcast(intent)
            
            Toast.makeText(this, "Added 10 minutes", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun cancelTimer() {
        countDownTimer?.cancel()
        isTimerRunning = false
        timerEndTime = 0
        timerDisplay.text = "--:--"
        
        // Notify MainActivity
        sendBroadcast(Intent("TIMER_CANCELLED"))
        
        Toast.makeText(this, "Timer cancelled", Toast.LENGTH_SHORT).show()
    }
    
    private fun startTimerWithRemainingTime(remainingMillis: Long) {
        countDownTimer?.cancel()
        
        countDownTimer = object : CountDownTimer(remainingMillis, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                val minutesLeft = millisUntilFinished / 60000
                val secondsLeft = (millisUntilFinished % 60000) / 1000
                timerDisplay.text = String.format("%02d:%02d", minutesLeft, secondsLeft)
            }
            
            override fun onFinish() {
                timerEndTime = 0
                isTimerRunning = false
                timerDisplay.text = "--:--"
                
                // Notify MainActivity
                sendBroadcast(Intent("TIMER_FINISHED"))
            }
        }.start()
        
        isTimerRunning = true
    }
    
    private fun checkForRunningTimer() {
        val savedEndTime = prefs.getLong("timer_end_time", 0)
        if (savedEndTime > 0 && System.currentTimeMillis() < savedEndTime) {
            val remainingTime = savedEndTime - System.currentTimeMillis()
            timerEndTime = savedEndTime
            startTimerWithRemainingTime(remainingTime)
        } else {
            timerDisplay.text = "--:--"
        }
    }
    
    private fun startQuickTimer(minutes: Int) {
        // Cancel existing timer
        countDownTimer?.cancel()
        
        val durationMillis = minutes * 60 * 1000L
        timerEndTime = System.currentTimeMillis() + durationMillis
        
        // Save to preferences
        prefs.edit().putLong("timer_end_time", timerEndTime).apply()
        
        // Start timer
        startTimerWithRemainingTime(durationMillis)
        
        // Notify MainActivity
        val intent = Intent("TIMER_STARTED")
        intent.putExtra("remaining_time", durationMillis)
        sendBroadcast(intent)
        
        Toast.makeText(this, "Timer set for $minutes minutes", Toast.LENGTH_SHORT).show()
    }
    
    private val timerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "TIMER_STARTED" -> {
                    val remainingTime = intent.getLongExtra("remaining_time", 0)
                    timerEndTime = System.currentTimeMillis() + remainingTime
                    startTimerWithRemainingTime(remainingTime)
                }
                "TIMER_CANCELLED" -> {
                    countDownTimer?.cancel()
                    isTimerRunning = false
                    timerEndTime = 0
                    timerDisplay.text = "--:--"
                }
                "TIMER_FINISHED" -> {
                    countDownTimer?.cancel()
                    isTimerRunning = false
                    timerEndTime = 0
                    timerDisplay.text = "--:--"
                }
                "TIMER_UPDATED" -> {
                    val remainingTime = intent.getLongExtra("remaining_time", 0)
                    if (remainingTime > 0) {
                        timerEndTime = System.currentTimeMillis() + remainingTime
                        startTimerWithRemainingTime(remainingTime)
                    }
                }
            }
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(timerReceiver)
        } catch (_: Exception) {}
        hideFloatingWidget()
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
} 