import React, { useEffect, useRef, useState } from 'react';
import {
  Box, Dialog, DialogContent, DialogTitle, IconButton, TextField, Button,
  InputAdornment, Divider, LinearProgress, Alert, CircularProgress, Skeleton,
} from '@mui/material';
import { Visibility, VisibilityOff, Lock, Close, CheckCircle, Cancel, WarningAmber } from '@mui/icons-material';
import { toast } from 'react-toastify';
import { useAuth, PWD_EXPIRY_NOTIFIED_KEY_PREFIX } from '../../context/AuthContext';
import { userAxios } from '../../api/axiosInstance';
import { changePassword } from '../../api/userSelfApi';
 
const DEFAULT_POLICY = {
  minLength: 8, requireUppercase: true, requireLowercase: true,
  requireDigit: true, requireSpecialChar: true,
};
 
function calcStrength(pwd, policy) {
  if (!pwd || !policy) return 0;
  let score = 0;
  if (pwd.length >= policy.minLength)                          score += 20;
  if (pwd.length >= Math.max(policy.minLength + 4, 12))       score += 10;
  if (!policy.requireUppercase || /[A-Z]/.test(pwd))          score += 20;
  if (!policy.requireLowercase || /[a-z]/.test(pwd))          score += 15;
  if (!policy.requireDigit    || /\d/.test(pwd))              score += 20;
  if (!policy.requireSpecialChar || /[^A-Za-z0-9]/.test(pwd)) score += 15;
  return Math.min(100, score);
}
 
const strengthLevels = [
  { label: 'Very Weak', color: '#E01950', min: 0  },
  { label: 'Weak',      color: '#ff6b35', min: 20 },
  { label: 'Fair',      color: '#f59e0b', min: 40 },
  { label: 'Good',      color: '#3b82f6', min: 60 },
  { label: 'Strong',    color: '#22c55e', min: 80 },
];
 
const CheckRow = ({ label, met }) => (
  <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 0.5 }}>
    {met
      ? <CheckCircle sx={{ fontSize: 14, color: '#22c55e' }} />
      : <Cancel     sx={{ fontSize: 14, color: '#d1d5db' }} />}
    <Box component="span" sx={{ fontSize: '0.75rem', color: met ? '#22c55e' : '#9ca3af' }}>{label}</Box>
  </Box>
);
 
const ExpiryToastBody = ({ daysLeft, onChangeNow }) => {
  const dayLabel =
    daysLeft == null ? 'soon'
    : daysLeft <= 0   ? 'today'
    : daysLeft === 1  ? 'in 1 day'
    : `in ${daysLeft} days`;
 
  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
        <WarningAmber sx={{ fontSize: 18 }} />
        <Box sx={{ fontWeight: 700, fontSize: '0.85rem' }}>Your password expires {dayLabel}</Box>
      </Box>
      <Box sx={{ fontSize: '0.78rem', opacity: 0.9 }}>
        Change it now to avoid being locked out.
      </Box>
      <Button
        size="small"
        onClick={onChangeNow}
        sx={{
          alignSelf: 'flex-start', mt: 0.5, textTransform: 'none', fontWeight: 700,
          bgcolor: 'rgba(255,255,255,0.18)', color: '#fff', px: 1.5, borderRadius: '8px',
          '&:hover': { bgcolor: 'rgba(255,255,255,0.3)' },
        }}
      >
        Change Password Now
      </Button>
    </Box>
  );
};
 
const ChangePasswordDialog = ({ open, onClose, onSuccess }) => {
  const [form, setForm]   = useState({ oldPassword: '', newPassword: '', confirmPassword: '' });
  const [show, setShow]   = useState({ old: false, new: false, confirm: false });
  const [loading, setLoading] = useState(false);
  const [error, setError]     = useState('');
  const [policy, setPolicy]   = useState(null);
  const [policyLoading, setPolicyLoading] = useState(true);
 
  useEffect(() => {
    if (!open) return;
    setForm({ oldPassword: '', newPassword: '', confirmPassword: '' });
    setError('');
    setPolicyLoading(true);
    userAxios.get('/api/v1/users/password-policy')
      .then((res) => setPolicy(res.data))
      .catch(() => setPolicy(DEFAULT_POLICY))
      .finally(() => setPolicyLoading(false));
  }, [open]);
 
  const activePolicy  = policy || DEFAULT_POLICY;
  const strength      = calcStrength(form.newPassword, activePolicy);
  const strengthLevel = strengthLevels.filter((l) => strength >= l.min).pop();
 
  const checks = {
    length:  form.newPassword.length >= activePolicy.minLength,
    upper:   !activePolicy.requireUppercase   || /[A-Z]/.test(form.newPassword),
    lower:   !activePolicy.requireLowercase   || /[a-z]/.test(form.newPassword),
    digit:   !activePolicy.requireDigit       || /\d/.test(form.newPassword),
    special: !activePolicy.requireSpecialChar || /[^A-Za-z0-9]/.test(form.newPassword),
    match:   form.newPassword && form.newPassword === form.confirmPassword,
  };
 
  const requirementRows = [
    { key: 'length',  label: `At least ${activePolicy.minLength} characters`, met: checks.length,  always: true },
    { key: 'upper',   label: 'At least one uppercase letter',                 met: checks.upper,   show: activePolicy.requireUppercase   },
    { key: 'lower',   label: 'At least one lowercase letter',                 met: checks.lower,   show: activePolicy.requireLowercase   },
    { key: 'digit',   label: 'At least one number',                          met: checks.digit,   show: activePolicy.requireDigit       },
    { key: 'special', label: 'At least one special character',               met: checks.special, show: activePolicy.requireSpecialChar },
  ].filter((r) => r.always || r.show);
 
  const toggle = (field) => setShow((p) => ({ ...p, [field]: !p[field] }));
 
  const handleSubmit = async () => {
    setError('');
    if (!form.oldPassword) {
      setError('Current password is required');
      return;
    }
    const failedCheck = requirementRows.find((r) => !r.met);
    if (failedCheck) {
      setError(failedCheck.label + ' is required');
      return;
    }
    if (!checks.match) {
      setError('Passwords do not match');
      return;
    }
    if (form.oldPassword === form.newPassword) {
      setError('New password must be different from your current password');
      return;
    }
 
    try {
      setLoading(true);
      await changePassword(form.oldPassword, form.newPassword);
      toast.success('Password changed successfully! You will not be reminded again this cycle.');
      onSuccess();
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to change password');
    } finally {
      setLoading(false);
    }
  };
 
  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="xs">
      <DialogTitle sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', pb: 1 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
          <Box sx={{
            width: 32, height: 32, borderRadius: 1.5,
            background: 'linear-gradient(135deg,#27235C,#97247E)',
            display: 'flex', alignItems: 'center', justifyContent: 'center',
          }}>
            <Lock sx={{ color: '#fff', fontSize: 16 }} />
          </Box>
          <Box sx={{ fontWeight: 700, fontSize: '1.05rem', color: '#1B193F' }}>Update Password</Box>
        </Box>
        <IconButton size="small" onClick={onClose}><Close fontSize="small" /></IconButton>
      </DialogTitle>
      <DialogContent>
        {error && <Alert severity="error" sx={{ mb: 2, borderRadius: 2 }}>{error}</Alert>}
 
        <TextField
          label="Current Password" type={show.old ? 'text' : 'password'}
          fullWidth size="small" sx={{ mb: 2.5, '& .MuiOutlinedInput-root': { borderRadius: 2 } }}
          value={form.oldPassword}
          onChange={(e) => setForm((p) => ({ ...p, oldPassword: e.target.value }))}
          InputProps={{
            endAdornment: (
              <InputAdornment position="end">
                <IconButton size="small" onClick={() => toggle('old')}>
                  {show.old ? <VisibilityOff fontSize="small" /> : <Visibility fontSize="small" />}
                </IconButton>
              </InputAdornment>
            ),
          }}
        />
 
        <Divider sx={{ mb: 2 }}>
          <Box component="span" sx={{ fontSize: '0.72rem', color: '#6B7280' }}>New Password</Box>
        </Divider>
 
        <TextField
          label="New Password" type={show.new ? 'text' : 'password'}
          fullWidth size="small" sx={{ mb: 2, '& .MuiOutlinedInput-root': { borderRadius: 2 } }}
          value={form.newPassword}
          onChange={(e) => setForm((p) => ({ ...p, newPassword: e.target.value }))}
          InputProps={{
            endAdornment: (
              <InputAdornment position="end">
                <IconButton size="small" onClick={() => toggle('new')}>
                  {show.new ? <VisibilityOff fontSize="small" /> : <Visibility fontSize="small" />}
                </IconButton>
              </InputAdornment>
            ),
          }}
        />
 
        {form.newPassword && (
          <Box sx={{ mb: 2 }}>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', mb: 0.5 }}>
              <Box component="span" sx={{ fontSize: '0.72rem', color: '#6B7280' }}>Password Strength</Box>
              <Box component="span" sx={{ fontSize: '0.72rem', fontWeight: 600, color: strengthLevel?.color }}>
                {strengthLevel?.label}
              </Box>
            </Box>
            <LinearProgress
              variant="determinate" value={strength}
              sx={{
                borderRadius: 4, height: 6, bgcolor: '#F0F0F8',
                '& .MuiLinearProgress-bar': { bgcolor: strengthLevel?.color, borderRadius: 4 },
              }}
            />
          </Box>
        )}
 
        <Box sx={{ bgcolor: '#F8F8FC', borderRadius: 2, p: 1.5, mb: 2.5 }}>
          {policyLoading
            ? [1, 2, 3].map((i) => <Skeleton key={i} height={18} sx={{ mb: 0.5 }} />)
            : requirementRows.map((r) => <CheckRow key={r.key} label={r.label} met={r.met} />)
          }
        </Box>
 
        <TextField
          label="Confirm New Password" type={show.confirm ? 'text' : 'password'}
          fullWidth size="small" sx={{ mb: 3, '& .MuiOutlinedInput-root': { borderRadius: 2 } }}
          value={form.confirmPassword}
          onChange={(e) => setForm((p) => ({ ...p, confirmPassword: e.target.value }))}
          error={!!form.confirmPassword && !checks.match}
          helperText={form.confirmPassword && !checks.match ? 'Passwords do not match' : ''}
          InputProps={{
            endAdornment: (
              <InputAdornment position="end">
                <IconButton size="small" onClick={() => toggle('confirm')}>
                  {show.confirm ? <VisibilityOff fontSize="small" /> : <Visibility fontSize="small" />}
                </IconButton>
              </InputAdornment>
            ),
          }}
        />
 
        <Button
          variant="contained" fullWidth size="large"
          onClick={handleSubmit} disabled={loading || policyLoading}
          sx={{
            borderRadius: 2, fontWeight: 700, py: 1.1,
            background: 'linear-gradient(135deg,#27235C,#97247E)',
            '&:hover': { background: 'linear-gradient(135deg,#1e1a4a,#7a1d66)' },
            '&:disabled': { opacity: 0.6 },
          }}
        >
          {loading ? <CircularProgress size={20} sx={{ color: '#fff' }} /> : 'Change Password'}
        </Button>
      </DialogContent>
    </Dialog>
  );
};
 
const PasswordExpiryNotifier = () => {
  const { user, isAuthenticated, hasRole, clearPasswordExpiryWarning } = useAuth();
  const [dialogOpen, setDialogOpen] = useState(false);
  const hasEvaluatedRef = useRef(false); // guards against StrictMode's double-invoke in dev
 
  useEffect(() => {
    hasEvaluatedRef.current = false;
  }, [user?.userId]);
 
  useEffect(() => {
    if (!isAuthenticated || !user) return;
    if (hasEvaluatedRef.current) return;
 
    // Never notify ADMIN (defense in depth — backend already excludes it).
    if (hasRole('ADMIN')) return;
 
    if (!user.passwordExpiringSoon) return;
 
    const storageKey = `${PWD_EXPIRY_NOTIFIED_KEY_PREFIX}${user.userId}`;
    let alreadyShown = false;
    try {
      alreadyShown = sessionStorage.getItem(storageKey) === 'true';
    } catch {
      // sessionStorage unavailable — in-memory guard still applies
    }
    if (alreadyShown) {
      hasEvaluatedRef.current = true;
      return;
    }
 
    hasEvaluatedRef.current = true;
    try { sessionStorage.setItem(storageKey, 'true'); } catch { /* ignore */ }
 
    const toastId = `pwd-expiry-${user.userId}`;
    toast.warning(
      <ExpiryToastBody
        daysLeft={user.daysUntilPasswordExpiry}
        onChangeNow={() => {
          setDialogOpen(true);
          toast.dismiss(toastId);
        }}
      />,
      {
        toastId,
        autoClose: false,
        closeOnClick: false,
        draggable: false,
        position: 'top-right',
      }
    );
  }, [isAuthenticated, user, hasRole]);
 
  if (!isAuthenticated || !user || hasRole('ADMIN')) return null;
 
  return (
    <ChangePasswordDialog
      open={dialogOpen}
      onClose={() => setDialogOpen(false)}
      onSuccess={() => {
        setDialogOpen(false);
        clearPasswordExpiryWarning();
      }}
    />
  );
};
 
export default PasswordExpiryNotifier;