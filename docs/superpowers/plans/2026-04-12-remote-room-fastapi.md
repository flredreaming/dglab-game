# Remote Room FastAPI Implementation Plan

## Progress Update 2026-04-14

Current recorded status for this implementation thread:

- Completed: FastAPI scaffold, `/health`, uniform `code/message/data` envelopes, room HTTP create/join/get, room config HTTP update, WebSocket room connection/action flow, Android remote repository integration, repository suspendification, ViewModel async call-chain update.
- Completed: backend and Android both support `roll` and `play_next_round` as separate actions.
- Completed: reserved config field `playerRollEnabled`, default `false`.
- Current default behavior: no player-side roll button in Android; when `playerRollEnabled=false`, the server still generates round dice values during `play_next_round`.
- Reserved future path: when `playerRollEnabled=true`, each player sends `roll`, the server records one random roll per player, then `play_next_round` resolves the round.
- Verified on 2026-04-14:
  - `python -m pytest server/tests -q`
  - `./gradlew.bat testDebugUnitTest`

Recommended next step after this checkpoint:

- Expose `playerRollEnabled` in room config only when ready to open the feature, then add Android player `roll` UI and MatchViewModel action handling behind that flag.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the current local-only two-player room flow with a FastAPI-backed remote room flow that supports create/join, ready sync, host-only start, three-round progression, and room snapshot broadcasting.

**Architecture:** Keep the Android UI and ViewModel layers centered on `GameRepository`, add a `RemoteGameRepository` that talks to a new FastAPI service over HTTP and WebSocket, and make the FastAPI service the single source of truth for room and match state. The backend stays deliberately small: in-memory room state, one process, one WebSocket channel per room, and uniform `code/message/data` envelopes.

**Tech Stack:** Kotlin, Jetpack Compose, StateFlow, Retrofit, OkHttp WebSocket, kotlinx.serialization, Python 3.12, FastAPI, Uvicorn, Pydantic, pytest, httpx.

---

## File Structure

- `server/pyproject.toml`: Python service dependencies and pytest configuration.
- `server/app/main.py`: FastAPI application entry point and router registration.
- `server/app/api/rooms.py`: `POST /rooms`, `POST /rooms/{room_id}/join`, `GET /rooms/{room_id}`, `GET /health`.
- `server/app/ws/rooms.py`: `WS /ws/rooms/{room_id}` endpoint and action dispatch.
- `server/app/core/models.py`: room, player, match, round, and response envelope models.
- `server/app/core/game_service.py`: deterministic room state transition functions and three-round game logic.
- `server/app/core/room_manager.py`: in-memory room storage, connection registry, snapshot broadcasting.
- `server/app/core/errors.py`: business exceptions to consistent `code/message/data` responses.
- `server/tests/test_health.py`: service boot and `/health`.
- `server/tests/test_rooms_api.py`: create/join/get room API behavior.
- `server/tests/test_room_actions_ws.py`: WebSocket room actions and snapshot broadcasting.
- `app/build.gradle.kts`: Android networking/test dependencies and optional debug config.
- `gradle/libs.versions.toml`: Retrofit, OkHttp, MockWebServer, coroutine test versions.
- `app/src/main/java/com/mumu/game/data/remote/`: remote DTOs, API interface, WebSocket client, repository.
- `app/src/main/java/com/mumu/game/domain/repository/GameRepository.kt`: minimal interface changes needed for remote session identity.
- `app/src/main/java/com/mumu/game/navigation/AppNavHost.kt`: repository injection and remote/local selection hook.
- `app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt`: preserve `playerId` from remote create/join responses.
- `app/src/main/java/com/mumu/game/ui/viewmodel/MatchViewModel.kt`: consume remote snapshots without local game authority.
- `app/src/test/java/com/mumu/game/data/remote/RemoteGameRepositoryTest.kt`: repository contract tests with MockWebServer.
- `app/src/test/java/com/mumu/game/ui/viewmodel/RoomViewModelTest.kt`: create/join binding assertions with remote-style repository responses.

### Task 1: Scaffold the FastAPI service and health endpoint

**Files:**
- Create: `server/pyproject.toml`
- Create: `server/app/__init__.py`
- Create: `server/app/main.py`
- Create: `server/app/api/__init__.py`
- Create: `server/app/api/rooms.py`
- Create: `server/tests/test_health.py`

- [ ] **Step 1: Write the failing backend health test**

```python
from fastapi.testclient import TestClient

from app.main import app


def test_health_returns_success_envelope() -> None:
    client = TestClient(app)

    response = client.get("/health")

    assert response.status_code == 200
    assert response.json() == {
        "code": 200,
        "message": "success",
        "data": {"status": "ok"},
    }
```

- [ ] **Step 2: Run the health test to verify it fails**

Run: `cd server; python -m pytest tests/test_health.py -v`
Expected: FAIL with `ModuleNotFoundError` because the service files do not exist yet.

- [ ] **Step 3: Add the Python project file**

```toml
[project]
name = "game-remote-server"
version = "0.1.0"
requires-python = ">=3.12"
dependencies = [
    "fastapi==0.115.12",
    "uvicorn[standard]==0.34.1",
    "pydantic==2.11.3",
]

[project.optional-dependencies]
dev = [
    "httpx==0.28.1",
    "pytest==8.3.5",
]

[tool.pytest.ini_options]
pythonpath = ["app"]
testpaths = ["tests"]
```

- [ ] **Step 4: Add the minimal FastAPI app and health route**

`server/app/main.py`

```python
from fastapi import FastAPI

from api.rooms import router as rooms_router

app = FastAPI(title="Game Remote Server")
app.include_router(rooms_router)
```

`server/app/api/rooms.py`

```python
from fastapi import APIRouter

router = APIRouter()


@router.get("/health")
def health() -> dict:
    return {
        "code": 200,
        "message": "success",
        "data": {"status": "ok"},
    }
```

- [ ] **Step 5: Run the health test again**

Run: `cd server; python -m pytest tests/test_health.py -v`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add server/pyproject.toml server/app/__init__.py server/app/main.py server/app/api/__init__.py server/app/api/rooms.py server/tests/test_health.py
git commit -m "feat: scaffold fastapi service"
```

### Task 2: Add backend room models, response envelopes, and in-memory manager

**Files:**
- Create: `server/app/core/__init__.py`
- Create: `server/app/core/errors.py`
- Create: `server/app/core/models.py`
- Create: `server/app/core/game_service.py`
- Create: `server/app/core/room_manager.py`
- Create: `server/tests/test_rooms_api.py`

- [ ] **Step 1: Write the failing room creation and join tests**

```python
from fastapi.testclient import TestClient

from app.main import app


def test_create_room_returns_host_player_and_waiting_room() -> None:
    client = TestClient(app)

    response = client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["data"]["player_id"] == "ABCD-P1"
    assert body["data"]["room"]["status"] == "WAITING"
    assert body["data"]["room"]["players"][0]["is_host"] is True


def test_join_room_returns_second_player_and_ready_room() -> None:
    client = TestClient(app)
    create_response = client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
    room_id = create_response.json()["data"]["room_id"]

    response = client.post(f"/rooms/{room_id}/join", json={"player_name": "Guest"})

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["data"]["player_id"] == f"{room_id}-P2"
    assert body["data"]["room"]["status"] == "READY"
    assert len(body["data"]["room"]["players"]) == 2
```

- [ ] **Step 2: Run the room API test to verify it fails**

Run: `cd server; python -m pytest tests/test_rooms_api.py -v`
Expected: FAIL because the create/join routes and models do not exist.

- [ ] **Step 3: Add the backend models and error types**

`server/app/core/models.py`

```python
from __future__ import annotations

from enum import StrEnum
from typing import Any

from pydantic import BaseModel, Field


class RoomStatus(StrEnum):
    WAITING = "WAITING"
    READY = "READY"
    PLAYING = "PLAYING"
    ROUND_CONFIRMING = "ROUND_CONFIRMING"
    FINISHED = "FINISHED"


class GameOutcome(StrEnum):
    WIN = "WIN"
    LOSE = "LOSE"
    DRAW = "DRAW"


class PlayerModel(BaseModel):
    player_id: str
    name: str
    is_host: bool
    is_ready: bool = False
    continue_confirmed: bool = False
    is_online: bool = False


class RoundResultModel(BaseModel):
    round_index: int
    player_one_value: int
    player_two_value: int
    player_one_result: GameOutcome
    player_two_result: GameOutcome


class MatchSessionModel(BaseModel):
    match_id: str
    room_id: str
    current_round: int = 0
    total_rounds: int = 3
    rounds: list[RoundResultModel] = Field(default_factory=list)
    status: RoomStatus
    final_result: GameOutcome | None = None


class RoomModel(BaseModel):
    room_id: str
    game_id: str
    status: RoomStatus = RoomStatus.WAITING
    players: list[PlayerModel] = Field(default_factory=list)
    auto_continue_enabled: bool = True
    current_match_id: str | None = None
    current_match: MatchSessionModel | None = None
    last_match_summary: MatchSessionModel | None = None


class Envelope(BaseModel):
    code: int
    message: str
    data: Any


class CreateRoomRequest(BaseModel):
    game_id: str
    player_name: str


class JoinRoomRequest(BaseModel):
    player_name: str
```

`server/app/core/errors.py`

```python
class RoomError(Exception):
    def __init__(self, message: str) -> None:
        self.message = message
        super().__init__(message)
```

- [ ] **Step 4: Add the in-memory room manager**

`server/app/core/room_manager.py`

```python
from __future__ import annotations

from dataclasses import dataclass, field
from random import Random

from core.errors import RoomError
from core.models import PlayerModel, RoomModel, RoomStatus


@dataclass
class RoomManager:
    random: Random = field(default_factory=Random)

    def __post_init__(self) -> None:
        self.rooms: dict[str, RoomModel] = {}

    def create_room(self, game_id: str, player_name: str) -> tuple[str, RoomModel]:
        room_id = "ABCD"
        room = RoomModel(
            room_id=room_id,
            game_id=game_id,
            status=RoomStatus.WAITING,
            players=[
                PlayerModel(
                    player_id=f"{room_id}-P1",
                    name=player_name,
                    is_host=True,
                    is_online=False,
                )
            ],
        )
        self.rooms[room_id] = room
        return room.players[0].player_id, room

    def join_room(self, room_id: str, player_name: str) -> tuple[str, RoomModel]:
        room = self.get_room(room_id)
        if len(room.players) >= 2:
            raise RoomError("room is full")
        guest = PlayerModel(
            player_id=f"{room_id}-P2",
            name=player_name,
            is_host=False,
            is_online=False,
        )
        updated = room.model_copy(
            update={
                "status": RoomStatus.READY,
                "players": [*room.players, guest],
            }
        )
        self.rooms[room_id] = updated
        return guest.player_id, updated

    def get_room(self, room_id: str) -> RoomModel:
        room = self.rooms.get(room_id)
        if room is None:
            raise RoomError("room not found")
        return room
```

- [ ] **Step 5: Wire the create, join, and get-room endpoints**

`server/app/api/rooms.py`

```python
from fastapi import APIRouter

from core.errors import RoomError
from core.models import CreateRoomRequest, Envelope, JoinRoomRequest
from core.room_manager import RoomManager

router = APIRouter()
room_manager = RoomManager()


@router.get("/health")
def health() -> Envelope:
    return Envelope(code=200, message="success", data={"status": "ok"})


@router.post("/rooms")
def create_room(payload: CreateRoomRequest) -> Envelope:
    try:
        player_id, room = room_manager.create_room(payload.game_id, payload.player_name)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(
        code=200,
        message="success",
        data={
            "room_id": room.room_id,
            "player_id": player_id,
            "room": room.model_dump(mode="json"),
        },
    )


@router.post("/rooms/{room_id}/join")
def join_room(room_id: str, payload: JoinRoomRequest) -> Envelope:
    try:
        player_id, room = room_manager.join_room(room_id, payload.player_name)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(
        code=200,
        message="success",
        data={
            "room_id": room.room_id,
            "player_id": player_id,
            "room": room.model_dump(mode="json"),
        },
    )


@router.get("/rooms/{room_id}")
def get_room(room_id: str) -> Envelope:
    try:
        room = room_manager.get_room(room_id)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(code=200, message="success", data=room.model_dump(mode="json"))
```

- [ ] **Step 6: Run the room API tests again**

Run: `cd server; python -m pytest tests/test_rooms_api.py -v`
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add server/app/core/__init__.py server/app/core/errors.py server/app/core/models.py server/app/core/room_manager.py server/app/api/rooms.py server/tests/test_rooms_api.py
git commit -m "feat: add room api models and manager"
```

### Task 3: Add backend room actions and WebSocket snapshot broadcasting

**Files:**
- Modify: `server/app/core/room_manager.py`
- Create: `server/app/ws/__init__.py`
- Create: `server/app/ws/rooms.py`
- Modify: `server/app/main.py`
- Create: `server/tests/test_room_actions_ws.py`

- [ ] **Step 1: Write the failing WebSocket action tests**

```python
from fastapi.testclient import TestClient

from app.main import app


def test_websocket_set_ready_broadcasts_room_snapshot() -> None:
    client = TestClient(app)
    create_response = client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
    room_id = create_response.json()["data"]["room_id"]
    player_id = create_response.json()["data"]["player_id"]

    with client.websocket_connect(f"/ws/rooms/{room_id}?player_id={player_id}") as socket:
        socket.send_json({"type": "set_ready", "is_ready": True})
        body = socket.receive_json()

    assert body["code"] == 200
    assert body["message"] == "room_snapshot"
    assert body["data"]["room"]["players"][0]["is_ready"] is True


def test_websocket_start_match_requires_host_and_two_ready_players() -> None:
    client = TestClient(app)
    create_response = client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
    room_id = create_response.json()["data"]["room_id"]
    player_id = create_response.json()["data"]["player_id"]

    with client.websocket_connect(f"/ws/rooms/{room_id}?player_id={player_id}") as socket:
        socket.send_json({"type": "start_match"})
        body = socket.receive_json()

    assert body == {
        "code": 500,
        "message": "both players must be ready",
        "data": None,
    }
```

- [ ] **Step 2: Run the WebSocket test to verify it fails**

Run: `cd server; python -m pytest tests/test_room_actions_ws.py -v`
Expected: FAIL because the WebSocket route does not exist.

- [ ] **Step 3: Extend the room manager with connection-aware actions**

`server/app/core/room_manager.py`

```python
from fastapi import WebSocket

from core.models import MatchSessionModel, RoomStatus


    def connect(self, room_id: str, player_id: str, websocket: WebSocket) -> RoomModel:
        room = self.get_room(room_id)
        players = [
            player.model_copy(update={"is_online": player.player_id == player_id or player.is_online})
            for player in room.players
        ]
        updated = room.model_copy(update={"players": players})
        self.rooms[room_id] = updated
        self.connections.setdefault(room_id, {})[player_id] = websocket
        return updated

    def set_ready(self, room_id: str, player_id: str, is_ready: bool) -> RoomModel:
        room = self.get_room(room_id)
        players = [
            player.model_copy(update={"is_ready": is_ready}) if player.player_id == player_id else player
            for player in room.players
        ]
        status = RoomStatus.READY if len(players) == 2 else RoomStatus.WAITING
        updated = room.model_copy(update={"players": players, "status": status})
        self.rooms[room_id] = updated
        return updated

    def start_match(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        host = next((player for player in room.players if player.player_id == player_id), None)
        if host is None:
            raise RoomError("player not found")
        if not host.is_host:
            raise RoomError("only host can start match")
        if len(room.players) != 2:
            raise RoomError("two players are required")
        if not all(player.is_ready for player in room.players):
            raise RoomError("both players must be ready")
        match = MatchSessionModel(
            match_id=f"{room_id}-M1",
            room_id=room_id,
            current_round=0,
            total_rounds=3,
            status=RoomStatus.PLAYING,
        )
        updated = room.model_copy(
            update={
                "status": RoomStatus.PLAYING,
                "current_match_id": match.match_id,
                "current_match": match,
                "last_match_summary": None,
            }
        )
        self.rooms[room_id] = updated
        return updated
```

- [ ] **Step 4: Add the room WebSocket route**

`server/app/ws/rooms.py`

```python
from fastapi import APIRouter, WebSocket, WebSocketDisconnect

from api.rooms import room_manager
from core.errors import RoomError

router = APIRouter()


@router.websocket("/ws/rooms/{room_id}")
async def room_socket(websocket: WebSocket, room_id: str, player_id: str) -> None:
    await websocket.accept()
    try:
        room = room_manager.connect(room_id=room_id, player_id=player_id, websocket=websocket)
        await websocket.send_json(
            {
                "code": 200,
                "message": "room_snapshot",
                "data": {"event": "room_snapshot", "room": room.model_dump(mode="json")},
            }
        )
        while True:
            payload = await websocket.receive_json()
            action_type = payload["type"]
            if action_type == "set_ready":
                room = room_manager.set_ready(room_id, player_id, payload["is_ready"])
            elif action_type == "start_match":
                room = room_manager.start_match(room_id, player_id)
            else:
                raise RoomError("unsupported action")
            await websocket.send_json(
                {
                    "code": 200,
                    "message": "room_snapshot",
                    "data": {"event": "room_snapshot", "room": room.model_dump(mode="json")},
                }
            )
    except RoomError as error:
        await websocket.send_json({"code": 500, "message": error.message, "data": None})
    except WebSocketDisconnect:
        return
```

`server/app/main.py`

```python
from ws.rooms import router as rooms_ws_router

app.include_router(rooms_ws_router)
```

- [ ] **Step 5: Run the WebSocket tests again**

Run: `cd server; python -m pytest tests/test_room_actions_ws.py -v`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add server/app/main.py server/app/core/room_manager.py server/app/ws/__init__.py server/app/ws/rooms.py server/tests/test_room_actions_ws.py
git commit -m "feat: add websocket room actions"
```

### Task 4: Complete backend three-round flow and auto-continue transitions

**Files:**
- Modify: `server/app/core/game_service.py`
- Modify: `server/app/core/room_manager.py`
- Modify: `server/tests/test_room_actions_ws.py`

- [ ] **Step 1: Add the failing round progression test**

```python
def test_confirm_next_round_finishes_match_after_third_round() -> None:
    client = TestClient(app)
    create_response = client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
    room_id = create_response.json()["data"]["room_id"]
    host_id = create_response.json()["data"]["player_id"]
    join_response = client.post(f"/rooms/{room_id}/join", json={"player_name": "Guest"})
    guest_id = join_response.json()["data"]["player_id"]

    with client.websocket_connect(f"/ws/rooms/{room_id}?player_id={host_id}") as host_socket:
        with client.websocket_connect(f"/ws/rooms/{room_id}?player_id={guest_id}") as guest_socket:
            host_socket.receive_json()
            guest_socket.receive_json()
            host_socket.send_json({"type": "set_ready", "is_ready": True})
            host_socket.receive_json()
            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            guest_socket.receive_json()
            host_socket.send_json({"type": "start_match"})
            host_socket.receive_json()

            for _ in range(3):
                host_socket.send_json({"type": "play_next_round"})
                round_snapshot = host_socket.receive_json()
                assert round_snapshot["data"]["room"]["status"] == "ROUND_CONFIRMING"
                host_socket.send_json({"type": "confirm_next_round"})
                host_socket.receive_json()
                guest_socket.send_json({"type": "confirm_next_round"})
                final_snapshot = guest_socket.receive_json()

            assert final_snapshot["data"]["room"]["status"] == "FINISHED"
            assert final_snapshot["data"]["room"]["last_match_summary"]["final_result"] in {"WIN", "LOSE", "DRAW"}
```

- [ ] **Step 2: Run the round progression test to verify it fails**

Run: `cd server; python -m pytest tests/test_room_actions_ws.py::test_confirm_next_round_finishes_match_after_third_round -v`
Expected: FAIL because `play_next_round` and `confirm_next_round` are not implemented.

- [ ] **Step 3: Add the game service helpers**

`server/app/core/game_service.py`

```python
from random import Random

from core.models import GameOutcome, RoundResultModel


class GameService:
    def __init__(self, random: Random | None = None) -> None:
        self.random = random or Random(7)

    def create_round(self, round_index: int) -> RoundResultModel:
        player_one_value = self.random.randint(1, 6)
        player_two_value = self.random.randint(1, 6)
        if player_one_value > player_two_value:
            player_one_result = GameOutcome.WIN
            player_two_result = GameOutcome.LOSE
        elif player_one_value < player_two_value:
            player_one_result = GameOutcome.LOSE
            player_two_result = GameOutcome.WIN
        else:
            player_one_result = GameOutcome.DRAW
            player_two_result = GameOutcome.DRAW
        return RoundResultModel(
            round_index=round_index,
            player_one_value=player_one_value,
            player_two_value=player_two_value,
            player_one_result=player_one_result,
            player_two_result=player_two_result,
        )

    def final_result_for(self, rounds: list[RoundResultModel]) -> GameOutcome:
        wins = sum(1 for round_result in rounds if round_result.player_one_result == GameOutcome.WIN)
        losses = sum(1 for round_result in rounds if round_result.player_one_result == GameOutcome.LOSE)
        if wins > losses:
            return GameOutcome.WIN
        if losses > wins:
            return GameOutcome.LOSE
        return GameOutcome.DRAW
```

- [ ] **Step 4: Extend the room manager with play/confirm transitions**

`server/app/core/room_manager.py`

```python
from core.game_service import GameService


    def __post_init__(self) -> None:
        self.rooms: dict[str, RoomModel] = {}
        self.connections: dict[str, dict[str, WebSocket]] = {}
        self.game_service = GameService(self.random)

    def play_next_round(self, room_id: str) -> RoomModel:
        room = self.get_room(room_id)
        match = room.current_match
        if room.status != RoomStatus.PLAYING or match is None:
            raise RoomError("match is not ready to play")
        round_result = self.game_service.create_round(round_index=len(match.rounds) + 1)
        rounds = [*match.rounds, round_result]
        updated_match = match.model_copy(
            update={
                "current_round": len(rounds),
                "rounds": rounds,
                "status": RoomStatus.ROUND_CONFIRMING,
            }
        )
        updated = room.model_copy(
            update={
                "status": RoomStatus.ROUND_CONFIRMING,
                "current_match": updated_match,
                "players": [player.model_copy(update={"continue_confirmed": False}) for player in room.players],
            }
        )
        self.rooms[room_id] = updated
        return updated

    def confirm_next_round(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        if room.status != RoomStatus.ROUND_CONFIRMING or room.current_match is None:
            raise RoomError("room is not waiting for confirmations")
        players = [
            player.model_copy(update={"continue_confirmed": True}) if player.player_id == player_id else player
            for player in room.players
        ]
        if not all(player.continue_confirmed for player in players):
            updated = room.model_copy(update={"players": players})
            self.rooms[room_id] = updated
            return updated
        if room.current_match.current_round >= room.current_match.total_rounds:
            summary = room.current_match.model_copy(
                update={
                    "status": RoomStatus.FINISHED,
                    "final_result": self.game_service.final_result_for(room.current_match.rounds),
                }
            )
            updated = room.model_copy(
                update={
                    "status": RoomStatus.FINISHED,
                    "current_match_id": None,
                    "current_match": None,
                    "last_match_summary": summary,
                    "players": [player.model_copy(update={"continue_confirmed": False}) for player in players],
                }
            )
            self.rooms[room_id] = updated
            return updated
        updated = room.model_copy(
            update={
                "status": RoomStatus.PLAYING,
                "current_match": room.current_match.model_copy(update={"status": RoomStatus.PLAYING}),
                "players": [player.model_copy(update={"continue_confirmed": False}) for player in players],
            }
        )
        self.rooms[room_id] = updated
        return updated
```

- [ ] **Step 5: Add the new WebSocket actions**

`server/app/ws/rooms.py`

```python
            elif action_type == "play_next_round":
                room = room_manager.play_next_round(room_id)
            elif action_type == "confirm_next_round":
                room = room_manager.confirm_next_round(room_id, player_id)
```

- [ ] **Step 6: Run the backend test suite**

Run: `cd server; python -m pytest -v`
Expected: PASS for `test_health.py`, `test_rooms_api.py`, and `test_room_actions_ws.py`.

- [ ] **Step 7: Commit**

```bash
git add server/app/core/game_service.py server/app/core/room_manager.py server/app/ws/rooms.py server/tests/test_room_actions_ws.py
git commit -m "feat: add backend round progression"
```

### Task 5: Add Android remote dependencies and transport contracts

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteModels.kt`
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteApi.kt`
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteRoomSocketClient.kt`
- Create: `app/src/test/java/com/mumu/game/data/remote/RemoteSerializationTest.kt`

- [ ] **Step 1: Write the failing Android serialization test**

```kotlin
package com.mumu.game.data.remote

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteSerializationTest {
    @Test
    fun roomEnvelope_decodes_success_payload() {
        val payload = """
            {
              "code": 200,
              "message": "success",
              "data": {
                "room_id": "ABCD",
                "player_id": "ABCD-P1",
                "room": {
                  "room_id": "ABCD",
                  "game_id": "dice",
                  "status": "WAITING",
                  "players": []
                }
              }
            }
        """.trimIndent()

        val response = Json { ignoreUnknownKeys = true }
            .decodeFromString<CreateRoomResponseEnvelope>(payload)

        assertEquals(200, response.code)
        assertEquals("ABCD", response.data?.roomId)
    }
}
```

- [ ] **Step 2: Run the targeted unit test to verify it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.remote.RemoteSerializationTest`
Expected: FAIL because the remote models and dependencies do not exist.

- [ ] **Step 3: Add the networking dependencies**

`gradle/libs.versions.toml`

```toml
[versions]
retrofit = "2.11.0"
okhttp = "4.12.0"
coroutinesTest = "1.8.1"

[libraries]
retrofit-core = { group = "com.squareup.retrofit2", name = "retrofit", version.ref = "retrofit" }
retrofit-kotlin-serialization = { group = "com.jakewharton.retrofit", name = "retrofit2-kotlinx-serialization-converter", version = "1.0.0" }
okhttp-core = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }
okhttp-logging = { group = "com.squareup.okhttp3", name = "logging-interceptor", version.ref = "okhttp" }
okhttp-mockwebserver = { group = "com.squareup.okhttp3", name = "mockwebserver", version.ref = "okhttp" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutinesTest" }
```

`app/build.gradle.kts`

```kotlin
dependencies {
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlin.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
```

- [ ] **Step 4: Add the remote DTO and socket interfaces**

`app/src/main/java/com/mumu/game/data/remote/RemoteModels.kt`

```kotlin
package com.mumu.game.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Envelope<T>(
    val code: Int,
    val message: String,
    val data: T? = null,
)

@Serializable
data class CreateRoomRequest(
    @SerialName("game_id") val gameId: String,
    @SerialName("player_name") val playerName: String,
)

@Serializable
data class JoinRoomRequest(
    @SerialName("player_name") val playerName: String,
)

@Serializable
data class RemotePlayer(
    @SerialName("player_id") val playerId: String,
    val name: String,
    @SerialName("is_host") val isHost: Boolean,
    @SerialName("is_ready") val isReady: Boolean = false,
    @SerialName("continue_confirmed") val continueConfirmed: Boolean = false,
    @SerialName("is_online") val isOnline: Boolean = false,
)

@Serializable
data class RemoteRoundResult(
    @SerialName("round_index") val roundIndex: Int,
    @SerialName("player_one_value") val playerOneValue: Int,
    @SerialName("player_two_value") val playerTwoValue: Int,
    @SerialName("player_one_result") val playerOneResult: String,
    @SerialName("player_two_result") val playerTwoResult: String,
)

@Serializable
data class RemoteMatchSession(
    @SerialName("match_id") val matchId: String,
    @SerialName("room_id") val roomId: String,
    @SerialName("current_round") val currentRound: Int = 0,
    @SerialName("total_rounds") val totalRounds: Int = 3,
    val rounds: List<RemoteRoundResult> = emptyList(),
    val status: String,
    @SerialName("final_result") val finalResult: String? = null,
)

@Serializable
data class RemoteRoom(
    @SerialName("room_id") val roomId: String,
    @SerialName("game_id") val gameId: String,
    val status: String,
    val players: List<RemotePlayer>,
    @SerialName("auto_continue_enabled") val autoContinueEnabled: Boolean = true,
    @SerialName("current_match_id") val currentMatchId: String? = null,
    @SerialName("current_match") val currentMatch: RemoteMatchSession? = null,
    @SerialName("last_match_summary") val lastMatchSummary: RemoteMatchSession? = null,
)

@Serializable
data class CreateRoomResponse(
    @SerialName("room_id") val roomId: String,
    @SerialName("player_id") val playerId: String,
    val room: RemoteRoom,
)

typealias CreateRoomResponseEnvelope = Envelope<CreateRoomResponse>
typealias JoinRoomResponseEnvelope = Envelope<CreateRoomResponse>
typealias GetRoomResponseEnvelope = Envelope<RemoteRoom>

@Serializable
data class RoomSocketAction(
    val type: String,
    @SerialName("is_ready") val isReady: Boolean? = null,
    val enabled: Boolean? = null,
)

@Serializable
data class RoomSnapshotPayload(
    val event: String,
    val room: RemoteRoom,
)

typealias RoomSnapshotEnvelope = Envelope<RoomSnapshotPayload>
```

`app/src/main/java/com/mumu/game/data/remote/RemoteApi.kt`

```kotlin
package com.mumu.game.data.remote

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

interface RemoteApi {
    @POST("rooms")
    suspend fun createRoom(@Body request: CreateRoomRequest): CreateRoomResponseEnvelope

    @POST("rooms/{roomId}/join")
    suspend fun joinRoom(
        @Path("roomId") roomId: String,
        @Body request: JoinRoomRequest,
    ): JoinRoomResponseEnvelope

    @GET("rooms/{roomId}")
    suspend fun getRoom(@Path("roomId") roomId: String): GetRoomResponseEnvelope
}
```

`app/src/main/java/com/mumu/game/data/remote/RemoteRoomSocketClient.kt`

```kotlin
package com.mumu.game.data.remote

import kotlinx.coroutines.flow.Flow

interface RemoteRoomSocketClient {
    fun connect(roomId: String, playerId: String): Flow<RoomSnapshotEnvelope>

    suspend fun send(action: RoomSocketAction)

    suspend fun disconnect()
}
```

- [ ] **Step 5: Run the serialization test again**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.remote.RemoteSerializationTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/mumu/game/data/remote/RemoteModels.kt app/src/main/java/com/mumu/game/data/remote/RemoteApi.kt app/src/main/java/com/mumu/game/data/remote/RemoteRoomSocketClient.kt app/src/test/java/com/mumu/game/data/remote/RemoteSerializationTest.kt
git commit -m "feat: add android remote transport models"
```

### Task 6: Implement `RemoteGameRepository` and repository contract tests

**Files:**
- Modify: `app/src/main/java/com/mumu/game/domain/repository/GameRepository.kt`
- Create: `app/src/main/java/com/mumu/game/data/remote/OkHttpRoomSocketClient.kt`
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteGameRepository.kt`
- Create: `app/src/test/java/com/mumu/game/data/remote/RemoteGameRepositoryTest.kt`

- [ ] **Step 1: Write the failing remote repository test**

```kotlin
package com.mumu.game.data.remote

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteGameRepositoryTest {
    @Test
    fun createRoom_returnsRoomAndPersistsPlayerIdForFollowupActions() = runTest {
        val server = MockWebServer().apply {
            enqueue(
                MockResponse().setBody(
                    """
                    {
                      "code": 200,
                      "message": "success",
                      "data": {
                        "room_id": "ABCD",
                        "player_id": "ABCD-P1",
                        "room": {
                          "room_id": "ABCD",
                          "game_id": "dice",
                          "status": "WAITING",
                          "players": [
                            {
                              "player_id": "ABCD-P1",
                              "name": "Host",
                              "is_host": true,
                              "is_ready": false,
                              "continue_confirmed": false,
                              "is_online": false
                            }
                          ]
                        }
                      }
                    }
                    """.trimIndent()
                )
            )
        }

        val json = Json { ignoreUnknownKeys = true }
        val client = OkHttpClient.Builder().build()
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RemoteApi::class.java)
        val repository = RemoteGameRepository(
            api = api,
            socketClient = object : RemoteRoomSocketClient {
                override fun connect(roomId: String, playerId: String) = emptyFlow<RoomSnapshotEnvelope>()
                override suspend fun send(action: RoomSocketAction) = Unit
                override suspend fun disconnect() = Unit
            },
            scope = backgroundScope,
        )

        val room = repository.createRoom(gameId = "dice", playerName = "Host")

        assertEquals("ABCD", room.roomId)
        assertEquals("ABCD-P1", repository.currentPlayerId("ABCD"))
        server.shutdown()
    }
}
```

- [ ] **Step 2: Run the repository test to verify it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.remote.RemoteGameRepositoryTest`
Expected: FAIL because the remote repository does not exist.

- [ ] **Step 3: Extend the repository contract with player identity lookup**

`app/src/main/java/com/mumu/game/domain/repository/GameRepository.kt`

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
    fun currentPlayerId(roomId: String): String?
}
```

- [ ] **Step 4: Implement the remote socket client and repository**

`app/src/main/java/com/mumu/game/data/remote/OkHttpRoomSocketClient.kt`

```kotlin
package com.mumu.game.data.remote

import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

class OkHttpRoomSocketClient(
    private val baseWsUrl: String,
    private val client: OkHttpClient,
    private val json: Json,
) : RemoteRoomSocketClient {
    private var socket: WebSocket? = null

    override fun connect(roomId: String, playerId: String): Flow<RoomSnapshotEnvelope> = callbackFlow {
        val request = Request.Builder()
            .url("$baseWsUrl/ws/rooms/$roomId?player_id=$playerId")
            .build()
        socket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    trySend(json.decodeFromString(RoomSnapshotEnvelope.serializer(), text))
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    close(t)
                }
            }
        )
        awaitClose { socket?.close(1000, "closed") }
    }

    override suspend fun send(action: RoomSocketAction) {
        socket?.send(json.encodeToString(RoomSocketAction.serializer(), action))
    }

    override suspend fun disconnect() {
        socket?.close(1000, "closed")
        socket = null
    }
}
```

`app/src/main/java/com/mumu/game/data/remote/RemoteGameRepository.kt`

```kotlin
package com.mumu.game.data.remote

import com.mumu.game.domain.model.GameDefinition
import com.mumu.game.domain.model.GameOutcome
import com.mumu.game.domain.model.MatchSession
import com.mumu.game.domain.model.Player
import com.mumu.game.domain.model.Room
import com.mumu.game.domain.model.RoomStatus
import com.mumu.game.domain.model.RoundResult
import com.mumu.game.domain.repository.GameRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class RemoteGameRepository(
    private val api: RemoteApi,
    private val socketClient: RemoteRoomSocketClient,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : GameRepository {
    private val games = listOf(GameDefinition(id = "dice", name = "随机比大小", description = "Remote room mode"))
    private val roomFlows = mutableMapOf<String, MutableStateFlow<Room>>()
    private val playerIdsByRoom = mutableMapOf<String, String>()

    override fun getGameList(): List<GameDefinition> = games

    override fun createRoom(gameId: String, playerName: String): Room {
        val response = requireSuccess(api.createRoom(CreateRoomRequest(gameId, playerName)))
        playerIdsByRoom[response.roomId] = response.playerId
        return response.room.toDomain().also { room ->
            roomFlows[room.roomId] = MutableStateFlow(room)
        }
    }

    override fun joinRoom(roomId: String, playerName: String): Room {
        val response = requireSuccess(api.joinRoom(roomId, JoinRoomRequest(playerName)))
        playerIdsByRoom[response.roomId] = response.playerId
        return response.room.toDomain().also { room ->
            roomFlows[room.roomId] = MutableStateFlow(room)
        }
    }

    override fun getRoom(roomId: String): Room {
        val flow = roomFlows[roomId]
        if (flow != null) return flow.value
        val remoteRoom = requireSuccess(api.getRoom(roomId))
        return remoteRoom.toDomain().also { room ->
            roomFlows[room.roomId] = MutableStateFlow(room)
        }
    }

    override fun observeRoom(roomId: String): Flow<Room> {
        val playerId = currentPlayerId(roomId) ?: error("Player not found: $roomId")
        val flow = roomFlows.getOrPut(roomId) { MutableStateFlow(getRoom(roomId)) }
        scope.launch {
            socketClient.connect(roomId, playerId).collect { envelope ->
                val payload = requireSuccess(envelope)
                flow.value = payload.room.toDomain()
            }
        }
        return flow.asStateFlow()
    }

    override fun setReady(roomId: String, playerId: String, isReady: Boolean): Room = sendAndReturn(roomId, RoomSocketAction(type = "set_ready", isReady = isReady))
    override fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean): Room = sendAndReturn(roomId, RoomSocketAction(type = "toggle_auto_continue", enabled = enabled))
    override fun startMatch(roomId: String, playerId: String): Room = sendAndReturn(roomId, RoomSocketAction(type = "start_match"))
    override fun confirmNextRound(roomId: String, playerId: String): Room = sendAndReturn(roomId, RoomSocketAction(type = "confirm_next_round"))
    override fun playNextRound(roomId: String): Room = sendAndReturn(roomId, RoomSocketAction(type = "play_next_round"))
    override fun finishMatch(roomId: String): Room = getRoom(roomId)
    override fun resetRoomForNextMatch(roomId: String): Room = getRoom(roomId)
    override fun currentPlayerId(roomId: String): String? = playerIdsByRoom[roomId]

    private fun sendAndReturn(roomId: String, action: RoomSocketAction): Room {
        val room = roomFlows[roomId]?.value ?: getRoom(roomId)
        scope.launch { socketClient.send(action) }
        return room
    }

    private fun <T> requireSuccess(envelope: Envelope<T>): T {
        check(envelope.code == 200) { envelope.message }
        return requireNotNull(envelope.data) { envelope.message }
    }

    private fun RemoteRoom.toDomain(): Room =
        Room(
            roomId = roomId,
            gameId = gameId,
            status = RoomStatus.valueOf(status),
            players = players.map {
                Player(
                    id = it.playerId,
                    name = it.name,
                    isHost = it.isHost,
                    isReady = it.isReady,
                    continueConfirmed = it.continueConfirmed,
                )
            },
            autoContinueEnabled = autoContinueEnabled,
            currentMatchId = currentMatchId,
            currentMatch = currentMatch?.toDomain(),
            lastMatchSummary = lastMatchSummary?.toDomain(),
        )

    private fun RemoteMatchSession.toDomain(): MatchSession =
        MatchSession(
            matchId = matchId,
            roomId = roomId,
            currentRound = currentRound,
            totalRounds = totalRounds,
            rounds = rounds.map {
                RoundResult(
                    roundIndex = it.roundIndex,
                    playerOneValue = it.playerOneValue,
                    playerTwoValue = it.playerTwoValue,
                    playerOneResult = GameOutcome.valueOf(it.playerOneResult),
                    playerTwoResult = GameOutcome.valueOf(it.playerTwoResult),
                )
            },
            status = RoomStatus.valueOf(status),
            finalResult = finalResult?.let(GameOutcome::valueOf),
        )
}
```

- [ ] **Step 5: Run the Android remote repository tests**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.data.remote.RemoteGameRepositoryTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/domain/repository/GameRepository.kt app/src/main/java/com/mumu/game/data/remote/OkHttpRoomSocketClient.kt app/src/main/java/com/mumu/game/data/remote/RemoteGameRepository.kt app/src/test/java/com/mumu/game/data/remote/RemoteGameRepositoryTest.kt
git commit -m "feat: add remote game repository"
```

### Task 7: Integrate remote repository into navigation and room flow

**Files:**
- Modify: `app/src/main/java/com/mumu/game/navigation/AppNavHost.kt`
- Modify: `app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt`
- Modify: `app/src/test/java/com/mumu/game/ui/viewmodel/RoomViewModelTest.kt`

- [ ] **Step 1: Write the failing ViewModel binding test**

```kotlin
@Test
fun createRoom_bindsRepositoryPlayerIdentityForRemoteRoom() {
    val createdRoom = Room(
        roomId = "ABCD",
        gameId = "dice",
        players = listOf(Player(id = "ABCD-P1", name = "Host", isHost = true)),
    )
    val repository = object : GameRepository {
        override fun getGameList() = listOf(GameDefinition(id = "dice", name = "随机比大小", description = "test"))
        override fun createRoom(gameId: String, playerName: String) = createdRoom
        override fun joinRoom(roomId: String, playerName: String) = createdRoom
        override fun getRoom(roomId: String) = createdRoom
        override fun observeRoom(roomId: String) = flowOf(createdRoom)
        override fun setReady(roomId: String, playerId: String, isReady: Boolean) = createdRoom
        override fun setAutoContinue(roomId: String, playerId: String, enabled: Boolean) = createdRoom
        override fun startMatch(roomId: String, playerId: String) = createdRoom
        override fun confirmNextRound(roomId: String, playerId: String) = createdRoom
        override fun playNextRound(roomId: String) = createdRoom
        override fun finishMatch(roomId: String) = createdRoom
        override fun resetRoomForNextMatch(roomId: String) = createdRoom
        override fun currentPlayerId(roomId: String) = "ABCD-P1"
    }
    val viewModel = RoomViewModel(repository, scope = this)

    viewModel.createRoom(gameId = "dice", playerName = "Host")

    assertEquals("ABCD-P1", viewModel.uiState.value.currentPlayerId)
}
```

- [ ] **Step 2: Run the ViewModel test to verify it fails**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.ui.viewmodel.RoomViewModelTest`
Expected: FAIL because `RoomViewModel` still infers player identity only from returned player ordering.

- [ ] **Step 3: Update `RoomViewModel` to prefer repository-backed identity**

`app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt`

```kotlin
    fun createRoom(gameId: String, playerName: String) {
        runRoomAction {
            val room = repository.createRoom(gameId = gameId, playerName = playerName)
            val playerId = repository.currentPlayerId(room.roomId)
                ?: room.players.first { it.isHost }.id
            bindRoom(roomId = room.roomId, playerId = playerId)
        }
    }

    fun joinRoom(roomId: String, playerName: String) {
        runRoomAction {
            val room = repository.joinRoom(roomId = roomId, playerName = playerName)
            val playerId = repository.currentPlayerId(room.roomId)
                ?: room.players.last().id
            bindRoom(roomId = room.roomId, playerId = playerId)
        }
    }
```

- [ ] **Step 4: Inject a repository builder into navigation**

`app/src/main/java/com/mumu/game/navigation/AppNavHost.kt`

```kotlin
@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    repositoryFactory: (() -> GameRepository)? = null,
    qrActionController: QrActionController? = null,
) {
    val gameRepository = remember(repositoryFactory) {
        repositoryFactory?.invoke() ?: LocalGameRepository()
    }
```

Keep the rest of `AppNavHost` behavior unchanged in this task. The point is to stop hardcoding `LocalGameRepository()` inside the composable.

- [ ] **Step 5: Run the ViewModel tests again**

Run: `./gradlew.bat testDebugUnitTest --tests com.mumu.game.ui.viewmodel.RoomViewModelTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/navigation/AppNavHost.kt app/src/main/java/com/mumu/game/ui/viewmodel/RoomViewModel.kt app/src/test/java/com/mumu/game/ui/viewmodel/RoomViewModelTest.kt
git commit -m "feat: bind remote player identity in room flow"
```

### Task 8: Add manual backend configuration and end-to-end smoke verification

**Files:**
- Create: `app/src/main/java/com/mumu/game/data/remote/RemoteRepositoryFactory.kt`
- Modify: `app/src/androidTest/java/com/mumu/game/MainActivitySmokeTest.kt`
- Create: `server/README.md`

- [ ] **Step 1: Write the failing smoke test assertion for remote factory wiring**

```kotlin
@Test
fun appNavHost_allowsInjectedRepositoryFactory() {
    composeRule.setContent {
        val navController = rememberNavController()
        AppNavHost(
            navController = navController,
            repositoryFactory = { LocalGameRepository() },
        )
    }

    composeRule.onNodeWithText("随机比大小").assertIsDisplayed()
}
```

- [ ] **Step 2: Run the smoke test to verify it fails**

Run: `./gradlew.bat connectedDebugAndroidTest --tests com.mumu.game.MainActivitySmokeTest`
Expected: FAIL until the updated `AppNavHost` signature is fully wired in tests and app startup.

- [ ] **Step 3: Add the remote repository factory**

`app/src/main/java/com/mumu/game/data/remote/RemoteRepositoryFactory.kt`

```kotlin
package com.mumu.game.data.remote

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.mumu.game.domain.repository.GameRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit

object RemoteRepositoryFactory {
    fun create(httpBaseUrl: String, wsBaseUrl: String): GameRepository {
        val json = Json { ignoreUnknownKeys = true }
        val okHttpClient = OkHttpClient.Builder().build()
        val retrofit = Retrofit.Builder()
            .baseUrl(httpBaseUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        val api = retrofit.create(RemoteApi::class.java)
        val socketClient = OkHttpRoomSocketClient(
            baseWsUrl = wsBaseUrl,
            client = okHttpClient,
            json = json,
        )
        return RemoteGameRepository(api = api, socketClient = socketClient)
    }
}
```

`server/README.md`

````md
# Game Remote Server

## Run locally

```bash
cd server
python -m pip install -e .[dev]
python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

## Verify

```bash
cd server
python -m pytest -v
```

The Android client should use:

- HTTP base URL: `http://<LAN_IP>:8000/`
- WebSocket base URL: `ws://<LAN_IP>:8000/`
````

- [ ] **Step 4: Update the Android smoke test and app entry wiring**

Make sure all `AppNavHost(...)` call sites use the new `repositoryFactory` parameter shape, including tests. Keep the default path local so the app still launches without remote config.

- [ ] **Step 5: Run the verification suite**

Run: `cd server; python -m pytest -v`
Expected: PASS.

Run: `./gradlew.bat testDebugUnitTest`
Expected: PASS.

Run: `./gradlew.bat connectedDebugAndroidTest --tests com.mumu.game.MainActivitySmokeTest`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/mumu/game/data/remote/RemoteRepositoryFactory.kt app/src/androidTest/java/com/mumu/game/MainActivitySmokeTest.kt server/README.md
git commit -m "feat: wire remote repository factory"
```

## Verification Checklist

- FastAPI service boots locally with `uvicorn`
- `/health` returns `{"code":200,"message":"success","data":{"status":"ok"}}`
- `POST /rooms` returns `room_id`, `player_id`, and a room snapshot
- `POST /rooms/{room_id}/join` returns the second player and updates room status to `READY`
- WebSocket connect returns an initial `room_snapshot`
- `set_ready` updates the correct player and emits a fresh snapshot
- `start_match` rejects non-host or not-ready flows with `code=500` and a failure reason in `message`
- `play_next_round` and `confirm_next_round` drive the room through `PLAYING`, `ROUND_CONFIRMING`, and `FINISHED`
- Android `RemoteGameRepository` maps remote envelopes into existing domain models
- `RoomViewModel` binds the player identity returned by the remote repository
- `AppNavHost` can be switched between local and remote repositories without rewriting screens

## Self-Review Notes

- Spec coverage:
  - Backend project creation: Task 1
  - Uniform `code/message/data` envelopes: Tasks 1-4
  - HTTP create/join/get room: Tasks 2 and 3
  - WebSocket room actions and full snapshot broadcast: Tasks 3 and 4
  - Service-side match progression: Task 4
  - Android remote repository and transport: Tasks 5 and 6
  - ViewModel/navigation integration without breaking current architecture: Tasks 6-8
  - Local LAN manual run instructions: Task 8
- Placeholder scan:
  - No `TBD`, `TODO`, or deferred "later" items remain inside task steps.
- Type consistency:
  - The plan consistently uses `room_id`, `player_id`, `current_match_id`, `auto_continue_enabled`, and `code/message/data` across backend and Android tasks.

## Execution Handoff

Plan complete and saved to `docs/superpowers/plans/2026-04-12-remote-room-fastapi.md`.

Two execution options:

1. Subagent-Driven (recommended) - I dispatch a fresh subagent per task, review between tasks, fast iteration
2. Inline Execution - Execute tasks in this session using executing-plans, batch execution with checkpoints

You already set the policy for this thread to use sub-sessions for execution, so the default next step is `Subagent-Driven`.
