import { useEffect, useRef, useState } from "react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";
import api from "../api/client";
import { useAuthStore } from "../stores/authStore";
import { isAdmin, roleLabel, canEdit } from "../utils/format";

const links = [
  { to: "/", label: "Обзор", end: true, icon: "overview" },
  { to: "/monitoring", label: "Мониторинг", icon: "monitoring" },
  { to: "/anomalies", label: "Отклонения", icon: "anomalies" },
  { to: "/processes", label: "Процессы", icon: "processes" },
  { to: "/sources", label: "Источники", icon: "sources" },
];

function Icon({ name }) {
  const props = {
    width: 18,
    height: 18,
    viewBox: "0 0 24 24",
    fill: "none",
    stroke: "currentColor",
    strokeWidth: 1.7,
    strokeLinecap: "round",
    strokeLinejoin: "round",
    "aria-hidden": true,
  };
  if (name === "overview") {
    return <svg {...props}><path d="M4 19V10M9.5 19V5.5M15 19v-7M20.5 19V8.5" /></svg>;
  }
  if (name === "monitoring") {
    return <svg {...props}><path d="M3 13h3.2l2.2-6 4.2 11 2.3-5H21" /></svg>;
  }
  if (name === "anomalies") {
    return <svg {...props}><path d="M12 4.2 20.2 19H3.8L12 4.2z" /><path d="M12 10v4" /><path d="M12 16.8h.01" /></svg>;
  }
  if (name === "processes") {
    return <svg {...props}><path d="M5 7h14M5 12h14M5 17h9" /></svg>;
  }
  if (name === "sources") {
    return <svg {...props}><path d="M12 4v4M12 16v4M4.9 7.5l3.5 2M15.6 14.5l3.5 2M4.9 16.5l3.5-2M15.6 9.5l3.5-2" /><circle cx="12" cy="12" r="3.1" /></svg>;
  }
  if (name === "settings") {
    return <svg {...props}><path d="M4 8h9M17 8h3M4 16h3M11 16h9" /><path d="M14 6.2v3.6M8 14.2v3.6" /></svg>;
  }
  return <svg {...props}><path d="M12 3.4 19.2 6.4v5.4c0 4.3-2.9 7-7.2 8.6-4.3-1.6-7.2-4.3-7.2-8.6V6.4L12 3.4z" /></svg>;
}

function BrandMark() {
  return (
    <svg className="brand-mark" viewBox="0 0 42 42" aria-hidden="true">
      <rect x="1.2" y="1.2" width="39.6" height="39.6" rx="12" />
      <path className="dim" d="M8 27c3.2-6 5.2-6 7.2 0s4 6 7.2 0 4-6 7.2 0" />
      <path d="M8 18c3.2-5 5.2-5 7.2 0s4 5 7.2 0 4-5 7.2 0" />
    </svg>
  );
}

export default function Layout() {
  const user = useAuthStore((state) => state.user);
  const clearAuth = useAuthStore((state) => state.clearAuth);
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [narrow, setNarrow] = useState(false);
  const asideRef = useRef(null);

  useEffect(() => {
    const node = asideRef.current;
    if (!node) return;
    if (narrow && !open) node.setAttribute("inert", "");
    else node.removeAttribute("inert");
  }, [narrow, open]);

  useEffect(() => {
    if (typeof window.matchMedia !== "function") return undefined;
    const media = window.matchMedia("(max-width: 860px)");
    const apply = () => setNarrow(media.matches);
    apply();
    media.addEventListener("change", apply);
    return () => media.removeEventListener("change", apply);
  }, []);

  useEffect(() => {
    if (!open) return undefined;
    const onKey = (event) => {
      if (event.key === "Escape") setOpen(false);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open]);

  const logout = async () => {
    try {
      await api.post("/api/auth/logout");
    } catch {
      /* локальный выход остаётся возможным, даже если сервер уже не принял токен */
    }
    clearAuth();
    navigate("/login");
  };

  const initials = user
    ? `${user.firstName || ""} ${user.lastName || ""}`.trim().split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join("").toUpperCase()
    : "—";
  const nav = [
    ...links,
    ...(canEdit(user) ? [{ to: "/settings", label: "Настройки анализа", icon: "settings" }] : []),
    ...(isAdmin(user) ? [{ to: "/admin", label: "Администрирование", icon: "admin" }] : []),
  ];

  return (
    <div className="shell">
      {narrow && open && <button className="scrim" aria-label="Закрыть меню" onClick={() => setOpen(false)} />}
      <aside ref={asideRef} className={open ? "sidebar open" : "sidebar"}>
        <div className="brand">
          <BrandMark />
          <div>
            <h1>ПОТОК</h1>
            <p>Аналитика отклонений</p>
          </div>
        </div>
        <nav className="nav">
          {nav.map((link) => (
            <NavLink key={link.to} to={link.to} end={link.end} onClick={() => setOpen(false)}>
              <Icon name={link.icon} />
              <span>{link.label}</span>
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-user">
          <div className="user-row">
            <span className="avatar">{initials || "—"}</span>
            <div>
              <div className="user-name">{user ? `${user.firstName} ${user.lastName}` : "Пользователь"}</div>
              <div className="user-role">{roleLabel[user?.role] || user?.role}</div>
            </div>
          </div>
          <button className="btn-ghost" onClick={logout}>Выйти</button>
        </div>
      </aside>
      <main className="content">
        <div className="mobile-bar">
          <button className="btn-secondary menu-toggle" onClick={() => setOpen((value) => !value)}>Меню</button>
          <span className="mobile-brand">ПОТОК</span>
        </div>
        <Outlet />
      </main>
    </div>
  );
}
