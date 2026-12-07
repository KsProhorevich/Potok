import axios from "axios";
import { baseUrl } from "../constants/baseUrl";
import { useAuthStore } from "../stores/authStore";

const api = axios.create({ baseURL: baseUrl, timeout: 20000 });
export const publicApi = axios.create({ baseURL: baseUrl, timeout: 20000 });

api.interceptors.request.use((config) => {
  const token = useAuthStore.getState().token || localStorage.getItem("token");
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config;
    if (error?.response?.status !== 401 || !original || original._retry || original.url?.includes("/api/auth/login")) {
      return Promise.reject(error);
    }
    original._retry = true;
    const refreshToken = useAuthStore.getState().refreshToken || localStorage.getItem("refreshToken");
    if (!refreshToken) {
      useAuthStore.getState().clearAuth();
      return Promise.reject(error);
    }
    try {
      const refresh = await publicApi.post("/api/auth/refresh", { refreshToken });
      useAuthStore.getState().setAuth({
        token: refresh.data.accessToken,
        refreshToken: refresh.data.refreshToken,
        user: refresh.data.user,
      });
      original.headers.Authorization = `Bearer ${refresh.data.accessToken}`;
      return api(original);
    } catch (refreshError) {
      useAuthStore.getState().clearAuth();
      return Promise.reject(refreshError);
    }
  }
);

export default api;
