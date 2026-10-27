from pydantic import BaseModel, Field, ConfigDict, model_validator
from datetime import datetime

class FeedRequest(BaseModel):
    compartments: int = Field(
        ge=1,
        le=3,
        description="The number of compartments to dispense"
    )

class WaterRequest(BaseModel):
    duration_ms: int = Field(
        ge=1000,
        le=30000,
        description="How long the water pump should run, in milliseconds"
    )

class DeviceCommandResponse(BaseModel):
    command: str
    device_status: str
    device_detail: str | None = None

class DeviceStatusResponse(BaseModel):
    device_status: str
    device_detail: str | None = None
    stored_count: int | None = None
    local_time: str | None = None

class ScheduleFeedingCreate(BaseModel):
    time: str = Field(
        pattern=r"^(?:[01]\d|2[0-3]):[0-5]\d$"
    )

    compartments: int = Field(
        ge=1,
        le=3,
        description="The number of compartments to dispense"
    )

class ScheduleCreate(BaseModel):
    name: str = Field(
        min_length=1,
        max_length=50
    )

    feedings: list[ScheduleFeedingCreate] = Field(
        min_length=1,
        max_length=3
    )

    @model_validator(mode="after")
    def feeding_times_are_unique(self):
        times = [feeding.time for feeding in self.feedings]
        if len(times) != len(set(times)):
            raise ValueError("Each feeding needs a different time")
        return self 

class ScheduleFeedingResponse(BaseModel):
    model_config = ConfigDict(
        from_attributes=True
    )

    id: int
    time: str
    compartments: int
    order_index: int

class ScheduleResponse(BaseModel):
    model_config = ConfigDict(
        from_attributes=True
    )

    id: str
    name: str
    is_active: bool
    created_at: datetime
    updated_at: datetime
    feedings: list[ScheduleFeedingResponse]

class ScheduleSyncResponse(ScheduleResponse):
    device_status: str
    device_detail: str | None = None

class ScheduleDeleteResponse(BaseModel):
    id: str
    was_active: bool
    device_status: str | None = None
    device_detail: str | None = None