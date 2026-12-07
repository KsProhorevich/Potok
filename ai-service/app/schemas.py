from datetime import datetime
from typing import Any

from pydantic import BaseModel, Field


class PointIn(BaseModel):
    id: str
    timestamp: datetime
    value: float | None = None


class AnalyzeRequest(BaseModel):
    metricCode: str = Field(min_length=1, max_length=64)
    algorithm: str = "AUTO"
    sensitivity: float = 3.0
    windowSize: int = 20
    minObservations: int = 12
    warningThreshold: float = 3.0
    criticalThreshold: float = 5.0
    expectedMin: float | None = None
    expectedMax: float | None = None
    targetValue: float | None = None
    points: list[PointIn] = Field(default_factory=list)


class ObservationOut(BaseModel):
    id: str
    timestamp: datetime
    actualValue: float
    expectedValue: float | None
    deviationScore: float
    severity: str
    anomaly: bool
    algorithm: str
    algorithmVersion: str
    explanation: str
    recommendation: str


class AnalyzeResponse(BaseModel):
    algorithm: str
    algorithmVersion: str
    parameters: dict[str, Any]
    insufficientData: bool
    summary: str
    recommendations: list[str]
    observations: list[ObservationOut]
