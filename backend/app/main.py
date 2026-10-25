from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.routes.device import router as device_router
from app.mqtt_client import connect_mqtt, disconnect_mqtt

from app.routes.schedule import router as schedule_router

@asynccontextmanager
async def lifespan(app: FastAPI):

    print("Starting up backend...")
    connect_mqtt()

    yield

    print("Shutting down backend...")
    disconnect_mqtt()

app = FastAPI(
    title="Cat Feeder Backend", 
    lifespan=lifespan
)

@app.get("/")
def root():
    return {
        "service": "cat-feeder-backend",
        "status": "running",
    }

app.include_router(device_router)
app.include_router(schedule_router)