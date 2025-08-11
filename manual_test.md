# Sleep Timer Manual Test Guide

## Issues Found and Fixed

### 1. Missing Permissions
- Added `WRITE_SECURE_SETTINGS` permission for system commands
- Added `WAKE_LOCK` permission for background timer operation

### 2. Silent Exception Handling
- Added proper logging with `Log.d()` and `Log.e()`
- Added user feedback with `Toast` messages
- Added exit code checking for system commands

### 3. Timer State Management
- Improved timer state persistence
- Added better error handling for timer completion

## Test Steps

### Quick Test (Debug Mode)
1. Set `debugMode = true` in MainActivity.kt
2. Build and install the app
3. Select "Screensaver" action (easiest to test)
4. Press any timer button - it will now run for seconds instead of minutes
5. Watch the timer countdown
6. When timer completes, check if screensaver activates

### Full Test
1. Set `debugMode = false` in MainActivity.kt
2. Build and install the app
3. Test each action:
   - **Screensaver**: Should show custom overlay or system screensaver
   - **Sleep Mode**: Should send sleep key or go to home screen
   - **Shutdown TV**: Should attempt shutdown or send power key

### Logcat Monitoring
Run this command to monitor logs:
```bash
adb logcat | grep SleepTimer
```

Expected log messages:
- "Starting timer for X seconds"
- "Executing selected action: X"
- "Successfully executed: [Action Name]"
- Or error messages if actions fail

### Common Issues and Solutions

1. **Timer doesn't execute action**: Check permissions and logcat for errors
2. **System commands fail**: Device may not have root access or proper permissions
3. **App gets killed**: Timer state should persist and restore on app resume

## Debug Mode
To enable quick testing, set `debugMode = true` in MainActivity.kt. This will:
- Run timers in seconds instead of minutes
- Add more detailed logging
- Show toast messages for all actions

## Testing Commands
```bash
# Build and install
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Monitor logs
adb logcat | grep SleepTimer

# Launch app
adb shell am start -n com.tvtimer.app/.MainActivity
``` 