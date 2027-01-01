# Student Study Planner and Focus Timer

**Injibara University · Department of Information Technology**  
**Course:** ITec4103 — Mobile Application Development (Group Project, Option 4)

## Overview
An offline-first Android productivity app built with **Kotlin**, **XML Views (`ConstraintLayout` + Material 3)**, **MVVM**, **SQLite**, and a **Foreground + Bound Service** to help university students plan courses, assignments, exams, and focused study sessions.

## Core Features
- **Courses Management (`CoursesActivity`)** — Add, edit, and delete courses with weekly study goals (hours).
- **Tasks & Deadlines (`AddEditTaskActivity`)** — Create tasks linked to a course with priority (`High`, `Medium`, `Low`), deadline date/time picker, input validation, and reminder scheduling.
- **Daily & Weekly Study Plan (`MainActivity`)** — Filter tasks for **Today** or **This Week**, view summary metrics, mark tasks done, delete tasks, and share your plan.
- **Focus Timer (`FocusTimerActivity` + `FocusTimerService`)** — Study and Break sessions (`1m Demo`, `15m`, `25m`, `45m`) running as a **Started Foreground Service** with a persistent notification (Pause/Resume/Reset actions) and **Bound Service** live countdown display.
- **Notifications & Reminders (`DeadlineReminderReceiver` + `NotificationHelper`)** — Alerts when a session finishes and when a task deadline is near (uses `AlarmManager` + `POST_NOTIFICATIONS` runtime rationale dialog on Android 13+).
- **Progress Summary (`ProgressActivity`)** — Total study time per course vs weekly target with progress bars.
- **Dark Mode & Adjustable Text Size (`SettingsActivity` + `BaseActivity`)** — System/Light/Dark mode and 4 font scales (`Small`, `Normal`, `Large`, `XL`) saved in `SharedPreferences`.
- **Export & Share Plan (`ACTION_SEND`)** — Shares daily or weekly plans as plain text with `ActivityNotFoundException` handling.

## How to Run
1. Open the `StudyPlanner` folder in **Android Studio**.
2. Wait for **Gradle Sync** to finish.
3. Connect an Android phone or start an emulator (**API 26+**).
4. Click **Run ▶** (`Shift + F10`).

## Permissions Used
- `POST_NOTIFICATIONS` (Android 13+): Requested with an explanation dialog before starting timer/deadline notifications.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE`: Keeps the user-initiated study focus timer running in the background.

## Group Members & Roles
1. Birhanu Workayehu — ID: INU1600969 — Role: SQLite database, models, repository & GitHub integration
2. Elias Himanot — ID: INU1702047 — Role: Add/Edit task screen, validation & deadline reminders
3. Dereje Getachew — ID: INU1601071 — Role: Main daily/weekly plan view & `ACTION_SEND` sharing
4. Sewasew Asefa — ID: INU1601572 — Role: `FocusTimerService` (Foreground + Bound) & timer UI
5. Zewudu Dersolign — ID: INU1601856 — Role: Progress summary, settings (dark mode & text size), testing & report
6. Tsion Abel — ID: INU1601692 — Role: Courses management UI/dialog, custom app icon, adaptive layouts & unit tests
