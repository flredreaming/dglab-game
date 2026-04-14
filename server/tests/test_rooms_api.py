from typing import Optional

import pytest
from httpx import ASGITransport, AsyncClient
from pydantic import ValidationError

from app.api.rooms import room_manager
from app.core.models import CreateRoomConfigRequest, CreateRoomRequest, UpdateRoomConfigRequest, UpdateRoomPatchRequest
from app.main import app


@pytest.fixture
def anyio_backend() -> str:
    return "asyncio"


@pytest.fixture(autouse=True)
def reset_room_manager() -> None:
    room_manager.reset()


def test_room_request_contract_uses_explicit_config_models() -> None:
    assert CreateRoomRequest.model_fields["config"].annotation is CreateRoomConfigRequest
    assert UpdateRoomConfigRequest.model_fields["config"].annotation is UpdateRoomPatchRequest
    assert CreateRoomConfigRequest.model_fields["auto_continue_enabled"].annotation is bool
    assert CreateRoomConfigRequest.model_fields["total_rounds"].annotation is int
    assert CreateRoomConfigRequest.model_fields["player_roll_enabled"].annotation is bool
    assert UpdateRoomPatchRequest.model_fields["auto_continue_enabled"].annotation == Optional[bool]
    assert UpdateRoomPatchRequest.model_fields["total_rounds"].annotation == Optional[int]
    assert UpdateRoomPatchRequest.model_fields["player_roll_enabled"].annotation == Optional[bool]


def test_room_request_contract_exposes_typed_config_schema() -> None:
    schema = app.openapi()["components"]["schemas"]

    assert schema["CreateRoomConfigRequest"]["properties"] == {
        "autoContinueEnabled": {
            "type": "boolean",
            "title": "Autocontinueenabled",
            "default": True,
        },
        "totalRounds": {
            "type": "integer",
            "title": "Totalrounds",
            "default": 3,
        },
        "playerRollEnabled": {
            "type": "boolean",
            "title": "Playerrollenabled",
            "default": False,
        },
    }
    assert schema["UpdateRoomPatchRequest"]["properties"] == {
        "autoContinueEnabled": {
            "anyOf": [{"type": "boolean"}, {"type": "null"}],
            "title": "Autocontinueenabled",
        },
        "totalRounds": {
            "anyOf": [{"type": "integer"}, {"type": "null"}],
            "title": "Totalrounds",
        },
        "playerRollEnabled": {
            "anyOf": [{"type": "boolean"}, {"type": "null"}],
            "title": "Playerrollenabled",
        },
    }


def test_create_room_config_request_rejects_coerced_values() -> None:
    with pytest.raises(ValidationError):
        CreateRoomRequest.model_validate(
            {
                "game_id": "dice",
                "player_name": "Host",
                "config": {"totalRounds": "5"},
            }
        )

    with pytest.raises(ValidationError):
        CreateRoomRequest.model_validate(
            {
                "game_id": "dice",
                "player_name": "Host",
                "config": {"totalRounds": True},
            }
        )

    with pytest.raises(ValidationError):
        CreateRoomRequest.model_validate(
            {
                "game_id": "dice",
                "player_name": "Host",
                "config": {"autoContinueEnabled": "false"},
            }
        )


@pytest.mark.anyio
async def test_create_room_returns_host_player_and_waiting_room() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["message"] == "success"
    assert body["data"]["room_id"] == "0001"
    assert body["data"]["player_id"] == "0001-P1"
    assert body["data"]["room"]["room_id"] == "0001"
    assert body["data"]["room"]["game_id"] == "dice"
    assert body["data"]["room"]["status"] == "WAITING"
    assert body["data"]["room"]["config"] == {
        "autoContinueEnabled": True,
        "totalRounds": 3,
        "playerRollEnabled": False,
    }
    assert body["data"]["room"]["players"] == [
        {
            "player_id": "0001-P1",
            "name": "Host",
            "is_host": True,
            "is_ready": False,
            "continue_confirmed": False,
            "current_roll": None,
        }
    ]


@pytest.mark.anyio
async def test_join_room_returns_second_player_and_ready_room() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        room_id = create_response.json()["data"]["room_id"]

        response = await client.post(
            "/rooms/{room_id}/join".format(room_id=room_id),
            json={"player_name": "Guest"},
        )

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["message"] == "success"
    assert body["data"]["room_id"] == room_id
    assert body["data"]["player_id"] == "{room_id}-P2".format(room_id=room_id)
    assert body["data"]["room"]["status"] == "READY"
    assert len(body["data"]["room"]["players"]) == 2
    assert body["data"]["room"]["players"][1] == {
        "player_id": "{room_id}-P2".format(room_id=room_id),
        "name": "Guest",
        "is_host": False,
        "is_ready": False,
        "continue_confirmed": False,
        "current_roll": None,
    }


@pytest.mark.anyio
async def test_create_room_applies_custom_config() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.post(
            "/rooms",
            json={
                "game_id": "dice",
                "player_name": "Host",
                "config": {
                    "autoContinueEnabled": False,
                    "totalRounds": 5,
                },
            },
        )

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["message"] == "success"
    assert body["data"]["room"]["config"] == {
        "autoContinueEnabled": False,
        "totalRounds": 5,
        "playerRollEnabled": False,
    }


@pytest.mark.anyio
async def test_get_room_returns_current_room_snapshot() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        room_id = create_response.json()["data"]["room_id"]
        await client.post("/rooms/{room_id}/join".format(room_id=room_id), json={"player_name": "Guest"})

        response = await client.get("/rooms/{room_id}".format(room_id=room_id))

    body = response.json()
    assert response.status_code == 200
    assert body == {
        "code": 200,
        "message": "success",
        "data": {
            "room_id": room_id,
            "game_id": "dice",
            "status": "READY",
            "config": {
                "autoContinueEnabled": True,
                "totalRounds": 3,
                "playerRollEnabled": False,
            },
            "players": [
                {
                    "player_id": "{room_id}-P1".format(room_id=room_id),
                    "name": "Host",
                    "is_host": True,
                    "is_ready": False,
                    "continue_confirmed": False,
                    "current_roll": None,
                },
                {
                    "player_id": "{room_id}-P2".format(room_id=room_id),
                    "name": "Guest",
                    "is_host": False,
                    "is_ready": False,
                    "continue_confirmed": False,
                    "current_roll": None,
                },
            ],
            "current_match_id": None,
            "current_match": None,
            "last_match_summary": None,
        },
    }


@pytest.mark.anyio
async def test_get_room_returns_error_envelope_when_room_missing() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.get("/rooms/9999")

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "room not found",
        "data": None,
    }


@pytest.mark.anyio
async def test_join_room_returns_error_envelope_when_room_is_full() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        room_id = create_response.json()["data"]["room_id"]
        await client.post("/rooms/{room_id}/join".format(room_id=room_id), json={"player_name": "Guest"})

        response = await client.post(
            "/rooms/{room_id}/join".format(room_id=room_id),
            json={"player_name": "Extra"},
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "room is full",
        "data": None,
    }


@pytest.mark.anyio
async def test_update_room_config_allows_host_before_match_start() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        create_body = create_response.json()
        room_id = create_body["data"]["room_id"]
        host_player_id = create_body["data"]["player_id"]

        response = await client.patch(
            "/rooms/{room_id}/config".format(room_id=room_id),
            json={
                "player_id": host_player_id,
                "config": {
                    "autoContinueEnabled": False,
                    "totalRounds": 7,
                    "playerRollEnabled": True,
                },
            },
        )

    body = response.json()
    assert response.status_code == 200
    assert body["code"] == 200
    assert body["message"] == "success"
    assert body["data"]["config"] == {
        "autoContinueEnabled": False,
        "totalRounds": 7,
        "playerRollEnabled": True,
    }


@pytest.mark.anyio
async def test_update_room_config_rejects_non_host() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        room_id = create_response.json()["data"]["room_id"]
        join_response = await client.post("/rooms/{room_id}/join".format(room_id=room_id), json={"player_name": "Guest"})
        guest_player_id = join_response.json()["data"]["player_id"]

        response = await client.patch(
            "/rooms/{room_id}/config".format(room_id=room_id),
            json={
                "player_id": guest_player_id,
                "config": {
                    "autoContinueEnabled": False,
                    "totalRounds": 7,
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "only host can update room config",
        "data": None,
    }


@pytest.mark.anyio
async def test_update_room_config_rejects_after_match_started() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        create_body = create_response.json()
        room_id = create_body["data"]["room_id"]
        host_player_id = create_body["data"]["player_id"]
        join_response = await client.post("/rooms/{room_id}/join".format(room_id=room_id), json={"player_name": "Guest"})
        guest_player_id = join_response.json()["data"]["player_id"]

        room_manager.set_ready(room_id, host_player_id, True)
        room_manager.set_ready(room_id, guest_player_id, True)
        room_manager.start_match(room_id, host_player_id)

        response = await client.patch(
            "/rooms/{room_id}/config".format(room_id=room_id),
            json={
                "player_id": host_player_id,
                "config": {
                    "autoContinueEnabled": False,
                    "totalRounds": 7,
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "room config is locked after match start",
        "data": None,
    }


@pytest.mark.anyio
async def test_create_room_rejects_out_of_range_total_rounds() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.post(
            "/rooms",
            json={
                "game_id": "dice",
                "player_name": "Host",
                "config": {
                    "autoContinueEnabled": True,
                    "totalRounds": 21,
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "totalRounds must be between 1 and 20",
        "data": None,
    }


@pytest.mark.anyio
async def test_create_room_rejects_non_strict_config_types() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.post(
            "/rooms",
            json={
                "game_id": "dice",
                "player_name": "Host",
                "config": {
                    "autoContinueEnabled": "false",
                    "totalRounds": "5",
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": (
            "config.autoContinueEnabled: Input should be a valid boolean; "
            "config.totalRounds: Input should be a valid integer"
        ),
        "data": None,
    }


@pytest.mark.anyio
async def test_update_room_config_rejects_bool_total_rounds_at_request_boundary() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        create_response = await client.post("/rooms", json={"game_id": "dice", "player_name": "Host"})
        create_body = create_response.json()
        room_id = create_body["data"]["room_id"]
        host_player_id = create_body["data"]["player_id"]

        response = await client.patch(
            "/rooms/{room_id}/config".format(room_id=room_id),
            json={
                "player_id": host_player_id,
                "config": {
                    "totalRounds": True,
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "config.totalRounds: Input should be a valid integer",
        "data": None,
    }


@pytest.mark.anyio
async def test_create_room_rejects_bool_auto_continue_at_request_boundary_with_envelope() -> None:
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as client:
        response = await client.post(
            "/rooms",
            json={
                "game_id": "dice",
                "player_name": "Host",
                "config": {
                    "autoContinueEnabled": True,
                    "totalRounds": False,
                },
            },
        )

    assert response.status_code == 200
    assert response.json() == {
        "code": 500,
        "message": "config.totalRounds: Input should be a valid integer",
        "data": None,
    }
