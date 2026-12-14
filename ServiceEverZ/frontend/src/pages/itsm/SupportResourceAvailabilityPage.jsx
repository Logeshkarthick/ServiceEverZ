// FILE: src/pages/itsm/SupportResourceAvailabilityPage.jsx
//
// User Story: Support Resource Availability Management
// Role: ITSM Manager
// Lets the manager view all support resources and mark them
// On Leave / Available so tickets are not auto-assigned to unavailable resources.

import { useEffect, useState, useCallback, useMemo } from 'react';
import {
  Box, Typography, Paper, Stack, Button, CircularProgress, Alert,
  Chip, TextField, InputAdornment, TableContainer, Table, TableHead,
  TableBody, TableRow, TableCell, Avatar, Tooltip, Snackbar, MenuItem,
} from '@mui/material';
import RefreshIcon from '@mui/icons-material/Refresh';
import SearchIcon from '@mui/icons-material/Search';
import EventBusyIcon from '@mui/icons-material/EventBusy';
import CheckCircleIcon from '@mui/icons-material/CheckCircle';
import GroupsIcon from '@mui/icons-material/Groups';

import { tokenUtils } from '../../utils/tokenUtils';
import {
  getSupportResources,
  markResourceOnLeave,
  markResourceAvailable,
} from '../../api/SupportResourceApi';

const BRAND = '#27235C';
const ACCENT = '#97247E';
const BG_PAGE = '#F4F5F9';

const STATUS_META = {
  AVAILABLE: { label: 'Available', bg: '#EDFAF2', color: '#166534' },
  ON_LEAVE: { label: 'On Leave', bg: '#FEE2E2', color: '#991B1B' },
};

function StatusChip({ status }) {
  const meta = STATUS_META[status] || STATUS_META.AVAILABLE;
  return (
    <Chip
      label={meta.label}
      size="small"
      sx={{ fontSize: '0.72rem', fontWeight: 700, height: 22, bgcolor: meta.bg, color: meta.color, borderRadius: '6px' }}
    />
  );
}

function initials(name = '') {
  return name.split(' ').filter(Boolean).slice(0, 2).map((p) => p[0]?.toUpperCase()).join('') || '?';
}

export default function SupportResourceAvailabilityPage() {
  const [resources, setResources] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [teamFilter, setTeamFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [actionLoadingId, setActionLoadingId] = useState(null);
  const [snack, setSnack] = useState({ open: false, msg: '', severity: 'success' });

  const currentUser = tokenUtils.getUser?.() || {};

  const loadResources = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const res = await getSupportResources();
      const list = res?.data?.data ?? res?.data ?? [];
      setResources(Array.isArray(list) ? list : []);
    } catch (e) {
      setError('Failed to load support resources. Please try again.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadResources();
  }, [loadResources]);

  const teams = useMemo(() => {
    const set = new Set(resources.map((r) => r.team).filter(Boolean));
    return ['ALL', ...Array.from(set)];
  }, [resources]);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return resources.filter((r) => {
      const matchesSearch =
        !q ||
        r.resourceName?.toLowerCase().includes(q) ||
        r.employeeId?.toLowerCase().includes(q) ||
        r.team?.toLowerCase().includes(q);
      const matchesTeam = teamFilter === 'ALL' || r.team === teamFilter;
      const matchesStatus = statusFilter === 'ALL' || r.status === statusFilter;
      return matchesSearch && matchesTeam && matchesStatus;
    });
  }, [resources, search, teamFilter, statusFilter]);

  const handleToggleStatus = async (resource) => {
    const goingOnLeave = resource.status === 'AVAILABLE';
    setActionLoadingId(resource.resourceId);
    try {
      const action = goingOnLeave ? markResourceOnLeave : markResourceAvailable;
      const res = await action(resource.resourceId, currentUser?.userId, currentUser?.name || currentUser?.email);
      const updated = res?.data?.data ?? res?.data;

      // AC-5: status change reflected immediately
      setResources((prev) =>
        prev.map((r) => (r.resourceId === resource.resourceId ? { ...r, ...updated } : r))
      );

      setSnack({
        open: true,
        severity: 'success',
        msg: goingOnLeave
          ? `${resource.resourceName} marked as On Leave`
          : `${resource.resourceName} marked as Available`,
      });
    } catch (e) {
      setSnack({ open: true, severity: 'error', msg: 'Failed to update status. Please try again.' });
    } finally {
      setActionLoadingId(null);
    }
  };

  const availableCount = resources.filter((r) => r.status === 'AVAILABLE').length;
  const onLeaveCount = resources.filter((r) => r.status === 'ON_LEAVE').length;

  return (
    <Box sx={{ bgcolor: BG_PAGE, minHeight: '100vh', p: { xs: 2, md: 3 } }}>
      <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ mb: 2 }}>
        <Box>
          <Typography sx={{ fontWeight: 800, fontSize: '1.4rem', color: BRAND }}>
            Support Resource Availability
          </Typography>
          <Typography sx={{ fontSize: '0.85rem', color: '#6B7280' }}>
            Manage which support resources are eligible for ticket auto-assignment.
          </Typography>
        </Box>
        <Button
          variant="outlined"
          startIcon={<RefreshIcon />}
          onClick={loadResources}
          sx={{ borderColor: BRAND, color: BRAND, textTransform: 'none', fontWeight: 600 }}
        >
          Refresh
        </Button>
      </Stack>

      {/* Summary cards */}
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ mb: 2.5 }}>
        <Paper elevation={0} sx={{ flex: 1, p: 2, borderRadius: '12px', border: '1px solid #E5E7EB', display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <GroupsIcon sx={{ color: BRAND }} />
          <Box>
            <Typography sx={{ fontSize: '1.3rem', fontWeight: 800, color: BRAND }}>{resources.length}</Typography>
            <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>Total resources</Typography>
          </Box>
        </Paper>
        <Paper elevation={0} sx={{ flex: 1, p: 2, borderRadius: '12px', border: '1px solid #E5E7EB', display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <CheckCircleIcon sx={{ color: '#166534' }} />
          <Box>
            <Typography sx={{ fontSize: '1.3rem', fontWeight: 800, color: '#166534' }}>{availableCount}</Typography>
            <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>Available</Typography>
          </Box>
        </Paper>
        <Paper elevation={0} sx={{ flex: 1, p: 2, borderRadius: '12px', border: '1px solid #E5E7EB', display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <EventBusyIcon sx={{ color: '#991B1B' }} />
          <Box>
            <Typography sx={{ fontSize: '1.3rem', fontWeight: 800, color: '#991B1B' }}>{onLeaveCount}</Typography>
            <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>On leave</Typography>
          </Box>
        </Paper>
      </Stack>

      {/* Filters */}
      <Paper elevation={0} sx={{ p: 2, mb: 2, borderRadius: '12px', border: '1px solid #E5E7EB' }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
          <TextField
            size="small"
            placeholder="Search by name, employee ID, or team"
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            sx={{ flex: 1 }}
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <SearchIcon fontSize="small" sx={{ color: '#9CA3AF' }} />
                </InputAdornment>
              ),
            }}
          />
          <TextField
            size="small"
            select
            label="Team"
            value={teamFilter}
            onChange={(e) => setTeamFilter(e.target.value)}
            sx={{ minWidth: 160 }}
          >
            {teams.map((t) => (
              <MenuItem key={t} value={t}>{t === 'ALL' ? 'All teams' : t}</MenuItem>
            ))}
          </TextField>
          <TextField
            size="small"
            select
            label="Status"
            value={statusFilter}
            onChange={(e) => setStatusFilter(e.target.value)}
            sx={{ minWidth: 160 }}
          >
            <MenuItem value="ALL">All statuses</MenuItem>
            <MenuItem value="AVAILABLE">Available</MenuItem>
            <MenuItem value="ON_LEAVE">On Leave</MenuItem>
          </TextField>
        </Stack>
      </Paper>

      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

      <Paper elevation={0} sx={{ borderRadius: '12px', border: '1px solid #E5E7EB', overflow: 'hidden' }}>
        {loading ? (
          <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}>
            <CircularProgress size={28} sx={{ color: BRAND }} />
          </Box>
        ) : filtered.length === 0 ? (
          <Box sx={{ textAlign: 'center', py: 6, color: '#9CA3AF' }}>
            <GroupsIcon sx={{ fontSize: 36, opacity: 0.3, mb: 1 }} />
            <Typography sx={{ fontSize: '0.85rem', fontWeight: 500 }}>No support resources found</Typography>
          </Box>
        ) : (
          <TableContainer>
            <Table size="small">
              <TableHead>
                <TableRow sx={{ bgcolor: '#FAFAFB' }}>
                  <TableCell sx={{ fontWeight: 700, fontSize: '0.78rem', color: '#6B7280' }}>Resource Name</TableCell>
                  <TableCell sx={{ fontWeight: 700, fontSize: '0.78rem', color: '#6B7280' }}>Employee ID</TableCell>
                  <TableCell sx={{ fontWeight: 700, fontSize: '0.78rem', color: '#6B7280' }}>Team/Group</TableCell>
                  <TableCell sx={{ fontWeight: 700, fontSize: '0.78rem', color: '#6B7280' }}>Current Status</TableCell>
                  <TableCell align="right" sx={{ fontWeight: 700, fontSize: '0.78rem', color: '#6B7280' }}>Action</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {filtered.map((r) => {
                  const isOnLeave = r.status === 'ON_LEAVE';
                  const isLoadingRow = actionLoadingId === r.resourceId;
                  return (
                    <TableRow key={r.resourceId} hover>
                      <TableCell>
                        <Stack direction="row" alignItems="center" spacing={1.2}>
                          <Avatar sx={{ width: 30, height: 30, fontSize: '0.78rem', bgcolor: ACCENT }}>
                            {initials(r.resourceName)}
                          </Avatar>
                          <Typography sx={{ fontSize: '0.85rem', fontWeight: 600, color: BRAND }}>
                            {r.resourceName}
                          </Typography>
                        </Stack>
                      </TableCell>
                      <TableCell sx={{ fontSize: '0.82rem' }}>{r.employeeId}</TableCell>
                      <TableCell sx={{ fontSize: '0.82rem' }}>{r.team || '—'}</TableCell>
                      <TableCell><StatusChip status={r.status} /></TableCell>
                      <TableCell align="right">
                        <Tooltip title={isOnLeave ? 'Mark this resource as Available' : 'Mark this resource as On Leave'}>
                          <span>
                            <Button
                              size="small"
                              variant={isOnLeave ? 'contained' : 'outlined'}
                              disabled={isLoadingRow}
                              onClick={() => handleToggleStatus(r)}
                              sx={{
                                textTransform: 'none',
                                fontWeight: 600,
                                fontSize: '0.75rem',
                                borderRadius: '8px',
                                ...(isOnLeave
                                  ? { bgcolor: '#166534', '&:hover': { bgcolor: '#14532D' } }
                                  : { borderColor: '#991B1B', color: '#991B1B', '&:hover': { borderColor: '#7F1D1D', bgcolor: '#FEF2F2' } }),
                              }}
                            >
                              {isLoadingRow ? (
                                <CircularProgress size={14} sx={{ color: 'inherit' }} />
                              ) : isOnLeave ? (
                                'Mark Available'
                              ) : (
                                'Mark On Leave'
                              )}
                            </Button>
                          </span>
                        </Tooltip>
                      </TableCell>
                    </TableRow>
                  );
                })}
              </TableBody>
            </Table>
          </TableContainer>
        )}
      </Paper>

      <Snackbar
        open={snack.open}
        autoHideDuration={3500}
        onClose={() => setSnack((s) => ({ ...s, open: false }))}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
      >
        <Alert
          onClose={() => setSnack((s) => ({ ...s, open: false }))}
          severity={snack.severity}
          variant="filled"
          sx={{ borderRadius: '10px' }}
        >
          {snack.msg}
        </Alert>
      </Snackbar>
    </Box>
  );
}
