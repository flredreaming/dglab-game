from fastapi import APIRouter

from app.core.errors import RoomError
from app.core.game_service import RoomService
from app.core.models import CreateRoomRequest, Envelope, JoinRoomRequest, UpdateRoomConfigRequest
from app.core.room_manager import RoomManager

router = APIRouter()
room_manager = RoomManager()
room_service = RoomService(room_manager)


@router.get("/health")
async def health() -> Envelope:
    return Envelope(code=200, message="success", data={"status": "ok"})


@router.post("/rooms")
async def create_room(payload: CreateRoomRequest) -> Envelope:
    try:
        data = room_service.create_room(payload.game_id, payload.player_name, payload.config)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(code=200, message="success", data=data)


@router.post("/rooms/{room_id}/join")
async def join_room(room_id: str, payload: JoinRoomRequest) -> Envelope:
    try:
        data = room_service.join_room(room_id, payload.player_name)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(code=200, message="success", data=data)


@router.get("/rooms/{room_id}")
async def get_room(room_id: str) -> Envelope:
    try:
        data = room_service.get_room(room_id)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(code=200, message="success", data=data)


@router.patch("/rooms/{room_id}/config")
async def update_room_config(room_id: str, payload: UpdateRoomConfigRequest) -> Envelope:
    try:
        data = room_service.update_room_config(room_id, payload.player_id, payload.config)
    except RoomError as error:
        return Envelope(code=500, message=error.message, data=None)
    return Envelope(code=200, message="success", data=data)
