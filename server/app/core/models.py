from enum import Enum
from typing import Any, Dict, List, Optional, Union

from pydantic import BaseModel, ConfigDict, Field, model_serializer


class RoomStatus(str, Enum):
    WAITING = "WAITING"
    READY = "READY"
    PLAYING = "PLAYING"
    ROUND_CONFIRMING = "ROUND_CONFIRMING"
    FINISHED = "FINISHED"


class GameOutcome(str, Enum):
    WIN = "WIN"
    LOSE = "LOSE"
    DRAW = "DRAW"


class PlayerModel(BaseModel):
    player_id: str
    name: str
    is_host: bool
    is_ready: bool = False
    is_online: bool = Field(default=False, exclude=True)
    continue_confirmed: bool = False
    current_roll: Optional[int] = None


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
    rounds: List[RoundResultModel] = Field(default_factory=list)
    final_result: Optional[GameOutcome] = None
    status: RoomStatus = RoomStatus.PLAYING


class RoomConfigModel(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    auto_continue_enabled: bool = Field(default=True, alias="autoContinueEnabled")
    total_rounds: int = Field(default=3, alias="totalRounds")
    player_roll_enabled: bool = Field(default=False, alias="playerRollEnabled")

    @model_serializer(mode="plain")
    def serialize_model(self) -> Dict[str, Any]:
        return {
            "autoContinueEnabled": self.auto_continue_enabled,
            "totalRounds": self.total_rounds,
            "playerRollEnabled": self.player_roll_enabled,
        }


class CreateRoomConfigRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    auto_continue_enabled: bool = Field(default=True, alias="autoContinueEnabled", strict=True)
    total_rounds: int = Field(default=3, alias="totalRounds", strict=True)
    player_roll_enabled: bool = Field(default=False, alias="playerRollEnabled", strict=True)


class UpdateRoomPatchRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    auto_continue_enabled: Optional[bool] = Field(default=None, alias="autoContinueEnabled", strict=True)
    total_rounds: Optional[int] = Field(default=None, alias="totalRounds", strict=True)
    player_roll_enabled: Optional[bool] = Field(default=None, alias="playerRollEnabled", strict=True)


RoomConfigRequestModel = Union[CreateRoomConfigRequest, UpdateRoomPatchRequest]


class RoomModel(BaseModel):
    room_id: str
    game_id: str
    status: RoomStatus = RoomStatus.WAITING
    players: List[PlayerModel] = Field(default_factory=list)
    config: RoomConfigModel = Field(default_factory=RoomConfigModel)
    current_match_id: Optional[str] = None
    current_match: Optional[MatchSessionModel] = None
    last_match_summary: Optional[MatchSessionModel] = None


class Envelope(BaseModel):
    code: int
    message: str
    data: Any


class CreateRoomRequest(BaseModel):
    game_id: str
    player_name: str
    config: CreateRoomConfigRequest = Field(default_factory=CreateRoomConfigRequest)


class JoinRoomRequest(BaseModel):
    player_name: str


class UpdateRoomConfigRequest(BaseModel):
    player_id: str
    config: UpdateRoomPatchRequest
