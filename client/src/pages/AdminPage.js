import { useEffect, useState } from "react";
import api from "../api/client";
import { errorText, formatDate, roleLabel } from "../utils/format";

export default function AdminPage() {
  const [users, setUsers] = useState([]);
  const [audit, setAudit] = useState([]);
  const [error, setError] = useState("");

  const load = () => {
    Promise.all([api.get("/api/users", { params: { page: 0, size: 50 } }), api.get("/api/admin/audit", { params: { page: 0, size: 30 } })])
      .then(([userResponse, auditResponse]) => {
        setUsers(userResponse.data.content || []);
        setAudit(auditResponse.data.content || []);
      })
      .catch((requestError) => setError(errorText(requestError)));
  };
  useEffect(() => { load(); }, []); // eslint-disable-line react-hooks/exhaustive-deps

  const changeRole = async (id, role) => {
    try {
      await api.patch(`/api/users/${id}/role`, { role });
      load();
    } catch (requestError) {
      setError(errorText(requestError));
    }
  };

  return (
    <div className="page">
      <div className="topbar">
        <div className="title-block">
          <p className="eyebrow">Доступ</p>
          <h2>Администрирование</h2>
          <p className="lede">Роли проверяются на сервере. Резервная копия базы создаётся командой из руководства по установке.</p>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      <section className="card">
        <h3>Пользователи</h3>
        <div className="table-wrap">
        <table>
          <thead><tr><th>Почта</th><th>Имя</th><th>Роль</th><th>Создан</th></tr></thead>
          <tbody>
            {users.map((user) => (
              <tr key={user.id}>
                <td>{user.email}</td>
                <td>{user.firstName} {user.lastName}</td>
                <td>
                  <select aria-label={`Роль ${user.email}`} value={user.role} onChange={(event) => changeRole(user.id, event.target.value)}>
                    {Object.entries(roleLabel).map(([code, label]) => <option key={code} value={code}>{label}</option>)}
                  </select>
                </td>
                <td>{formatDate(user.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        </div>
      </section>
      <section className="card">
        <h3>Журнал действий</h3>
        {!audit.length ? <div className="empty">Записей пока нет</div> : (
          <div className="table-wrap">
            <table>
              <thead><tr><th>Время</th><th>Действие</th><th>Объект</th><th>Описание</th></tr></thead>
              <tbody>
                {audit.map((entry) => (
                  <tr key={entry.id}>
                    <td>{formatDate(entry.createdAt)}</td>
                    <td>{entry.action}</td>
                    <td>{entry.entityType}</td>
                    <td className="wrap">{entry.details}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
