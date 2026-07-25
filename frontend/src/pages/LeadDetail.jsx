import { useEffect, useState, useCallback } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../AuthContext';

const STATUSES = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'WON', 'LOST'];

export default function LeadDetail() {
  const { id } = useParams();
  const { user, isAdmin } = useAuth();
  const navigate = useNavigate();

  const [lead, setLead] = useState(null);
  const [notes, setNotes] = useState([]);
  const [activity, setActivity] = useState([]);
  const [users, setUsers] = useState([]);
  const [error, setError] = useState('');
  const [noteBody, setNoteBody] = useState('');
  const [savingNote, setSavingNote] = useState(false);

  const isOwner = lead?.assignedToId === user?.id;
  const canEdit = isAdmin || isOwner;

  const load = useCallback(async () => {
    setError('');
    try {
      const [leadRes, notesRes, activityRes] = await Promise.all([
        api.getLead(id),
        api.listNotes(id),
        api.listActivity(id),
      ]);
      setLead(leadRes);
      setNotes(notesRes);
      setActivity(activityRes);
    } catch (err) {
      setError(err.message);
    }
  }, [id]);

  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    if (isAdmin) api.listUsers().then(setUsers).catch(() => {});
  }, [isAdmin]);

  const patch = async (payload) => {
    setError('');
    try {
      const updated = await api.updateLead(id, payload);
      setLead(updated);
      const activityRes = await api.listActivity(id);
      setActivity(activityRes);
    } catch (err) {
      setError(err.message);
    }
  };

  const addNote = async (e) => {
    e.preventDefault();
    if (!noteBody.trim()) return;
    setSavingNote(true);
    setError('');
    try {
      await api.addNote(id, noteBody);
      setNoteBody('');
      const [notesRes, activityRes] = await Promise.all([api.listNotes(id), api.listActivity(id)]);
      setNotes(notesRes);
      setActivity(activityRes);
    } catch (err) {
      setError(err.message);
    } finally {
      setSavingNote(false);
    }
  };

  const remove = async () => {
    if (!window.confirm('Delete this lead permanently?')) return;
    try {
      await api.deleteLead(id);
      navigate('/dashboard');
    } catch (err) {
      setError(err.message);
    }
  };

  if (error && !lead) return <div className="container"><div className="error">{error}</div></div>;
  if (!lead) return <div className="container muted">Loading...</div>;

  return (
    <div className="container">
      <Link to="/dashboard" className="muted">&larr; Back to leads</Link>

      <div style={{ display: 'flex', gap: 20, marginTop: 16, alignItems: 'flex-start', flexWrap: 'wrap' }}>
        <div className="card" style={{ flex: '1 1 340px' }}>
          <h2 style={{ marginTop: 0 }}>{lead.name}</h2>
          <p className="muted">{lead.email} {lead.phone && `· ${lead.phone}`}</p>
          <p className="muted">{lead.company || 'No company on file'} · source: {lead.source}</p>

          <div className="field">
            <label>Status</label>
            <select value={lead.status} disabled={!canEdit} onChange={(e) => patch({ status: e.target.value })}>
              {STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
            {!canEdit && <p className="muted" style={{ fontSize: 12 }}>Only the assigned member or an admin can change status.</p>}
          </div>

          <div className="field">
            <label>Assigned to</label>
            {isAdmin ? (
              <select value={lead.assignedToId || ''} onChange={(e) => e.target.value ? patch({ assignedToId: Number(e.target.value) }) : patch({ unassign: true })}>
                <option value="">Unassigned</option>
                {users.map((u) => <option key={u.id} value={u.id}>{u.name}</option>)}
              </select>
            ) : (
              <>
                <p>{lead.assignedToName || 'Unassigned'}</p>
                {!lead.assignedToId && (
                  <button onClick={() => patch({ assignedToId: user.id })}>Claim this lead</button>
                )}
              </>
            )}
          </div>

          {isAdmin && (
            <button className="danger" onClick={remove} style={{ marginTop: 8 }}>Delete lead</button>
          )}

          {error && <div className="error">{error}</div>}
        </div>

        <div className="card" style={{ flex: '1 1 340px' }}>
          <h3 style={{ marginTop: 0 }}>Notes</h3>
          <form onSubmit={addNote}>
            <textarea rows={3} placeholder="Add a note..." value={noteBody} onChange={(e) => setNoteBody(e.target.value)} />
            <button className="primary" type="submit" disabled={savingNote} style={{ marginTop: 8 }}>
              {savingNote ? 'Saving...' : 'Add note'}
            </button>
          </form>
          <div style={{ marginTop: 16 }}>
            {notes.length === 0 && <p className="muted">No notes yet.</p>}
            {notes.map((n) => (
              <div key={n.id} className="activity-item">
                <div>{n.body}</div>
                <div className="muted" style={{ fontSize: 12 }}>{n.authorName} · {new Date(n.createdAt).toLocaleString()}</div>
              </div>
            ))}
          </div>
        </div>

        <div className="card" style={{ flex: '1 1 260px' }}>
          <h3 style={{ marginTop: 0 }}>Activity trail</h3>
          {activity.map((a) => (
            <div key={a.id} className="activity-item">
              <span className="type">{a.type}</span>
              <div>{a.description}</div>
              <div className="muted" style={{ fontSize: 12 }}>{a.actorName} · {new Date(a.createdAt).toLocaleString()}</div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
