import { create } from "zustand";

const readUser = () => {
  const raw = localStorage.getItem("user");
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
};

export const useAuthStore = create((set) => ({
  token: localStorage.getItem("token"),
  refreshToken: localStorage.getItem("refreshToken"),
  user: readUser(),
  setAuth: ({ token, refreshToken, user }) =>
    set(() => {
      if (token) localStorage.setItem("token", token);
      else localStorage.removeItem("token");
      if (refreshToken) localStorage.setItem("refreshToken", refreshToken);
      else localStorage.removeItem("refreshToken");
      if (user) localStorage.setItem("user", JSON.stringify(user));
      else localStorage.removeItem("user");
      return { token: token ?? null, refreshToken: refreshToken ?? null, user: user ?? null };
    }),
  clearAuth: () =>
    set(() => {
      localStorage.removeItem("token");
      localStorage.removeItem("refreshToken");
      localStorage.removeItem("user");
      return { token: null, refreshToken: null, user: null };
    }),
}));
