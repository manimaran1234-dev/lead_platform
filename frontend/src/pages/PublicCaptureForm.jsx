import { useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';

const initial = { name: '', email: '', phone: '', company: '', message: '' };

export default function PublicCaptureForm() {
  const [form, setForm] = useState(initial);
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);
  const [loading, setLoading] = useState(false);

  const update = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await api.captureLead(form);
      setDone(true);
      setForm(initial);
    } catch (err) {
      setError(err.details?.join(', ') || err.message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="narrow">
      <div className="card">
        <h2>Talk to sales</h2>
        <p className="muted">This form requires no login — anyone can submit a lead.</p>

        {done ? (
          <>
            <p className="success">Thanks! A team member will be in touch shortly.</p>
            <button onClick={() => setDone(false)}>Submit another</button>
          </>
        ) : (
          <form onSubmit={submit}>
            <div className="field">
              <label>Name</label>
              <input required value={form.name} onChange={update('name')} />
            </div>
            <div className="field">
              <label>Email</label>
              <input required type="email" value={form.email} onChange={update('email')} />
            </div>
            <div className="field">
              <label>Phone</label>
              <input value={form.phone} onChange={update('phone')} />
            </div>
            <div className="field">
              <label>Company</label>
              <input value={form.company} onChange={update('company')} />
            </div>
            <div className="field">
              <label>What are you looking for?</label>
              <textarea rows={3} value={form.message} onChange={update('message')} />
            </div>
            {error && <div className="error">{error}</div>}
            <button className="primary" type="submit" disabled={loading}>
              {loading ? 'Submitting...' : 'Submit'}
            </button>
          </form>
        )}

        <p style={{ marginTop: 18 }}>
          <Link to="/login" className="muted">Team member? Log in</Link>
        </p>
      </div>
    </div>
  );
}
