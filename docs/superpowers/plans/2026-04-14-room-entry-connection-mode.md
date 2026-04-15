# Room Entry Connection Mode Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add create/join mode dialogs to the room entry screen so local actions still work, LAN join can use a manual IP, and remote options remain placeholders.

**Architecture:** Keep room-entry state in `RoomEntryViewModel`, keep navigation and repository orchestration in `AppNavHost`, and introduce a small remote repository factory for manual LAN addresses. Local and networked actions are selected per button path instead of globally for the whole app.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation Compose, coroutines, Retrofit, OkHttp, JUnit, Compose UI tests.

---

### Task 1: Add room-entry dialog state

**Files:**
- Modify: `app/src/main/java/com/mumu/game/ui/state/RoomEntryUiState.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/viewmodel/RoomEntryViewModel.kt`
- Create: `app/src/test/java/com/mumu/game/ui/viewmodel/RoomEntryViewModelTest.kt`

- [x] **Step 1: Write failing state tests**
- [x] **Step 2: Run the new test class to verify RED**
- [x] **Step 3: Add dialog/server-address state and view model methods**
- [x] **Step 4: Run the state tests to verify GREEN**

Task 1 note: Added room-entry dialog visibility, manual server address state, and a reserved LAN list with unit test coverage.

### Task 2: Add room-entry dialogs and placeholder actions

**Files:**
- Modify: `app/src/main/java/com/mumu/game/ui/screen/RoomEntryScreen.kt`
- Create: `app/src/androidTest/java/com/mumu/game/ui/screen/RoomEntryScreenTest.kt`

- [x] **Step 1: Write failing Compose tests for create/join dialogs**
- [x] **Step 2: Run the Compose tests to verify RED**
- [x] **Step 3: Implement the dialogs, manual LAN address input, and callback wiring**
- [x] **Step 4: Run the Compose tests to verify GREEN**

Task 2 note: Implemented create/join mode dialogs, manual LAN address entry, and placeholder callbacks in `RoomEntryScreen`. Verified on 2026-04-15 with `.\gradlew.bat --% -Pandroid.testInstrumentationRunnerArguments.class=com.mumu.game.ui.screen.RoomEntryScreenTest :app:connectedDebugAndroidTest` against emulator `sdk_gphone64_x86_64`.

### Task 3: Add repository factory and action-scoped routing

**Files:**
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteRepositoryFactory.kt`
- Modify: `app/src/main/java/com/mumu/game/navigation/AppNavHost.kt`
- Modify: `app/src/androidTest/java/com/mumu/game/navigation/AppNavHostTest.kt`

- [x] **Step 1: Write failing navigation tests for local create/local join/LAN join and remote placeholders**
- [x] **Step 2: Run the navigation tests to verify RED**
- [x] **Step 3: Implement manual-address repository selection and placeholder message routing**
- [x] **Step 4: Run the navigation tests to verify GREEN**

Task 3 note: Added `RemoteRepositoryFactory` and action-scoped repository routing in `AppNavHost`, with navigation coverage for local create, local join, LAN join, and remote placeholder messaging. Verified on 2026-04-15 with `.\gradlew.bat --% -Pandroid.testInstrumentationRunnerArguments.class=com.mumu.game.navigation.AppNavHostTest :app:connectedDebugAndroidTest`.

### Task 4: Verify end-to-end entry behavior

**Files:**
- Modify: `app/src/androidTest/java/com/mumu/game/MainActivitySmokeTest.kt`

- [x] **Step 1: Update the smoke test to pass through the create/join dialogs**
- [x] **Step 2: Run the targeted Android/unit tests**
- [x] **Step 3: Fix regressions if any**
- [x] **Step 4: Summarize verification and leave future LAN discovery hooks untouched**

Task 4 note: Narrowed the smoke coverage to the real app launch path through the updated room-entry connection dialogs, while leaving future LAN discovery hooks untouched. Verified on 2026-04-15 with `.\gradlew.bat :app:testDebugUnitTest --tests "com.mumu.game.ui.viewmodel.RoomEntryViewModelTest"` and `.\gradlew.bat --% -Pandroid.testInstrumentationRunnerArguments.class=com.mumu.game.ui.screen.RoomEntryScreenTest,com.mumu.game.navigation.AppNavHostTest,com.mumu.game.MainActivitySmokeTest :app:connectedDebugAndroidTest`.
