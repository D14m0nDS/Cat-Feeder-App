from contextlib import asynccontextmanager

from fastapi import FastAPI

from app.auth import docs_enabled, require_configured_key
from app.routes.device import router as device_router
from app.mqtt_client import connect_mqtt, disconnect_mqtt

from app.routes.schedule import router as schedule_router

@asynccontextmanager
async def lifespan(app: FastAPI):
    require_configured_key()
    print("Starting up backend...")
    connect_mqtt()

    yield

    print("Shutting down backend...")
    disconnect_mqtt()

_expose_docs = docs_enabled()

app = FastAPI(
    title="Cat Feeder Backend",
    lifespan=lifespan,
    docs_url="/docs" if _expose_docs else None,
    redoc_url=None,
    openapi_url="/openapi.json" if _expose_docs else None,
)

@app.get("/health")
def health():
    return {"status": "ok"}

@app.get("/")
def root():
    return {
        "service": "cat-feeder-backend",
        "status": "running",
    }

app.include_router(device_router)
app.include_router(schedule_router)