#!/bin/bash

echo "Testing SleepTimer DreamService Implementation"
echo "=============================================="

# Check if the DreamService is properly registered
echo "1. Checking if DreamService is registered in package manager..."
adb shell pm list packages | grep tvtimer

echo ""
echo "2. Checking DreamService manifest registration..."
adb shell dumpsys package com.tvtimer.app | grep -A 10 -B 5 "DreamService"

echo ""
echo "3. Testing DreamService activation..."
echo "Starting DreamService directly..."
adb shell am start -n com.tvtimer.app/.SleepTimerDreamService

echo ""
echo "4. Manual Testing Instructions:"
echo "   - Go to Android TV Settings"
echo "   - Navigate to Device Preferences"
echo "   - Select 'Screen saver'"
echo "   - Choose 'SleepTimer' from the list"
echo "   - Set activation time (e.g., 5 minutes)"
echo "   - Wait for screensaver to activate automatically"
echo ""
echo "5. Testing from within the app:"
echo "   - Open SleepTimer app"
echo "   - Set a short timer (e.g., 10 seconds)"
echo "   - Select 'Screensaver' as the action"
echo "   - Wait for timer to complete"
echo "   - Should activate DreamService instead of custom screensaver"

echo ""
echo "Test completed!" 