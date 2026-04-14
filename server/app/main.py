from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.api import rooms_router
from app.core.errors import format_validation_errors
from app.core.models import Envelope
from app.ws import rooms_ws_router


app = FastAPI()


@app.exception_handler(RequestValidationError)
async def request_validation_exception_handler(
    request: Request, exc: RequestValidationError
) -> JSONResponse:
    envelope = Envelope(code=500, message=format_validation_errors(exc.errors()), data=None)
    return JSONResponse(status_code=200, content=envelope.model_dump())


app.include_router(rooms_router)
app.include_router(rooms_ws_router)
