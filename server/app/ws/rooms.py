from typing import Any, Dict, List

from fastapi import APIRouter, WebSocket
from starlette.websockets import WebSocketDisconnect

from app.api.rooms import room_manager
from app.core.errors import RoomError
from app.core.models import RoomModel


router = APIRouter()


class RoomConnectionManager:
    def __init__(self) -> None:
        self._connections = {}  # type: Dict[str, List[WebSocket]]

    async def connect(self, room_id: str, websocket: WebSocket) -> None:
        await websocket.accept()
        self._connections.setdefault(room_id, []).append(websocket)

    def disconnect(self, room_id: str, websocket: WebSocket) -> None:
        room_connections = self._connections.get(room_id, [])
        if websocket in room_connections:
            room_connections.remove(websocket)
        if not room_connections and room_id in self._connections:
            del self._connections[room_id]

    async def send_json(self, websocket: WebSocket, payload: Dict[str, Any]) -> None:
        await websocket.send_json(payload)

    async def broadcast(self, room_id: str, payload: Dict[str, Any]) -> None:
        stale_connections = []
        for websocket in list(self._connections.get(room_id, [])):
            try:
                await websocket.send_json(payload)
            except RuntimeError:
                stale_connections.append(websocket)

        for websocket in stale_connections:
            self.disconnect(room_id, websocket)


connection_manager = RoomConnectionManager()


@router.websocket("/ws/rooms/{room_id}")
async def room_socket(websocket: WebSocket, room_id: str, player_id: str) -> None:
    await connection_manager.connect(room_id, websocket)

    try:
        room = room_manager.set_player_online(room_id, player_id, True)
    except RoomError as error:
        await connection_manager.send_json(websocket, _error_envelope(error.message))
        connection_manager.disconnect(room_id, websocket)
        await websocket.close()
        return

    await connection_manager.send_json(websocket, _room_snapshot_envelope(room))

    try:
        while True:
            try:
                payload = await websocket.receive_json()
            except WebSocketDisconnect:
                break

            try:
                updated_room = _handle_room_action(room_id, player_id, payload)
            except RoomError as error:
                await connection_manager.send_json(websocket, _error_envelope(error.message))
                continue

            await connection_manager.broadcast(room_id, _room_snapshot_envelope(updated_room))
    finally:
        try:
            room_manager.set_player_online(room_id, player_id, False)
        except RoomError:
            pass
        connection_manager.disconnect(room_id, websocket)


def _handle_room_action(room_id: str, player_id: str, payload: Dict[str, Any]) -> RoomModel:
    action = payload.get("type")

    if action == "set_ready":
        is_ready = payload.get("is_ready")
        if not isinstance(is_ready, bool):
            raise RoomError("is_ready must be boolean")
        return room_manager.set_ready(room_id, player_id, is_ready)

    if action == "start_match":
        return room_manager.start_match(room_id, player_id)

    if action == "roll":
        return room_manager.roll(room_id, player_id)

    if action == "play_next_round":
        return room_manager.play_next_round(room_id, player_id)

    if action == "confirm_next_round":
        return room_manager.confirm_next_round(room_id, player_id)

    raise RoomError("unsupported action")


def _room_snapshot_envelope(room: RoomModel) -> Dict[str, Any]:
    return {
        "code": 200,
        "message": "room_snapshot",
        "data": {
            "event": "room_snapshot",
            "room": room.model_dump(mode="json"),
        },
    }


def _error_envelope(message: str) -> Dict[str, Any]:
    return {
        "code": 500,
        "message": message,
        "data": None,
    }
