package com.tvtimer.app

import android.content.Intent
import android.os.CountDownTimer
import android.view.View
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.*

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    private lateinit var mainActivity: MainActivity

    @Before
    fun setUp() {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            scenario.onActivity { activity ->
                mainActivity = activity
            }
        }
    }

    @Test
    fun testTimerStartsCorrectly() {
        // Test that timer starts when button is clicked
        val button = mainActivity.findViewById<Button>(R.id.btn_15)
        val timerDisplay = mainActivity.findViewById<TextView>(R.id.timer_display)
        val timerContainer = mainActivity.findViewById<View>(R.id.timer_container)

        // Initially timer should be hidden
        assertEquals(View.GONE, timerContainer.visibility)

        // Click the 15-minute button
        button.performClick()

        // Timer should now be visible
        assertEquals(View.VISIBLE, timerContainer.visibility)

        // Timer display should show initial time
        assertTrue(timerDisplay.text.toString().contains("15:00"))
    }

    @Test
    fun testTimerCountdown() {
        // Test that timer counts down correctly
        val button = mainActivity.findViewById<Button>(R.id.btn_30)
        val timerDisplay = mainActivity.findViewById<TextView>(R.id.timer_display)

        button.performClick()

        // Wait a few seconds and check countdown
        Thread.sleep(3000)
        val currentTime = timerDisplay.text.toString()
        assertTrue(currentTime.contains("29:") || currentTime.contains("28:"))
    }

    @Test
    fun testTimerCancellation() {
        // Test that timer can be cancelled
        val startButton = mainActivity.findViewById<Button>(R.id.btn_15)
        val cancelButton = mainActivity.findViewById<Button>(R.id.cancel_button)
        val timerContainer = mainActivity.findViewById<View>(R.id.timer_container)

        startButton.performClick()
        assertEquals(View.VISIBLE, timerContainer.visibility)

        cancelButton.performClick()
        assertEquals(View.GONE, timerContainer.visibility)
    }

    @Test
    fun testActionSelection() {
        // Test that different actions can be selected
        val actionSpinner = mainActivity.findViewById<Spinner>(R.id.action_spinner)
        
        // Test default selection (should be 0 - Shutdown TV)
        assertEquals(0, actionSpinner.selectedItemPosition)
        
        // Test changing selection
        actionSpinner.setSelection(1) // Sleep Mode
        assertEquals(1, actionSpinner.selectedItemPosition)
        
        actionSpinner.setSelection(2) // Screensaver
        assertEquals(2, actionSpinner.selectedItemPosition)
    }

    @Test
    fun testTimerCompletion() {
        // Test that timer executes action when it completes
        // This is a simulation since we can't easily test the actual system commands
        val button = mainActivity.findViewById<Button>(R.id.btn_15)
        val actionSpinner = mainActivity.findViewById<Spinner>(R.id.action_spinner)
        
        // Set action to screensaver (easiest to test)
        actionSpinner.setSelection(2)
        
        button.performClick()
        
        // Simulate timer completion by directly calling the method
        // In a real scenario, this would be called by the CountDownTimer
        mainActivity.javaClass.getDeclaredMethod("executeSelectedAction").apply {
            isAccessible = true
            invoke(mainActivity)
        }
        
        // Timer should be reset
        val timerContainer = mainActivity.findViewById<View>(R.id.timer_container)
        assertEquals(View.GONE, timerContainer.visibility)
    }

    @Test
    fun testBackgroundTimerRestoration() {
        // Test that timer state is preserved when app goes to background
        val button = mainActivity.findViewById<Button>(R.id.btn_30)
        button.performClick()
        
        // Simulate app going to background and coming back
        mainActivity.onPause()
        mainActivity.onResume()
        
        // Timer should still be running
        val timerContainer = mainActivity.findViewById<View>(R.id.timer_container)
        assertEquals(View.VISIBLE, timerContainer.visibility)
    }
} 