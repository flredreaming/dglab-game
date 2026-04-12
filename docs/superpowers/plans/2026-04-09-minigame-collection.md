# 小游戏集合 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a local-first two-player mini-game flow with room creation/joining, ready/start gating, a 3-round random game, optional auto-continue, and a stub QR action interface.

**Architecture:** Use a single-app Compose UI with Navigation Compose, ViewModels for screen state, a repository interface for room and match operations, and a local in-memory backend that simulates the future server. Keep QR actions behind a separate controller interface so game results remain decoupled from device control.

**Tech Stack:** Kotlin, Jetpack Compose, Navigation Compose, StateFlow, Coroutines, local in-memory repository, JUnit4, Compose UI tests.

---

## Progress Snapshot

- Completed: Task 1, Task 2, Task 3, Task 4, Task 6
- Largely completed: Task 5
- Verified on real device: app install, launcher start, and `MainActivitySmokeTest`
- Delivered in Task 6: room flow, match flow, round-confirm flow, 15-second auto-continue countdown, and third-round confirmation before match end
- Known remaining issue: QR bind page shell still has one placeholder behavior mismatch and should be cleaned up in a follow-up

> 当前仓库已经完成初始化。下面保留提交步骤是为了继续分任务执行时复用。

## File Structure

- `app/src/main/java/com/mumu/game/MainActivity.kt`: App 入口，承载导航宿主
- `app/src/main/java/com/mumu/game/navigation/`: 类型安全路由与 `NavHost`
- `app/src/main/java/com/mumu/game/domain/model/`: 游戏、房间、玩家、回合领域模型
- `app/src/main/java/com/mumu/game/domain/repository/`: 仓库与二维码控制接口
- `app/src/main/java/com/mumu/game/data/local/`: 本地内存假服务端实现
- `app/src/main/java/com/mumu/game/ui/state/`: 各页面 UI 状态
- `app/src/main/java/com/mumu/game/ui/viewmodel/`: 页面 ViewModel
- `app/src/main/java/com/mumu/game/ui/screen/`: Compose 页面
- `app/src/test/java/com/mumu/game/`: 单元测试
- `app/src/androidTest/java/com/mumu/game/`: Compose/UI 测试

### Task 1: Add dependencies and app shell

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/java/com/mumu/game/MainActivity.kt`

- [ ] **Step 1: Write the failing dependency expectations**

Plan the exact dependency additions needed for navigation, lifecycle-aware Compose collection, and serialization.

```toml
[versions]
navigationCompose = "2.8.5"
lifecycleRuntimeCompose = "2.8.6"
serializationJson = "1.7.3"

[libraries]
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }
androidx-lifecycle-runtime-compose = { group = "androidx.lifecycle", name = "lifecycle-runtime-compose", version.ref = "lifecycleRuntimeCompose" }
kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "serializationJson" }
```

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    kotlin("plugin.serialization") version "2.0.21"
}

dependencies {
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.serialization.json)
}
```

- [ ] **Step 2: Run the debug build before app shell changes**

Run: `./gradlew.bat assembleDebug`
Expected: passes with the current placeholder app, confirming the baseline.

- [ ] **Step 3: Add a minimal app root composable in `MainActivity.kt`**

Replace the sample greeting host with an `AppRoot()` call so the rest of the tasks have a stable entry point.

```kotlin
setContent {
    GameTheme {
        AppRoot()
    }
}
```

- [ ] **Step 4: Run the build again to verify the baseline still passes**

Run: `./gradlew.bat assembleDebug`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/mumu/game/MainActivity.kt
git commit -m "build: add app shell dependencies"
```

### Task 2: Create domain models and contracts

**Files:**
- Create: `app/src/main/java/com/mumu/game/domain/model/GameDefinition.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/GameOutcome.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/Player.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/Room.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/RoomStatus.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/RoundResult.kt`
- Create: `app/src/main/java/com/mumu/game/domain/model/MatchSession.kt`
- Create: `app/src/main/java/com/mumu/game/domain/repository/GameRepository.kt`
- Create: `app/src/main/java/com/mumu/game/domain/repository/QrActionController.kt`
- Test: `app/src/test/java/com/mumu/game/domain/model/ModelSanityTest.kt`

- [ ] **Step 1: Write the failing model sanity test**

```kotlin
package com.mumu.game.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelSanityTest {
    @Test
    fun gameOutcome_hasThreeValues() {
        assertEquals(3, GameOutcome.entries.size)
    }
}
```

- [ ] **Step 2: Run the targeted test to confirm it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.domain.model.ModelSanityTest`
Expected: fail because the models are not defined yet.

- [ ] **Step 3: Implement the core enums and data classes**

Use immutable Kotlin data classes only.

```kotlin
enum class GameOutcome { WIN, LOSE, DRAW }

enum class RoomStatus {
    WAITING,
    READY,
    PLAYING,
    ROUND_CONFIRMING,
    FINISHED,
}
```

```kotlin
data class GameDefinition(
    val id: String,
    val name: String,
    val description: String,
)

data class Player(
    val id: String,
    val name: String,
    val isHost: Boolean,
    val isReady: Boolean = false,
    val continueConfirmed: Boolean = false,
)
```

```kotlin
interface GameRepository {
    fun getGameList(): List<GameDefinition>
    fun createRoom(gameId: String, playerName: String): Room
    fun joinRoom(roomId: String, playerName: String): Room
    fun getRoom(roomId: String): Room
    fun observeRoom(roomId: String): Flow<Room>
    fun setReady(roomId: String, playerId: String, isReady: Boolean): Room
    fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room
    fun startMatch(roomId: String, playerId: String): Room
    fun confirmNextRound(roomId: String, playerId: String): Room
    fun playNextRound(roomId: String): Room
    fun finishMatch(roomId: String): Room
    fun resetRoomForNextMatch(roomId: String): Room
}

interface QrActionController {
    fun dispatchMatchResult(roomId: String, result: GameOutcome)
}
```

- [ ] **Step 4: Run the sanity test again**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.domain.model.ModelSanityTest`
Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/mumu/game/domain app/src/test/java/com/mumu/game/domain/model/ModelSanityTest.kt
git commit -m "feat: add game domain models"
```

### Task 3: Implement the local in-memory backend

**Files:**
- Create: `app/src/main/java/com/mumu/game/data/local/LocalGameRepository.kt`
- Create: `app/src/main/java/com/mumu/game/data/local/LocalQrActionController.kt`
- Test: `app/src/test/java/com/mumu/game/data/local/LocalGameRepositoryTest.kt`

- [ ] **Step 1: Write repository tests for the room flow**

```kotlin
package com.mumu.game.data.local

import org.junit.Test

class LocalGameRepositoryTest {
    @Test fun createRoom_marksCreatorAsHostAndNotReady() {}
    @Test fun joinRoom_addsSecondPlayerWhenRoomExists() {}
    @Test fun startMatch_requiresBothPlayersReady() {}
    @Test fun playThreeRounds_producesFinalResult() {}
    @Test fun resetRoomForNextMatch_clearsReadyFlags() {}
}
```

- [ ] **Step 2: Run the repository test to confirm it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.local.LocalGameRepositoryTest`
Expected: fail because the repository implementation does not exist yet.

- [ ] **Step 3: Implement `LocalGameRepository` with a synchronized room map**

Use a private `MutableMap<String, Room>` and keep transitions explicit.

Required behavior:
- room IDs are short uppercase strings
- room size is capped at 2
- host is the creator
- `startMatch` only succeeds when both players are ready
- each `playNextRound` produces random values and round outcomes
- after round 3 the room stores a final summary and resets transient round state

- [ ] **Step 4: Implement `LocalQrActionController` as a testable stub**

Keep the last dispatched pair of `roomId` and `GameOutcome` in memory for assertions.

```kotlin
class LocalQrActionController : QrActionController {
    var lastDispatch: Pair<String, GameOutcome>? = null
        private set

    override fun dispatchMatchResult(roomId: String, result: GameOutcome) {
        lastDispatch = roomId to result
    }
}
```

- [ ] **Step 5: Run repository tests again**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.local.LocalGameRepositoryTest`
Expected: pass.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/data/local app/src/test/java/com/mumu/game/data/local/LocalGameRepositoryTest.kt
git commit -m "feat: add local game backend"
```

### Task 4: Add screen UI state and ViewModels

**Files:**
- Create: `app/src/main/java/com/mumu/game/ui/state/GameSelectUiState.kt`
- Create: `app/src/main/java/com/mumu/game/ui/state/RoomEntryUiState.kt`
- Create: `app/src/main/java/com/mumu/game/ui/state/RoomUiState.kt`
- Create: `app/src/main/java/com/mumu/game/ui/state/MatchUiState.kt`
- Create: `app/src/main/java/com/mumu/game/ui/viewmodel/GameSelectViewModel.kt`
- Create: `app/src/main/java/com/mumu/game/ui/viewmodel/RoomEntryViewModel.kt`
- Create: `app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt`
- Create: `app/src/main/java/com/mumu/game/ui/viewmodel/MatchViewModel.kt`
- Test: `app/src/test/java/com/mumu/game/ui/viewmodel/RoomViewModelTest.kt`

- [ ] **Step 1: Write the failing ViewModel test**

```kotlin
package com.mumu.game.ui.viewmodel

import org.junit.Test

class RoomViewModelTest {
    @Test fun createRoom_updatesUiStateWithRoomId() {}
    @Test fun joinRoom_missingRoom_emitsMessage() {}
    @Test fun toggleAutoContinue_updatesUiState() {}
    @Test fun startButton_onlyEnabledWhenBothReadyAndHost() {}
}
```

- [ ] **Step 2: Run the ViewModel test to confirm it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.ui.viewmodel.RoomViewModelTest`
Expected: fail because the ViewModel and UI state types do not exist.

- [ ] **Step 3: Implement immutable UI state objects**

```kotlin
data class RoomUiState(
    val roomId: String = "",
    val gameName: String = "",
    val players: List<Player> = emptyList(),
    val autoContinueEnabled: Boolean = true,
    val canStart: Boolean = false,
    val isCurrentUserHost: Boolean = false,
    val currentMatch: MatchSession? = null,
    val message: String? = null,
)
```

- [ ] **Step 4: Implement ViewModels with `StateFlow` and `SharedFlow`**

Follow the repo guidance:
- private `MutableStateFlow`
- public `StateFlow`
- `collectAsStateWithLifecycle()` on the UI side
- transient navigation or toast events through `MutableSharedFlow(replay = 0)`

- [ ] **Step 5: Run ViewModel tests again**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.ui.viewmodel.RoomViewModelTest`
Expected: pass.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/ui/state app/src/main/java/com/mumu/game/ui/viewmodel app/src/test/java/com/mumu/game/ui/viewmodel/RoomViewModelTest.kt
git commit -m "feat: add room and match viewmodels"
```

### Task 5: Build typed navigation and page skeletons

**Files:**
- Create: `app/src/main/java/com/mumu/game/navigation/AppDestination.kt`
- Create: `app/src/main/java/com/mumu/game/navigation/AppNavHost.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/GameSelectScreen.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/RoomEntryScreen.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/RoomScreen.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/MatchScreen.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/RoundConfirmScreen.kt`
- Create: `app/src/main/java/com/mumu/game/ui/screen/BindQrScreen.kt`
- Test: `app/src/androidTest/java/com/mumu/game/navigation/AppNavHostTest.kt`

- [ ] **Step 1: Write the failing navigation test**

```kotlin
package com.mumu.game.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class AppNavHostTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun startDestination_showsRandomGameCard() {
        composeRule.onNodeWithText("随机比大小").assertIsDisplayed()
    }
}
```

- [ ] **Step 2: Run the test to confirm it fails**

Run: `./gradlew.bat connectedDebugAndroidTest --tests com.mumu.game.navigation.AppNavHostTest`
Expected: fail because the app navigation host does not exist.

- [ ] **Step 3: Implement typed destinations and `AppNavHost`**

```kotlin
@Serializable object GameSelectDestination
@Serializable data class RoomEntryDestination(val gameId: String)
@Serializable data class RoomDestination(val roomId: String)
@Serializable data class MatchDestination(val roomId: String)
@Serializable data class RoundConfirmDestination(val roomId: String)
@Serializable data class BindQrDestination(val roomId: String)
```

- [ ] **Step 4: Implement stateless page skeletons with callback parameters**

Each screen should follow state hoisting and expose only:
- state
- event callbacks
- `modifier: Modifier = Modifier`

- [ ] **Step 5: Run the navigation test again**

Run: `./gradlew.bat connectedDebugAndroidTest --tests com.mumu.game.navigation.AppNavHostTest`
Expected: pass.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/navigation app/src/main/java/com/mumu/game/ui/screen app/src/androidTest/java/com/mumu/game/navigation/AppNavHostTest.kt
git commit -m "feat: add app navigation and screen shells"
```

### Task 6: Implement room, match, and round-confirm flows

**Files:**
- Modify: `app/src/main/java/com/mumu/game/ui/screen/RoomScreen.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/screen/MatchScreen.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/screen/RoundConfirmScreen.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/viewmodel/MatchViewModel.kt`
- Test: `app/src/androidTest/java/com/mumu/game/MainActivitySmokeTest.kt`

- [ ] **Step 1: Write a smoke test for the critical user path**

Test the visible shell states only:
- home shows `随机比大小`
- room page shows `房间 ID`
- room page shows `开始游戏`
- round confirm page shows `继续` and `自动继续`

- [ ] **Step 2: Run the smoke test to confirm it fails**

Run: `./gradlew.bat connectedDebugAndroidTest --tests com.mumu.game.MainActivitySmokeTest`
Expected: fail until the new flow is connected end to end.

- [ ] **Step 3: Finish the room page interactions**

Implement:
- create room success navigation
- join room by input room ID
- ready toggle
- host-only start button enablement
- QR bind button navigation
- auto-continue toggle on room page

- [ ] **Step 4: Finish the match and round-confirm interactions**

Implement:
- fixed 3-round progression
- per-round `WIN` / `LOSE` / `DRAW`
- 15-second timer when auto-continue is enabled
- immediate transition when both players confirm
- timer cancellation when auto-continue is turned off mid-wait
- direct room return after round 3 with final summary

- [ ] **Step 5: Dispatch the final result to the QR controller before returning**

Use the final match outcome only once per match.

```kotlin
val finalResult = repository.getRoom(roomId).lastMatchSummary?.finalResult ?: return
qrActionController.dispatchMatchResult(roomId, finalResult)
```

- [ ] **Step 6: Run the full verification suite**

Run: `./gradlew.bat testDebugUnitTest connectedDebugAndroidTest`
Expected: all unit and UI tests pass.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/mumu/game app/src/androidTest/java/com/mumu/game/MainActivitySmokeTest.kt
git commit -m "feat: complete mini game room and match flow"
```

## Verification Checklist

- The home screen shows exactly one game card: `随机比大小`
- Room creation produces a visible room ID
- Joining rejects empty, missing, or full room IDs
- Only the host can start the match
- Match start requires both players to be ready
- Every match runs exactly 3 rounds
- Every round yields `WIN`, `LOSE`, or `DRAW`
- Auto-continue can be toggled on the room page and round-confirm page
- Auto-continue starts a 15-second timer when enabled
- Final match result is dispatched through `QrActionController`
- Returning to the room resets both players' ready state

## Self-Review Notes

- Spec coverage is complete for the first release scope
- No unresolved placeholders remain in this plan
- File responsibilities stay narrow enough for subagent execution task by task

## Execution Handoff

Plan complete and saved to `docs/superpowers/plans/2026-04-09-minigame-collection.md`.

你已经明确要求后续执行时开启子会话，因此默认采用：

1. Subagent-Driven (selected) - 每个任务开新子会话执行，这个主线程只做流程控制
2. Inline Execution - 不采用，除非你后面改口

下一步最自然的是：从 `Task 1` 开始，派发第一个子会话执行依赖和应用壳层搭建。
