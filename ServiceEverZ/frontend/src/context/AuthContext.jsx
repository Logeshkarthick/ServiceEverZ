// FILE: src/context/AuthContext.jsx
import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { tokenUtils } from '../utils/tokenUtils';
import { authApi } from '../api/authApi';
 
const AuthContext = createContext(null);
 
// Prefix for the sessionStorage flag that tracks whether the password-expiry
// toast has already been shown in this browser tab session, per user.
export const PWD_EXPIRY_NOTIFIED_KEY_PREFIX = 'sez_pwd_expiry_shown_';
 
export const AuthProvider = ({ children }) => {
  const [user, setUser]       = useState(null);
  const [loading, setLoading] = useState(true);
 
  useEffect(() => {
    const stored = tokenUtils.getUser();
    if (stored && tokenUtils.isTokenValid()) setUser(stored);
    else tokenUtils.clearAll();
    setLoading(false);
  }, []);
 
  const login = useCallback((userData, token) => {
    const normalised = {
      ...userData,
      roles:           userData.roles           || [],
      effectiveRoles:  userData.effectiveRoles  || userData.roles || [],
      allowedFeatures: userData.allowedFeatures ?? null,
      // ── NEW: password-expiration-notification fields ─────────────────────
      passwordExpiringSoon:    Boolean(userData.passwordExpiringSoon),
      daysUntilPasswordExpiry: userData.daysUntilPasswordExpiry ?? null,
    };
 
    // A brand new login clears any stale "already shown" flag for this user
    // so PasswordExpiryNotifier re-evaluates fresh, even if the user logs
    // out and back in within the same browser tab.
    if (normalised.userId != null) {
      try {
        sessionStorage.removeItem(`${PWD_EXPIRY_NOTIFIED_KEY_PREFIX}${normalised.userId}`);
      } catch {
        // sessionStorage unavailable — safe to ignore
      }
    }
 
    tokenUtils.setToken(token);
    tokenUtils.setUser(normalised);
    setUser(normalised);
  }, []);
 
  const logout = useCallback(async () => {
    await authApi.logout();
    tokenUtils.clearAll();
    setUser(null);
  }, []);
 
  const hasRole = useCallback(
    (role) => Boolean(user?.roles?.includes(role)),
    [user]
  );
 
  const hasEffectiveRole = useCallback(
    (role) => Boolean(user?.effectiveRoles?.includes(role)),
    [user]
  );
 
  const canAccess = useCallback(
    (featureKey) => {
      if (user?.roles?.includes('ADMIN')) return true;
      if (user?.allowedFeatures === null || user?.allowedFeatures === undefined) return true;
      return Boolean(user.allowedFeatures.includes(featureKey));
    },
    [user]
  );
 
  const isAdmin             = useCallback(() => hasRole('ADMIN'),                  [hasRole]);
  const isRMO               = useCallback(() => hasRole('RMO'),                    [hasRole]);
  const isEndUser           = useCallback(() => hasRole('END_USER'),               [hasRole]);
  const isITSMManager       = useCallback(() => hasEffectiveRole('ITSM_MANAGER'),  [hasEffectiveRole]);
  const isSupportPersonnel  = useCallback(() => hasEffectiveRole('SUPPORT_PERSONNEL'), [hasEffectiveRole]);
  const isApprovalManagerL1 = useCallback(() => hasEffectiveRole('APPROVAL_MANAGER_L1'), [hasEffectiveRole]);
  const isApprovalManagerL2 = useCallback(() => hasEffectiveRole('APPROVAL_MANAGER_L2'), [hasEffectiveRole]);
  const isResourceOwner     = useCallback(() => hasEffectiveRole('RESOURCE_OWNER'), [hasEffectiveRole]);
 
  const isAuthenticated = Boolean(user && tokenUtils.isTokenValid());
 
  // ── NEW: called after a successful in-session password change so the
  // notification never re-appears for the rest of this session.
  const clearPasswordExpiryWarning = useCallback(() => {
    setUser((prev) => {
      if (!prev) return prev;
      const updated = { ...prev, passwordExpiringSoon: false, daysUntilPasswordExpiry: null };
      tokenUtils.setUser(updated);
      return updated;
    });
  }, []);
 
  return (
    <AuthContext.Provider value={{
      user,
      loading,
      login,
      logout,
      isAuthenticated,
      hasRole,
      hasEffectiveRole,
      canAccess,
      isAdmin,
      isRMO,
      isEndUser,
      isITSMManager,
      isSupportPersonnel,
      isApprovalManagerL1,
      isApprovalManagerL2,
      isResourceOwner,
      clearPasswordExpiryWarning, // ← NEW
    }}>
      {children}
    </AuthContext.Provider>
  );
};
 
export const useAuth = () => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be inside AuthProvider');
  return ctx;
};
 