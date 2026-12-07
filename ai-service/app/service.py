from app.algorithms import (
    ENSEMBLE_VERSION,
    change_point,
    clean,
    isolation_forest,
    median_mad,
    merge,
    range_threshold,
    recommendation_for,
    rolling_zscore,
    validate,
)
from app.schemas import AnalyzeRequest, AnalyzeResponse, ObservationOut


def analyze(request: AnalyzeRequest) -> AnalyzeResponse:
    validate(
        request.algorithm,
        request.sensitivity,
        request.windowSize,
        request.minObservations,
        request.warningThreshold,
        request.criticalThreshold,
        len(request.points),
    )
    points, skipped = clean(request.points)
    parameters = {
        "algorithm": request.algorithm,
        "sensitivity": request.sensitivity,
        "windowSize": request.windowSize,
        "minObservations": request.minObservations,
        "warningThreshold": request.warningThreshold,
        "criticalThreshold": request.criticalThreshold,
        "expectedMin": request.expectedMin,
        "expectedMax": request.expectedMax,
        "skipped": skipped,
    }
    if len(points) < request.minObservations:
        return AnalyzeResponse(
            algorithm=request.algorithm,
            algorithmVersion=ENSEMBLE_VERSION,
            parameters=parameters,
            insufficientData=True,
            summary=(
                f"Недостаточно наблюдений для анализа: доступно {len(points)}, "
                f"требуется не меньше {request.minObservations}. Пропущено некорректных значений: {skipped}."
            ),
            recommendations=[recommendation_for(request.metricCode)],
            observations=[],
        )

    selected = request.algorithm
    groups = []
    if selected in {"AUTO", "ROLLING_ZSCORE"}:
        groups.append(rolling_zscore(points, request.windowSize, request.minObservations, request.sensitivity,
                                     request.warningThreshold, request.criticalThreshold))
    if selected in {"AUTO", "MEDIAN_MAD"}:
        groups.append(median_mad(points, request.windowSize, request.minObservations, request.sensitivity,
                                 request.warningThreshold, request.criticalThreshold))
    if selected in {"AUTO", "CHANGE_POINT"}:
        groups.append(change_point(points, request.windowSize, request.minObservations, request.sensitivity,
                                   request.warningThreshold, request.criticalThreshold))
    if selected == "AUTO":
        groups.append(isolation_forest(points, request.minObservations, request.warningThreshold, request.criticalThreshold))
    if selected == "ISOLATION_FOREST":
        groups.append(isolation_forest(points, request.minObservations, request.warningThreshold, request.criticalThreshold))
    groups.append(range_threshold(points, request.expectedMin, request.expectedMax, request.warningThreshold, request.criticalThreshold))

    findings = merge(groups, request.metricCode)
    observations = [
        ObservationOut(
            id=item.id,
            timestamp=item.timestamp,
            actualValue=item.actual,
            expectedValue=item.expected,
            deviationScore=item.score,
            severity=item.severity,
            anomaly=True,
            algorithm=item.algorithm,
            algorithmVersion=item.version,
            explanation=item.explanation,
            recommendation=item.recommendation,
        )
        for item in findings
    ]
    if observations:
        summary = f"Обнаружено отклонений: {len(observations)}. Использован набор алгоритмов «{selected}», версия {ENSEMBLE_VERSION}."
    else:
        summary = "Отклонений по заданным правилам не обнаружено. Это не гарантирует отсутствие проблем вне наблюдаемого ряда."
    if skipped:
        summary += f" Пропущено некорректных значений: {skipped}."
    return AnalyzeResponse(
        algorithm=selected if selected != "AUTO" else "ensemble",
        algorithmVersion=ENSEMBLE_VERSION,
        parameters=parameters,
        insufficientData=False,
        summary=summary,
        recommendations=[recommendation_for(request.metricCode)],
        observations=observations,
    )
