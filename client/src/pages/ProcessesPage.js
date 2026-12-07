import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import api from "../api/client";
import { useAuthStore } from "../stores/authStore";
import { errorText, formatNumber, isAdmin } from "../utils/format";

const statusText = { ACTIVE: "Активен", PAUSED: "Приостановлен", ARCHIVED: "Архив" };

export default function ProcessesPage() {
  const user = useAuthStore((state) => state.user);
  const [processes, setProcesses] = useState([]);
  const [metrics, setMetrics] = useState([]);
  const [error, setError] = useState("");
  const [form, setForm] = useState({ code: "", name: "", description: "" });

  const load = () => {
    Promise.all([api.get("/api/processes"), api.get("/api/metrics")])
      .then(([processResponse, metricResponse]) => {
        setProcesses(processResponse.data);
        setMetrics(metricResponse.data);
        setError("");
      })
      .catch((requestError) => setError(errorText(requestError)));
  };
  useEffect(() => { load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const create = async (event) => {
    event.preventDefault();
    try {
      await api.post("/api/processes", { ...form, status: "ACTIVE" });
      setForm({ code: "", name: "", description: "" });
      load();
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Справочник</p>
          <h2>Бизнес-процессы</h2>
          <p className="lede">Каждый процесс содержит собственные показатели. Новый процесс добавляется без изменения клиентских алгоритмов.</p>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      <div className="grid-main">
        {processes.map((process) => (
          <article className="card" key={process.id}>
            <div className="row spread">
              <h3>{process.name}</h3>
              <span className={process.status === "ACTIVE" ? "badge ok" : process.status === "ARCHIVED" ? "badge" : "badge warning"}>{statusText[process.status] || process.status}</span>
            </div>
            <p className="muted">{process.description}</p>
            <div className="row">
              <span>События: {formatNumber(process.eventCount, 0)}</span>
              <span>Отклонения: {formatNumber(process.anomalyCount, 0)}</span>
            </div>
            <div className="row" style={{ marginTop: 10 }}>
              {metrics.filter((metric) => metric.processId === process.id).map((metric) => (
                <Link key={metric.id} className="btn-secondary" to={`/metrics/${metric.id}`}>{metric.name}</Link>
              ))}
            </div>
          </article>
        ))}
        {!processes.length && <div className="empty">Процессы ещё не заведены</div>}
      </div>
      {isAdmin(user) && (
        <form className="card form-grid" onSubmit={create}>
          <h3>Новый процесс</h3>
          <label className="field">Код<input value={form.code} onChange={(event) => setForm({ ...form, code: event.target.value })} required placeholder="support-desk" /></label>
          <label className="field">Название<input value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} required /></label>
          <label className="field">Описание<textarea value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} /></label>
          <button className="btn">Добавить</button>
        </form>
      )}
    </div>
  );
}
