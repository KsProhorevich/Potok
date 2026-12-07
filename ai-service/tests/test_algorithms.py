from datetime import datetime, timedelta, timezone

import pytest
from fastapi.testclient import TestClient

from app.main import app
from app.schemas import AnalyzeRequest, PointIn
from app.service import analyze

client = TestClient(app)


def series(values, start=None):
    moment = start or datetime(2026, 1, 1, tzinfo=timezone.utc)
    return [PointIn(id=str(index), timestamp=moment + timedelta(minutes=index), value=value) for index, value in enumerate(values)]


def request(values, **kwargs):
    payload = dict(
        metricCode="order_processing_time",
        algorithm="ROLLING_ZSCORE",
        sensitivity=3,
        windowSize=10,
        minObservations=8,
        warningThreshold=3,
        criticalThreshold=5,
        points=series(values),
    )
    payload.update(kwargs)
    return AnalyzeRequest(**payload)


def test_health():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "UP"


def test_normal_series_has_no_anomaly():
    result = analyze(request([40 + (index % 3) * 0.2 for index in range(30)]))
    assert result.observations == []
    assert result.insufficientData is False


def test_sharp_rise_is_detected():
    values = [40] * 20 + [160]
    result = analyze(request(values, algorithm="CHANGE_POINT"))
    assert result.observations
    assert result.observations[-1].actualValue == 160
    assert "рост" in result.observations[-1].explanation


def test_sharp_drop_is_detected():
    values = [50] * 20 + [5]
    result = analyze(request(values, algorithm="CHANGE_POINT", metricCode="orders_per_minute"))
    assert any(item.actualValue == 5 for item in result.observations)
    assert any("падение" in item.explanation for item in result.observations)


def test_range_breach():
    result = analyze(request([10] * 12 + [50], algorithm="ROLLING_ZSCORE", expectedMin=0, expectedMax=20, sensitivity=20))
    assert any(item.algorithm == "range_threshold" for item in result.observations)


def test_short_series():
    result = analyze(request([1, 2, 3], minObservations=8))
    assert result.insufficientData is True
    assert result.observations == []


def test_empty_series():
    result = analyze(request([]))
    assert result.insufficientData is True


def test_gaps_are_skipped():
    points = series([40] * 15)
    points[3] = PointIn(id="3", timestamp=points[3].timestamp, value=None)
    points.append(PointIn(id="bad", timestamp=points[-1].timestamp, value=float("nan")))
    result = analyze(AnalyzeRequest(
        metricCode="error_count",
        algorithm="ROLLING_ZSCORE",
        sensitivity=3,
        windowSize=10,
        minObservations=8,
        warningThreshold=3,
        criticalThreshold=5,
        points=points,
    ))
    assert result.parameters["skipped"] == 2


def test_constant_series_has_no_false_anomaly():
    result = analyze(request([7] * 25, algorithm="AUTO"))
    assert result.observations == []


def test_constant_series_with_spike():
    result = analyze(request([7] * 20 + [70], algorithm="MEDIAN_MAD"))
    assert any(item.actualValue == 70 for item in result.observations)


def test_invalid_sensitivity():
    with pytest.raises(ValueError):
        analyze(request([1] * 10, sensitivity=0))


def test_invalid_payload_returns_422():
    response = client.post("/internal/analyze", json={"metricCode": "", "points": []})
    assert response.status_code == 422


def test_auto_uses_more_than_one_signal_name_on_spike():
    result = analyze(request([20] * 25 + [200], algorithm="AUTO", expectedMax=50))
    assert result.observations
    assert result.algorithm == "ensemble"
    assert "1.0.0" == result.algorithmVersion
