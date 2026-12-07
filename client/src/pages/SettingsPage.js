import { useEffect, useState } from "react";
import api from "../api/client";
import { errorText, scenarioLabel } from "../utils/format";

export default function SettingsPage() {
  const [settings, setSettings] = useState(null);
  const [applyToAll, setApplyToAll] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  useEffect(() => {
    api.get("/api/settings").then((response) => setSettings(response.data)).catch((requestError) => setError(errorText(requestError)));
  }, []);

  const saveAnalysis = async (event) => {
    event.preventDefault();
    try {
      const response = await api.put("/api/settings/analysis", {
        algorithm: settings.algorithm,
        sensitivity: Number(settings.sensitivity),
        windowSize: Number(settings.windowSize),
        minObservations: Number(settings.minObservations),
        warningThreshold: Number(settings.warningThreshold),
        criticalThreshold: Number(settings.criticalThreshold),
        applyToAllMetrics: applyToAll,
      });
      setSettings(response.data);
      setMessage("Параметры анализа сохранены");
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  const saveGenerator = async (event) => {
    event.preventDefault();
    try {
      const response = await api.put("/api/settings/generator", {
        enabled: settings.generatorEnabled,
        intensity: settings.generatorIntensity,
        scenario: settings.generatorScenario,
      });
      setSettings(response.data);
      setMessage(response.data.generatorEnabled ? "Генератор включён" : "Генератор выключен");
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  if (!settings) return <div className="page"><p className="muted">Загрузка настроек…</p></div>;

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Конфигурация</p>
          <h2>Настройки анализа</h2>
          <p className="lede">Параметры проверяются и сохраняются на сервере.</p>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      {message && <p className="note">{message}</p>}
      <div className="grid-2">
        <form className="card form-grid" onSubmit={saveAnalysis}>
          <h3>Алгоритм</h3>
          <label className="field">Метод
            <select value={settings.algorithm} onChange={(event) => setSettings({ ...settings, algorithm: event.target.value })}>
              <option value="AUTO">Автоматический набор</option>
              <option value="ROLLING_ZSCORE">Скользящее среднее и отклонение</option>
              <option value="MEDIAN_MAD">Медиана и MAD</option>
              <option value="CHANGE_POINT">Резкие изменения</option>
              <option value="ISOLATION_FOREST">Isolation Forest</option>
            </select>
          </label>
          <label className="field">Чувствительность<input type="number" step="0.1" value={settings.sensitivity} onChange={(event) => setSettings({ ...settings, sensitivity: event.target.value })} /></label>
          <label className="field">Размер окна<input type="number" value={settings.windowSize} onChange={(event) => setSettings({ ...settings, windowSize: event.target.value })} /></label>
          <label className="field">Минимум наблюдений<input type="number" value={settings.minObservations} onChange={(event) => setSettings({ ...settings, minObservations: event.target.value })} /></label>
          <label className="field">Порог предупреждения<input type="number" step="0.1" value={settings.warningThreshold} onChange={(event) => setSettings({ ...settings, warningThreshold: event.target.value })} /></label>
          <label className="field">Критический порог<input type="number" step="0.1" value={settings.criticalThreshold} onChange={(event) => setSettings({ ...settings, criticalThreshold: event.target.value })} /></label>
          <label className="row"><input type="checkbox" checked={applyToAll} onChange={(event) => setApplyToAll(event.target.checked)} /> Применить ко всем показателям</label>
          <button className="btn">Сохранить анализ</button>
        </form>
        <form className="card form-grid" onSubmit={saveGenerator}>
          <h3>Демонстрационный генератор</h3>
          <label className="row"><input type="checkbox" checked={settings.generatorEnabled} onChange={(event) => setSettings({ ...settings, generatorEnabled: event.target.checked })} /> Включить поток</label>
          <label className="field">Интенсивность
            <select value={settings.generatorIntensity} onChange={(event) => setSettings({ ...settings, generatorIntensity: event.target.value })}>
              <option value="LOW">Низкая</option>
              <option value="MEDIUM">Средняя</option>
              <option value="HIGH">Высокая</option>
            </select>
          </label>
          <label className="field">Сценарий
            <select value={settings.generatorScenario} onChange={(event) => setSettings({ ...settings, generatorScenario: event.target.value })}>
              {Object.entries(scenarioLabel).map(([code, label]) => <option key={code} value={code}>{label}</option>)}
            </select>
          </label>
          <p className="muted">Генератор работает на сервере. После выключения остаются уже сохранённые события и отклонения.</p>
          <button className="btn">Сохранить генератор</button>
        </form>
      </div>
    </div>
  );
}
