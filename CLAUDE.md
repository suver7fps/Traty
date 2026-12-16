# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Traty is a personal expense tracker for Android (Kotlin + Jetpack Compose, single `:app` module, package `app.traty`). It replaces a Google Sheet the owner used for 2026: daily rows, one column per category, monthly totals and per-category bar charts. The UI is in Russian. The target device is the owner's Pixel 7 Pro (minSdk 33, dynamic Material You colors).

## Commands

```bash
./gradlew :app:assembleDebug
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
~/Library/Android/sdk/platform-tools/adb shell am start -n app.traty/.MainActivity
~/Library/Android/sdk/platform-tools/adb logcat -d -b crash   # check for crashes after launch
```

There are no tests and no lint setup. To verify UI changes, install on the device and take screenshots with `adb exec-out screencap -p`. The phone is often locked: check `dumpsys window | grep isKeyguardShowing` and ask the owner to unlock it. `adb shell input text` cannot type Cyrillic.

## Build constraints

- AGP 9.5.1 with its built-in Kotlin support (no `kotlin-android` plugin), plus `org.jetbrains.kotlin.plugin.compose` 2.4.21 and Gradle 9.9.1, matching the owner's other Pixel project.
- The installed SDK platform is android-37.0. Compose `material3` 1.5.0 / `ui` 1.13.x require compileSdk 37.1, so they are pinned at `material3:1.4.0` and `ui`/`foundation:1.12.1`. Don't bump them unless the 37.1 platform is installed.
- No dependencies beyond activity-compose, material3, ui and foundation: no Room, no navigation, no icon pack, no charting library. Icons in the UI are emoji, and charts are drawn on `Canvas`.

## Architecture

- **Data model** (`Model.kt`): one immutable `AppData` holds `startBalance`/`startDay`, `currency`, an ordered list of `Category`, all `Tx` rows and `nextId`. A `Tx.day` is `LocalDate.toEpochDay()` as an `Int`. Income is not a separate type: a transaction is income when its category has `income = true` (`AppData.incomeIds`).
- **Balance («ликвидность»)**: `startBalance + income − expenses` for transactions dated on or after `startDay` (`balanceThrough`). It mirrors the spreadsheet's running balance column, so it must keep matching that logic.
- **Persistence** (`Store.kt`): the whole `AppData` is serialized with `org.json` to `filesDir/data.json` and written atomically (tmp file + rename) on every change. `Store.data` is Compose `mutableStateOf`, so all screens recompose from it. Every mutation goes through `Store.update { }`. A corrupt file is renamed to `data.corrupt-*.json`, never overwritten. The JSON keys are short (`d`, `c`, `a`, `e`, `n`); keep `appDataFromJson` backward compatible, since backups made by the app are restored through it.
- **Formula amounts** (`Util.kt`, `Expr`): amounts can be entered as arithmetic (`2083.22-350`, `81*2+99`), the same way the sheet used cell formulas. The evaluated value goes in `amount`; the normalized expression is kept in `Tx.expr` only when it contains operators. `TxEditor` has its own keypad instead of the system keyboard so that `+ − ×` are available.
- **Navigation** (`MainActivity.kt`): a bottom `NavigationBar` with an integer tab index (Журнал / Сводка / Категории / Ещё) plus one `TxEditor` bottom sheet for add/edit. There is no nav library and no ViewModel; `Store` is created in `onCreate`.
- **Summary** (`StatsScreen.kt` + `Charts.kt`): a `Period` (week/month/quarter/year/all/custom) is split into buckets: by day up to 31 days, by week up to 120 days, otherwise by month. Category selection is a `Set<String>`, where empty means "all". Tapping a category row focuses on it alone, which reproduces the sheet's per-category charts, and the checkboxes combine several. `BarChart` is stacked by default and `grouped = true` draws income vs spending side by side.

## Private data

`app/src/main/assets/seed.json` contains the owner's real 2026 spending and income, imported from the spreadsheet. It is gitignored and must never be committed: the repository (github.com/suver7fps/Traty) is public. `Store` loads the seed only on first launch when `data.json` doesn't exist, and starts with empty `AppData()` if the asset is missing. The existing data on the phone lives in `data.json`, so reinstalling with `install -r` keeps it.
