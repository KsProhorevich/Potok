import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import api from "../api/client";
import { useAuthStore } from "../stores/authStore";
import { anomalyStatusLabel, canEdit, errorText, formatDate, formatNumber, severityLabel } from "../utils/format";

export default function AnomalyDetailPage() {
  const { id } = useParams();
  const user = useAuthStore((state) => state.user);
  const [data, setData] = useState(null);
  const [note, setNote] = useState("");
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    api.get(`/api/anomalies/${id}`).then((response) => { if (active) { setData(response.data); setError(""); } })
      .catch((requestError) => { if (active) setError(errorText(requestError)); });
    return () => { active = false; };
  }, [id]);

  const changeStatus = async (status) => {
    try {
      const response = await api.patch(`/api/anomalies/${id}/status`, { status, note });
      setData(response.data);
      setNote("");
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  if (error && !data) return <div className="page"><div className="error">{error}</div></div>;
  if (!data) return <div className="page"><p className="muted">Загрузка…</p></div>;
  const item = data.anomaly;

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Карточка</p>
          <h2>Отклонение</h2>
          <p className="lede">{item.processName} · <Link to={`/metrics/${item.metricId}`}>{item.metricName}</Link></p>
        </div>
        <span className={item.severity === "CRITICAL" ? "badge critical" : "badge warning"}>{severityLabel[item.severity]}</span>
      </div>
      {error && <div className="error">{error}</div>}
      <section className="card detail-grid">
        <div className="kv">
          <span className="muted">Время</span><span>{formatDate(item.detectedAt)}</span>
          <span className="muted">Фактическое значение</span><span>{formatNumber(item.actualValue)} {item.unit}</span>
          <span className="muted">Ожидаемое значение</span><span>{formatNumber(item.expectedValue)}</span>
          <span className="muted">Оценка отклонения</span><span>{formatNumber(item.deviationScore)}</span>
          <span className="muted">Алгоритм</span><span>{item.algorithm} {item.algorithmVersion}</span>
          <span className="muted">Статус</span><span><span className={item.status === "RESOLVED" ? "badge ok" : item.status === "IN_REVIEW" ? "badge warning" : "badge accent"}>{anomalyStatusLabel[item.status]}</span></span>
        </div>
        <div>
          <h3>Объяснение</h3>
          <p>{item.explanation || "Объяснение не сформировано"}</p>
          <h3>Рекомендация</h3>
          <p>{item.recommendation || "Рекомендация не сформирована"}</p>
        </div>
      </section>
      {canEdit(user) && (
        <section className="card">
          <h3>Изменить статус</h3>
          <label className="field">Комментарий<textarea value={note} onChange={(event) => setNote(event.target.value)} /></label>
          <div className="row" style={{ marginTop: 10 }}>
            <button className="btn-secondary" onClick={() => changeStatus("NEW")}>Новое</button>
            <button className="btn-secondary" onClick={() => changeStatus("IN_REVIEW")}>На рассмотрении</button>
            <button className="btn" onClick={() => changeStatus("RESOLVED")}>Решено</button>
          </div>
        </section>
      )}
      <section className="card">
        <h3>История статуса</h3>
        {!data.history?.length ? <div className="empty">История пуста</div> : (
          <ul className="timeline">
            {data.history.map((row, index) => (
              <li key={index}>{formatDate(row.changedAt)}: {row.oldStatus ? anomalyStatusLabel[row.oldStatus] : "—"} → {anomalyStatusLabel[row.newStatus]} {row.note ? `· ${row.note}` : ""}</li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
