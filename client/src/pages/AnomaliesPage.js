import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import api from "../api/client";
import { anomalyStatusLabel, errorText, formatDate, formatNumber, rangeFromPreset, severityLabel } from "../utils/format";

export default function AnomaliesPage() {
  const [preset, setPreset] = useState("7d");
  const [severity, setSeverity] = useState("");
  const [status, setStatus] = useState("");
  const [processId, setProcessId] = useState("");
  const [metricId, setMetricId] = useState("");
  const [processes, setProcesses] = useState([]);
  const [metrics, setMetrics] = useState([]);
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState("detectedAt");
  const [data, setData] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api.get("/api/processes").then((response) => setProcesses(response.data)).catch(() => {});
    api.get("/api/metrics").then((response) => setMetrics(response.data)).catch(() => {});
  }, []);

  useEffect(() => {
    const range = rangeFromPreset(preset);
    api.get("/api/anomalies", {
      params: { ...range, severity: severity || undefined, status: status || undefined, processId: processId || undefined, metricId: metricId || undefined, page, size: 20, sort, direction: "desc" },
    }).then((response) => { setData(response.data); setError(""); })
      .catch((requestError) => setError(errorText(requestError)));
  }, [preset, severity, status, processId, metricId, page, sort]);

  const statusClass = (status) => (status === "RESOLVED" ? "badge ok" : status === "IN_REVIEW" ? "badge warning" : status === "NEW" ? "badge accent" : "badge");

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Результаты анализа</p>
          <h2>Отклонения</h2>
          <p className="lede">Результаты сохраняются в базе и не пропадают после обновления страницы.</p>
        </div>
      </div>
      <div className="filters">
        <select aria-label="Период отклонений" value={preset} onChange={(event) => { setPreset(event.target.value); setPage(0); }}>
          <option value="1h">1 час</option>
          <option value="6h">6 часов</option>
          <option value="24h">24 часа</option>
          <option value="7d">7 дней</option>
        </select>
        <select aria-label="Серьёзность" value={severity} onChange={(event) => { setSeverity(event.target.value); setPage(0); }}>
          <option value="">Любая серьёзность</option>
          <option value="WARNING">Предупреждение</option>
          <option value="CRITICAL">Критическая</option>
        </select>
        <select aria-label="Статус отклонения" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }}>
          <option value="">Любой статус</option>
          <option value="NEW">Новое</option>
          <option value="IN_REVIEW">На рассмотрении</option>
          <option value="RESOLVED">Решено</option>
        </select>
        <select aria-label="Процесс отклонения" value={processId} onChange={(event) => { setProcessId(event.target.value); setPage(0); }}>
          <option value="">Все процессы</option>
          {processes.map((process) => <option key={process.id} value={process.id}>{process.name}</option>)}
        </select>
        <select aria-label="Показатель отклонения" value={metricId} onChange={(event) => { setMetricId(event.target.value); setPage(0); }}>
          <option value="">Все показатели</option>
          {metrics.map((metric) => <option key={metric.id} value={metric.id}>{metric.name}</option>)}
        </select>
        <button className="btn-secondary" onClick={() => setSort(sort === "detectedAt" ? "deviationScore" : "detectedAt")}>
          Сортировка: {sort === "detectedAt" ? "по времени" : "по величине"}
        </button>
      </div>
      {error && <div className="error" role="alert">{error}</div>}
      <section className="card">
        {!data?.content?.length ? <div className="empty">Отклонений не найдено</div> : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Время</th><th>Показатель</th><th>Факт</th><th>Ожидание</th><th>Отклонение</th><th>Серьёзность</th><th>Алгоритм</th><th>Статус</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((item) => (
                  <tr key={item.id}>
                    <td>{formatDate(item.detectedAt)}</td>
                    <td className="wrap"><Link to={`/anomalies/${item.id}`} title={item.metricName}>{item.metricName}</Link></td>
                    <td>{formatNumber(item.actualValue)} {item.unit}</td>
                    <td>{formatNumber(item.expectedValue)}</td>
                    <td>{formatNumber(item.deviationScore)}</td>
                    <td><span className={item.severity === "CRITICAL" ? "badge critical" : "badge warning"}>{severityLabel[item.severity]}</span></td>
                    <td>{item.algorithm}</td>
                    <td><span className={statusClass(item.status)}>{anomalyStatusLabel[item.status]}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="pager">
          <span>Найдено: {data?.totalElements || 0}</span>
          <div className="row">
            <button className="btn-secondary" disabled={!page} onClick={() => setPage((value) => value - 1)}>Назад</button>
            <button className="btn-secondary" disabled={!data || page + 1 >= data.totalPages} onClick={() => setPage((value) => value + 1)}>Дальше</button>
          </div>
        </div>
      </section>
    </div>
  );
}
