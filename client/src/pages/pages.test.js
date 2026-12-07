import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import api from "../api/client";
import DashboardPage from "./DashboardPage";
import MonitoringPage from "./MonitoringPage";
import MetricPage from "./MetricPage";
import { rangeFromPreset } from "../utils/format";
import { useAuthStore } from "../stores/authStore";

jest.mock("../api/client", () => ({
  __esModule: true,
  default: { get: jest.fn(), post: jest.fn(), put: jest.fn(), patch: jest.fn() },
  publicApi: { post: jest.fn() },
}));

beforeEach(() => {
  api.get.mockReset();
  useAuthStore.getState().setAuth({
    token: "token",
    refreshToken: "refresh",
    user: { role: "ANALYST", firstName: "Илья", lastName: "Орлов", email: "i@test.local" },
  });
});

test("диапазон пресета смещает начало раньше конца", () => {
  const range = rangeFromPreset("1h");
  expect(new Date(range.from).getTime()).toBeLessThan(new Date(range.to).getTime());
});

test("показывает пустое состояние обзора", async () => {
  api.get.mockImplementation((url) => {
    if (url === "/api/processes") return Promise.resolve({ data: [] });
    return Promise.resolve({
      data: {
        eventCount: 0,
        anomalyCount: 0,
        criticalCount: 0,
        anomalyShare: 0,
        avgOrderProcessingTime: null,
        errorCount: 0,
        aiStatus: "DOWN",
        lastEventTime: null,
        series: [],
        recentAnomalies: [],
        severityDistribution: [],
        anomalyTimeline: [],
      },
    });
  });
  render(<MemoryRouter><DashboardPage /></MemoryRouter>);
  expect(await screen.findByText("Отклонений за выбранный период нет")).toBeInTheDocument();
  expect(screen.getByText("Нет точек для графика за выбранный период")).toBeInTheDocument();
});

test("показывает ошибку API на обзоре", async () => {
  api.get.mockImplementation((url) => {
    if (url === "/api/processes") return Promise.resolve({ data: [] });
    return Promise.reject({ response: { data: { message: "Сервис аналитики недоступен" } } });
  });
  render(<MemoryRouter><DashboardPage /></MemoryRouter>);
  expect(await screen.findByRole("alert")).toHaveTextContent("Сервис аналитики недоступен");
});

test("фильтр мониторинга запрашивает сервер", async () => {
  api.get.mockImplementation((url) => {
    if (url === "/api/processes") return Promise.resolve({ data: [{ id: "p1", name: "Заказы" }] });
    if (url === "/api/metrics") return Promise.resolve({ data: [] });
    return Promise.resolve({ data: { content: [], totalElements: 0, totalPages: 1, number: 0 } });
  });
  render(<MemoryRouter><MonitoringPage /></MemoryRouter>);
  await screen.findByLabelText("Фильтр процесса");
  await userEvent.selectOptions(screen.getByLabelText("Фильтр статуса"), "ANALYZED");
  await waitFor(() => {
    const eventCalls = api.get.mock.calls.filter((call) => call[0] === "/api/events");
    expect(eventCalls.some((call) => call[1].params.status === "ANALYZED")).toBe(true);
  });
});

test("график показателя строится по ответу сервера", async () => {
  api.get.mockImplementation((url) => {
    if (url.includes("/series")) {
      return Promise.resolve({
        data: {
          metric: {
            name: "Время обработки заказа",
            processName: "Обработка заказов",
            unit: "с",
            algorithm: "AUTO",
            sensitivity: 3,
            windowSize: 20,
            minObservations: 12,
            warningThreshold: 3,
            criticalThreshold: 5,
            expectedMin: 5,
            expectedMax: 90,
            targetValue: 40,
          },
          points: [{ timestamp: "2026-01-01T00:00:00Z", value: 42, samples: 1 }],
          anomalies: [{ detectedAt: "2026-01-01T00:00:00Z", actualValue: 42 }],
          average: 42,
          minimum: 42,
          maximum: 42,
          anomalyCount: 1,
        },
      });
    }
    return Promise.resolve({ data: { content: [] } });
  });
  render(
    <MemoryRouter initialEntries={["/metrics/m1"]}>
      <Routes><Route path="/metrics/:id" element={<MetricPage />} /></Routes>
    </MemoryRouter>
  );
  expect(await screen.findByRole("heading", { name: "Время обработки заказа" })).toBeInTheDocument();
  expect(screen.getByTestId("time-series")).toBeInTheDocument();
});
