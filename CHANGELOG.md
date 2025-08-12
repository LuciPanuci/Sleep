# Changelog

## [2.0] - 2024-08-12

### Added
- **AlarmManager integration** for reliable background timer execution
- **TimerReceiver** component for automatic action execution
- **Foreground service** for FloatingTimerService to prevent system kills
- **Comprehensive timer state persistence** using SharedPreferences
- **Automatic timer restoration** on app resume/recreation
- **Periodic widget visibility checks** to restore widget if removed
- **Cross-component timer synchronization** between MainActivity and FloatingTimerService

### Changed
- **Replaced CountDownTimer with AlarmManager** for background reliability
- **Converted FloatingTimerService to foreground service** with persistent notification
- **Enhanced timer state management** with proper persistence and restoration
- **Improved widget persistence** with system-exempted foreground service type

### Fixed
- **Timer resetting when app goes to background** - Now persists across app lifecycle
- **App getting lost and not reaching end** - Timer executes actions automatically
- **Widget disappearing during timer operation** - Now stays visible with foreground service
- **Timer not surviving system kills** - AlarmManager ensures completion regardless of app state

### Technical
- Added `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` permissions
- Implemented `systemExempted` foreground service type for higher persistence
- Enhanced error handling and logging throughout timer operations
- Optimized for Android TV memory management patterns

### Testing
- ✅ Verified 90-minute timer with background operation
- ✅ Confirmed automatic screensaver activation
- ✅ Tested app kill scenarios with timer survival
- ✅ Validated widget persistence during extended operation 