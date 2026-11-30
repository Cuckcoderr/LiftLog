# LiftLog

[Download the Android APK](https://github.com/Raaandam/LiftLog/releases/latest/download/LiftLog.apk)

LiftLog is a local workout journal for Android 8.0 and later. Open the folder containing `settings.gradle.kts` in Android Studio, sync Gradle, and run the app module. The project uses Kotlin, Gradle 8.12, Android SDK 35, and a Java 17-compatible toolchain.

## Training

Use **Train → New** to name a routine and select exercises in order. Search by name, equipment or muscle, or use **Custom** to add your own exercise. Start a routine or an empty workout. Tap **Edit** on a set to enter weight and reps, then **Log** when complete. Finish the workout to save the logged sets to history.

The first time you use an exercise, it starts with three editable sets. Subsequent workouts start with the sets from the latest finished session that included that exercise. The previous values stay visible as you edit the current session. An unfinished session resumes after reopening the app. A weight of zero can be used for bodyweight movements.

Open **Settings** to switch kg/lb or add the workout widget. The widget targets the first unfinished set in exercise order. Its weight buttons adjust by 2.5 kg or 5 lb, and its rep buttons adjust by one. **Complete set** logs that set and advances. Finish the workout in the app.

## Build and check

On Windows, run `gradlew.bat assembleDebug testDebugUnitTest`. On macOS or Linux, run `sh gradlew assembleDebug testDebugUnitTest`. Gradle writes the installable debug APK to `app/build/outputs/apk/debug/app-debug.apk`.

Exercise catalog attribution and license are included in `app/src/main/assets`.
