// FILE: src/routes/ProtectedRoute.jsx
import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { Box, CircularProgress } from '@mui/material';
import PasswordExpiryNotifier from '../components/common/PasswordExpiryNotifier';
 
const ProtectedRoute = ({
  children,
  requiredRole,
  requiredRoles,
  requiredEffective,
  requiredEffectives,
}) => {
  const { isAuthenticated, loading, hasRole, hasEffectiveRole } = useAuth();
  const location = useLocation();
 
  if (loading) {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', height: '100vh' }}>
        <CircularProgress sx={{ color: '#27235C' }} />
      </Box>
    );
  }
 
  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }
 
  if (requiredRole && !hasRole(requiredRole)) {
    return <Navigate to="/unauthorized" replace />;
  }
  if (requiredRoles && !requiredRoles.some((r) => hasRole(r))) {
    return <Navigate to="/unauthorized" replace />;
  }
 
  if (requiredEffective && !hasEffectiveRole(requiredEffective)) {
    return <Navigate to="/unauthorized" replace />;
  }
  if (requiredEffectives && !requiredEffectives.some((r) => hasEffectiveRole(r))) {
    return <Navigate to="/unauthorized" replace />;
  }
 
  // ── NEW: password-expiration-notification ─────────────────────────────────
  // Covers every authenticated area from one place. No-op for ADMIN,
  // renders nothing visible until there's something to show.
  return (
    <>
      <PasswordExpiryNotifier />
      {children}
    </>
  );
};
 
export default ProtectedRoute;
 