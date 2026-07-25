import { useEffect, useState, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../AuthContext';

const STATUSES = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON', 'LOST'];

export default function Dashboard() {
  const { user, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [items, setItems] = useState([]);
  const [totalItems, setTotalItems] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [page, setPage] = useState(0);
  const pageSize = 10;

  const [status, setStatus] = useState('');
  const [assignedToId, setAssignedToId] = useState('');
  const [search, setSearch] = useState('');
  const [users, setUsers] = useState([]);

  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const [showCreate, setShowCreate] = useState(false);
  const [newLead, setNewLead] = useState({ name: '', email: '', phone: '', company: '', source: 'manual' });
  const [creating, setCreating] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.listLeads({ status, assignedToId, search, page, pageSize, sortBy: 'createdAt', sortDir: 'desc' });
      setItems(res.items);
      setTotalItems(res.totalItems);
      setTotalPages(res.totalPages);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [status, assignedToId, search, page]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    if (isAdmin) {
      api.listUsers().then(setUsers).catch(() => {});
    }
  }, [isAdmin]);

  const createLead = async (e) => {
    e.preventDefault();
    setCreating(true);
    setError('');
    try {
      await api.createLead({ ...newLead, assignedToId: isAdmin ? null : user.id });
      setShowCreate(false);
      setNewLead({ name: '', email: '', phone: '', company: '', source: 'manual' });
      setPage(0);
      load();
    } catch (err) {
      setError(err.details?.join(', ') || err.message);
    } finally {
      setCreating(false);
    }
  };

  return (
    <div className="container">
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
        <h2>Leads <span className="muted" style={{ fontSize: 15 }}>({totalItems})</span></h2>
        <button className="primary" onClick={() => setShowCreate((s) => !s)}>
          {showCreate ? 'Cancel' : '+ New lead'}
        </button>
      </div>

      {showCreate && (
        <div className="card" style={{ marginBottom: 20 }}>
          <form onSubmit={createLead}>
            <div className="toolbar">
              <div className="field">
                <label>Name</label>
                <input required value={newLead.name} onChange={(e) => setNewLead({ ...newLead, name: e.target.value })} />
              </div>
              <div className="field">
                <label>Email</label>
                <input required type="email" value={newLead.email} onChange={(e) => setNewLead({ ...newLead, email: e.target.value })} />
              </div>
              <div className="field">
                <label>Phone</label>
                <input value={newLead.phone} onChange={(e) => setNewLead({ ...newLead, phone: e.target.value })} />
              </div>
              <div className="field">
                <label>Company</label>
                <input value={newLead.company} onChange={(e) => setNewLead({ ...newLead, company: e.target.value })} />
              </div>
              <button className="primary" type="submit" disabled={creating}>{creating ? 'Creating...' : 'Create'}</button>
            </div>
            <p className="muted" style={{ fontSize: 12 }}>
              {isAdmin ? 'New leads start unassigned — assign one from its detail page.' : `This lead will be assigned to you (${user.name}).`}
            </p>
          </form>
        </div>
      )}

      <div className="toolbar">
        <div className="field">
          <label>Status</label>
          <select value={status} onChange={(e) => { setStatus(e.target.value); setPage(0); }}>
            <option value="">All</option>
            {STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
          </select>
        </div>
        {isAdmin && (
          <div className="field">
            <label>Assigned to</label>
            <select value={assignedToId} onChange={(e) => { setAssignedToId(e.target.value); setPage(0); }}>
              <option value="">Anyone</option>
              {users.map((u) => <option key={u.id} value={u.id}>{u.name}</option>)}
            </select>
          </div>
        )}
        <div className="field">
          <label>Search (name / email / company)</label>
          <input value={search} onChange={(e) => { setSearch(e.target.value); setPage(0); }} placeholder="Search..." />
        </div>
      </div>

      {error && <div className="error" style={{ marginBottom: 12 }}>{error}</div>}

      <div className="card" style={{ padding: 0 }}>
        <table>
          <thead>
            <tr>
              <th>Name</th>
              <th>Company</th>
              <th>Status</th>
              <th>Assigned to</th>
              <th>Created</th>
            </tr>
          </thead>
          <tbody>
            {items.map((lead) => (
              <tr key={lead.id} className="clickable" onClick={() => navigate(`/leads/${lead.id}`)}>
                <td>{lead.name}<br /><span className="muted" style={{ fontSize: 12 }}>{lead.email}</span></td>
                <td>{lead.company || '—'}</td>
                <td><span className={`badge ${lead.status}`}>{lead.status}</span></td>
                <td>{lead.assignedToName || <span className="muted">Unassigned</span>}</td>
                <td className="muted">{new Date(lead.createdAt).toLocaleDateString()}</td>
              </tr>
            ))}
            {!loading && items.length === 0 && (
              <tr><td colSpan={5} className="muted" style={{ textAlign: 'center', padding: 24 }}>No leads match these filters.</td></tr>
            )}
          </tbody>
        </table>
      </div>

      <div className="pagination">
        <button disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Prev</button>
        <span className="muted">Page {page + 1} of {Math.max(totalPages, 1)}</span>
        <button disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>Next</button>
      </div>
    </div>
  );
}
