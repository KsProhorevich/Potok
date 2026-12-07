from fastapi import FastAPI, HTTPException

from app.schemas import AnalyzeRequest, AnalyzeResponse
from app.service import analyze

app = FastAPI(title="Сервис обнаружения отклонений", version="1.0.0")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP", "service": "anomaly-analysis", "version": "1.0.0"}


@app.post("/internal/analyze", response_model=AnalyzeResponse)
def internal_analyze(request: AnalyzeRequest) -> AnalyzeResponse:
    try:
        return analyze(request)
    except ValueError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error
