import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import api from "../api/client";
import { CompareChart, SeverityChart, TimelineChart, TimeSeriesChart } from "../components/Charts";
import { aiLabel, anomalyStatusLabel, errorText, formatDate, formatNumber, formatPercent, processingLabel, rangeFromPreset, severityLabel } from "../utils/format";

const PRESETS = [
  ["1h", "1 час"],
  ["6h", "6 часов"],
  ["24h", "24 часа"],
  ["7d", "7 дней"],
];

const PERIOD_TEXT = { "1h": "час", "6h": "6 часов", "24h": "сутки", "7d": "7 дней" };

function Sparkline({ points }) {
  const values = (points || []).map((point) => Number(point.value)).filter((value) => Number.isFinite(value));
  if (values.length < 2) return null;
  const step = Math.ceil(values.length / 48);
  const sampled = values.filter((_, index) => index % step === 0);
  const min = Math.min(...sampled);
  const max = Math.max(...sampled);
  const span = max - min || 1;
  const width = 112;
  const height = 36;
  const path = sampled.map((value, index) => {
    const x = (index / (sampled.length - 1)) * width;
    const y = height - ((value - min) / span) * (height - 4) - 2;
    return `${index === 0 ? "M" : "L"}${x.toFixed(1)} ${y.toFixed(1)}`;
  }).join(" ");
  return (
    <svg className="spark" viewBox={`0 0 ${width} ${height}`} aria-hidden="true">
      <path d={path} />
    </svg>
  );
}

function noValue(value) {
  return value === null || value === undefined;
}

function statusClass(status) {
  if (status === "RESOLVED") return "badge ok";
  if (status === "IN_REVIEW") return "badge warning";
  if (status === "NEW") return "badge accent";
  return "badge";
}

export default function DashboardPage() {
  const [preset, setPreset] = useState("24h");
  const [processId, setProcessId] = useState("");
  const [processes, setProcesses] = useState(null);
  const [data, setData] = useState(null);
  const [events, setEvents] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    api.get("/api/processes")
      .then((response) => setProcesses(response.data))
      .catch(() => setProcesses([]));
  }, []);

  useEffect(() => {
    let active = true;
    const load = () => {
      const range = rangeFromPreset(preset);
      const scope = { ...range, processId: processId || undefined };
      Promise.allSettled([
        api.get("/api/analytics/dashboard", { params: scope }),
        api.get("/api/events", { params: { ...scope, page: 0, size: 6, sort: "eventTime", direction: "desc" } }),
      ]).then(([dashboardResult, eventsResult]) => {
        if (!active) return;
        if (dashboardResult.status === "fulfilled") {
          setData(dashboardResult.value.data);
          setError("");
        } else {
          setError(errorText(dashboardResult.reason));
        }
        if (eventsResult.status === "fulfilled") {
          setEvents(eventsResult.value.data?.content || []);
        } else {
          setEvents((current) => current ?? []);
        }
      });
    };
    load();
    const timer = setInterval(load, 5000);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [preset, processId]);

  const primary = data?.series?.[0];
  const chartData = (primary?.points || []).map((point) => ({
    ...point,
    timeLabel: formatDate(point.timestamp),
    value: Number(point.value),
  }));
  const activeProcessCount = Array.isArray(processes)
    ? processes.filter((process) => process.status === "ACTIVE").length
    : null;
  const timeline = (data?.anomalyTimeline || []).map((point) => ({
    ...point,
    timeLabel: formatDate(point.timestamp),
    value: Number(point.value),
  }));

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Сводка</p>
          <h2>Обзор</h2>
          <p className="lede">
            За {PERIOD_TEXT[preset]} в базе {formatNumber(data?.eventCount, 0)} событий и {formatNumber(data?.anomalyCount, 0)} отклонений.
            Сервис анализа: {aiLabel[data?.aiStatus] || "нет данных"}. Последнее событие: {formatDate(data?.lastEventTime)}.
          </p>
        </div>
        <div className="toolbar">
          <div className="segment" role="group" aria-label="Период">
            {PRESETS.map(([item, label]) => (
              <button key={item} className={item === preset ? "btn" : "btn-secondary"} onClick={() => setPreset(item)}>
                {label}
              </button>
            ))}
          </div>
          <select aria-label="Бизнес-процесс" value={processId} onChange={(event) => setProcessId(event.target.value)}>
            <option value="">Все процессы обзора</option>
            {(processes || []).map((process) => <option key={process.id} value={process.id}>{process.name}</option>)}
          </select>
        </div>
      </div>
      {error && <div className="error" role="alert">{error}</div>}
      <section className="bento">
        <article className="card stat-hero">
          <div>
            <div className="stat-kicker">Поступившие события</div>
            <div className={noValue(data?.eventCount) ? "stat-value is-empty" : "stat-value"}>{formatNumber(data?.eventCount, 0)}</div>
            <p className="stat-note">Сохранены в базе за выбранный период.</p>
          </div>
          <div className="stat-meta">
            <div>
              <span>Последнее событие</span>
              <strong>{formatDate(data?.lastEventTime)}</strong>
            </div>
            {data?.generatorEnabled && <span className="badge accent">Генератор включён</span>}
          </div>
        </article>
        <article className="card stat-hot">
          <div className="stat-label">Обнаруженные отклонения</div>
          <div className={noValue(data?.anomalyCount) ? "stat-value is-empty" : "stat-value"}>{formatNumber(data?.anomalyCount, 0)}</div>
          <Sparkline points={data?.anomalyTimeline} />
          <p className="stat-note">Линия строится по часовым точкам периода, если они есть.</p>
        </article>
        <article className="card stat-alert">
          <div className="stat-label">Критические</div>
          <div className={noValue(data?.criticalCount) ? "stat-value is-empty" : "stat-value"}>{formatNumber(data?.criticalCount, 0)}</div>
          <p className="stat-note">Серьёзность «Критическая» за тот же период.</p>
        </article>
        <article className="card stat-flow">
          <div className="stat-label">Активные процессы</div>
          <div className={noValue(activeProcessCount) ? "stat-value is-empty" : "stat-value"}>{formatNumber(activeProcessCount, 0)}</div>
          <p className="stat-note">Процессы справочника со статусом «Активен».</p>
        </article>
        <article className="card stat-share">
          <div className="stat-label">Доля событий с отклонениями</div>
          <div className={noValue(data?.anomalyShare) ? "stat-value is-empty" : "stat-value"}>{formatPercent(data?.anomalyShare)}</div>
          <p className="stat-note">Считается на сервере по событиям периода.</p>
        </article>
      </section>
      <section className="stat-row">
        <article className="card">
          <div className="stat-label">Среднее время обработки заказа, с</div>
          <div className={noValue(data?.avgOrderProcessingTime) ? "stat-value is-empty" : "stat-value"}>{formatNumber(data?.avgOrderProcessingTime)}</div>
        </article>
        <article className="card">
          <div className="stat-label">Ошибки за период</div>
          <div className={noValue(data?.errorCount) ? "stat-value is-empty" : "stat-value"}>{formatNumber(data?.errorCount, 0)}</div>
        </article>
        <article className="card">
          <div className="stat-label">Интеллектуальный сервис</div>
          <div className="stat-value"><span className={data?.aiStatus === "UP" ? "badge ok" : "badge down"}>{aiLabel[data?.aiStatus] || "Нет данных"}</span></div>
        </article>
      </section>
      <section className="grid-2">
        <article className="card">
          <div className="section-head"><span className="section-index">01</span><h3>{primary ? primary.name : "Динамика показателя"}</h3></div>
          <TimeSeriesChart data={chartData} unit={primary?.unit} />
        </article>
        <article className="card">
          <div className="section-head"><span className="section-index">02</span><h3>Серьёзность отклонений</h3></div>
          <SeverityChart data={(data?.severityDistribution || []).map((item) => ({ name: item.name, count: item.count }))} />
        </article>
      </section>
      <section className="card">
        <div className="section-head"><span className="section-index">03</span><h3>Сравнение показателей</h3></div>
        <CompareChart series={(data?.series || []).map((item) => ({
          ...item,
          points: (item.points || []).map((point) => ({ ...point, timeLabel: formatDate(point.timestamp) })),
        }))} />
      </section>
      <section className="grid-2">
        <article className="card">
          <div className="section-head"><span className="section-index">04</span><h3>Количество отклонений по времени</h3></div>
          <TimelineChart data={timeline} />
        </article>
        <article className="card">
          <div className="section-head"><span className="section-index">05</span><h3>Последние события</h3></div>
          {events === null ? <p className="muted">Загрузка…</p> : !events.length ? <div className="empty">Событий за выбранный период нет</div> : (
            <div className="table-wrap">
              <table>
                <thead>
                  <tr><th>Время</th><th>Событие</th><th>Значение</th><th>Статус</th></tr>
                </thead>
                <tbody>
                  {events.map((event) => (
                    <tr key={event.id}>
                      <td>{formatDate(event.eventTime)}</td>
                      <td className="wrap">
                        <div className="cell-title">{event.metricName}</div>
                        <div className="cell-sub">{event.processName}</div>
                      </td>
                      <td>{formatNumber(event.value)} {event.unit}</td>
                      <td>
                        <span className={event.processingStatus === "ANALYZED" ? "badge ok" : event.processingStatus === "ANALYSIS_UNAVAILABLE" ? "badge critical" : "badge"}>
                          {processingLabel[event.processingStatus] || event.processingStatus}
                        </span>
                        {event.anomalous && <span className="badge warning">Отклонение</span>}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </article>
      </section>
      <section className="card">
        <div className="section-head"><span className="section-index">06</span><h3>Последние отклонения</h3></div>
        {!data?.recentAnomalies?.length ? <div className="empty">Отклонений за выбранный период нет</div> : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr><th>Время</th><th>Показатель</th><th>Факт</th><th>Ожидание</th><th>Серьёзность</th><th>Статус</th></tr>
              </thead>
              <tbody>
                {data.recentAnomalies.map((item) => (
                  <tr key={item.id}>
                    <td>{formatDate(item.detectedAt)}</td>
                    <td className="wrap"><Link to={`/anomalies/${item.id}`} title={item.metricName}>{item.metricName}</Link></td>
                    <td>{formatNumber(item.actualValue)}</td>
                    <td>{formatNumber(item.expectedValue)}</td>
                    <td><span className={item.severity === "CRITICAL" ? "badge critical" : "badge warning"}>{severityLabel[item.severity]}</span></td>
                    <td><span className={statusClass(item.status)}>{anomalyStatusLabel[item.status]}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
