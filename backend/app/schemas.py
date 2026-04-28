from pydantic import BaseModel, Field

class FeedRequest(BaseModel):
    compartments: int = Field(
        ge=1,
        le=4,
        description="The number of compartments to dispense"
    )

class WaterRequest(BaseModel):
    duration_ms: int = Field(
        ge=1000,
        le=30000,
        description="How long the water pump should run, in milliseconds"
    )

    