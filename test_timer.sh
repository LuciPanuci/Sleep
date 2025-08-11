#!/bin/bash

echo "=== Sleep Timer Test Script ==="
echo "Building and testing the Sleep Timer app..."

# Build the app
echo "Building app..."
./gradlew assembleDebug

if [ $? -eq 0 ]; then
    echo "Build successful!"
    
    # Check if device is connected
    echo "Checking for connected devices..."
    adb devices
    
    # Install the app
    echo "Installing app..."
    adb install -r app/build/outputs/apk/debug/app-debug.apk
    
    # Clear logcat and start monitoring
    echo "Starting logcat monitoring..."
    adb logcat -c
    adb logcat | grep -E "(SleepTimer|AndroidRuntime)" &
    LOGCAT_PID=$!
    
    # Launch the app
    echo "Launching app..."
    adb shell am start -n com.tvtimer.app/.MainActivity
    
    echo ""
    echo "=== Test Instructions ==="
    echo "1. The app should now be running on your device"
    echo "2. Select an action (Screensaver is easiest to test)"
    echo "3. Press a timer button (15, 30, 45, 60, or 90 minutes)"
    echo "4. Watch the timer countdown"
    echo "5. When timer completes, check if the action executes"
    echo "6. Check the logcat output for any errors"
    echo ""
    echo "Press Ctrl+C to stop monitoring and exit"
    
    # Wait for user to finish testing
    wait $LOGCAT_PID
else
    echo "Build failed!"
    exit 1
fi 