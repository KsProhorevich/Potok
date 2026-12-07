import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import api from "./api/client";
import { AppRoutes } from "./App";
import { useAuthStore } from "./stores/authStore";

jest.mock("./api/client", () => ({
  __esModule: true,
  default: {
    get: jest.fn(),
    post: jest.fn(() => Promise.resolve({ data: {} })),
    put: jest.fn(() => Promise.resolve({ data: {} })),
    patch: jest.fn(() => Promise.resolve({ data: {} })),
  },
  publicApi: { post: jest.fn() },
}));

beforeEach(() => {
  localStorage.clear();
  useAuthStore.getState().clearAuth();
  api.get.mockImplementation((url) => {
    if (url === "/api/processes" || url === "/api/metrics" || url === "/api/sources") {
      return Promise.resolve({ data: [] });
    }
    return Promise.resolve({
      data: {
        content: [],
        series: [],
        recentAnomalies: [],
        severityDistribution: [],
        anomalyTimeline: [],
        eventCount: 0,
        anomalyCount: 0,
        criticalCount: 0,
        anomalyShare: 0,
        errorCount: 0,
        totalPages: 0,
        number: 0,
      },
    });
  });
  api.post.mockResolvedValue({ data: {} });
});

test("показывает форму входа", () => {
  render(
    <MemoryRouter initialEntries={["/login"]}>
      <AppRoutes />
    </MemoryRouter>
  );
  expect(screen.getByRole("button", { name: "Войти" })).toBeInTheDocument();
});

test("закрывает аналитику без токена", () => {
  render(
    <MemoryRouter initialEntries={["/"]}>
      <AppRoutes />
    </MemoryRouter>
  );
  expect(screen.getByRole("button", { name: "Войти" })).toBeInTheDocument();
});

test("не пускает наблюдателя в администрирование", () => {
  useAuthStore.getState().setAuth({
    token: "token",
    refreshToken: "refresh",
    user: { email: "a@b.c", firstName: "Анна", lastName: "Иванова", role: "OBSERVER" },
  });
  render(
    <MemoryRouter initialEntries={["/admin"]}>
      <AppRoutes />
    </MemoryRouter>
  );
  expect(screen.queryByRole("heading", { name: "Администрирование" })).not.toBeInTheDocument();
});
