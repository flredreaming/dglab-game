from fastapi import FastAPI

from app.api import rooms_router


app = FastAPI()
app.include_router(rooms_router)
