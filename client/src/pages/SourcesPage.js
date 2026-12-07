import { useEffect, useState } from "react";
import api from "../api/client";
import { useAuthStore } from "../stores/authStore";
import { canEdit, errorText, formatDate, formatNumber, isAdmin } from "../utils/format";

const typeText = { GENERATOR: "Генератор", API: "Локальный API", MANUAL: "Ручной ввод" };
const statusText = { ACTIVE: "Активен", DISABLED: "Отключён" };

export default function SourcesPage() {
  const user = useAuthStore((state) => state.user);
  const [sources, setSources] = useState([]);
  const [metrics, setMetrics] = useState([]);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [form, setForm] = useState({ code: "", name: "", sourceType: "API", description: "" });
  const [test, setTest] = useState({ sourceId: "", processCode: "order-processing", metricCode: "order_processing_time" });

  const load = () => {
    Promise.all([api.get("/api/sources"), api.get("/api/metrics")])
      .then(([sourceResponse, metricResponse]) => {
        setSources(sourceResponse.data);
        setMetrics(metricResponse.data);
      })
      .catch((requestError) => setError(errorText(requestError)));
  };
  useEffect(() => { load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const create = async (event) => {
    event.preventDefault();
    try {
      await api.post("/api/sources", form);
      setForm({ code: "", name: "", sourceType: "API", description: "" });
      load();
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  const sendTest = async (event) => {
    event.preventDefault();
    try {
      const response = await api.post(`/api/sources/${test.sourceId}/test-event`, {
        processCode: test.processCode,
        metricCode: test.metricCode,
      });
      setMessage(`Событие принято: ${response.data.status}`);
      load();
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Подключения</p>
          <h2>Источники данных</h2>
          <p className="lede">Подключение выполняется только к локальному API. Внешние системы не используются.</p>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      {message && <p className="note">{message}</p>}
      <div className="grid-main">
        {sources.map((source) => (
          <article className="card" key={source.id}>
            <div className="row spread">
              <h3>{source.name}</h3>
              <span className={source.status === "ACTIVE" ? "badge ok" : "badge"}>{statusText[source.status] || source.status}</span>
            </div>
            <p>{typeText[source.sourceType] || source.sourceType} · код {source.code}</p>
            <p className="muted">{source.description}</p>
            <div className="row">
              <span>События: {formatNumber(source.eventCount, 0)}</span>
              <span>Последнее: {formatDate(source.lastEventAt)}</span>
            </div>
            <p className="muted">{source.ingestHint}</p>
          </article>
        ))}
      </div>
      {canEdit(user) && (
        <form className="card form-grid" onSubmit={sendTest}>
          <h3>Тестовая отправка</h3>
          <label className="field">Источник
            <select value={test.sourceId} onChange={(event) => setTest({ ...test, sourceId: event.target.value })} required>
              <option value="">Выберите источник</option>
              {sources.map((source) => <option key={source.id} value={source.id}>{source.name}</option>)}
            </select>
          </label>
          <label className="field">Показатель
            <select value={`${test.processCode}|${test.metricCode}`} onChange={(event) => {
              const [processCode, metricCode] = event.target.value.split("|");
              setTest({ ...test, processCode, metricCode });
            }}>
              {metrics.map((metric) => (
                <option key={metric.id} value={`${metric.processCode}|${metric.code}`}>{metric.processName}: {metric.name}</option>
              ))}
            </select>
          </label>
          <button className="btn">Отправить событие</button>
        </form>
      )}
      {isAdmin(user) && (
        <form className="card form-grid" onSubmit={create}>
          <h3>Новый источник</h3>
          <label className="field">Код<input value={form.code} onChange={(event) => setForm({ ...form, code: event.target.value })} required /></label>
          <label className="field">Название<input value={form.name} onChange={(event) => setForm({ ...form, name: event.target.value })} required /></label>
          <label className="field">Тип
            <select value={form.sourceType} onChange={(event) => setForm({ ...form, sourceType: event.target.value })}>
              <option value="API">Локальный API</option>
              <option value="MANUAL">Ручной ввод</option>
              <option value="GENERATOR">Генератор</option>
            </select>
          </label>
          <label className="field">Описание<textarea value={form.description} onChange={(event) => setForm({ ...form, description: event.target.value })} /></label>
          <button className="btn">Добавить</button>
        </form>
      )}
    </div>
  );
}
