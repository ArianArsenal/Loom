# Changelog

All notable changes to Loom are documented here.

## [1.2] – 2026-12-05

A big daily-life update: habits, a real journal, birthdays and workout achievements, plus a full review of every screen. Updating from 1.1 keeps your data (tested from 1.1's database to this one).

### Added
- **Habits** – daily habits with streaks and a heat-map, a Habits card and a **Today** timeline on Home (habits, due tasks, supplements, skincare, fasting), an evening habits reminder and the habit count on the Today widget.
- **Journal** – Diary is now one entry per day with mood, feelings and a day summary (sleep, workout, calories, water, habits); opens from Calendar days; mood chart and journal streak in Trends; "Journal" app shortcut for today's entry. Private entries are encrypted on the phone.
- **Birthdays** – in Calendar (Gregorian or Jalali), days left, age, notes, reminders, import from contacts.
- **Workout achievements** – medals per exercise, personal records, milestones and a celebration on a new PR.
- **Workouts** – per-set logging with a rest timer, routines, 99 exercises grouped by body part.
- **Health** – fasting history, measurement history, calories bar, edit servings, customizable card order.
- **Home** – reorder cards, date and week strip, quick tasks instead of the agenda.
- **Settings** – Lock Loom with PIN/fingerprint, test reminders, CSV export, restore a safety copy.
- **Spaces** – page actions (pin, duplicate, word count), hub sort and grid view, trash that empties itself after 30 days, Pomodoro timer with its own lengths, database sort/filter/formulas, Kanban and Timeline dragging, Sketch undo and eraser, table header row, image full screen, code language and copy, private spaces with a lock.

### Changed
- One look for cards, buttons and dialogs everywhere; the old Hydration layout is back.
- Persian (Jalali) dates throughout, including task deadlines, widgets and safety copies.

### Fixed
- Locking one Space no longer unlocked every private Space; the crash-recovery prompt can't appear over the app lock.
- Private journal entries stay encrypted inside safety copies; entries that can't be opened on this phone are never overwritten; erasing or importing stops if the safety copy can't be made.
- Opening a day from Calendar could create an empty duplicate journal entry.
- The "new day starts at" hour is now respected by reminders and widgets; Health Undo goes back to the right day.
- Locked Space cards were still editable in places; a Space saved by a newer version could reset a board or table; deleted Pomodoro timers could still ring.
- Older backups import again; many smaller fixes on every screen.

## [1.1] – 2026-11-23

A full bug and performance pass, new daily-use features, and safer backups. Updating from 1.0 keeps your data.

### Added
- **Reminders** – water, supplements, skincare (AM/PM), task deadlines, fasting finished and an evening recap, each with its own time and switch; notification actions (+250 ml, Mark taken, Done).
- **Backups** – ZIP export including images; weekly automatic backups to a chosen folder (latest 5 kept). Older `.json` backups still import.
- **Trends & Streaks** – weight, sleep, calories, protein and water over 7/30/90 days; workout, water, supplement and skincare streaks; Calendar days shaded by activity.
- **Widgets** – Water (one-tap add) and Today (macros, fasting, next task).
- **Health Connect** – sync weight, sleep and water.
- **Food** – favourites, recent foods, copy yesterday's meals, meal templates, full-text search.
- **Workouts** – last session, personal records, pre-filled sets, progress chart.
- **Spaces** – undo/redo, duplicate block, "Linked from" backlinks, nested search, audio recording.
- **Appearance** – Material You colours, pure black (AMOLED), accent colours.
- **Calendar** – optional Jalali calendar with Persian month names; choice of first weekday.

### Fixed
- Future app updates could wipe all data (database migrations were never applied).
- A bad import file could leave the app empty; imports are now validated and all-or-nothing.
- Pages in Spaces gained a hidden nested block every time they were opened (cleaned up automatically).
- Edits in Spaces could be lost when switching quickly between pages.
- Logs went to the wrong day if the app stayed open past midnight; quick taps could overwrite each other.
- Crashes from a 0 supplement interval, a 0 water goal and uneven tables.
- Recurring tasks repeating on the same date, and date pickers choosing the previous day.
- Done tasks are hidden instead of deleted, so Calendar history keeps them.
- PIN is stored hashed with attempt lockout; private spaces' cards no longer appear on Home.
- Typed text in dialogs survives rotation.

## [1.0] – 2026-11-01

First public release.

- **Spaces** – modular pages built from 30+ block types: text & lists, tables, databases, kanban, timeline, calendar, gallery, charts, progress trackers, sketch, code, math, media, cards and nested Spaces.
- **Health** – hydration, nutrition (7,000+ food pantry), workouts, skincare and supplements.
- **Dashboard** – customizable home with daily agenda, nutrition, hydration and pinned cards.
- **Calendar** – events, tasks, checklists and a per-day health summary.
- **Diary & Notes** – tagged, searchable notes with PIN lock.
- **Privacy** – fully offline, PIN & biometric lock, JSON export / import.
