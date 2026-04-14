from typing import Dict, List, Optional, Tuple

from app.core.errors import RoomError
from app.core.game_service import GameService
from app.core.models import (
    CreateRoomConfigRequest,
    MatchSessionModel,
    PlayerModel,
    RoomConfigModel,
    RoomConfigRequestModel,
    RoomModel,
    RoomStatus,
    UpdateRoomPatchRequest,
)


class RoomManager:
    def __init__(self, game_service: Optional[GameService] = None) -> None:
        self.game_service = game_service or GameService()
        self.reset()

    def reset(self) -> None:
        self._rooms = {}  # type: Dict[str, RoomModel]
        self._next_room_number = 1

    def create_room(
        self,
        game_id: str,
        player_name: str,
        config: Optional[CreateRoomConfigRequest] = None,
    ) -> Tuple[str, RoomModel]:
        room_id = self._generate_room_id()
        host_player = PlayerModel(
            player_id="{room_id}-P1".format(room_id=room_id),
            name=player_name,
            is_host=True,
        )
        room = RoomModel(
            room_id=room_id,
            game_id=game_id,
            status=RoomStatus.WAITING,
            players=[host_player],
            config=self._build_room_config(config),
        )
        self._rooms[room_id] = room
        return host_player.player_id, room

    def join_room(self, room_id: str, player_name: str) -> Tuple[str, RoomModel]:
        room = self.get_room(room_id)
        if len(room.players) >= 2:
            raise RoomError("room is full")

        guest_player = PlayerModel(
            player_id="{room_id}-P2".format(room_id=room_id),
            name=player_name,
            is_host=False,
        )
        updated_room = room.model_copy(
            update={
                "status": RoomStatus.READY,
                "players": room.players + [guest_player],
            }
        )
        self._rooms[room_id] = updated_room
        return guest_player.player_id, updated_room

    def get_room(self, room_id: str) -> RoomModel:
        room = self._rooms.get(room_id)
        if room is None:
            raise RoomError("room not found")
        return room

    def set_player_online(self, room_id: str, player_id: str, is_online: bool) -> RoomModel:
        room = self.get_room(room_id)
        player_index = self._find_player_index(room.players, player_id)
        updated_players = list(room.players)
        updated_players[player_index] = updated_players[player_index].model_copy(update={"is_online": is_online})
        updated_room = room.model_copy(update={"players": updated_players})
        self._rooms[room_id] = updated_room
        return updated_room

    def set_ready(self, room_id: str, player_id: str, is_ready: bool) -> RoomModel:
        room = self.get_room(room_id)
        player_index = self._find_player_index(room.players, player_id)
        updated_players = list(room.players)
        updated_players[player_index] = updated_players[player_index].model_copy(update={"is_ready": is_ready})
        updated_room = room.model_copy(
            update={
                "players": updated_players,
                "status": self._derive_waiting_status(updated_players, room.status),
            }
        )
        self._rooms[room_id] = updated_room
        return updated_room

    def roll(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        current_match = self._require_current_match(room)

        if room.status != RoomStatus.PLAYING:
            raise RoomError("match is not in playing state")
        if not room.config.player_roll_enabled:
            raise RoomError("player roll is disabled")
        if current_match.current_round >= current_match.total_rounds:
            raise RoomError("all rounds already played")

        player_index = self._find_player_index(room.players, player_id)
        player = room.players[player_index]
        if player.current_roll is not None:
            raise RoomError("player already rolled this round")

        next_round_number = current_match.current_round + 1
        rolled_value = self.game_service.roll_value(current_match.match_id, next_round_number, player_id)
        updated_players = list(room.players)
        updated_players[player_index] = updated_players[player_index].model_copy(update={"current_roll": rolled_value})
        updated_room = room.model_copy(update={"players": updated_players})
        self._rooms[room_id] = updated_room
        return updated_room

    def start_match(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        player = room.players[self._find_player_index(room.players, player_id)]
        if not player.is_host:
            raise RoomError("only host can start match")
        if len(room.players) < 2:
            raise RoomError("room needs 2 players")
        if any(not room_player.is_ready for room_player in room.players):
            raise RoomError("both players must be ready")

        match_id = "{room_id}-M1".format(room_id=room.room_id)
        current_match = MatchSessionModel(
            match_id=match_id,
            room_id=room.room_id,
            total_rounds=room.config.total_rounds,
        )
        updated_players = [
            room_player.model_copy(update={"continue_confirmed": False, "current_roll": None})
            for room_player in room.players
        ]
        updated_room = room.model_copy(
            update={
                "status": RoomStatus.PLAYING,
                "players": updated_players,
                "current_match_id": match_id,
                "current_match": current_match,
                "last_match_summary": None,
            }
        )
        self._rooms[room_id] = updated_room
        return updated_room

    def update_room_config(self, room_id: str, player_id: str, config: UpdateRoomPatchRequest) -> RoomModel:
        room = self.get_room(room_id)
        player = room.players[self._find_player_index(room.players, player_id)]
        if not player.is_host:
            raise RoomError("only host can update room config")
        if room.status not in (RoomStatus.WAITING, RoomStatus.READY):
            raise RoomError("room config is locked after match start")

        updated_room = room.model_copy(update={"config": self._build_room_config(config, room.config)})
        self._rooms[room_id] = updated_room
        return updated_room

    def play_next_round(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        current_match = self._require_current_match(room)
        self._find_player_index(room.players, player_id)

        if room.status != RoomStatus.PLAYING:
            raise RoomError("match is not in playing state")

        if current_match.current_round >= current_match.total_rounds:
            raise RoomError("all rounds already played")

        next_round_number = current_match.current_round + 1
        if room.config.player_roll_enabled:
            if any(room_player.current_roll is None for room_player in room.players):
                raise RoomError("both players must roll before resolving the round")
            player_one_value = room.players[0].current_roll
            player_two_value = room.players[1].current_roll
        else:
            player_one_value = self.game_service.roll_value(
                current_match.match_id,
                next_round_number,
                room.players[0].player_id,
            )
            player_two_value = self.game_service.roll_value(
                current_match.match_id,
                next_round_number,
                room.players[1].player_id,
            )

        round_result = self.game_service.build_round_result(
            round_number=next_round_number,
            player_one_value=player_one_value,
            player_two_value=player_two_value,
        )
        updated_players = [
            room_player.model_copy(update={"continue_confirmed": False, "current_roll": None})
            for room_player in room.players
        ]
        updated_match = current_match.model_copy(
            update={
                "current_round": next_round_number,
                "rounds": current_match.rounds + [round_result],
                "status": RoomStatus.ROUND_CONFIRMING,
            }
        )
        updated_room = room.model_copy(
            update={
                "status": RoomStatus.ROUND_CONFIRMING,
                "players": updated_players,
                "current_match": updated_match,
            }
        )
        self._rooms[room_id] = updated_room
        return updated_room

    def confirm_next_round(self, room_id: str, player_id: str) -> RoomModel:
        room = self.get_room(room_id)
        current_match = self._require_current_match(room)

        if room.status != RoomStatus.ROUND_CONFIRMING:
            raise RoomError("match is not awaiting round confirmation")

        player_index = self._find_player_index(room.players, player_id)
        updated_players = list(room.players)
        updated_players[player_index] = updated_players[player_index].model_copy(update={"continue_confirmed": True})

        if not all(room_player.continue_confirmed for room_player in updated_players):
            updated_room = room.model_copy(update={"players": updated_players})
            self._rooms[room_id] = updated_room
            return updated_room

        reset_players = [
            room_player.model_copy(update={"continue_confirmed": False, "current_roll": None})
            for room_player in updated_players
        ]

        if current_match.current_round >= current_match.total_rounds:
            final_result = self.game_service.final_result_for(current_match.rounds)
            match_summary = current_match.model_copy(
                update={
                    "status": RoomStatus.FINISHED,
                    "final_result": final_result,
                }
            )
            updated_room = room.model_copy(
                update={
                    "status": RoomStatus.FINISHED,
                    "players": reset_players,
                    "current_match_id": None,
                    "current_match": None,
                    "last_match_summary": match_summary,
                }
            )
            self._rooms[room_id] = updated_room
            return updated_room

        updated_match = current_match.model_copy(update={"status": RoomStatus.PLAYING})
        updated_room = room.model_copy(
            update={
                "status": RoomStatus.PLAYING,
                "players": reset_players,
                "current_match": updated_match,
            }
        )
        self._rooms[room_id] = updated_room
        return updated_room

    def _generate_room_id(self) -> str:
        room_id = "{number:04d}".format(number=self._next_room_number)
        self._next_room_number += 1
        return room_id

    @staticmethod
    def _build_room_config(
        payload: Optional[RoomConfigRequestModel],
        current_config: Optional[RoomConfigModel] = None,
    ) -> RoomConfigModel:
        auto_continue_enabled = True
        total_rounds = 3
        player_roll_enabled = False
        if current_config is not None:
            auto_continue_enabled = current_config.auto_continue_enabled
            total_rounds = current_config.total_rounds
            player_roll_enabled = current_config.player_roll_enabled

        if isinstance(payload, CreateRoomConfigRequest):
            auto_continue_enabled = payload.auto_continue_enabled
            total_rounds = payload.total_rounds
            player_roll_enabled = payload.player_roll_enabled
        elif isinstance(payload, UpdateRoomPatchRequest):
            if payload.auto_continue_enabled is not None:
                auto_continue_enabled = payload.auto_continue_enabled
            if payload.total_rounds is not None:
                total_rounds = payload.total_rounds
            if payload.player_roll_enabled is not None:
                player_roll_enabled = payload.player_roll_enabled

        if total_rounds < 1 or total_rounds > 20:
            raise RoomError("totalRounds must be between 1 and 20")

        return RoomConfigModel(
            auto_continue_enabled=auto_continue_enabled,
            total_rounds=total_rounds,
            player_roll_enabled=player_roll_enabled,
        )

    @staticmethod
    def _derive_waiting_status(players: List[PlayerModel], current_status: RoomStatus) -> RoomStatus:
        if current_status in (RoomStatus.PLAYING, RoomStatus.ROUND_CONFIRMING, RoomStatus.FINISHED):
            return current_status
        if len(players) < 2:
            return RoomStatus.WAITING
        return RoomStatus.READY

    @staticmethod
    def _require_current_match(room: RoomModel) -> MatchSessionModel:
        if room.current_match is None:
            raise RoomError("match not started")
        return room.current_match

    @staticmethod
    def _find_player_index(players: List[PlayerModel], player_id: str) -> int:
        for index, player in enumerate(players):
            if player.player_id == player_id:
                return index
        raise RoomError("player not found")
