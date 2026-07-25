import { Navigate } from 'react-router-dom';
import { useAuth } from '../AuthContext';

/**
 * Client-side gate. This is a UX convenience only — every permission it enforces is
 * re-checked by the server, which is the actual source of truth (see SecurityConfig /
 * LeadService on the backend).
 */
export default function ProtectedRoute({ children, adminOnly = false }) {
  const { user, isAdmin } = useAuth();

  if (!user) return <Navigate to="/login" replace />;
  if (adminOnly && !isAdmin) return <Navigate to="/dashboard" replace />;

  return children;
}
