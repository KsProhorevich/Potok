import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import Layout from "./components/Layout";
import ProtectedRoute from "./components/ProtectedRoute";
import AdminPage from "./pages/AdminPage";
import AnomaliesPage from "./pages/AnomaliesPage";
import AnomalyDetailPage from "./pages/AnomalyDetailPage";
import DashboardPage from "./pages/DashboardPage";
import LoginPage from "./pages/LoginPage";
import MetricPage from "./pages/MetricPage";
import MonitoringPage from "./pages/MonitoringPage";
import ProcessesPage from "./pages/ProcessesPage";
import SettingsPage from "./pages/SettingsPage";
import SourcesPage from "./pages/SourcesPage";

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<ProtectedRoute><Layout /></ProtectedRoute>}>
        <Route path="/" element={<DashboardPage />} />
        <Route path="/monitoring" element={<MonitoringPage />} />
        <Route path="/anomalies" element={<AnomaliesPage />} />
        <Route path="/anomalies/:id" element={<AnomalyDetailPage />} />
        <Route path="/metrics/:id" element={<MetricPage />} />
        <Route path="/processes" element={<ProcessesPage />} />
        <Route path="/sources" element={<SourcesPage />} />
        <Route path="/settings" element={<ProtectedRoute roles={["ADMIN", "ANALYST"]}><SettingsPage /></ProtectedRoute>} />
        <Route path="/admin" element={<ProtectedRoute roles={["ADMIN"]}><AdminPage /></ProtectedRoute>} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  );
}
