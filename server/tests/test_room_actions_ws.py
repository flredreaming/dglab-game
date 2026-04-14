from typing import Any, Dict, Optional, Tuple

from fastapi.testclient import TestClient
import pytest

from app.api.rooms import room_manager
from app.main import app


@pytest.fixture(autouse=True)
def reset_room_manager() -> None:
    room_manager.reset()


def _create_room_with_guest(client: TestClient, config: Optional[Dict[str, Any]] = None) -> Tuple[str, str, str]:
    create_payload = {"game_id": "dice", "player_name": "Host"}
    if config is not None:
        create_payload["config"] = config

    create_response = client.post("/rooms", json=create_payload)
    create_body = create_response.json()
    room_id = create_body["data"]["room_id"]
    host_player_id = create_body["data"]["player_id"]

    join_response = client.post("/rooms/{room_id}/join".format(room_id=room_id), json={"player_name": "Guest"})
    guest_player_id = join_response.json()["data"]["player_id"]
    return room_id, host_player_id, guest_player_id


def _receive_room_snapshot(websocket) -> dict:
    message = websocket.receive_json()
    assert message["code"] == 200
    assert message["message"] == "room_snapshot"
    assert message["data"]["event"] == "room_snapshot"
    return message["data"]["room"]


def test_set_ready_returns_initial_and_updated_room_snapshot() -> None:
    client = TestClient(app)
    room_id, host_player_id, _guest_player_id = _create_room_with_guest(client)

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as websocket:
        initial_message = websocket.receive_json()
        websocket.send_json({"type": "set_ready", "is_ready": True})
        updated_message = websocket.receive_json()

    assert initial_message["code"] == 200
    assert initial_message["message"] == "room_snapshot"
    assert initial_message["data"]["event"] == "room_snapshot"
    assert initial_message["data"]["room"]["players"][0]["is_ready"] is False

    assert updated_message["code"] == 200
    assert updated_message["message"] == "room_snapshot"
    assert updated_message["data"]["event"] == "room_snapshot"
    assert updated_message["data"]["room"]["room_id"] == room_id
    assert updated_message["data"]["room"]["players"][0]["player_id"] == host_player_id
    assert updated_message["data"]["room"]["players"][0]["is_ready"] is True


def test_start_match_returns_error_when_both_players_not_ready() -> None:
    client = TestClient(app)
    room_id, host_player_id, _guest_player_id = _create_room_with_guest(client)

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as websocket:
        websocket.receive_json()
        websocket.send_json({"type": "start_match"})
        error_message = websocket.receive_json()

    assert error_message == {
        "code": 500,
        "message": "both players must be ready",
        "data": None,
    }


def test_start_match_sets_playing_status_and_current_match() -> None:
    client = TestClient(app)
    room_id, host_player_id, guest_player_id = _create_room_with_guest(client)

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as host_socket:
        host_socket.receive_json()
        host_socket.send_json({"type": "set_ready", "is_ready": True})
        host_socket.receive_json()

        with client.websocket_connect(
            "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=guest_player_id)
        ) as guest_socket:
            guest_socket.receive_json()
            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            guest_socket.receive_json()
            host_socket.receive_json()

            host_socket.send_json({"type": "start_match"})
            match_started_message = host_socket.receive_json()

    room_snapshot = match_started_message["data"]["room"]
    assert match_started_message["code"] == 200
    assert match_started_message["message"] == "room_snapshot"
    assert room_snapshot["status"] == "PLAYING"
    assert room_snapshot["config"] == {
        "autoContinueEnabled": True,
        "totalRounds": 3,
        "playerRollEnabled": False,
    }
    assert room_snapshot["current_match_id"] is not None
    assert room_snapshot["current_match"] == {
        "match_id": room_snapshot["current_match_id"],
        "room_id": room_id,
        "current_round": 0,
        "total_rounds": 3,
        "rounds": [],
        "final_result": None,
        "status": "PLAYING",
    }


def test_match_finishes_after_third_round_confirmations() -> None:
    client = TestClient(app)
    room_id, host_player_id, guest_player_id = _create_room_with_guest(client)

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as host_socket:
        _receive_room_snapshot(host_socket)

        with client.websocket_connect(
            "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=guest_player_id)
        ) as guest_socket:
            _receive_room_snapshot(guest_socket)

            host_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(guest_socket)
            _receive_room_snapshot(host_socket)

            host_socket.send_json({"type": "start_match"})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            for round_index in range(1, 4):
                host_socket.send_json({"type": "play_next_round"})
                host_round_snapshot = _receive_room_snapshot(host_socket)
                guest_round_snapshot = _receive_room_snapshot(guest_socket)

                assert host_round_snapshot["status"] == "ROUND_CONFIRMING"
                assert guest_round_snapshot["status"] == "ROUND_CONFIRMING"
                assert host_round_snapshot["current_match"]["current_round"] == round_index
                assert len(host_round_snapshot["current_match"]["rounds"]) == round_index
                assert set(host_round_snapshot["current_match"]["rounds"][-1].keys()) == {
                    "round_index",
                    "player_one_value",
                    "player_two_value",
                    "player_one_result",
                    "player_two_result",
                }
                assert all(player["continue_confirmed"] is False for player in host_round_snapshot["players"])

                host_socket.send_json({"type": "confirm_next_round"})
                host_confirm_snapshot = _receive_room_snapshot(host_socket)
                guest_confirm_snapshot = _receive_room_snapshot(guest_socket)

                assert host_confirm_snapshot["status"] == "ROUND_CONFIRMING"
                assert guest_confirm_snapshot["status"] == "ROUND_CONFIRMING"
                assert host_confirm_snapshot["players"][0]["continue_confirmed"] is True
                assert host_confirm_snapshot["players"][1]["continue_confirmed"] is False

                guest_socket.send_json({"type": "confirm_next_round"})
                host_post_confirm_snapshot = _receive_room_snapshot(host_socket)
                guest_post_confirm_snapshot = _receive_room_snapshot(guest_socket)

                expected_status = "FINISHED" if round_index == 3 else "PLAYING"
                assert host_post_confirm_snapshot["status"] == expected_status
                assert guest_post_confirm_snapshot["status"] == expected_status
                assert all(player["continue_confirmed"] is False for player in host_post_confirm_snapshot["players"])

            final_snapshot = host_post_confirm_snapshot
            assert final_snapshot["current_match_id"] is None
            assert final_snapshot["current_match"] is None
            assert final_snapshot["last_match_summary"]["status"] == "FINISHED"
            assert final_snapshot["last_match_summary"]["current_round"] == 3
            assert final_snapshot["last_match_summary"]["final_result"] in {"WIN", "LOSE", "DRAW"}
            assert len(final_snapshot["last_match_summary"]["rounds"]) == 3
            assert set(final_snapshot["last_match_summary"]["rounds"][-1].keys()) == {
                "round_index",
                "player_one_value",
                "player_two_value",
                "player_one_result",
                "player_two_result",
            }


def test_start_match_uses_configured_total_rounds() -> None:
    client = TestClient(app)
    room_id, host_player_id, guest_player_id = _create_room_with_guest(
        client,
        config={
            "autoContinueEnabled": False,
            "totalRounds": 5,
        },
    )

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as host_socket:
        host_socket.receive_json()
        host_socket.send_json({"type": "set_ready", "is_ready": True})
        host_socket.receive_json()

        with client.websocket_connect(
            "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=guest_player_id)
        ) as guest_socket:
            guest_socket.receive_json()
            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            guest_socket.receive_json()
            host_socket.receive_json()

            host_socket.send_json({"type": "start_match"})
            match_started_message = host_socket.receive_json()

    room_snapshot = match_started_message["data"]["room"]
    assert room_snapshot["config"] == {
        "autoContinueEnabled": False,
        "totalRounds": 5,
        "playerRollEnabled": False,
    }
    assert room_snapshot["current_match"]["total_rounds"] == 5


def test_player_roll_mode_requires_rolls_before_play_next_round() -> None:
    client = TestClient(app)
    room_id, host_player_id, guest_player_id = _create_room_with_guest(
        client,
        config={
            "playerRollEnabled": True,
        },
    )

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as host_socket:
        _receive_room_snapshot(host_socket)

        with client.websocket_connect(
            "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=guest_player_id)
        ) as guest_socket:
            _receive_room_snapshot(guest_socket)

            host_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(guest_socket)
            _receive_room_snapshot(host_socket)

            host_socket.send_json({"type": "start_match"})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            host_socket.send_json({"type": "play_next_round"})
            error_message = host_socket.receive_json()

    assert error_message == {
        "code": 500,
        "message": "both players must roll before resolving the round",
        "data": None,
    }


def test_player_roll_mode_rolls_then_play_next_round_resolves_round() -> None:
    client = TestClient(app)
    room_id, host_player_id, guest_player_id = _create_room_with_guest(
        client,
        config={
            "playerRollEnabled": True,
        },
    )

    with client.websocket_connect(
        "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=host_player_id)
    ) as host_socket:
        _receive_room_snapshot(host_socket)

        with client.websocket_connect(
            "/ws/rooms/{room_id}?player_id={player_id}".format(room_id=room_id, player_id=guest_player_id)
        ) as guest_socket:
            _receive_room_snapshot(guest_socket)

            host_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            guest_socket.send_json({"type": "set_ready", "is_ready": True})
            _receive_room_snapshot(guest_socket)
            _receive_room_snapshot(host_socket)

            host_socket.send_json({"type": "start_match"})
            _receive_room_snapshot(host_socket)
            _receive_room_snapshot(guest_socket)

            host_socket.send_json({"type": "roll"})
            host_after_roll = _receive_room_snapshot(host_socket)
            guest_after_host_roll = _receive_room_snapshot(guest_socket)

            guest_socket.send_json({"type": "roll"})
            host_after_guest_roll = _receive_room_snapshot(host_socket)
            guest_after_roll = _receive_room_snapshot(guest_socket)

            assert host_after_roll["status"] == "PLAYING"
            assert guest_after_host_roll["status"] == "PLAYING"
            assert host_after_roll["players"][0]["current_roll"] is not None
            assert host_after_roll["players"][1]["current_roll"] is None
            assert host_after_guest_roll["players"][0]["current_roll"] is not None
            assert host_after_guest_roll["players"][1]["current_roll"] is not None
            assert host_after_guest_roll["current_match"]["current_round"] == 0
            assert guest_after_roll["current_match"]["current_round"] == 0

            host_socket.send_json({"type": "play_next_round"})
            host_round_snapshot = _receive_room_snapshot(host_socket)
            guest_round_snapshot = _receive_room_snapshot(guest_socket)

    assert host_round_snapshot["status"] == "ROUND_CONFIRMING"
    assert guest_round_snapshot["status"] == "ROUND_CONFIRMING"
    assert host_round_snapshot["current_match"]["current_round"] == 1
    assert len(host_round_snapshot["current_match"]["rounds"]) == 1
    assert all(player["current_roll"] is None for player in host_round_snapshot["players"])
