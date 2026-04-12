from typing import Any, Dict

from fastapi import APIRouter


router = APIRouter()


@router.get("/health")
async def health() -> Dict[str, Any]:
    return {
        "code": 200,
        "message": "success",
        "data": {"status": "ok"},
    }
