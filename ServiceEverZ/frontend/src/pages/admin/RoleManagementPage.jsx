// src/pages/admin/RoleManagementPage.jsx
import React, { useEffect, useState, useCallback, useMemo, useRef } from 'react';
import {
  Box,
  Typography,
  Button,
  TextField,
  InputAdornment,
  Chip,
  Avatar,
  Tooltip,
  IconButton,
  CircularProgress,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  Snackbar,
  Alert,
  Paper,
  Menu,
  MenuItem,
  Checkbox,
  Tab,
  Tabs,
  LinearProgress,
  Select,
  Fade,
  Skeleton,
  Popover,
  Divider,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
} from '@mui/material';
import {
  Search as SearchIcon,
  MoreVert as MoreVertIcon,
  Edit as EditIcon,
  DeleteOutline as DeleteOutlineIcon,
  PersonAdd as PersonAddIcon,
  PersonRemoveAlt1 as PersonRemoveIcon,
  Group as GroupIcon,
  Shield as ShieldIcon,
  Close as CloseIcon,
  Refresh as RefreshIcon,
  KeyboardArrowLeft,
  KeyboardArrowRight,
  Visibility as EyeIcon,
  HelpOutline as HelpIcon,
  AdminPanelSettings as AdminIcon,
  CheckCircleOutline as CheckIcon,
  ArrowForward as ArrowIcon,
  History as HistoryIcon,
  VerifiedUser as VerifiedIcon,
} from '@mui/icons-material';
import { roleApi } from '../../api/roleApi';
import { orgApi } from '../../api/orgApi';

/* ─── Design tokens ─────────────────────────────────────────── */
const T = {
  primary: '#27235C',
  secondary: '#97247E',
  bg: '#F0F2F8',
  surface: '#FFFFFF',
  border: '#E2E5EF',
  textPri: '#1B193F',
  textSec: '#6B7280',
  success: '#16A34A',
  error: '#DC2626',
  warning: '#D97706',
  grad: 'linear-gradient(135deg, #27235C 0%, #97247E 100%)',
  gradLight: 'linear-gradient(135deg, #27235C18 0%, #97247E18 100%)',
};

const AVATAR_PALETTE = [
  '#27235C','#97247E','#2563EB','#0891B2',
  '#059669','#D97706','#7C3AED','#BE185D','#0D9488','#DC2626',
];
const ac  = (s = '') => AVATAR_PALETTE[(s.charCodeAt(0) || 0) % AVATAR_PALETTE.length];
const ini = (f = '', l = '') => `${f[0] || ''}${l[0] || ''}`.toUpperCase() || '?';

/* ─── Keyframe styles injected once ─────────────────────────── */
const globalStyles = `
  @keyframes slideInLeft {
    from { opacity: 0; transform: translateX(-12px); }
    to   { opacity: 1; transform: translateX(0); }
  }
  @keyframes slideInRight {
    from { opacity: 0; transform: translateX(12px); }
    to   { opacity: 1; transform: translateX(0); }
  }
  @keyframes fadeInUp {
    from { opacity: 0; transform: translateY(8px); }
    to   { opacity: 1; transform: translateY(0); }
  }
  @keyframes pulse {
    0%,100% { transform: scale(1); }
    50%      { transform: scale(1.08); }
  }
  @keyframes shimmer {
    0%   { background-position: -200% 0; }
    100% { background-position:  200% 0; }
  }
`;

/* ─── Helper: inject styles once ────────────────────────────── */
let _stylesInjected = false;
function useGlobalStyles() {
  if (!_stylesInjected && typeof document !== 'undefined') {
    const el = document.createElement('style');
    el.textContent = globalStyles;
    document.head.appendChild(el);
    _stylesInjected = true;
  }
}

/* ─── Onboarding / Eye Guide ─────────────────────────────────
   A floating "?" button that opens a friendly step-by-step
   popover to walk new users through the page.               */
const GUIDE_STEPS = [
  {
    icon: <AdminIcon sx={{ color: T.secondary, fontSize: 22 }} />,
    title: 'Browse Roles',
    body: 'The left panel lists every role in your system. Click a role to open its details on the right.',
  },
  {
    icon: <SearchIcon sx={{ color: T.secondary, fontSize: 22 }} />,
    title: 'Search & Filter',
    body: 'Use the search box to find roles by name. In the right panel you can filter members by department, designation, or status.',
  },
  {
    icon: <GroupIcon sx={{ color: T.secondary, fontSize: 22 }} />,
    title: 'Manage Members',
    body: 'Switch between "Current Members" and "Available Employees" tabs. Use the single-row icon or check multiple rows for bulk actions.',
  },
  {
    icon: <EditIcon sx={{ color: T.secondary, fontSize: 22 }} />,
    title: 'Edit a Role',
    body: 'Click the ⋮ menu on any role card to rename or delete it. Changes apply immediately across the system.',
  },
];

function UserGuide() {
  const [anchor, setAnchor] = useState(null);
  const [step, setStep]     = useState(0);
  const open = Boolean(anchor);

  const handleOpen  = (e) => { setStep(0); setAnchor(e.currentTarget); };
  const handleClose = ()  => setAnchor(null);

  return (
    <>
      <Tooltip title="How to use this page" placement="left">
        <IconButton
          onClick={handleOpen}
          sx={{
            position: 'fixed',
            bottom: 28,
            right: 28,
            zIndex: 1300,
            background: T.grad,
            color: '#fff',
            width: 48,
            height: 48,
            boxShadow: '0 4px 20px rgba(39,35,92,.35)',
            animation: 'pulse 3s ease-in-out infinite',
            '&:hover': { background: T.grad, opacity: 0.9, animation: 'none' },
          }}
        >
          <EyeIcon sx={{ fontSize: 22 }} />
        </IconButton>
      </Tooltip>

      <Popover
        open={open}
        anchorEl={anchor}
        onClose={handleClose}
        anchorOrigin={{ vertical: 'top', horizontal: 'left' }}
        transformOrigin={{ vertical: 'bottom', horizontal: 'right' }}
        PaperProps={{
          sx: {
            borderRadius: 3,
            width: 320,
            boxShadow: '0 12px 40px rgba(39,35,92,.18)',
            overflow: 'visible',
          },
        }}
      >
        {/* header */}
        <Box sx={{ background: T.grad, px: 2.5, pt: 2, pb: 1.5, borderRadius: '12px 12px 0 0' }}>
          <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
            <Typography sx={{ color: '#fff', fontWeight: 800, fontSize: 15 }}>
              Quick Guide
            </Typography>
            <IconButton size="small" onClick={handleClose} sx={{ color: '#fff', opacity: .8 }}>
              <CloseIcon sx={{ fontSize: 16 }} />
            </IconButton>
          </Box>
          <Typography sx={{ color: '#ffffff99', fontSize: 12, mt: 0.3 }}>
            Step {step + 1} of {GUIDE_STEPS.length}
          </Typography>
          {/* progress dots */}
          <Box sx={{ display: 'flex', gap: 0.6, mt: 1.2 }}>
            {GUIDE_STEPS.map((_, i) => (
              <Box
                key={i}
                onClick={() => setStep(i)}
                sx={{
                  width: i === step ? 20 : 7,
                  height: 7,
                  borderRadius: 10,
                  bgcolor: i === step ? '#fff' : '#ffffff55',
                  cursor: 'pointer',
                  transition: 'all .25s',
                }}
              />
            ))}
          </Box>
        </Box>

        {/* body */}
        <Box sx={{ px: 2.5, py: 2 }}>
          <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5, mb: 1.5 }}>
            <Box
              sx={{
                width: 40, height: 40, borderRadius: 2,
                bgcolor: `${T.secondary}14`,
                display: 'flex', alignItems: 'center', justifyContent: 'center',
                flexShrink: 0,
              }}
            >
              {GUIDE_STEPS[step].icon}
            </Box>
            <Box>
              <Typography sx={{ fontWeight: 800, fontSize: 14, color: T.textPri }}>
                {GUIDE_STEPS[step].title}
              </Typography>
              <Typography sx={{ fontSize: 13, color: T.textSec, mt: 0.4, lineHeight: 1.5 }}>
                {GUIDE_STEPS[step].body}
              </Typography>
            </Box>
          </Box>

          <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <Button
              size="small"
              disabled={step === 0}
              onClick={() => setStep((s) => s - 1)}
              sx={{ fontSize: 12, color: T.textSec, minWidth: 0 }}
            >
              ← Back
            </Button>
            {step < GUIDE_STEPS.length - 1 ? (
              <Button
                size="small"
                variant="contained"
                endIcon={<ArrowIcon sx={{ fontSize: 14 }} />}
                onClick={() => setStep((s) => s + 1)}
                sx={{ background: T.grad, borderRadius: 2, fontWeight: 700, fontSize: 12, boxShadow: 'none' }}
              >
                Next
              </Button>
            ) : (
              <Button
                size="small"
                variant="contained"
                startIcon={<CheckIcon sx={{ fontSize: 14 }} />}
                onClick={handleClose}
                sx={{ background: T.success, borderRadius: 2, fontWeight: 700, fontSize: 12, boxShadow: 'none' }}
              >
                Got it!
              </Button>
            )}
          </Box>
        </Box>
      </Popover>
    </>
  );
}

/* ─── StatusChip ─────────────────────────────────────────────── */
const StatusChip = ({ active }) => (
  <Chip
    size="small"
    label={active ? 'Active' : 'Inactive'}
    sx={{
      height: 20,
      fontSize: 10,
      fontWeight: 700,
      borderRadius: 10,
      bgcolor: active ? '#DCFCE7' : '#FEE2E2',
      color: active ? '#166534' : '#991B1B',
      letterSpacing: 0.3,
    }}
  />
);

const UserStatusChip = ({ status }) => {
  const map = {
    ACTIVE:            { bg: '#DCFCE7', color: '#166534' },
    INACTIVE:          { bg: '#FEE2E2', color: '#991B1B' },
    PENDINGACTIVATION: { bg: '#FEF3C7', color: '#92400E' },
    DISABLED:          { bg: '#FEE2E2', color: '#991B1B' },
  };
  const s = map[status] || map.ACTIVE;
  return (
    <Chip
      size="small"
      label={status || 'ACTIVE'}
      sx={{ height: 20, fontSize: 10, fontWeight: 600, borderRadius: 10, bgcolor: s.bg, color: s.color }}
    />
  );
};

/* ─── RoleDialog (Edit only — no Create in header) ───────────── */
function RoleDialog({ open, onClose, onSave, existing }) {
  const [name, setName] = useState('');
  const [desc, setDesc] = useState('');
  const [busy, setBusy] = useState(false);
  const [err,  setErr]  = useState('');

  useEffect(() => {
    if (open) { setName(existing?.name || ''); setDesc(existing?.description || ''); setErr(''); }
  }, [open, existing]);

  const save = async () => {
    const n = name.trim().toUpperCase();
    if (!n) { setErr('Name is required'); return; }
    if (!/^[A-Z][A-Z0-9_]{1,49}$/.test(n)) { setErr('Use UPPER_CASE, digits, underscore — e.g. MY_ROLE'); return; }
    setBusy(true);
    try { await onSave({ name: n, description: desc.trim() }); onClose(); }
    catch (e) { setErr(e?.response?.data?.message || 'Failed to save'); }
    finally { setBusy(false); }
  };

  return (
    <Dialog open={open} onClose={onClose} maxWidth="xs" fullWidth
      PaperProps={{ sx: { borderRadius: 3, overflow: 'visible' } }}>
      {/* gradient accent bar */}
      <Box sx={{ height: 4, background: T.grad, borderRadius: '12px 12px 0 0' }} />
      <DialogTitle sx={{ fontWeight: 800, color: T.primary, pb: 1, pt: 2 }}>
        {existing ? 'Edit Role' : 'Create New Role'}
      </DialogTitle>
      <DialogContent sx={{ display: 'flex', flexDirection: 'column', gap: 2, pt: '8px !important' }}>
        <TextField
          label="Role Name" value={name} autoFocus fullWidth
          onChange={(e) => { setName(e.target.value.toUpperCase()); setErr(''); }}
          error={!!err} helperText={err || 'e.g. FINANCE_MANAGER'}
          inputProps={{ style: { letterSpacing: 1, fontWeight: 600 } }}
          sx={{ '& .MuiOutlinedInput-root': { borderRadius: 2 } }}
        />
        <TextField
          label="Description" value={desc} fullWidth multiline rows={2}
          onChange={(e) => setDesc(e.target.value)}
          placeholder="What does this role do?"
          sx={{ '& .MuiOutlinedInput-root': { borderRadius: 2 } }}
        />
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5, gap: 1 }}>
        <Button onClick={onClose} disabled={busy} sx={{ color: T.textSec, borderRadius: 2 }}>Cancel</Button>
        <Button variant="contained" onClick={save} disabled={busy}
          startIcon={busy ? <CircularProgress size={14} color="inherit" /> : null}
          sx={{ background: T.grad, borderRadius: 2, fontWeight: 700, px: 3, boxShadow: 'none' }}>
          {existing ? 'Save Changes' : 'Create Role'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── ConfirmDialog ──────────────────────────────────────────── */
function ConfirmDialog({ open, title, body, confirmLabel = 'Confirm', danger = false, onConfirm, onClose }) {
  return (
    <Dialog open={open} onClose={onClose} maxWidth="xs" fullWidth
      PaperProps={{ sx: { borderRadius: 3, overflow: 'visible' } }}>
      <Box sx={{ height: 4, background: danger ? T.error : T.grad, borderRadius: '12px 12px 0 0' }} />
      <DialogTitle sx={{ fontWeight: 800, pt: 2 }}>{title}</DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary">{body}</Typography>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5, gap: 1 }}>
        <Button onClick={onClose} sx={{ color: T.textSec, borderRadius: 2 }}>Cancel</Button>
        <Button variant="contained" onClick={onConfirm}
          sx={{ background: danger ? T.error : T.grad, borderRadius: 2, fontWeight: 700, boxShadow: 'none' }}>
          {confirmLabel}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── BulkAssignDialog ───────────────────────────────────────── */
function BulkAssignDialog({ open, onClose, selectedUsers, roleName, onConfirm, loading }) {
  return (
    <Dialog open={open} onClose={onClose} maxWidth="sm" fullWidth
      PaperProps={{ sx: { borderRadius: 3, overflow: 'visible' } }}>
      <Box sx={{ height: 4, background: T.grad, borderRadius: '12px 12px 0 0' }} />
      <DialogTitle sx={{ fontWeight: 800, color: T.primary, pt: 2 }}>
        Bulk Assign — {roleName}
      </DialogTitle>
      <DialogContent>
        <Typography variant="body2" color="text.secondary" mb={2}>
          Assign <strong>{roleName}</strong> to the following {selectedUsers.length} employee
          {selectedUsers.length !== 1 ? 's' : ''}:
        </Typography>
        <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1, maxHeight: 200, overflowY: 'auto' }}>
          {selectedUsers.map((u) => (
            <Chip key={u.id} size="small"
              avatar={<Avatar sx={{ bgcolor: ac(u.firstName), fontSize: 10 }}>{ini(u.firstName, u.lastName)}</Avatar>}
              label={`${u.firstName} ${u.lastName}`}
              sx={{ bgcolor: '#F0F2F8', fontWeight: 600 }}
            />
          ))}
        </Box>
        <Alert severity="info" sx={{ mt: 2, borderRadius: 2, fontSize: 12 }}>
          The selected employees are frozen at the time you opened this dialog.
        </Alert>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2.5, gap: 1 }}>
        <Button onClick={onClose} disabled={loading} sx={{ color: T.textSec, borderRadius: 2 }}>Cancel</Button>
        <Button variant="contained" onClick={onConfirm} disabled={loading}
          startIcon={loading ? <CircularProgress size={14} color="inherit" /> : <GroupIcon fontSize="small" />}
          sx={{ background: T.grad, borderRadius: 2, fontWeight: 700, px: 3, boxShadow: 'none' }}>
          Assign {selectedUsers.length} Employee{selectedUsers.length !== 1 ? 's' : ''}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── RoleItem ───────────────────────────────────────────────── */
function RoleItem({ role, selected, memberCount, onClick, onEdit, onDelete, animDelay = 0 }) {
  const [anchor, setAnchor] = useState(null);

  return (
    <Box
      onClick={onClick}
      sx={{
        display: 'flex',
        alignItems: 'center',
        gap: 1.5,
        px: 1.5,
        py: 1.3,
        borderRadius: 2.5,
        cursor: 'pointer',
        border: selected ? `2px solid ${T.primary}` : '2px solid transparent',
        bgcolor: selected ? `${T.primary}0D` : 'transparent',
        '&:hover': {
          bgcolor: selected ? `${T.primary}18` : `${T.primary}07`,
          transform: 'translateX(2px)',
        },
        transition: 'all .15s ease',
        position: 'relative',
        animation: `slideInLeft .3s ease both`,
        animationDelay: `${animDelay}ms`,
      }}
    >
      {/* coloured left accent when selected */}
      {selected && (
        <Box sx={{
          position: 'absolute', left: 0, top: '20%', bottom: '20%',
          width: 3, borderRadius: 4, background: T.grad,
        }} />
      )}

      <Avatar
        sx={{
          width: 38, height: 38, fontSize: 12, fontWeight: 800,
          bgcolor: ac(role.name), flexShrink: 0,
          boxShadow: selected ? `0 0 0 2px ${T.surface}, 0 0 0 4px ${ac(role.name)}60` : 'none',
          transition: 'box-shadow .15s',
        }}
      >
        {role.name.slice(0, 2)}
      </Avatar>

      <Box sx={{ flex: 1, minWidth: 0 }}>
        <Typography variant="body2" fontWeight={700} noWrap
          sx={{ color: selected ? T.primary : T.textPri, fontSize: 13 }}>
          {role.name === 'END_USER' ? 'Application User' : role.name}
        </Typography>
        <Typography variant="caption" color="text.secondary" noWrap sx={{ display: 'block', fontSize: 11 }}>
          {role.description || 'No description'}
        </Typography>
      </Box>

      <Box sx={{ display: 'flex', flexDirection: 'column', alignItems: 'flex-end', gap: 0.4, flexShrink: 0 }}>
        <StatusChip active={role.active} />
        {memberCount > 0 && (
          <Typography variant="caption" sx={{ fontSize: 10, color: T.primary, fontWeight: 700 }}>
            {memberCount} member{memberCount !== 1 ? 's' : ''}
          </Typography>
        )}
      </Box>

      <IconButton size="small" onClick={(e) => { e.stopPropagation(); setAnchor(e.currentTarget); }}
        sx={{ ml: 0.3, color: T.textSec, '&:hover': { bgcolor: `${T.primary}15`, color: T.primary } }}>
        <MoreVertIcon sx={{ fontSize: 16 }} />
      </IconButton>

      <Menu anchorEl={anchor} open={!!anchor} onClose={() => setAnchor(null)}
        onClick={(e) => e.stopPropagation()}
        PaperProps={{ sx: { borderRadius: 2.5, boxShadow: '0 6px 24px rgba(0,0,0,.12)', minWidth: 150 } }}>
        <MenuItem onClick={() => { setAnchor(null); onEdit(role); }} sx={{ fontSize: 13, gap: 1.5, py: 1 }}>
          <EditIcon fontSize="small" sx={{ color: T.primary }} /> Edit Role
        </MenuItem>
        {role.active && (
          <MenuItem onClick={() => { setAnchor(null); onDelete(role); }}
            sx={{ fontSize: 13, gap: 1.5, color: T.error, py: 1 }}>
            <DeleteOutlineIcon fontSize="small" /> Delete Role
          </MenuItem>
        )}
      </Menu>
    </Box>
  );
}

/* ─── UserRow ────────────────────────────────────────────────── */
/* ═══════════════════════════════════════════════════════════════
   EMPLOYEE DETAILS MODAL
   ═══════════════════════════════════════════════════════════════ */
function EmployeeDetailsModal({
  open,
  onClose,
  employee,
  roleId,
  roleName,
  onRevoke,
  onAssign,
  revoking,
  assigning,
  isMembersTab,
}) {
  const [historyOpen, setHistoryOpen] = useState(false);
  const [historyData, setHistoryData] = useState([]);
  const [historyLoading, setHistoryLoading] = useState(false);

  const handleViewHistory = async () => {
    setHistoryLoading(true);
    try {
      const response = await roleApi.getRoleAssignmentHistory?.(employee.id, roleId);
      setHistoryData(response?.data || []);
      setHistoryOpen(true);
    } catch (error) {
      console.error('Failed to fetch role history:', error);
    } finally {
      setHistoryLoading(false);
    }
  };

  if (!employee) return null;

  const statusColor = {
    ACTIVE: T.success,
    INACTIVE: T.textSec,
    PENDINGACTIVATION: T.warning,
  }[employee.status] || T.textSec;

  const statusBg = {
    ACTIVE: '#16A34A20',
    INACTIVE: '#6B728020',
    PENDINGACTIVATION: '#D9770620',
  }[employee.status] || '#F3F4F620';

  return (
    <>
      <Dialog
        open={open && !historyOpen}
        onClose={onClose}
        maxWidth="sm"
        fullWidth
        PaperProps={{
          sx: {
            borderRadius: 3,
            boxShadow: '0 12px 40px rgba(39,35,92,.15)',
          },
        }}
      >
        <DialogTitle
          sx={{
            background: T.grad,
            color: '#fff',
            fontWeight: 700,
            fontSize: 16,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            py: 2.5,
          }}
        >
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
            <VerifiedIcon sx={{ fontSize: 20 }} />
            Employee Details
          </Box>
          <IconButton
            onClick={onClose}
            sx={{
              color: '#fff',
              opacity: 0.8,
              '&:hover': { opacity: 1 },
              width: 32,
              height: 32,
            }}
          >
            <CloseIcon sx={{ fontSize: 18 }} />
          </IconButton>
        </DialogTitle>

        <DialogContent sx={{ py: 3 }}>
          <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2.5 }}>
            {/* Employee Header */}
            <Box
              sx={{
                display: 'flex',
                gap: 2,
                p: 2,
                background: T.gradLight,
                borderRadius: 2.5,
                alignItems: 'center',
              }}
            >
              <Avatar
                sx={{
                  width: 56,
                  height: 56,
                  background: ac(employee.firstName),
                  fontSize: 16,
                  fontWeight: 700,
                  color: '#fff',
                }}
              >
                {ini(employee.firstName, employee.lastName)}
              </Avatar>
              <Box sx={{ flex: 1 }}>
                <Typography
                  sx={{
                    fontSize: 15,
                    fontWeight: 700,
                    color: T.textPri,
                    mb: 0.5,
                  }}
                >
                  {employee.firstName} {employee.lastName}
                </Typography>
                <Typography sx={{ fontSize: 12, color: T.textSec }}>
                  {employee.email}
                </Typography>
              </Box>
            </Box>

            <Divider />

            {/* Employee Information */}
            <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
              <Box>
                <Typography
                  sx={{
                    fontSize: 11,
                    fontWeight: 700,
                    color: T.textSec,
                    textTransform: 'uppercase',
                    letterSpacing: 0.5,
                    mb: 0.5,
                  }}
                >
                  Status
                </Typography>
                <Chip
                  icon={
                    employee.status === 'ACTIVE' ? <CheckIcon /> : undefined
                  }
                  label={employee.status}
                  size="small"
                  sx={{
                    background: statusBg,
                    color: statusColor,
                    fontWeight: 600,
                    fontSize: 12,
                    borderRadius: 1.5,
                  }}
                />
              </Box>

              <Box>
                <Typography
                  sx={{
                    fontSize: 11,
                    fontWeight: 700,
                    color: T.textSec,
                    textTransform: 'uppercase',
                    letterSpacing: 0.5,
                    mb: 0.5,
                  }}
                >
                  Current Role
                </Typography>
                <Chip
                  icon={<ShieldIcon />}
                  label={roleName}
                  size="small"
                  sx={{
                    background: `${T.primary}15`,
                    color: T.primary,
                    fontWeight: 600,
                    fontSize: 12,
                    borderRadius: 1.5,
                  }}
                />
              </Box>

              <Box>
                <Typography
                  sx={{
                    fontSize: 11,
                    fontWeight: 700,
                    color: T.textSec,
                    textTransform: 'uppercase',
                    letterSpacing: 0.5,
                    mb: 0.5,
                  }}
                >
                  Department
                </Typography>
                <Typography sx={{ fontSize: 13, color: T.textPri }}>
                  {employee.departmentName || employee.department?.name || 'N/A'}
                </Typography>
              </Box>

              <Box>
                <Typography
                  sx={{
                    fontSize: 11,
                    fontWeight: 700,
                    color: T.textSec,
                    textTransform: 'uppercase',
                    letterSpacing: 0.5,
                    mb: 0.5,
                  }}
                >
                  Designation
                </Typography>
                <Typography sx={{ fontSize: 13, color: T.textPri }}>
                  {employee.designationName || employee.designation?.name || 'N/A'}
                </Typography>
              </Box>
            </Box>

            <Divider />

            {/* Action Buttons - Show different buttons based on tab */}
            <Box sx={{ display: 'flex', gap: 1.5, flexDirection: 'column' }}>
              {isMembersTab ? (
                <>
                  <Button
                    variant="outlined"
                    startIcon={<HistoryIcon sx={{ fontSize: 16 }} />}
                    onClick={handleViewHistory}
                    disabled={historyLoading}
                    fullWidth
                    sx={{
                      borderColor: T.primary,
                      color: T.primary,
                      fontWeight: 600,
                      fontSize: 13,
                      py: 1.2,
                      borderRadius: 2,
                      textTransform: 'none',
                      '&:hover': {
                        borderColor: T.primary,
                        background: `${T.primary}08`,
                      },
                    }}
                  >
                    {historyLoading ? <CircularProgress size={20} /> : 'View Role History'}
                  </Button>

                  <Button
                    variant="contained"
                    startIcon={<PersonRemoveIcon sx={{ fontSize: 16 }} />}
                    onClick={() => {
                      onRevoke(employee.id, roleId);
                      onClose();
                    }}
                    disabled={revoking}
                    fullWidth
                    sx={{
                      background: T.error,
                      color: '#fff',
                      fontWeight: 600,
                      fontSize: 13,
                      py: 1.2,
                      borderRadius: 2,
                      textTransform: 'none',
                      '&:hover': {
                        background: T.error,
                        opacity: 0.9,
                      },
                      '&:disabled': {
                        background: T.error,
                        opacity: 0.5,
                      },
                    }}
                  >
                    {revoking ? <CircularProgress size={20} color="inherit" /> : 'Revoke Role'}
                  </Button>
                </>
              ) : (
                <Button
                  variant="contained"
                  startIcon={<PersonAddIcon sx={{ fontSize: 16 }} />}
                  onClick={() => {
                    onAssign(employee);
                    onClose();
                  }}
                  disabled={assigning}
                  fullWidth
                  sx={{
                    background: T.grad,
                    color: '#fff',
                    fontWeight: 600,
                    fontSize: 13,
                    py: 1.2,
                    borderRadius: 2,
                    textTransform: 'none',
                    '&:hover': {
                      background: T.grad,
                      opacity: 0.9,
                    },
                    '&:disabled': {
                      opacity: 0.5,
                    },
                  }}
                >
                  {assigning ? <CircularProgress size={20} color="inherit" /> : 'Assign Employee to Role'}
                </Button>
              )}
            </Box>
          </Box>
        </DialogContent>
      </Dialog>

      {/* Role Assignment History Modal */}
      {isMembersTab && (
        <RoleAssignmentHistoryModal
          open={historyOpen}
          onClose={() => {
            setHistoryOpen(false);
            setHistoryData([]);
          }}
          employee={employee}
          roleName={roleName}
          history={historyData}
          loading={historyLoading}
        />
      )}
    </>
  );
}

/* ═══════════════════════════════════════════════════════════════
   ROLE ASSIGNMENT HISTORY MODAL
   ═══════════════════════════════════════════════════════════════ */
function RoleAssignmentHistoryModal({
  open,
  onClose,
  employee,
  roleName,
  history,
  loading,
}) {
  if (!employee) return null;

  const formatDate = (dateString) => {
    if (!dateString) return 'N/A';
    const date = new Date(dateString);
    return date.toLocaleDateString('en-US', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    });
  };

  return (
    <Dialog
      open={open}
      onClose={onClose}
      maxWidth="md"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: 3,
          boxShadow: '0 12px 40px rgba(39,35,92,.15)',
        },
      }}
    >
      <DialogTitle
        sx={{
          background: T.grad,
          color: '#fff',
          fontWeight: 700,
          fontSize: 16,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          py: 2.5,
        }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <HistoryIcon sx={{ fontSize: 20 }} />
          Role Assignment History
        </Box>
        <IconButton
          onClick={onClose}
          sx={{
            color: '#fff',
            opacity: 0.8,
            '&:hover': { opacity: 1 },
            width: 32,
            height: 32,
          }}
        >
          <CloseIcon sx={{ fontSize: 18 }} />
        </IconButton>
      </DialogTitle>

      <DialogContent sx={{ py: 3 }}>
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
          {/* Employee Summary */}
          <Box
            sx={{
              display: 'flex',
              gap: 1.5,
              p: 2,
              background: T.gradLight,
              borderRadius: 2.5,
              alignItems: 'center',
            }}
          >
            <Avatar
              sx={{
                width: 48,
                height: 48,
                background: ac(employee.firstName),
                fontSize: 14,
                fontWeight: 700,
                color: '#fff',
              }}
            >
              {ini(employee.firstName, employee.lastName)}
            </Avatar>
            <Box sx={{ flex: 1 }}>
              <Typography sx={{ fontSize: 14, fontWeight: 700, color: T.textPri }}>
                {employee.firstName} {employee.lastName}
              </Typography>
              <Typography sx={{ fontSize: 12, color: T.textSec }}>
                Role: <strong>{roleName}</strong>
              </Typography>
            </Box>
          </Box>

          <Divider />

          {/* History Table */}
          {loading ? (
            <Box
              sx={{
                display: 'flex',
                justifyContent: 'center',
                alignItems: 'center',
                py: 4,
              }}
            >
              <CircularProgress />
            </Box>
          ) : history && history.length > 0 ? (
            <TableContainer>
              <Table size="small">
                <TableHead>
                  <TableRow sx={{ background: T.gradLight }}>
                    <TableCell
                      sx={{
                        fontWeight: 700,
                        color: T.primary,
                        fontSize: 12,
                        textTransform: 'uppercase',
                      }}
                    >
                      Action
                    </TableCell>
                    <TableCell
                      sx={{
                        fontWeight: 700,
                        color: T.primary,
                        fontSize: 12,
                        textTransform: 'uppercase',
                      }}
                    >
                      Date & Time
                    </TableCell>
                    <TableCell
                      sx={{
                        fontWeight: 700,
                        color: T.primary,
                        fontSize: 12,
                        textTransform: 'uppercase',
                      }}
                    >
                      Assigned By
                    </TableCell>
                    <TableCell
                      sx={{
                        fontWeight: 700,
                        color: T.primary,
                        fontSize: 12,
                        textTransform: 'uppercase',
                      }}
                    >
                      Status
                    </TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {history.map((record, idx) => (
                    <TableRow
                      key={idx}
                      sx={{
                        '&:hover': { background: T.gradLight },
                        borderBottom: `1px solid ${T.border}`,
                      }}
                    >
                      <TableCell sx={{ fontSize: 12, color: T.textPri }}>
                        <Chip
                          label={record.action || 'ASSIGNED'}
                          size="small"
                          sx={{
                            background:
                              record.action === 'REVOKED'
                                ? `${T.error}20`
                                : `${T.success}20`,
                            color:
                              record.action === 'REVOKED' ? T.error : T.success,
                            fontWeight: 600,
                            fontSize: 11,
                          }}
                        />
                      </TableCell>
                      <TableCell sx={{ fontSize: 12, color: T.textPri }}>
                        {formatDate(record.assignmentDate || record.date)}
                      </TableCell>
                      <TableCell sx={{ fontSize: 12, color: T.textPri }}>
                        {record.assignedBy || 'System'}
                      </TableCell>
                      <TableCell sx={{ fontSize: 12, color: T.textPri }}>
                        <Chip
                          label={record.status || 'COMPLETED'}
                          size="small"
                          sx={{
                            background: `${T.success}20`,
                            color: T.success,
                            fontWeight: 600,
                            fontSize: 11,
                          }}
                        />
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </TableContainer>
          ) : (
            <Box
              sx={{
                textAlign: 'center',
                py: 4,
                display: 'flex',
                flexDirection: 'column',
                alignItems: 'center',
                gap: 1,
              }}
            >
              <HistoryIcon sx={{ fontSize: 40, color: T.border, mb: 1 }} />
              <Typography sx={{ color: T.textSec, fontSize: 13 }}>
                No role assignment history found
              </Typography>
            </Box>
          )}
        </Box>
      </DialogContent>

      <DialogActions sx={{ p: 2, borderTop: `1px solid ${T.border}` }}>
        <Button
          onClick={onClose}
          variant="contained"
          sx={{
            background: T.grad,
            color: '#fff',
            fontWeight: 600,
            borderRadius: 2,
            textTransform: 'none',
          }}
        >
          Close
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── UserRow Component - Now clickable ─────────────────────────────── */
function UserRow({ user, checked, onCheck, actionIcon, onAction, actionDisabled, actionTooltip, actionColor, onRowClick, isMembersTab }) {
  const handleEyeIconClick = (e) => {
    e.stopPropagation();
    onRowClick?.(user);
  };

  return (
    <Box sx={{
      display: 'grid',
      gridTemplateColumns: '40px 1fr 130px 130px 200px 110px 40px 48px',
      alignItems: 'center',
      gap: 1,
      px: 2,
      py: 1,
      borderBottom: `1px solid ${T.border}`,
      '&:last-child': { borderBottom: 'none' },
      '&:hover': { bgcolor: `${T.primary}05` },
      transition: 'background .1s',
      cursor: 'pointer',
    }}
    onClick={() => onRowClick?.(user)}
    >
      <Checkbox size="small" checked={checked} onChange={(e) => {
        e.stopPropagation();
        onCheck(e);
      }}
        sx={{ p: 0.5, color: T.border, '&.Mui-checked': { color: T.primary } }} />

      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, minWidth: 0 }}>
        <Avatar sx={{ width: 32, height: 32, fontSize: 11, fontWeight: 700, bgcolor: ac(user.firstName || '') }}>
          {ini(user.firstName, user.lastName)}
        </Avatar>
        <Box sx={{ minWidth: 0 }}>
          <Typography variant="body2" fontWeight={600} noWrap sx={{ fontSize: 13 }}>
            {user.firstName} {user.lastName}
          </Typography>
          <Typography variant="caption" color="text.secondary" noWrap sx={{ fontSize: 11 }}>
            EMP{String(user.employeeId || user.id || '').padStart(4, '0')}
          </Typography>
        </Box>
      </Box>

      <Typography variant="body2" color="text.secondary" noWrap sx={{ fontSize: 12 }}>
        {user.departmentName || user.department?.name || '—'}
      </Typography>
      <Typography variant="body2" color="text.secondary" noWrap sx={{ fontSize: 12 }}>
        {user.designationName || user.designation?.name || '—'}
      </Typography>
      <Typography variant="body2" color="text.secondary" noWrap sx={{ fontSize: 11 }}>
        {user.email}
      </Typography>
      <UserStatusChip status={user.status} />

      {/* Info icon - Only show in available employees tab */}
      {!isMembersTab && (
        <Tooltip title="View Details">
          <IconButton
            size="small"
            onClick={handleEyeIconClick}
            sx={{
              color: T.primary,
              width: 32,
              height: 32,
              '&:hover': { bgcolor: `${T.primary}15` },
            }}>
            <HelpIcon sx={{ fontSize: 16 }} />
          </IconButton>
        </Tooltip>
      )}

      <Tooltip title={actionTooltip}>
        <span>
          <IconButton size="small" disabled={actionDisabled} onClick={(e) => {
            e.stopPropagation();
            onAction(user);
          }}
            sx={{
              color: actionColor || T.primary,
              '&:hover': { bgcolor: `${actionColor || T.primary}15` },
            }}>
            {actionIcon}
          </IconButton>
        </span>
      </Tooltip>
    </Box>
  );
}

/* ─── Pager ──────────────────────────────────────────────────── */
function Pager({ page, totalPages, totalItems, pageSize, onPage, onPageSize }) {
  const start = totalItems === 0 ? 0 : page * pageSize + 1;
  const end   = Math.min((page + 1) * pageSize, totalItems);
  return (
    <Box sx={{
      display: 'flex', alignItems: 'center', justifyContent: 'space-between',
      px: 2, py: 1.2, borderTop: `1px solid ${T.border}`, flexWrap: 'wrap', gap: 1,
    }}>
      <Typography variant="caption" color="text.secondary">
        {totalItems === 0 ? 'No results' : `${start}–${end} of ${totalItems}`}
      </Typography>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
        <Typography variant="caption" color="text.secondary">Rows:</Typography>
        <Select value={pageSize} onChange={(e) => onPageSize(e.target.value)}
          size="small" variant="outlined"
          sx={{ fontSize: 12, height: 28, '.MuiOutlinedInput-notchedOutline': { borderColor: T.border }, borderRadius: 2 }}>
          {[10, 25, 50, 100].map((n) => (
            <MenuItem key={n} value={n} sx={{ fontSize: 13 }}>{n}</MenuItem>
          ))}
        </Select>
        <IconButton size="small" disabled={page === 0} onClick={() => onPage(page - 1)}>
          <KeyboardArrowLeft />
        </IconButton>
        <Typography variant="caption" sx={{ minWidth: 60, textAlign: 'center', fontWeight: 600 }}>
          {totalPages === 0 ? '—' : `${page + 1} / ${totalPages}`}
        </Typography>
        <IconButton size="small" disabled={page >= totalPages - 1} onClick={() => onPage(page + 1)}>
          <KeyboardArrowRight />
        </IconButton>
      </Box>
    </Box>
  );
}

/* ─── TableHeader ─────────────────────────────────────────────── */
function TableHeader({ allChecked, someChecked, onCheckAll, tab }) {
  return (
    <Box sx={{
      display: 'grid',
      gridTemplateColumns: '40px 1fr 130px 130px 200px 110px 48px',
      alignItems: 'center',
      gap: 1, px: 2, py: 1.2,
      bgcolor: `${T.primary}07`,
      borderBottom: `1px solid ${T.border}`,
    }}>
      <Checkbox size="small" checked={allChecked} indeterminate={someChecked && !allChecked} onChange={onCheckAll}
        sx={{ p: 0.5, color: T.border, '&.Mui-checked': { color: T.primary }, '&.MuiCheckbox-indeterminate': { color: T.primary } }} />
      {['Employee', 'Department', 'Designation', 'Email', 'Status', tab === 'members' ? 'Revoke' : 'Assign'].map((h) => (
        <Typography key={h} variant="caption" fontWeight={800}
          sx={{ color: T.primary, textTransform: 'uppercase', letterSpacing: 0.6, fontSize: 11 }}>
          {h}
        </Typography>
      ))}
    </Box>
  );
}

/* ─── EmptyState ─────────────────────────────────────────────── */
function EmptyState({ icon, title, subtitle }) {
  return (
    <Box sx={{
      display: 'flex', flexDirection: 'column', alignItems: 'center',
      justifyContent: 'center', py: 8, gap: 2,
      animation: 'fadeInUp .35s ease',
    }}>
      <Box sx={{
        width: 64, height: 64, borderRadius: '50%',
        background: T.gradLight,
        display: 'flex', alignItems: 'center', justifyContent: 'center',
      }}>
        {icon}
      </Box>
      <Typography variant="body1" fontWeight={700} color={T.textPri}>{title}</Typography>
      <Typography variant="body2" color="text.secondary" textAlign="center" maxWidth={280} lineHeight={1.6}>
        {subtitle}
      </Typography>
    </Box>
  );
}

/* ─── Main component ─────────────────────────────────────────── */
export default function RoleManagement() {
  useGlobalStyles();

  const [roles, setRoles]               = useState([]);
  const [rolesLoading, setRolesLoading] = useState(true);
  const [roleSearch, setRoleSearch]     = useState('');
  const [selected, setSelected]         = useState(null);
  const [memberCounts, setMemberCounts] = useState({});

  // dialogs — no createOpen needed (Create Role button removed)
  const [editTarget, setEditTarget]     = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [bulkOpen, setBulkOpen]         = useState(false);
  const [bulkRevokeOpen, setBulkRevokeOpen] = useState(false);

  // NEW: Employee details modal state
  const [selectedEmployee, setSelectedEmployee] = useState(null);
  const [employeeDetailsOpen, setEmployeeDetailsOpen] = useState(false);

  const [tab, setTab] = useState('members');

  const [members, setMembers]   = useState([]);
  const [available, setAvailable] = useState([]);
  const [usersLoading, setUsersLoading] = useState(false);

  const [userSearch, setUserSearch]               = useState('');
  const [deptFilter, setDeptFilter]               = useState('');
  const [statusFilter, setStatusFilter]           = useState('');
  const [departments, setDepartments]             = useState([]);
  const [designationFilter, setDesignationFilter] = useState('');
  const [designations, setDesignations]           = useState([]);

  const [page, setPage]         = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [total, setTotal]       = useState(0);

  const [checkedIds, setCheckedIds]     = useState(new Set());
  const [bulkSelection, setBulkSelection] = useState([]);

  const [assigning, setAssigning] = useState(false);
  const [bulkBusy, setBulkBusy]   = useState(false);

  const [snack, setSnack] = useState({ open: false, msg: '', sev: 'success' });
  const notify = (msg, sev = 'success') => setSnack({ open: true, msg, sev });

  /* resizable panel */
  const [panelW, setPanelW] = useState(300);
  const dragging = useRef(false);
  const startX   = useRef(0);
  const startW   = useRef(0);
  const onMouseDown = (e) => {
    dragging.current = true; startX.current = e.clientX; startW.current = panelW;
    document.body.style.cursor = 'col-resize'; document.body.style.userSelect = 'none';
  };
  useEffect(() => {
    const move = (e) => { if (!dragging.current) return; setPanelW(Math.max(220, Math.min(480, startW.current + e.clientX - startX.current))); };
    const up   = ()  => { dragging.current = false; document.body.style.cursor = ''; document.body.style.userSelect = ''; };
    window.addEventListener('mousemove', move);
    window.addEventListener('mouseup', up);
    return () => { window.removeEventListener('mousemove', move); window.removeEventListener('mouseup', up); };
  }, [panelW]);

  /* ── data loaders ── */
  const loadRoles = useCallback(async () => {
    setRolesLoading(true);
    try {
      const { data } = await roleApi.getAllRoles();
      setRoles(data);
      if (data.length && !selected) setSelected(data[0]);
      const counts = {};
      await Promise.all(data.map(async (role) => {
        try {
          const { data: ud } = await roleApi.getUsers({ roleId: role.id, page: 0, size: 1 });
          counts[role.id] = Array.isArray(ud) ? ud.length : (ud.totalElements ?? 0);
        } catch { counts[role.id] = 0; }
      }));
      setMemberCounts(counts);
    } catch { notify('Failed to load roles', 'error'); }
    finally { setRolesLoading(false); }
  }, [selected]);

  useEffect(() => { loadRoles(); }, [loadRoles]);

  useEffect(() => {
    orgApi.getAllDepartments()
      .then(({ data }) => setDepartments(Array.isArray(data) ? data : (data.content || [])))
      .catch(() => {});
  }, []);

  useEffect(() => {
    const fn = deptFilter
      ? () => orgApi.getDesignationsByDepartment(deptFilter)
      : () => orgApi.getAllDesignations();
    fn()
      .then(({ data }) => setDesignations(Array.isArray(data) ? data : (data.content || [])))
      .catch(() => setDesignations([]));
  }, [deptFilter]);

  const loadMembers = useCallback(async (role) => {
    if (!role) return;
    setUsersLoading(true); setCheckedIds(new Set());
    try {
      const { data } = await roleApi.getUsers({
        roleId: role.id, page, size: pageSize,
        search: userSearch || undefined, department: deptFilter || undefined,
        designation: designationFilter || undefined, status: statusFilter || undefined,
      });
      const content = Array.isArray(data) ? data : (data.content || []);
      setMembers(content);
      setTotal(Array.isArray(data) ? data.length : (data.totalElements || content.length));
      if (!userSearch && !deptFilter && !statusFilter)
        setMemberCounts((prev) => ({ ...prev, [role.id]: Array.isArray(data) ? data.length : (data.totalElements || 0) }));
    } catch { notify('Failed to load members', 'error'); }
    finally { setUsersLoading(false); }
  }, [page, pageSize, userSearch, deptFilter, designationFilter, statusFilter]);

  const loadAvailable = useCallback(async () => {
    setUsersLoading(true); setCheckedIds(new Set());
    try {
      const { data } = await roleApi.getUsers({
        hasNoRole: true, page, size: pageSize,
        search: userSearch || undefined, department: deptFilter || undefined,
        designation: designationFilter || undefined, status: statusFilter || undefined,
      });
      const content = Array.isArray(data) ? data : (data.content || []);
      setAvailable(content);
      setTotal(Array.isArray(data) ? data.length : (data.totalElements || 0));
    } catch { notify('Failed to load available users', 'error'); }
    finally { setUsersLoading(false); }
  }, [page, pageSize, userSearch, deptFilter, designationFilter, statusFilter]);

  useEffect(() => {
    if (!selected) return;
    if (tab === 'members') loadMembers(selected); else loadAvailable();
  }, [selected, tab, page, pageSize, userSearch, deptFilter, designationFilter, statusFilter, loadMembers, loadAvailable]);

  useEffect(() => { setPage(0); setCheckedIds(new Set()); }, [userSearch, deptFilter, designationFilter, statusFilter, tab, selected?.id]);

  /* ── computed ── */
  const displayUsers = tab === 'members' ? members : available;
  const totalPages   = Math.ceil(total / pageSize);
  const allChecked   = displayUsers.length > 0 && displayUsers.every((u) => checkedIds.has(u.id));
  const someChecked  = displayUsers.some((u) => checkedIds.has(u.id));

  const toggleCheck = (id) => setCheckedIds((prev) => { const s = new Set(prev); s.has(id) ? s.delete(id) : s.add(id); return s; });
  const toggleAll   = () => { if (allChecked) setCheckedIds(new Set()); else setCheckedIds(new Set(displayUsers.map((u) => u.id))); };

  /* ── actions ── */
  const handleAssign = async (user) => {
    if (!selected) return;
    setAssigning(true);
    try { await roleApi.assignRole(user.id, selected.id); notify(`"${selected.name}" assigned to ${user.firstName} ${user.lastName}`); if (tab === 'members') loadMembers(selected); else loadAvailable(); loadRoles(); }
    catch (e) { notify(e?.response?.data?.message || 'Failed to assign', 'error'); }
    finally { setAssigning(false); }
  };

  const handleRevoke = async (user) => {
    if (!selected) return;
    setAssigning(true);
    try { await roleApi.revokeRole(user.id, selected.id); notify(`Role revoked from ${user.firstName} ${user.lastName}`, 'warning'); loadMembers(selected); loadRoles(); }
    catch (e) { notify(e?.response?.data?.message || 'Failed to revoke', 'error'); }
    finally { setAssigning(false); }
  };

  const handleBulkAssign = async () => {
    if (!selected || bulkSelection.length === 0) return;
    setBulkBusy(true);
    try {
      const userIds = bulkSelection.map((u) => u.id);
      const res = await roleApi.assignRoleBulk(userIds, selected.id);
      const { assigned, failed, errors } = res.data;
      if (assigned > 0) notify(`${assigned} employee${assigned > 1 ? 's' : ''} assigned to "${selected.name}"`, 'success');
      if (failed > 0) { notify(`${failed} assignment${failed > 1 ? 's' : ''} failed`, 'error'); console.error('Failed:', errors); }
      setCheckedIds(new Set()); setBulkSelection([]); setBulkOpen(false);
      await Promise.all([loadAvailable(), loadMembers(selected), loadRoles()]);
    } catch (e) { notify(e?.response?.data?.message || 'Bulk assign failed', 'error'); }
    finally { setBulkBusy(false); }
  };

  const handleBulkRevoke = async () => {
    if (!selected || bulkSelection.length === 0) return;
    setBulkBusy(true);
    try {
      const results = await Promise.allSettled(bulkSelection.map((u) => roleApi.revokeRole(u.id, selected.id)));
      const ok  = results.filter((r) => r.status === 'fulfilled').length;
      const bad = results.filter((r) => r.status === 'rejected').length;
      if (ok  > 0) notify(`${ok} employee${ok > 1 ? 's' : ''} removed from "${selected.name}"`, 'warning');
      if (bad > 0) notify(`${bad} revoke${bad > 1 ? 's' : ''} failed`, 'error');
      setCheckedIds(new Set()); setBulkSelection([]); setBulkRevokeOpen(false);
      await Promise.all([loadMembers(selected), loadAvailable(), loadRoles()]);
    } finally { setBulkBusy(false); }
  };

  const handleEdit = async (data) => {
    await roleApi.updateRole(editTarget.id, data);
    notify(`Role "${data.name}" updated`); setEditTarget(null); await loadRoles();
  };

  const handleDelete = async () => {
    try {
      await roleApi.deactivateRole(deleteTarget.id);
      notify(`Role "${deleteTarget.name}" deleted`, 'warning');
      setDeleteTarget(null);
      if (selected?.id === deleteTarget.id) setSelected(null);
      await loadRoles();
    } catch (e) { notify(e?.response?.data?.message || 'Failed to delete role', 'error'); }
  };

  // NEW: Handlers for employee details modal
  const handleEmployeeRowClick = (employee) => {
    setSelectedEmployee(employee);
    setEmployeeDetailsOpen(true);
  };

  const handleCloseEmployeeDetails = () => {
    setEmployeeDetailsOpen(false);
    setSelectedEmployee(null);
  };

  const handleRevokeFromModal = async (userId, roleId) => {
    setAssigning(true);
    try {
      await roleApi.revokeRole(userId, roleId);
      notify(`Role revoked successfully`, 'warning');
      setEmployeeDetailsOpen(false);
      loadMembers(selected);
      loadRoles();
    } catch (e) {
      notify(e?.response?.data?.message || 'Failed to revoke', 'error');
    } finally {
      setAssigning(false);
    }
  };

  const HIDDEN_ROLES = ['APPROVAL_MANAGER_L1', 'APPROVAL_MANAGER_L2', 'RESOURCE_OWNER'];
  const filteredRoles = useMemo(() =>
    roles
      .filter((r) => !HIDDEN_ROLES.includes(r.name.toUpperCase()))
      .filter((r) => r.name.toLowerCase().includes(roleSearch.toLowerCase()) || (r.description || '').toLowerCase().includes(roleSearch.toLowerCase())),
    [roles, roleSearch]
  );

  /* ─── RENDER ─── */
  return (
    <Box sx={{ bgcolor: T.bg, minHeight: '100vh', p: { xs: 1.5, md: 3 }, display: 'flex', flexDirection: 'column' }}>

      {/* ── Page header ── */}
      <Box sx={{
        mb: 2.5,
        display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', flexWrap: 'wrap', gap: 1,
        animation: 'fadeInUp .3s ease',
      }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
          {/* Icon badge */}
          <Box sx={{
            width: 44, height: 44, borderRadius: 2.5,
            background: T.grad,
            display: 'flex', alignItems: 'center', justifyContent: 'center',
            boxShadow: '0 4px 14px rgba(39,35,92,.25)',
          }}>
            <AdminIcon sx={{ color: '#fff', fontSize: 22 }} />
          </Box>
          <Box>
            <Typography variant="h5" fontWeight={800} color={T.primary} sx={{ lineHeight: 1.2 }}>
              Role Management
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Assign roles to employees and manage access levels
            </Typography>
          </Box>
        </Box>

     
      </Box>

      {/* ── Split layout ── */}
      <Box sx={{ display: 'flex', flex: 1, gap: 0, alignItems: 'stretch', minHeight: 0 }}>

        {/* LEFT PANEL — Role list */}
        <Paper elevation={0} sx={{
          width: panelW, flexShrink: 0,
          border: `1px solid ${T.border}`,
          borderRadius: '16px 0 0 16px',
          display: 'flex', flexDirection: 'column', overflow: 'hidden',
          bgcolor: T.surface,
          animation: 'slideInLeft .35s ease',
        }}>
          {/* panel header */}
          <Box sx={{ px: 3, pt: 3, pb: 2, borderBottom: `1px solid ${T.border}` }}>
            <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', mb: 1.5 }}>
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                <Typography variant="subtitle2" fontWeight={800} color={T.primary}>Roles</Typography>
                <Chip label={filteredRoles.length} size="small"
                  sx={{ height: 20, fontSize: 11, fontWeight: 700, bgcolor: `${T.primary}15`, color: T.primary, borderRadius: 10 }} />
              </Box>
              <Tooltip title="Refresh roles">
                <IconButton size="small" onClick={loadRoles}
                  sx={{ color: T.textSec, '&:hover': { color: T.primary, bgcolor: `${T.primary}10` } }}>
                  <RefreshIcon sx={{ fontSize: 16 }} />
                </IconButton>
              </Tooltip>
            </Box>

            <TextField size="small" fullWidth placeholder="Search roles…"
              value={roleSearch} onChange={(e) => setRoleSearch(e.target.value)}
              InputProps={{
                startAdornment: <InputAdornment position="start"><SearchIcon sx={{ fontSize: 16, color: T.textSec }} /></InputAdornment>,
                endAdornment: roleSearch ? (
                  <InputAdornment position="end">
                    <IconButton size="small" onClick={() => setRoleSearch('')} sx={{ p: 0.3 }}>
                      <CloseIcon sx={{ fontSize: 14 }} />
                    </IconButton>
                  </InputAdornment>
                ) : null,
              }}
              sx={{ '& .MuiOutlinedInput-root': { fontSize: 13, borderRadius: 2.5, bgcolor: '#FAFBFD' } }}
            />
          </Box>

          {/* role list */}
          <Box sx={{ overflowY: 'auto', flex: 1, p: 1 }}>
            {rolesLoading ? (
              Array.from({ length: 6 }).map((_, i) => (
                <Box key={i} sx={{ display: 'flex', gap: 1, px: 1, py: 1.2 }}>
                  <Skeleton variant="circular" width={38} height={38} />
                  <Box sx={{ flex: 1 }}>
                    <Skeleton width="60%" height={16} />
                    <Skeleton width="80%" height={12} sx={{ mt: 0.5 }} />
                  </Box>
                </Box>
              ))
            ) : filteredRoles.length === 0 ? (
              <Box sx={{ py: 6, textAlign: 'center' }}>
                <Typography variant="body2" color="text.secondary">
                  {roleSearch ? 'No roles match your search' : 'No roles available'}
                </Typography>
              </Box>
            ) : (
              filteredRoles.map((role, idx) => (
                <RoleItem
                  key={role.id}
                  role={role}
                  selected={selected?.id === role.id}
                  memberCount={memberCounts[role.id] || 0}
                  animDelay={idx * 40}
                  onClick={() => { setSelected(role); setTab('members'); }}
                  onEdit={(r) => setEditTarget(r)}
                  onDelete={(r) => setDeleteTarget(r)}
                />
              ))
            )}
          </Box>
        </Paper>

        {/* Drag handle */}
        <Box onMouseDown={onMouseDown} sx={{
          width: 6, cursor: 'col-resize', bgcolor: 'transparent', flexShrink: 0,
          '&:hover': { bgcolor: `${T.primary}30` },
          transition: 'background .15s', zIndex: 1,
        }} />

        {/* RIGHT PANEL — Members */}
        <Paper elevation={0} sx={{
          flex: 1, border: `1px solid ${T.border}`, borderLeft: 'none',
          borderRadius: '0 16px 16px 0',
          display: 'flex', flexDirection: 'column', overflow: 'hidden',
          bgcolor: T.surface, minWidth: 0,
          animation: 'slideInRight .35s ease',
        }}>
          {!selected ? (
            <EmptyState
              icon={<ShieldIcon sx={{ color: T.secondary, fontSize: 28 }} />}
              title="Select a role to get started"
              subtitle="Choose any role from the left panel to view its members, assign employees, or update details."
            />
          ) : (
            <>
              {/* role detail header */}
              <Box sx={{ px: 3, py: 2.5, borderBottom: `1px solid ${T.border}`, background: T.gradLight }}>
                <Box sx={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', gap: 2, flexWrap: 'wrap' }}>
                  <Box sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
                    <Avatar sx={{
                      bgcolor: ac(selected.name), width: 52, height: 52, fontSize: 17, fontWeight: 800,
                      boxShadow: `0 0 0 3px ${T.surface}, 0 0 0 5px ${ac(selected.name)}50`,
                    }}>
                      {selected.name.slice(0, 2)}
                    </Avatar>
                    <Box>
                      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                        <Typography variant="h6" fontWeight={800} color={T.primary}>
                          {selected.name === 'END_USER' ? 'Application User' : selected.name}
                        </Typography>
                        <StatusChip active={selected.active} />
                      </Box>
                      <Typography variant="body2" color="text.secondary" sx={{ mt: 0.3 }}>
                        {selected.description || 'No description provided'}
                      </Typography>
                    </Box>
                  </Box>

                  <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'center' }}>
                    <Box sx={{
                      textAlign: 'center', px: 2.5, py: 1.2, borderRadius: 2.5,
                      bgcolor: T.surface, border: `1px solid ${T.border}`,
                      boxShadow: '0 1px 4px rgba(0,0,0,.05)',
                    }}>
                      <Typography variant="h6" fontWeight={800} color={T.primary}>
                        {memberCounts[selected.id] || 0}
                      </Typography>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>Members</Typography>
                    </Box>
                  </Box>
                </Box>
              </Box>

              {/* tabs */}
              <Box sx={{ px: 2, borderBottom: `1px solid ${T.border}` }}>
                <Tabs value={tab} onChange={(_, v) => setTab(v)} sx={{
                  minHeight: 44,
                  '& .MuiTab-root': { minHeight: 44, fontSize: 13, fontWeight: 700, textTransform: 'none', py: 0 },
                  '& .Mui-selected': { color: T.primary },
                  '& .MuiTabs-indicator': { bgcolor: T.secondary, height: 3, borderRadius: 2 },
                }}>
                  <Tab value="members" label={
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.8 }}>
                      Current Members
                      <Chip size="small" label={memberCounts[selected.id] || 0}
                        sx={{ height: 20, fontSize: 10, bgcolor: `${T.primary}15`, color: T.primary, fontWeight: 700 }} />
                    </Box>
                  } />
                  <Tab value="available" label="Available Employees" />
                </Tabs>
              </Box>

              {/* filter bar */}
              <Box sx={{
                px: 2, py: 1.2, borderBottom: `1px solid ${T.border}`,
                display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap',
                bgcolor: '#FAFBFD',
              }}>
                <TextField size="small" placeholder="Search name or email…"
                  value={userSearch} onChange={(e) => setUserSearch(e.target.value)}
                  InputProps={{
                    startAdornment: <InputAdornment position="start"><SearchIcon sx={{ fontSize: 15, color: T.textSec }} /></InputAdornment>,
                    endAdornment: userSearch ? (
                      <InputAdornment position="end">
                        <IconButton size="small" onClick={() => setUserSearch('')} sx={{ p: 0.3 }}>
                          <CloseIcon sx={{ fontSize: 14 }} />
                        </IconButton>
                      </InputAdornment>
                    ) : null,
                  }}
                  sx={{ width: 210, '& .MuiOutlinedInput-root': { fontSize: 12, borderRadius: 2, height: 34, bgcolor: T.surface } }}
                />

                {/* Department */}
                <Select size="small" displayEmpty value={deptFilter}
                  onChange={(e) => { setDeptFilter(e.target.value); setDesignationFilter(''); }}
                  renderValue={(v) => v ? (departments.find((d) => d.id === v)?.name || v) : <Typography sx={{ fontSize: 12, color: T.textSec }}>Department</Typography>}
                  sx={{ fontSize: 12, height: 34, minWidth: 140, borderRadius: 2, bgcolor: T.surface, '& .MuiOutlinedInput-notchedOutline': { borderColor: deptFilter ? T.primary : T.border } }}>
                  <MenuItem value="" sx={{ fontSize: 12, color: T.textSec }}>All Departments</MenuItem>
                  {departments.map((d) => <MenuItem key={d.id} value={d.id} sx={{ fontSize: 12 }}>{d.name}</MenuItem>)}
                </Select>

                {/* Designation */}
                <Select size="small" displayEmpty value={designationFilter}
                  onChange={(e) => setDesignationFilter(e.target.value)}
                  renderValue={(v) => v ? (designations.find((d) => d.id === v)?.name || v) : <Typography sx={{ fontSize: 12, color: T.textSec }}>Designation</Typography>}
                  sx={{ fontSize: 12, height: 34, minWidth: 140, borderRadius: 2, bgcolor: T.surface, '& .MuiOutlinedInput-notchedOutline': { borderColor: designationFilter ? T.primary : T.border } }}>
                  <MenuItem value="" sx={{ fontSize: 12, color: T.textSec }}>All Designations</MenuItem>
                  {designations.map((d) => <MenuItem key={d.id} value={d.id} sx={{ fontSize: 12 }}>{d.name}</MenuItem>)}
                </Select>

                {/* Status */}
                <Select size="small" displayEmpty value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value)}
                  renderValue={(v) => v || <Typography sx={{ fontSize: 12, color: T.textSec }}>Status</Typography>}
                  sx={{ fontSize: 12, height: 34, minWidth: 120, borderRadius: 2, bgcolor: T.surface, '& .MuiOutlinedInput-notchedOutline': { borderColor: statusFilter ? T.primary : T.border } }}>
                  <MenuItem value="" sx={{ fontSize: 12, color: T.textSec }}>All Status</MenuItem>
                  <MenuItem value="ACTIVE" sx={{ fontSize: 12 }}>ACTIVE</MenuItem>
                  <MenuItem value="INACTIVE" sx={{ fontSize: 12 }}>INACTIVE</MenuItem>
                  <MenuItem value="PENDINGACTIVATION" sx={{ fontSize: 12 }}>PENDINGACTIVATION</MenuItem>
                </Select>

                <Box sx={{ width: 1, height: 24, bgcolor: T.border, mx: 0.5 }} />

                {/* active filter chip */}
                {(userSearch || deptFilter || designationFilter || statusFilter) && (
                  <Fade in>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                      <Chip size="small"
                        label={`${[userSearch, deptFilter, designationFilter, statusFilter].filter(Boolean).length} filter${[userSearch, deptFilter, designationFilter, statusFilter].filter(Boolean).length > 1 ? 's' : ''} active`}
                        sx={{ height: 24, fontSize: 11, fontWeight: 700, bgcolor: `${T.primary}12`, color: T.primary, borderRadius: 10 }}
                      />
                      <Button size="small" variant="outlined"
                        startIcon={<CloseIcon sx={{ fontSize: 13 }} />}
                        onClick={() => { setUserSearch(''); setDeptFilter(''); setDesignationFilter(''); setStatusFilter(''); }}
                        sx={{ height: 28, fontSize: 11, borderRadius: 2, color: T.error, borderColor: `${T.error}50`, px: 1.5, minWidth: 0, '&:hover': { borderColor: T.error, bgcolor: `${T.error}08` } }}>
                        Clear
                      </Button>
                    </Box>
                  </Fade>
                )}

                <Box sx={{ flex: 1 }} />

                {/* bulk action button */}
                {someChecked && (
                  <Fade in>
                    <Button size="small" variant="contained"
                      startIcon={tab === 'members' ? <PersonRemoveIcon fontSize="small" /> : <PersonAddIcon fontSize="small" />}
                      onClick={() => {
                        const currentSelection = displayUsers.filter((u) => checkedIds.has(u.id));
                        setBulkSelection(currentSelection);
                        if (tab === 'members') setBulkRevokeOpen(true); else setBulkOpen(true);
                      }}
                      sx={{
                        background: tab === 'members' ? T.error : T.grad,
                        borderRadius: 2, fontWeight: 700, fontSize: 12, height: 32,
                        boxShadow: 'none', whiteSpace: 'nowrap',
                      }}>
                      {tab === 'members' ? `Revoke from ${checkedIds.size}` : `Assign ${checkedIds.size}`}
                    </Button>
                  </Fade>
                )}
              </Box>

              {usersLoading && <LinearProgress sx={{ height: 2 }} />}

              <TableHeader allChecked={allChecked} someChecked={someChecked} onCheckAll={toggleAll} tab={tab} />

              {/* user rows */}
              <Box sx={{ flex: 1, overflowY: 'auto' }}>
                {usersLoading && displayUsers.length === 0 ? (
                  Array.from({ length: 5 }).map((_, i) => (
                    <Box key={i} sx={{ display: 'grid', gridTemplateColumns: '40px 1fr 140px 140px 200px 110px 48px', gap: 1, px: 2, py: 1.2, borderBottom: `1px solid ${T.border}` }}>
                      <Skeleton variant="rectangular" width={20} height={20} />
                      <Box sx={{ display: 'flex', gap: 1 }}>
                        <Skeleton variant="circular" width={32} height={32} />
                        <Box sx={{ flex: 1 }}><Skeleton width="60%" height={14} /><Skeleton width="40%" height={12} /></Box>
                      </Box>
                      <Skeleton width="70%" height={14} />
                      <Skeleton width="60%" height={14} />
                      <Skeleton width="80%" height={14} />
                      <Skeleton width={60} height={18} />
                      <Skeleton variant="circular" width={28} height={28} />
                    </Box>
                  ))
                ) : displayUsers.length === 0 ? (
                  <EmptyState
                    icon={tab === 'members' ? <GroupIcon sx={{ color: T.secondary, fontSize: 28 }} /> : <PersonAddIcon sx={{ color: T.secondary, fontSize: 28 }} />}
                    title={tab === 'members' ? 'No members yet' : 'No available employees'}
                    subtitle={tab === 'members' ? 'Switch to "Available Employees" to assign this role' : 'All employees already have a role assigned'}
                  />
                ) : (
                  displayUsers.map((user) => (
                    <UserRow
                      key={user.id}
                      user={user}
                      checked={checkedIds.has(user.id)}
                      onCheck={() => toggleCheck(user.id)}
                      actionDisabled={assigning}
                      actionTooltip={tab === 'members' ? 'Revoke role' : 'Assign role'}
                      actionColor={tab === 'members' ? T.error : T.primary}
                      actionIcon={tab === 'members' ? <PersonRemoveIcon sx={{ fontSize: 18 }} /> : <PersonAddIcon sx={{ fontSize: 18 }} />}
                      onAction={tab === 'members' ? handleRevoke : handleAssign}
                      onRowClick={handleEmployeeRowClick}
                      isMembersTab={tab === 'members'}
                    />
                  ))
                )}
              </Box>

              <Pager
                page={page} totalPages={totalPages} totalItems={total} pageSize={pageSize}
                onPage={setPage} onPageSize={(v) => { setPageSize(v); setPage(0); }}
              />
            </>
          )}
        </Paper>
      </Box>

      {/* ── floating guide button ── */}
      <UserGuide />

      {/* ── Dialogs ── */}
      {/* Edit role (no Create role dialog per request) */}
      <RoleDialog open={!!editTarget} onClose={() => setEditTarget(null)} onSave={handleEdit} existing={editTarget} />

      <ConfirmDialog
        open={!!deleteTarget} danger title="Delete Role"
        body={`Permanently delete "${deleteTarget?.name}"? This cannot be undone. Members will lose this role assignment.`}
        confirmLabel="Delete" onConfirm={handleDelete} onClose={() => setDeleteTarget(null)}
      />

      <BulkAssignDialog
        open={bulkOpen}
        onClose={() => { setBulkOpen(false); setBulkSelection([]); }}
        selectedUsers={bulkSelection} roleName={selected?.name || ''}
        onConfirm={handleBulkAssign} loading={bulkBusy}
      />

      <ConfirmDialog
        open={bulkRevokeOpen} danger
        title={`Revoke "${selected?.name}" from ${bulkSelection.length} employees?`}
        body="This will remove the role from all selected employees. They will have no role until reassigned."
        confirmLabel={`Revoke from ${bulkSelection.length}`}
        onConfirm={handleBulkRevoke}
        onClose={() => { setBulkRevokeOpen(false); setBulkSelection([]); }}
      />

      {/* NEW: Employee Details Modal */}
      <EmployeeDetailsModal
        open={employeeDetailsOpen}
        onClose={handleCloseEmployeeDetails}
        employee={selectedEmployee}
        roleId={selected?.id}
        roleName={selected?.name}
        onRevoke={handleRevokeFromModal}
        onAssign={handleAssign}
        revoking={assigning}
        assigning={assigning}
        isMembersTab={tab === 'members'}
      />

      {/* ── Snackbar ── */}
      <Snackbar open={snack.open} autoHideDuration={4000}
        onClose={() => setSnack((s) => ({ ...s, open: false }))}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}>
        <Alert severity={snack.sev} variant="filled"
          onClose={() => setSnack((s) => ({ ...s, open: false }))}
          sx={{ borderRadius: 2.5, fontWeight: 600 }}>
          {snack.msg}
        </Alert>
      </Snackbar>
    </Box>
  );
}
