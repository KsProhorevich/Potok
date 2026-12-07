import { useState } from "react";
import { Navigate } from "react-router-dom";
import { publicApi } from "../api/client";
import { useAuthStore } from "../stores/authStore";
import { errorText } from "../utils/format";

function BrandMark() {
  return (
    <svg className="brand-mark" viewBox="0 0 42 42" aria-hidden="true">
      <rect x="1.2" y="1.2" width="39.6" height="39.6" rx="12" />
      <path className="dim" d="M8 27c3.2-6 5.2-6 7.2 0s4 6 7.2 0 4-6 7.2 0" />
      <path d="M8 18c3.2-5 5.2-5 7.2 0s4 5 7.2 0 4-5 7.2 0" />
    </svg>
  );
}

export default function LoginPage() {
  const token = useAuthStore((state) => state.token);
  const setAuth = useAuthStore((state) => state.setAuth);
  const [mode, setMode] = useState("login");
  const [form, setForm] = useState({ email: "", password: "", firstName: "", lastName: "" });
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);

  if (token) return <Navigate to="/" replace />;

  const onChange = (event) => setForm((current) => ({ ...current, [event.target.name]: event.target.value }));

  const submit = async (event) => {
    event.preventDefault();
    setError("");
    setPending(true);
    try {
      const path = mode === "login" ? "/api/auth/login" : "/api/auth/register";
      const payload = mode === "login"
        ? { email: form.email, password: form.password }
        : form;
      const response = await publicApi.post(path, payload);
      setAuth({ token: response.data.accessToken, refreshToken: response.data.refreshToken, user: response.data.user });
    } catch (requestError) {
      const fields = requestError?.response?.data?.fields;
      const fieldText = fields ? Object.values(fields).join(". ") : "";
      setError(fieldText || errorText(requestError, "Не удалось выполнить вход"));
    } finally {
      setPending(false);
    }
  };

  return (
    <div className="auth-screen">
      <aside className="auth-aside">
        <div className="brand">
          <BrandMark />
          <div>
            <h1>ПОТОК</h1>
            <p>Аналитика отклонений</p>
          </div>
        </div>
        <p className="eyebrow">Визуальная аналитика</p>
        <h2 className="display-title">Поток событий, в котором видны отклонения</h2>
        <p className="lede">Ряды, пороги и найденные отклонения остаются в базе и открываются после входа.</p>
        <svg className="auth-stream" viewBox="0 0 420 72" aria-hidden="true">
          <path d="M4 46c28-22 42-22 62 0s34 22 62 0 34-22 62 0 34 22 62 0 34-22 62 0 28 18 58 0" />
          <circle cx="316" cy="24" r="4" />
        </svg>
      </aside>
      <form className="card auth-card form-grid" onSubmit={submit}>
        <h2>{mode === "login" ? "Вход" : "Регистрация"}</h2>
        <p className="muted">Система визуальной аналитики отклонений в потоках бизнес-процессов.</p>
        {error && <div className="error" role="alert">{error}</div>}
        {mode === "register" && (
          <>
            <label className="field">Имя<input name="firstName" value={form.firstName} onChange={onChange} required /></label>
            <label className="field">Фамилия<input name="lastName" value={form.lastName} onChange={onChange} required /></label>
          </>
        )}
        <label className="field">Электронная почта<input name="email" type="email" autoComplete="username" value={form.email} onChange={onChange} required /></label>
        <label className="field">Пароль<input name="password" type="password" autoComplete={mode === "login" ? "current-password" : "new-password"} minLength={8} value={form.password} onChange={onChange} required /></label>
        <button className="btn" disabled={pending}>{pending ? "Подождите…" : mode === "login" ? "Войти" : "Создать учётную запись"}</button>
        <button type="button" className="btn-ghost" onClick={() => { setMode(mode === "login" ? "register" : "login"); setError(""); }}>
          {mode === "login" ? "Нет учётной записи? Зарегистрироваться" : "Уже есть учётная запись? Войти"}
        </button>
      </form>
    </div>
  );
}
