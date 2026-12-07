"""Алгоритмы обнаружения отклонений.

Результаты описывают наблюдаемое отклонение и не утверждают единственную причину.
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import datetime

import numpy as np
from sklearn.ensemble import IsolationForest

ROLLING_VERSION = "1.0.0"
MAD_VERSION = "1.0.0"
CHANGE_VERSION = "1.0.0"
RANGE_VERSION = "1.0.0"
FOREST_VERSION = "1.0.0"
ENSEMBLE_VERSION = "1.0.0"

ALGORITHMS = {"AUTO", "ROLLING_ZSCORE", "MEDIAN_MAD", "CHANGE_POINT", "ISOLATION_FOREST"}
EPS = 1e-9


@dataclass
class CleanPoint:
    id: str
    timestamp: datetime
    value: float


@dataclass
class Finding:
    id: str
    timestamp: datetime
    actual: float
    expected: float | None
    score: float
    severity: str
    algorithm: str
    version: str
    explanation: str
    recommendation: str


def validate(request_algorithm: str, sensitivity: float, window: int, minimum: int, warning: float, critical: float, count: int) -> None:
    if request_algorithm not in ALGORITHMS:
        raise ValueError("Неизвестный алгоритм")
    if not math.isfinite(sensitivity) or sensitivity <= 0 or sensitivity > 20:
        raise ValueError("Чувствительность должна быть больше 0 и не больше 20")
    if window < 2 or window > 500:
        raise ValueError("Размер окна должен быть от 2 до 500")
    if minimum < 1 or minimum > window:
        raise ValueError("Минимум наблюдений должен быть от 1 до размера окна")
    if not math.isfinite(warning) or warning <= 0:
        raise ValueError("Порог предупреждения должен быть больше нуля")
    if not math.isfinite(critical) or critical < warning:
        raise ValueError("Критический порог не может быть ниже порога предупреждения")
    if count > 5000:
        raise ValueError("Слишком много точек для одного запроса")


def clean(points) -> tuple[list[CleanPoint], int]:
    cleaned: list[CleanPoint] = []
    skipped = 0
    for point in points:
        value = point.value
        if value is None or not math.isfinite(value):
            skipped += 1
            continue
        cleaned.append(CleanPoint(point.id, point.timestamp, float(value)))
    return cleaned, skipped


def severity(score: float, warning: float, critical: float) -> str:
    if score >= critical:
        return "CRITICAL"
    if score >= warning:
        return "WARNING"
    return "WARNING"


def _cap(score: float) -> float:
    if not math.isfinite(score):
        return 0.0
    return max(0.0, min(score, 1_000_000.0))


def _safe_std(values: np.ndarray) -> float:
    if len(values) < 2:
        return 0.0
    deviation = float(np.std(values, ddof=1))
    if not math.isfinite(deviation):
        return 0.0
    return deviation


def _score_against_level(value: float, level: float, scale: float) -> float:
    if scale <= EPS:
        if abs(value - level) <= EPS:
            return 0.0
        return 10.0
    score = abs(value - level) / scale
    if not math.isfinite(score):
        return 0.0
    return score


def rolling_zscore(points: list[CleanPoint], window: int, minimum: int, sensitivity: float, warning: float, critical: float) -> list[Finding]:
    findings: list[Finding] = []
    values = np.array([point.value for point in points], dtype=float)
    for index, point in enumerate(points):
        start = max(0, index - window)
        history = values[start:index]
        if len(history) < minimum:
            continue
        level = float(np.mean(history))
        score = _cap(_score_against_level(point.value, level, _safe_std(history)))
        if score < sensitivity:
            continue
        direction = "выше" if point.value > level else "ниже"
        findings.append(Finding(
            point.id, point.timestamp, point.value, level, round(score, 4),
            severity(score, warning, critical), "rolling_zscore", ROLLING_VERSION,
            (
                f"Значение {point.value:.4g} находится {direction} скользящего среднего ({level:.4g}). "
                f"Оценка отклонения {score:.2f} не ниже порога чувствительности {sensitivity:.2f}. "
                "Это статистический признак, а не доказанная причина."
            ),
            "Сравните этот интервал с соседними показателями и источником данных.",
        ))
    return findings


def median_mad(points: list[CleanPoint], window: int, minimum: int, sensitivity: float, warning: float, critical: float) -> list[Finding]:
    findings: list[Finding] = []
    values = np.array([point.value for point in points], dtype=float)
    for index, point in enumerate(points):
        start = max(0, index - window)
        history = values[start:index]
        if len(history) < minimum:
            continue
        level = float(np.median(history))
        mad = float(np.median(np.abs(history - level)))
        scale = 1.4826 * mad
        score = _cap(_score_against_level(point.value, level, scale))
        if score < sensitivity:
            continue
        direction = "выше" if point.value > level else "ниже"
        findings.append(Finding(
            point.id, point.timestamp, point.value, level, round(score, 4),
            severity(score, warning, critical), "median_mad", MAD_VERSION,
            (
                f"Значение {point.value:.4g} находится {direction} медианы окна ({level:.4g}). "
                f"Робастная оценка отклонения {score:.2f} превышает чувствительность {sensitivity:.2f}. "
                "Медиана и MAD устойчивее среднего к единичным выбросам, но не объясняют причину."
            ),
            "Проверьте, не является ли отклонение единичным сбоем измерения.",
        ))
    return findings


def change_point(points: list[CleanPoint], window: int, minimum: int, sensitivity: float, warning: float, critical: float) -> list[Finding]:
    findings: list[Finding] = []
    values = np.array([point.value for point in points], dtype=float)
    for index, point in enumerate(points):
        if index == 0:
            continue
        start = max(0, index - window)
        history = values[start:index]
        if len(history) < minimum:
            continue
        level = float(np.mean(history))
        scale = _safe_std(history)
        score = _score_against_level(point.value, level, scale)
        previous = float(values[index - 1])
        base = max(abs(previous), EPS)
        jump = abs(point.value - previous) / base
        jump_threshold = max(0.5, sensitivity * 0.25)
        if score < sensitivity and jump < jump_threshold:
            continue
        used = _cap(max(score, jump * sensitivity))
        if point.value > previous:
            movement = "резкий рост"
        else:
            movement = "резкое падение"
        findings.append(Finding(
            point.id, point.timestamp, point.value, level, round(used, 4),
            severity(used, warning, critical), "change_point", CHANGE_VERSION,
            (
                f"Обнаружено {movement}: текущее значение {point.value:.4g}, предыдущее {previous:.4g}, "
                f"средний уровень окна {level:.4g}. Относительное изменение {jump:.2%}. "
                "Алгоритм фиксирует изменение динамики, но не называет его причину."
            ),
            "Сопоставьте момент изменения с журналом операций и загрузкой процесса.",
        ))
    return findings


def range_threshold(points: list[CleanPoint], expected_min: float | None, expected_max: float | None,
                    warning: float, critical: float) -> list[Finding]:
    findings: list[Finding] = []
    if expected_min is None and expected_max is None:
        return findings
    for point in points:
        breached = None
        boundary = None
        if expected_max is not None and point.value > expected_max:
            breached = expected_max
            boundary = "верхнюю"
        elif expected_min is not None and point.value < expected_min:
            breached = expected_min
            boundary = "нижнюю"
        if breached is None:
            continue
        width = None
        if expected_min is not None and expected_max is not None and expected_max > expected_min:
            width = expected_max - expected_min
        scale = width if width and width > EPS else max(abs(breached), 1.0)
        score = _cap(abs(point.value - breached) / scale)
        if score <= EPS:
            score = warning
        level = "CRITICAL" if score >= 0.5 else severity(max(score, warning), warning, critical)
        findings.append(Finding(
            point.id, point.timestamp, point.value, breached, round(max(score, warning), 4),
            level, "range_threshold", RANGE_VERSION,
            (
                f"Значение {point.value:.4g} вышло за {boundary} границу ожидаемого диапазона ({breached:.4g}). "
                "Выход за заданный порог сам по себе не доказывает причину отклонения."
            ),
            "Проверьте настройку ожидаемого диапазона и фактические события этого интервала.",
        ))
    return findings


def isolation_forest(points: list[CleanPoint], minimum: int, warning: float, critical: float) -> list[Finding]:
    if len(points) < max(minimum, 16):
        return []
    values = np.array([point.value for point in points], dtype=float).reshape(-1, 1)
    if _safe_std(values.ravel()) <= EPS:
        return []
    model = IsolationForest(n_estimators=100, contamination=0.05, random_state=42)
    labels = model.fit_predict(values)
    decision = model.decision_function(values)
    inliers = values[labels == 1]
    level = float(np.median(inliers)) if len(inliers) else float(np.median(values))
    findings: list[Finding] = []
    for point, label, raw_score in zip(points, labels, decision):
        if label != -1:
            continue
        score = _cap(max(warning, abs(float(raw_score)) * 10))
        findings.append(Finding(
            point.id, point.timestamp, point.value, level, round(score, 4),
            severity(score, warning, critical), "isolation_forest", FOREST_VERSION,
            (
                f"Isolation Forest выделил значение {point.value:.4g} как редкое относительно ряда "
                f"(ориентир по типичным точкам {level:.4g}). Метод дополняет статистические правила и не указывает причину."
            ),
            "Используйте этот сигнал вместе со статистическим алгоритмом и контекстом процесса.",
        ))
    return findings


def recommendation_for(metric_code: str) -> str:
    code = metric_code.lower()
    if "error" in code or "failed" in code:
        return "Сопоставьте всплеск ошибок с типом события и источником. Возможна деградация шага обработки или некорректные входные данные."
    if "time" in code or "delay" in code or "latency" in code:
        return "Проверьте очередь и длительность этапов: рост времени часто связан с перегрузкой или ожиданием, но это нужно подтвердить по событиям."
    if "load" in code:
        return "Сравните загрузку с числом операций за тот же интервал, чтобы отличить перегрузку от изменения состава работ."
    if "order" in code or "minute" in code:
        return "Сравните производительность с соседними интервалами и проверьте, не остановился ли один из этапов."
    return "Сравните отклонение с другими показателями того же процесса и не считайте автоматический вывод окончательной причиной."


def merge(groups: list[list[Finding]], metric_code: str) -> list[Finding]:
    by_id: dict[str, Finding] = {}
    rank = {"WARNING": 1, "CRITICAL": 2}
    extra = recommendation_for(metric_code)
    for findings in groups:
        for finding in findings:
            current = by_id.get(finding.id)
            text = finding.recommendation
            if extra not in text:
                text = text + " " + extra
            finding = Finding(
                finding.id, finding.timestamp, finding.actual, finding.expected, finding.score,
                finding.severity, finding.algorithm, finding.version, finding.explanation, text,
            )
            if current is None:
                by_id[finding.id] = finding
                continue
            algorithms = current.algorithm.split("+")
            if finding.algorithm not in algorithms:
                algorithms.append(finding.algorithm)
            best = finding if finding.score > current.score else current
            by_id[finding.id] = Finding(
                best.id, best.timestamp, best.actual, best.expected, max(current.score, finding.score),
                finding.severity if rank[finding.severity] > rank[current.severity] else current.severity,
                "+".join(algorithms),
                ENSEMBLE_VERSION,
                current.explanation + " " + finding.explanation,
                text if len(text) >= len(current.recommendation) else current.recommendation,
            )
    return list(by_id.values())
