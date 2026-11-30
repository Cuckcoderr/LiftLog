# LiftLog

LiftLog is an offline workout journal for Android. It records what you actually lifted, plans your training as a repeating cycle, and shows whether your volume, weights and body weight are moving the way you want.

- Android 8.0 (API 26) or later
- No account, no network permission, no ads; data stays on the device
- Kotlin with plain Android views and SQLite; no runtime libraries to add

[Download LiftLog for Android](https://github.com/Raaandam/LiftLog/releases/latest/download/LiftLog.apk) or [open the release page](https://github.com/Raaandam/LiftLog/releases/latest) for the Android Studio project.

## Contents

- [Quick start](#quick-start)
- [Exercises](#exercises)
- [Routines](#routines)
- [Cycles](#cycles)
- [Logging a workout](#logging-a-workout)
- [Punctuality](#punctuality)
- [Progress graphs](#progress-graphs)
- [Home screen widgets](#home-screen-widgets)
- [History and settings](#history-and-settings)
- [Your data](#your-data)
- [Build and run](#build-and-run)
- [Test data](#test-data)
- [Project layout](#project-layout)
- [Credits](#credits)

## Quick start

1. **Train → Routines → + New**: name a workout, add its exercises, set the sets and reps, and save.
2. **Train → Cycles → + New**: lay your routines and rest days out over as many days as you like, and pick the date of day 1.
3. On the Train screen, tap **Start** on today's routine. Enter weights and reps, tick each set, then **Finish workout**.
4. Open **Progress** to see your circles and graphs, and add widgets from **Settings**.

The bottom bar switches between **Train**, **Progress**, **History** and **Library**.

## Exercises

The library holds more than 700 exercises with their main muscle and equipment. Search by name, muscle or equipment, or filter with the muscle chips. The same list appears when you add an exercise to a routine or a running workout. Use **+ Custom exercise** to add your own.

## Routines

A routine is one workout: an ordered list of exercises, each with its sets and the target reps of every set. Sets within an exercise may have different reps (for example 8, 8, 8, 6). Reorder exercises with ↑ and remove them with ✕.

New exercises are prefilled with 3 sets of 10 reps. Change that default in **Settings**; you can always override it in a routine or while logging.

## Cycles

A cycle is a repeating plan of any length; it does not have to be a week.

- Each day holds one or more routines, or none for a rest day. For example: Push, then Pull + Core, then Legs, then rest.
- The cycle follows the calendar. You choose the date day 1 falls on, and it moves to the next day at midnight, whether or not you trained.
- Only one cycle is active at a time. Use **Use** to switch.
- Editing or switching a cycle applies from today. Past days keep what was planned then.
- Deleting a cycle keeps your routines and workout history.

### Making up a missed workout

On a rest day, the Train screen and the logging widget offer routines you missed in the previous 14 days. Starting one from there counts it toward the day you missed.

## Logging a workout

Start one of today's routines, any saved routine, or **Start empty workout**.

- Every set has its own weight, reps and tick. Use − and +, or type the value. The amount − and + change a weight by is set in **Settings**.
- A new weight carries down to the unticked sets below that had the same weight.
- Ticking a set locks it. Long press a locked set to edit it again.
- Add or remove sets with the **Sets** control.
- Add exercises, or remove one with ✕. This changes the current workout only, never the routine.
- **Finish workout** saves the ticked sets and drops the rest. **Discard workout** saves nothing.

Prefilled values:

| Started from | Sets and reps | Weight |
|---|---|---|
| A routine | From the routine | From the last time you did the exercise |
| An empty workout | From the last time, otherwise the defaults | From the last time |

## Punctuality

The Progress screen and the punctuality widget show one circle for each day of the **current** pass through the cycle, from its day 1 to its last day. Tap a circle in the app for details.

| Circle | Meaning |
|---|---|
| Green, filled | Every routine for the day was completed |
| Yellow, bottom half | Completed with a planned exercise dropped, or a rest day used to make up a workout |
| Yellow, filled clockwise | Some of the day's routines were completed; the filled share matches |
| Red, empty | Missed |
| Red with a U-turn | Missed, then made up on a rest day |
| Grey, filled | Rest day |
| Outline in the theme colour | Today, still to do |
| Faint | Still to come |

How a day is judged:

- A workout counts when it is one of that day's planned routines, started on that day or started as a make-up for it.
- Adding exercises does not change the circle. A planned exercise with no logged set counts as dropped.
- Empty workouts, and routines that were not planned for the day, do not count.

## Progress graphs

Each graph plots a value against the date.

| Graph | One point per | Value |
|---|---|---|
| Body weight | Measurement | Body weight on the date it was taken |
| Cycle volume | Pass through a cycle, dated from its day 1 | Total volume of the routine workouts in that pass |
| Routine volume | Workout of that routine | Weight × reps over every set |
| Exercise volume | Workout | Weight × reps of that exercise |
| Max weight | Workout | Heaviest set |
| Estimated 1RM | Workout | Highest estimate from any set |
| Reps | Workout | Total reps, offered for exercises logged only at zero weight |

Exercise graphs are listed for every exercise saved in a routine, and include sets logged in empty workouts.

**Options:** 3 months, 6 months, 1 year, all time, or custom dates from a calendar. Two tick boxes add segments joining the points and a best fit curve (a straight line for two or three dates, a quadratic from four). The data is dimmed while the curve is shown. Touch or drag across a graph to read a point.

**Estimated 1RM:** each set's weight is divided by the share of a one-rep max that its rep count represents (100% for 1 rep, 89% for 5, 75% for 10, and 50% from 30 reps). The full table is in [`Metrics.kt`](app/src/main/java/com/liftlog/app/Metrics.kt). Sets without weight give no estimate. The result is an estimate, not a tested maximum.

Body weight can be logged with today's date or an earlier one. Long press an entry in the list to delete it.

## Home screen widgets

Add widgets from **Settings**, or touch and hold the home screen and choose **Widgets**.

| Widget | What it does |
|---|---|
| **Log workout** | Starts today's routines, or a make-up on rest days. Shows one exercise at a time with ‹ › to move between them. Adjusts weight and reps, logs and undoes sets, lists the sets logged for the exercise on show, removes exercises and finishes. Remove and Finish need a second tap. **+ Add** opens the exercise list in the app. |
| **Punctuality** | The circles for the current pass through the cycle. |
| **Graph** | A stack of graphs, each with its own duration and tick boxes. The arrows move between them. **Edit** changes, adds, reorders and removes graphs. Tap a graph to open it in the app. |
| **Body weight** | Starts from your last reading. Adjust by 1 or 0.1, log it, and undo if needed. Tap the number to type it in the app. |

On a graph screen in the app, **Add this graph to a widget** adds it to an existing graph widget or creates a new one. All widgets can be resized and follow the app's colour theme.

## History and settings

**History** lists finished workouts with their set count and volume. Open one to see every set, or to repeat it.

**Settings** offers:

- 13 two-colour themes, dark and light
- kg or lb; saved weights are converted when you switch
- the weight step for each unit (2.5 kg and 5 lb by default)
- the prefilled number of sets and reps
- buttons to add widgets

## Your data

Everything is stored in a private SQLite database on the device. Android backup is turned off, so **uninstalling the app or clearing its storage deletes your history**. Installing a newer build over an older one keeps it, and databases from earlier versions are upgraded automatically. An upgraded database may not open in an older build.

## Build and run

Requirements:

- JDK 17 through 27 (the app targets Java 17 bytecode)
- Android SDK 35
- The included wrapper downloads Gradle 9.9.3; the build uses Android Gradle plugin 9.5.3 and Kotlin 2.4.21

In Android Studio, open the folder containing `settings.gradle.kts`, sync Gradle and run the `app` module.

From a terminal, with `JAVA_HOME` set and the SDK path in `ANDROID_HOME` or `local.properties`:

```powershell
# Windows
.\gradlew.bat assembleDebug testDebugUnitTest
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

```sh
# macOS or Linux
sh gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The tests run on the computer with Robolectric, so they need no device.

`lintDebug` currently fails on one known error, `UnspecifiedRegisterReceiverFlag` in `MainActivity.kt`, reported for the receiver registration used below Android 13.

## Test data

**An APK you build does not come with test data.** A fresh install starts with the exercise library only: no routines, cycles, workouts or body weights. The generator is test code, which is not packaged into the APK, and data reaches a device only when you run the script below.

A PowerShell script fills a device with about a month of made-up history ending today, for trying every feature:

```powershell
testdata\load.ps1 -Install        # build, install, and load a training day
testdata\load.ps1 -Today rest     # a rest day with workouts to make up
```

**It erases the app's workouts, routines, cycles and body weights on that device.** It needs a debug build. See [`testdata/README.md`](testdata/README.md) for what the data contains.

## Project layout

App source is in `app/src/main/java/com/liftlog/app`.

| File | Contents |
|---|---|
| `Journal.kt` | Database, upgrades, routines, cycles, calendar states, logging and graph data |
| `MainActivity.kt` | Navigation and screen state |
| `PlanScreens.kt` | Train screen, routine and cycle editors |
| `WorkoutScreen.kt` | Live logging |
| `ProgressScreens.kt` | Punctuality, graph and body weight screens |
| `RecordScreens.kt` | History and settings |
| `ExerciseList.kt` | Library and exercise picker |
| `Attendance.kt`, `Chart.kt` | Drawing of circles and graphs |
| `Metrics.kt` | One-rep max, best fit and graph settings |
| `Theme.kt`, `Ui.kt` | Colours and shared controls |
| `widget/` | The four widgets and the graph widget's setup screen |

Tests are in `app/src/test`: `WorkoutTest.kt` covers behaviour, and `TestDataGenerator.kt` builds the test data.

## Credits

The exercise catalog comes from [free-exercise-db](https://github.com/yuhonas/free-exercise-db), released into the public domain. Its source revision and license are in [`app/src/main/assets`](app/src/main/assets).
