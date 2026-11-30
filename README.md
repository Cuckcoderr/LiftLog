# LiftLog

[Download the Android APK](https://github.com/Raaandam/LiftLog/releases/latest/download/LiftLog.apk)

LiftLog is a local workout journal for Android 8.0 and later. Open the folder containing `settings.gradle.kts` in Android Studio, sync Gradle, and run the app module. The project uses Kotlin, Gradle 9.9.3, Android Gradle plugin 9.5.3, Android SDK 35, and JDK 17 through 27 (the app targets Java 17 bytecode).

## Routines and cycles

A routine is one workout. Use **Train → Routines → New**, name it, add exercises and set the number of sets and the reps for each set.

A cycle repeats over any number of days. Each day holds one or more routines, or none for a rest day. The cycle follows the calendar: pick the date day 1 falls on, and it moves to the next day at midnight. Changes to a cycle apply from today; past days keep what was planned then.

## Logging

Start a routine or an empty workout. Each set has its own weight, reps and tick. Use − and + or type a value. A new weight carries down to the unticked sets below that had the same weight. Tick a set to lock it, and long press a locked set to edit it. Finishing saves only the ticked sets. During a workout you can add exercises, or remove one with ✕; this changes that workout only, never the routine.

Routines supply their own sets and reps. In an empty workout, an exercise starts with the sets from the last finished workout that included it, or with the defaults (3 sets of 10, changeable in **Settings**). Weights are prefilled from the last time.

## Punctuality

| Circle | Meaning |
|---|---|
| Green, filled | Every routine for the day was completed |
| Yellow, bottom half | Completed with a planned exercise dropped, or a rest day used to make up a workout |
| Yellow, filled clockwise | Some of the day's routines were completed |
| Red, empty | Missed |
| Red with a U-turn | Missed, then made up on a rest day |
| Grey | Rest day |
| Outline in the theme colour | Today, still to do |

A workout counts for a day when it is that day's planned routine, started on that day. On a rest day, the Train screen and the logging widget offer to make up routines missed in the previous 14 days. Adding exercises does not affect the circle. A planned exercise with no logged set counts as dropped. Empty workouts do not count.

## Progress

Graphs plot values against dates for body weight, each routine's volume (weight × reps), each cycle's volume per pass, and, for every exercise saved in a routine, volume, maximum weight and estimated one-rep max per workout. Exercises logged only at zero weight also show reps. Choose 3 months, 6 months, 1 year, all time or custom dates, and tick joining segments or a best fit curve (a straight line for two or three dates, a quadratic from four). The one-rep max follows [`1 rep max logic.md`](1%20rep%20max%20logic.md).

## Widgets

- **Log workout:** starts today's routines, shows one exercise at a time with ‹ › to move between them, and logs, undoes, adds and removes. Remove and Finish need a second tap. Adding an exercise opens the app's exercise list.
- **Punctuality:** the recent weeks of circles.
- **Graph:** any graph with its own duration and tick boxes.

**Settings** also switches kg/lb and offers 13 two-colour themes.

## Build and check

On Windows, run `gradlew.bat assembleDebug testDebugUnitTest`. On macOS or Linux, run `sh gradlew assembleDebug testDebugUnitTest`. Gradle writes the installable debug APK to `app/build/outputs/apk/debug/app-debug.apk`.

Exercise catalog attribution and license are included in `app/src/main/assets`.
