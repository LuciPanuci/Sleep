# SleepTimer Troubleshooting Guide

## Issue 1: DreamService Not Appearing in System Screensaver List

### Problem
The SleepTimer app doesn't appear in Android TV's system screensaver settings.

### Solution Steps

1. **Check if DreamService is properly registered:**
   ```bash
   adb shell dumpsys package com.tvtimer.app | grep -A 5 -B 5 "DreamService"
   ```

2. **Test DreamService directly:**
   - Open SleepTimer app
   - Set a short timer (10 seconds)
   - Select "Screensaver" as action
   - Wait for timer to complete
   - Should activate DreamService instead of custom screensaver

3. **Manual system screensaver setup:**
   - Go to Android TV Settings
   - Navigate to Device Preferences → Screen saver
   - Look for "SleepTimer" in the list
   - If not visible, try restarting the device

4. **Alternative: Use custom screensaver**
   - The app falls back to custom screensaver if DreamService fails
   - This provides the same visual experience

## Issue 2: Floating Widget Not Appearing

### Problem
Pressing the "FW" button doesn't show any floating widget.

### Solution Steps

1. **Grant Overlay Permission:**
   - Press the "FW" button in the app
   - A permission request dialog should appear
   - If not, manually go to:
     - Settings → Apps → SleepTimer → Permissions
     - Enable "Display over other apps"

2. **Test Floating Widget:**
   - Open SleepTimer app
   - Press the "FW" button (top right)
   - Should see a small circular widget appear
   - If permission dialog appears, grant permission and try again

3. **Auto-show on Timer Start:**
   - Start a timer from the main app
   - Floating widget should automatically appear
   - Shows timer countdown in real-time

4. **Widget Features:**
   - **Collapsed state**: Small circle showing timer
   - **Expanded state**: Full controls (tap to expand)
   - **Drag**: Long press and drag to move
   - **Quick timers**: 15, 30, 60 minute buttons
   - **Add time**: +10 minutes button
   - **Cancel**: X button to stop timer

## Issue 3: Floating Widget Not Staying on Top

### Problem
Floating widget disappears when switching apps.

### Solution Steps

1. **Check permission status:**
   ```bash
   adb shell dumpsys package com.tvtimer.app | grep -i overlay
   ```

2. **Restart floating widget:**
   - Press "FW" button to hide widget
   - Press "FW" button again to show widget
   - Should now stay on top of other apps

3. **Verify service is running:**
   ```bash
   adb shell dumpsys activity services | grep FloatingTimerService
   ```

## Issue 4: Timer Not Syncing Between App and Widget

### Problem
Timer state doesn't match between main app and floating widget.

### Solution Steps

1. **Restart both components:**
   - Close SleepTimer app completely
   - Restart the app
   - Press "FW" to show floating widget
   - Start a new timer

2. **Check broadcast communication:**
   - Timer changes should sync automatically
   - If not, try restarting the floating widget

## Debug Commands

### Check DreamService Registration
```bash
adb shell dumpsys package com.tvtimer.app | grep -A 10 "DreamService"
```

### Test DreamService Directly
```bash
adb shell am start -n com.tvtimer.app/.SleepTimerDreamService
```

### Check Floating Widget Service
```bash
adb shell dumpsys activity services | grep FloatingTimerService
```

### Check Overlay Permissions
```bash
adb shell dumpsys package com.tvtimer.app | grep -i overlay
```

## Expected Behavior

### DreamService
- Should appear in system screensaver settings
- Activates when timer completes with "Screensaver" action
- Shows clock, date, weather, and dynamic backgrounds
- Exits on any key press or touch

### Floating Widget
- Appears as small circular overlay in top right
- Expands to show full controls when tapped
- Draggable around the screen
- Shows real-time timer countdown
- Syncs with main app timer state
- Stays on top of other apps

## Common Solutions

1. **Restart the device** - Often fixes permission and service issues
2. **Clear app data** - Resets all settings and permissions
3. **Reinstall the app** - Ensures clean installation
4. **Check Android TV version** - Some features require specific Android versions

## Support

If issues persist:
1. Check the logs: `adb logcat | grep SleepTimer`
2. Verify Android TV version and permissions
3. Test on different Android TV devices if available 