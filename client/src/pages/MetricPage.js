import { useEffect, useState } from "react";
import { useParams } from "react-router-dom";
import api from "../api/client";
import { TimeSeriesChart } from "../components/Charts";
import { useAuthStore } from "../stores/authStore";
import { canEdit, errorText, formatDate, formatNumber, processingLabel, rangeFromPreset } from "../utils/format";

export default function MetricPage() {
  const { id } = useParams();
  const user = useAuthStore((state) => state.user);
  const [preset, setPreset] = useState("24h");
  const [step, setStep] = useState(300);
  const [detail, setDetail] = useState(null);
  const [events, setEvents] = useState([]);
  const [form, setForm] = useState(null);
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");

  const [version, setVersion] = useState(0);

  useEffect(() => {
    const range = rangeFromPreset(preset);
    let active = true;
    api.get(`/api/metrics/${id}/series`, { params: { ...range, step } })
      .then((response) => {
        if (!active) return;
        setDetail(response.data);
        setForm({
          algorithm: response.data.metric.algorithm,
          sensitivity: response.data.metric.sensitivity,
          windowSize: response.data.metric.windowSize,
          minObservations: response.data.metric.minObservations,
          warningThreshold: response.data.metric.warningThreshold,
          criticalThreshold: response.data.metric.criticalThreshold,
          expectedMin: response.data.metric.expectedMin ?? "",
          expectedMax: response.data.metric.expectedMax ?? "",
          targetValue: response.data.metric.targetValue ?? "",
        });
        setError("");
      })
      .catch((requestError) => { if (active) setError(errorText(requestError)); });
    api.get(`/api/metrics/${id}/events`, { params: { ...range, page: 0, size: 15 } })
      .then((response) => { if (active) setEvents(response.data.content || []); })
      .catch(() => { if (active) setEvents([]); });
    return () => { active = false; };
  }, [id, preset, step, version]);

  const chartData = (detail?.points || []).map((point) => {
    const anomaly = (detail.anomalies || []).find((item) => Math.abs(new Date(item.detectedAt) - new Date(point.timestamp)) < step * 1000);
    return {
      timeLabel: formatDate(point.timestamp),
      value: Number(point.value),
      anomaly: anomaly ? Number(point.value) : null,
    };
  });

  const save = async (event) => {
    event.preventDefault();
    try {
      await api.put(`/api/metrics/${id}`, {
        ...form,
        expectedMin: form.expectedMin === "" ? null : Number(form.expectedMin),
        expectedMax: form.expectedMax === "" ? null : Number(form.expectedMax),
        targetValue: form.targetValue === "" ? null : Number(form.targetValue),
        sensitivity: Number(form.sensitivity),
        windowSize: Number(form.windowSize),
        minObservations: Number(form.minObservations),
        warningThreshold: Number(form.warningThreshold),
        criticalThreshold: Number(form.criticalThreshold),
      });
      setMessage("Параметры сохранены");
      setVersion((value) => value + 1);
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  const analyze = async () => {
    try {
      const response = await api.post(`/api/metrics/${id}/analyze`);
      setMessage(`Анализ поставлен в очередь: ${response.data.jobId}`);
      setTimeout(() => setVersion((value) => value + 1), 1200);
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  if (!detail && error) return <div className="page"><div className="error">{error}</div></div>;
  if (!detail) return <div className="page"><p className="muted">Загрузка…</p></div>;

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Показатель</p>
          <h2>{detail.metric.name}</h2>
          <p className="lede">{detail.metric.processName} · {detail.metric.unit}</p>
        </div>
        <div className="toolbar">
          <div className="segment" role="group" aria-label="Период">
            {["1h", "6h", "24h", "7d"].map((item) => (
              <button key={item} className={item === preset ? "btn" : "btn-secondary"} onClick={() => setPreset(item)}>
                {{ "1h": "1 час", "6h": "6 часов", "24h": "24 часа", "7d": "7 дней" }[item]}
              </button>
            ))}
          </div>
          <select aria-label="Шаг агрегации" value={step} onChange={(event) => setStep(Number(event.target.value))}>
            <option value={60}>1 минута</option>
            <option value={300}>5 минут</option>
            <option value={900}>15 минут</option>
            <option value={3600}>1 час</option>
          </select>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      {message && <p className="note">{message}</p>}
      <section className="grid-stats">
        <article className="card"><div className="stat-label">Среднее</div><div className={detail.average === null || detail.average === undefined ? "stat-value is-empty" : "stat-value"}>{formatNumber(detail.average)}</div></article>
        <article className="card"><div className="stat-label">Минимум</div><div className={detail.minimum === null || detail.minimum === undefined ? "stat-value is-empty" : "stat-value"}>{formatNumber(detail.minimum)}</div></article>
        <article className="card"><div className="stat-label">Максимум</div><div className={detail.maximum === null || detail.maximum === undefined ? "stat-value is-empty" : "stat-value"}>{formatNumber(detail.maximum)}</div></article>
        <article className="card"><div className="stat-label">Отклонения в периоде</div><div className="stat-value">{formatNumber(detail.anomalyCount, 0)}</div></article>
      </section>
      <section className="card">
        <div className="section-head"><span className="section-index">01</span><h3>Временной ряд</h3></div>
        <TimeSeriesChart data={chartData} unit={detail.metric.unit} expectedMin={detail.metric.expectedMin} expectedMax={detail.metric.expectedMax} target={detail.metric.targetValue} />
      </section>
      <section className="grid-2">
        <article className="card">
          <h3>События интервала</h3>
          {!events.length ? <div className="empty">Событий нет</div> : (
            <div className="table-wrap">
            <table>
              <thead><tr><th>Время</th><th>Значение</th><th>Статус</th></tr></thead>
              <tbody>
                {events.map((event) => (
                  <tr key={event.id}>
                    <td>{formatDate(event.eventTime)}</td>
                    <td>{formatNumber(event.value)}</td>
                    <td><span className={event.processingStatus === "ANALYZED" ? "badge ok" : event.processingStatus === "ANALYSIS_UNAVAILABLE" ? "badge critical" : "badge"}>{processingLabel[event.processingStatus]}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
            </div>
          )}
        </article>
        <article className="card">
          <h3>Пороги и алгоритм</h3>
          {form && (
            <form className="form-grid" onSubmit={save}>
              <label className="field">Алгоритм
                <select value={form.algorithm} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, algorithm: event.target.value })}>
                  <option value="AUTO">Автоматический набор</option>
                  <option value="ROLLING_ZSCORE">Скользящее среднее</option>
                  <option value="MEDIAN_MAD">Медиана и MAD</option>
                  <option value="CHANGE_POINT">Резкие изменения</option>
                  <option value="ISOLATION_FOREST">Isolation Forest</option>
                </select>
              </label>
              <label className="field">Чувствительность<input type="number" step="0.1" value={form.sensitivity} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, sensitivity: event.target.value })} /></label>
              <label className="field">Размер окна<input type="number" value={form.windowSize} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, windowSize: event.target.value })} /></label>
              <label className="field">Минимум наблюдений<input type="number" value={form.minObservations} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, minObservations: event.target.value })} /></label>
              <label className="field">Порог предупреждения<input type="number" step="0.1" value={form.warningThreshold} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, warningThreshold: event.target.value })} /></label>
              <label className="field">Критический порог<input type="number" step="0.1" value={form.criticalThreshold} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, criticalThreshold: event.target.value })} /></label>
              <label className="field">Нижняя граница<input type="number" step="0.01" value={form.expectedMin} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, expectedMin: event.target.value })} /></label>
              <label className="field">Верхняя граница<input type="number" step="0.01" value={form.expectedMax} disabled={!canEdit(user)} onChange={(event) => setForm({ ...form, expectedMax: event.target.value })} /></label>
              {canEdit(user) && (
                <div className="row">
                  <button className="btn" type="submit">Сохранить</button>
                  <button className="btn-secondary" type="button" onClick={analyze}>Запустить анализ</button>
                </div>
              )}
            </form>
          )}
        </article>
      </section>
    </div>
  );
}
