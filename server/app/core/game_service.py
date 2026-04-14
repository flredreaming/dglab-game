import random
from typing import TYPE_CHECKING, Any, Dict, List, Optional

from app.core.models import CreateRoomConfigRequest, GameOutcome, RoomModel, RoundResultModel, UpdateRoomPatchRequest

if TYPE_CHECKING:
    from app.core.room_manager import RoomManager


class GameService:
    def roll_value(self, match_id: str, round_number: int, player_id: str) -> int:
        rng = random.Random("{match_id}:{round_number}:{player_id}".format(
            match_id=match_id,
            round_number=round_number,
            player_id=player_id,
        ))
        return rng.randint(1, 6)

    def build_round_result(
        self,
        round_number: int,
        player_one_value: int,
        player_two_value: int,
    ) -> RoundResultModel:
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
            round_index=round_number,
            player_one_value=player_one_value,
            player_two_value=player_two_value,
            player_one_result=player_one_result,
            player_two_result=player_two_result,
        )

    @staticmethod
    def final_result_for(rounds: List[RoundResultModel]) -> GameOutcome:
        player_one_round_wins = sum(1 for round_result in rounds if round_result.player_one_result == GameOutcome.WIN)
        player_two_round_wins = sum(1 for round_result in rounds if round_result.player_two_result == GameOutcome.WIN)

        if player_one_round_wins > player_two_round_wins:
            return GameOutcome.WIN
        if player_one_round_wins < player_two_round_wins:
            return GameOutcome.LOSE
        return GameOutcome.DRAW


class RoomService:
    def __init__(self, room_manager: "RoomManager") -> None:
        self.room_manager = room_manager

    def create_room(
        self,
        game_id: str,
        player_name: str,
        config: Optional[CreateRoomConfigRequest] = None,
    ) -> Dict[str, Any]:
        player_id, room = self.room_manager.create_room(game_id, player_name, config)
        return self._room_action_payload(room, player_id)

    def join_room(self, room_id: str, player_name: str) -> Dict[str, Any]:
        player_id, room = self.room_manager.join_room(room_id, player_name)
        return self._room_action_payload(room, player_id)

    def get_room(self, room_id: str) -> Dict[str, Any]:
        room = self.room_manager.get_room(room_id)
        return room.model_dump(mode="json", by_alias=True)

    def update_room_config(self, room_id: str, player_id: str, config: UpdateRoomPatchRequest) -> Dict[str, Any]:
        room = self.room_manager.update_room_config(room_id, player_id, config)
        return room.model_dump(mode="json", by_alias=True)

    @staticmethod
    def _room_action_payload(room: RoomModel, player_id: str) -> Dict[str, Any]:
        return {
            "room_id": room.room_id,
            "player_id": player_id,
            "room": room.model_dump(mode="json", by_alias=True),
        }
