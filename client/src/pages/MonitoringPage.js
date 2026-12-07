import { useEffect, useState } from "react";
import api from "../api/client";
import { errorText, formatDate, formatNumber, processingLabel, rangeFromPreset } from "../utils/format";

export default function MonitoringPage() {
  const [preset, setPreset] = useState("24h");
  const [processes, setProcesses] = useState([]);
  const [metrics, setMetrics] = useState([]);
  const [processId, setProcessId] = useState("");
  const [metricId, setMetricId] = useState("");
  const [status, setStatus] = useState("");
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState("eventTime");
  const [direction, setDirection] = useState("desc");
  const [data, setData] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api.get("/api/processes").then((response) => setProcesses(response.data)).catch(() => setProcesses([]));
    api.get("/api/metrics").then((response) => setMetrics(response.data)).catch(() => setMetrics([]));
  }, []);

  useEffect(() => {
    let active = true;
    const load = () => {
      const range = rangeFromPreset(preset);
      api.get("/api/events", { params: { ...range, processId: processId || undefined, metricId: metricId || undefined, status: status || undefined, page, size: 20, sort, direction } })
        .then((response) => { if (active) { setData(response.data); setError(""); } })
        .catch((requestError) => { if (active) setError(errorText(requestError)); });
    };
    load();
    const timer = setInterval(load, 5000);
    return () => { active = false; clearInterval(timer); };
  }, [preset, processId, metricId, status, page, sort, direction]);

  const toggleSort = (field) => {
    if (sort === field) setDirection(direction === "asc" ? "desc" : "asc");
    else { setSort(field); setDirection("desc"); }
  };

  const sortMark = (field) => (sort === field ? (direction === "asc" ? " ↑" : " ↓") : "");

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Поток событий</p>
          <h2>Мониторинг потока</h2>
          <p className="lede">Таблица обновляется каждые 5 секунд по данным сервера.</p>
        </div>
      </div>
      <div className="filters">
        <div className="segment" role="group" aria-label="Период">
          {["1h", "6h", "24h", "7d"].map((item) => (
            <button key={item} className={item === preset ? "btn" : "btn-secondary"} onClick={() => { setPreset(item); setPage(0); }}>
              {{ "1h": "1 час", "6h": "6 часов", "24h": "24 часа", "7d": "7 дней" }[item]}
            </button>
          ))}
        </div>
        <select aria-label="Фильтр процесса" value={processId} onChange={(event) => { setProcessId(event.target.value); setPage(0); }}>
          <option value="">Все процессы</option>
          {processes.map((process) => <option key={process.id} value={process.id}>{process.name}</option>)}
        </select>
        <select aria-label="Фильтр показателя" value={metricId} onChange={(event) => { setMetricId(event.target.value); setPage(0); }}>
          <option value="">Все показатели</option>
          {metrics.filter((metric) => !processId || metric.processId === processId).map((metric) => (
            <option key={metric.id} value={metric.id}>{metric.name}</option>
          ))}
        </select>
        <select aria-label="Фильтр статуса" value={status} onChange={(event) => { setStatus(event.target.value); setPage(0); }}>
          <option value="">Все статусы</option>
          <option value="STORED">Сохранено</option>
          <option value="ANALYZED">Проанализировано</option>
          <option value="ANALYSIS_UNAVAILABLE">Анализ недоступен</option>
        </select>
      </div>
      {error && <div className="error" role="alert">{error}</div>}
      <section className="card">
        {!data?.content?.length ? <div className="empty">Событий по выбранным условиям нет</div> : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th><button className="btn-ghost" onClick={() => toggleSort("eventTime")}>Время{sortMark("eventTime")}</button></th>
                  <th>Процесс</th>
                  <th>Показатель</th>
                  <th><button className="btn-ghost" onClick={() => toggleSort("numericValue")}>Значение{sortMark("numericValue")}</button></th>
                  <th>Источник</th>
                  <th>Статус</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((event) => (
                  <tr key={event.id}>
                    <td>{formatDate(event.eventTime)}</td>
                    <td className="wrap" title={event.processName}>{event.processName}</td>
                    <td className="wrap" title={event.metricName}>{event.metricName}</td>
                    <td>{formatNumber(event.value)} {event.unit}</td>
                    <td>{event.sourceName}</td>
                    <td>
                      <span className={event.processingStatus === "ANALYZED" ? "badge ok" : event.processingStatus === "ANALYSIS_UNAVAILABLE" || event.anomalous ? "badge critical" : "badge"}>{processingLabel[event.processingStatus] || event.processingStatus}</span>
                      {event.anomalous && <span className="badge warning">Отклонение</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <div className="pager">
          <span>Страница {(data?.number || 0) + 1} из {Math.max(data?.totalPages || 1, 1)}</span>
          <div className="row">
            <button className="btn-secondary" disabled={!data || data.number <= 0} onClick={() => setPage((value) => Math.max(0, value - 1))}>Назад</button>
            <button className="btn-secondary" disabled={!data || data.number + 1 >= data.totalPages} onClick={() => setPage((value) => value + 1)}>Дальше</button>
          </div>
        </div>
      </section>
    </div>
  );
}
