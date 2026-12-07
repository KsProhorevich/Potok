export function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  return new Intl.DateTimeFormat("ru-RU", { dateStyle: "short", timeStyle: "medium" }).format(date);
}

export function formatNumber(value, digits = 2) {
  if (value === null || value === undefined || value === "") return "—";
  const number = Number(value);
  if (Number.isNaN(number)) return "—";
  return new Intl.NumberFormat("ru-RU", { maximumFractionDigits: digits }).format(number);
}

export function formatPercent(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) return "—";
  return new Intl.NumberFormat("ru-RU", { style: "percent", maximumFractionDigits: 1 }).format(Number(value));
}

export function errorText(error, fallback = "Не удалось выполнить запрос") {
  return error?.response?.data?.message || fallback;
}

export function rangeFromPreset(preset) {
  const to = new Date();
  const from = new Date(to);
  const hours = { "1h": 1, "6h": 6, "24h": 24, "7d": 168 }[preset] || 24;
  from.setHours(from.getHours() - hours);
  return { from: from.toISOString(), to: to.toISOString() };
}

export const severityLabel = { WARNING: "Предупреждение", CRITICAL: "Критическая" };
export const anomalyStatusLabel = { NEW: "Новое", IN_REVIEW: "На рассмотрении", RESOLVED: "Решено" };
export const processingLabel = {
  STORED: "Сохранено",
  ANALYZED: "Проанализировано",
  ANALYSIS_UNAVAILABLE: "Анализ недоступен",
};
export const roleLabel = { ADMIN: "Администратор", ANALYST: "Аналитик", OBSERVER: "Наблюдатель" };
export const aiLabel = { UP: "Доступен", DOWN: "Недоступен" };
export const scenarioLabel = {
  NORMAL: "Нормальный поток",
  SPIKE_LATENCY: "Резкий рост времени обработки",
  ERROR_BURST: "Всплеск ошибок",
  PERF_DROP: "Падение производительности",
  GRADUAL_DELAY: "Постепенный рост задержки",
  THRESHOLD_BREACH: "Выход за порог",
};

export function canEdit(user) {
  return user?.role === "ADMIN" || user?.role === "ANALYST";
}

export function isAdmin(user) {
  return user?.role === "ADMIN";
}
