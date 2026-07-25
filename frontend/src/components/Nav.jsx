import { NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../AuthContext';

export default function Nav() {
  const { user, logout, isAdmin } = useAuth();
  const navigate = useNavigate();

  if (!user) return null;

  return (
    <div className="nav">
      <div>
        <NavLink to="/dashboard" className={({ isActive }) => (isActive ? 'active' : '')}>Dashboard</NavLink>
        {isAdmin && <NavLink to="/users" className={({ isActive }) => (isActive ? 'active' : '')}>Users</NavLink>}
        <NavLink to="/capture" className={({ isActive }) => (isActive ? 'active' : '')}>Public Form</NavLink>
      </div>
      <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
        <span className="muted">{user.name}</span>
        <span className={`badge ${user.role}`}>{user.role}</span>
        <button onClick={() => { logout(); navigate('/login'); }}>Log out</button>
      </div>
    </div>
  );
}
