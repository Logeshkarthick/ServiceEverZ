import React, { useState, useEffect, useCallback } from 'react';
import {
  Box, Typography, Stack, Button, IconButton, Tooltip, Paper, Chip,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow,
  CircularProgress, Tabs, Tab, TextField, Dialog, DialogTitle,
  DialogContent, DialogActions, Divider, Drawer, FormControl, InputLabel, Select, MenuItem, InputAdornment,
} from '@mui/material';
import RefreshIcon from '@mui/icons-material/Refresh';
import SearchIcon from '@mui/icons-material/Search';
import AddIcon from '@mui/icons-material/Add';
import DeleteIcon from '@mui/icons-material/Delete';
import AcUnitIcon from '@mui/icons-material/AcUnit';
import FactCheckIcon from '@mui/icons-material/FactCheck';
import {
  getAllChangePlans, getChangePlanById,
  getAllFreezeWindows, createFreezeWindow, deleteFreezeWindow, getActiveFreezeWindows,
} from '../../api/changeApi';
import { ChangeStatusChip, PriorityChip, ChangeTypeChip } from '../../components/change/ChangeStatusChip';
import ChangeDetailPanel from '../../components/change/ChangeDetailPanel';
import { useAuth } from '../../context/AuthContext';
import toast from '../../utils/toast';
import CustomPagination from '../../components/common/CustomPagination';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import { FREEZE_WINDOW_REASONS } from '../../constants/freezeReasons';
import useUserNames from '../../components/hooks/useUserNames';

// Always 12-hour (AM/PM) clock, in IST
const fmt = (dt) => dt ? new Date(dt).toLocaleString('en-IN', { timeZone: 'Asia/Kolkata', hour12: true }) : '—';
const fmtShort = (dt) => dt ? new Date(dt).toLocaleDateString() : '—';

const isActiveWindow = (fw) => {
  const now = new Date();
  return new Date(fw.freezeStart) <= now && new Date(fw.freezeEnd) >= now;
};

const PRIORITIES = ['All', 'LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
const TYPES      = ['All', 'STANDARD', 'NORMAL', 'EMERGENCY'];
const FREEZE_STATUSES = ['All', 'Active', 'Upcoming', 'Expired'];
const freezeStatusOf = (fw) => {
  if (isActiveWindow(fw)) return 'Active';
  return new Date(fw.freezeStart) > new Date() ? 'Upcoming' : 'Expired';
};

const EMPTY_FORM = { reason: '', customReason: '', freezeStart: '', freezeEnd: '' };

// Current local date/time in the format <input type="datetime-local"> expects (YYYY-MM-DDTHH:mm)
const todayLocalDate = () => nowLocalInput().slice(0, 10);
const nowLocalInput = () => {
  const d = new Date();
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 16);
};

const fieldSx = {
  '& .MuiOutlinedInput-root': {
    borderRadius: '10px', backgroundColor: '#FAFAFA',
    '&:hover fieldset': { borderColor: '#27235C' },
    '&.Mui-focused fieldset': { borderColor: '#27235C', borderWidth: '1.5px' },
  },
  '& .MuiInputLabel-root.Mui-focused': { color: '#27235C' },
};

// ─── Date + 12-hour time picker ───────────────────────────────────────────────
// Value in/out is "YYYY-MM-DDTHH:mm" (24-hour, same as <input type="datetime-local">),
// but the user picks the time with Hour (1-12) / Minute / AM-PM so it is always 12-hour.
const HOURS_12 = Array.from({ length: 12 }, (_, i) => String(i + 1));
const MINUTES  = Array.from({ length: 60 }, (_, i) => String(i).padStart(2, '0'));

function DateTime12Field({ label, value, onChange, error, helperText, minDate, required }) {
  const parse = (v) => {
    if (!v) return { d: '', h: '', m: '', ap: '' };
    const [d, t = ''] = v.split('T');
    if (!t) return { d, h: '', m: '', ap: '' };
    const h24 = parseInt(t.slice(0, 2), 10);
    return { d, h: String(h24 % 12 === 0 ? 12 : h24 % 12), m: t.slice(3, 5), ap: h24 >= 12 ? 'PM' : 'AM' };
  };
  const [parts, setParts] = useState(parse(value));
  useEffect(() => { if (!value) setParts(parse('')); else setParts(parse(value)); }, [value]);

  const update = (patch) => {
    const next = { ...parts, ...patch };
    setParts(next);
    if (next.d && next.h && next.m && next.ap) {
      let h = parseInt(next.h, 10) % 12;
      if (next.ap === 'PM') h += 12;
      onChange(`${next.d}T${String(h).padStart(2, '0')}:${next.m}`);
    } else {
      onChange('');
    }
  };

  return (
    <Box>
      <Typography variant="caption" sx={{ color: error ? '#D32F2F' : '#6B7280', fontWeight: 600, display: 'block', mb: 0.5 }}>
        {label}{required ? ' *' : ''}
      </Typography>
      <Stack direction="row" spacing={1}>
        <TextField
          size="small" type="date" value={parts.d} error={!!error}
          onChange={(e) => update({ d: e.target.value })}
          inputProps={{ min: minDate }} sx={{ ...fieldSx, flex: 1.6 }}
        />
        <FormControl size="small" error={!!error} sx={{ ...fieldSx, flex: 0.8, minWidth: 64 }}>
          <Select displayEmpty value={parts.h} onChange={(e) => update({ h: e.target.value })}
                  renderValue={(v) => v || 'Hr'} MenuProps={{ PaperProps: { sx: { maxHeight: 240 } } }}>
            {HOURS_12.map((h) => <MenuItem key={h} value={h}>{h}</MenuItem>)}
          </Select>
        </FormControl>
        <FormControl size="small" error={!!error} sx={{ ...fieldSx, flex: 0.8, minWidth: 64 }}>
          <Select displayEmpty value={parts.m} onChange={(e) => update({ m: e.target.value })}
                  renderValue={(v) => v || 'Min'} MenuProps={{ PaperProps: { sx: { maxHeight: 240 } } }}>
            {MINUTES.map((m) => <MenuItem key={m} value={m}>{m}</MenuItem>)}
          </Select>
        </FormControl>
        <FormControl size="small" error={!!error} sx={{ ...fieldSx, flex: 0.8, minWidth: 72 }}>
          <Select displayEmpty value={parts.ap} onChange={(e) => update({ ap: e.target.value })}
                  renderValue={(v) => v || 'AM/PM'}>
            <MenuItem value="AM">AM</MenuItem>
            <MenuItem value="PM">PM</MenuItem>
          </Select>
        </FormControl>
      </Stack>
      {helperText && (
        <Typography variant="caption" sx={{ color: '#D32F2F', ml: '14px', mt: '3px', display: 'block' }}>{helperText}</Typography>
      )}
    </Box>
  );
}

function FreezeStatusChip({ fw }) {
  const active_ = isActiveWindow(fw);
  const upcoming = new Date(fw.freezeStart) > new Date();
  const label = active_ ? 'Active' : upcoming ? 'Upcoming' : 'Expired';
  const bg = active_ ? '#DBEAFE' : upcoming ? '#FEF3C7' : '#F3F4F6';
  const color = active_ ? '#1E40AF' : upcoming ? '#92400E' : '#6B7280';
  return <Chip label={label} size="small" sx={{ backgroundColor: bg, color, fontWeight: 600, fontSize: '0.7rem', height: 22 }} />;
}

function NotifChip({ sent }) {
  return (
    <Chip
      label={sent ? 'Sent' : 'Pending'} size="small"
      sx={{ backgroundColor: sent ? '#D1FAE5' : '#FEE2E2', color: sent ? '#065F46' : '#991B1B', fontWeight: 600, fontSize: '0.7rem', height: 22 }}
    />
  );
}

// ─── Approvals Section ────────────────────────────────────────────────────────
function ApprovalsSection({ user }) {
  const [subTab, setSubTab] = useState(0);
  const [all, setAll] = useState([]);
  const [loading, setLoading] = useState(false);
  const [selected, setSelected] = useState(null);
  const [detail, setDetail] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [search, setSearch] = useState('');
  const [priority, setPriority] = useState('All');
  const [typeFilter, setTypeFilter] = useState('All');

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await getAllChangePlans();
      setAll(res.data?.data ?? []);
    } catch {
      toast.error('Failed to load change plans');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const pending = all.filter((c) => c.status === 'PENDING_APPROVAL');
  const baseRows = subTab === 0 ? pending : all;
  const rows = baseRows.filter((c) => {
    if (priority !== 'All' && c.priority !== priority) return false;
    if (typeFilter !== 'All' && c.changeType !== typeFilter) return false;
    if (search.trim()) {
      const q = search.toLowerCase();
      return (
        c.title?.toLowerCase().includes(q) ||
        c.changeNumber?.toLowerCase().includes(q) ||
        c.createdBySpName?.toLowerCase().includes(q)
      );
    }
    return true;
  });
  const hasFilters = !!search.trim() || priority !== 'All' || typeFilter !== 'All';

  const openDrawer = async (row) => {
    setSelected(row);
    setDrawerOpen(true);
    setDetailLoading(true);
    try {
      const res = await getChangePlanById(row.id);
      setDetail(res.data?.data ?? row);
    } catch {
      setDetail(row);
    } finally {
      setDetailLoading(false);
    }
  };

  const closeDrawer = () => {
    setDrawerOpen(false);
    setTimeout(() => { setSelected(null); setDetail(null); }, 300);
  };

  const handleRefresh = () => { load(); if (selected) openDrawer(selected); };

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', flex: 1, overflow: 'hidden' }}>
      <Box sx={{ flexShrink: 0 }}>
        <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 1 }}>
          <Tabs
            value={subTab}
            onChange={(_, v) => { setSubTab(v); setPage(0); }}
            sx={{ borderBottom: '2px solid #E5E7EB', minHeight: 38 }}
            TabIndicatorProps={{ style: { backgroundColor: '#27235C' } }}
          >
            <Tab label={`Pending (${pending.length})`} sx={{ minHeight: 38, fontSize: '0.8rem', fontWeight: 600 }} />
            <Tab label={`All Changes (${all.length})`} sx={{ minHeight: 38, fontSize: '0.8rem', fontWeight: 600 }} />
          </Tabs>
          <Tooltip title="Refresh">
            <IconButton onClick={handleRefresh} size="small" sx={{ width: 36, height: 36 }}>
              <RefreshIcon fontSize="small" />
            </IconButton>
          </Tooltip>
        </Stack>
      </Box>

      {/* Search + filters (same as the support change plan page) */}
      <Stack direction="row" spacing={1.5} sx={{ mb: 2, mt: 1, flexShrink: 0, flexWrap: 'wrap' }} alignItems="center">
        <TextField
          size="small"
          placeholder="Search by title, number, SP…"
          value={search}
          onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          InputProps={{ startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" sx={{ color: '#9CA3AF' }} /></InputAdornment> }}
          sx={{ flex: '1 1 200px', maxWidth: 340 }}
        />
        <FormControl size="small" sx={{ minWidth: 130 }}>
          <InputLabel>Priority</InputLabel>
          <Select label="Priority" value={priority} onChange={(e) => { setPriority(e.target.value); setPage(0); }}>
            {PRIORITIES.map((p) => <MenuItem key={p} value={p}>{p === 'All' ? 'All Priorities' : p.charAt(0) + p.slice(1).toLowerCase()}</MenuItem>)}
          </Select>
        </FormControl>
        <FormControl size="small" sx={{ minWidth: 130 }}>
          <InputLabel>Type</InputLabel>
          <Select label="Type" value={typeFilter} onChange={(e) => { setTypeFilter(e.target.value); setPage(0); }}>
            {TYPES.map((t) => <MenuItem key={t} value={t}>{t === 'All' ? 'All Types' : t.charAt(0) + t.slice(1).toLowerCase()}</MenuItem>)}
          </Select>
        </FormControl>
        <Typography variant="caption" sx={{ color: '#9CA3AF', ml: 'auto !important' }}>
          {rows.length} plan{rows.length !== 1 ? 's' : ''}
        </Typography>
      </Stack>

      <Box sx={{ flex: 1, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
        {loading ? (
          <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}><CircularProgress size={36} /></Box>
        ) : rows.length === 0 ? (
          <Box sx={{ textAlign: 'center', py: 8 }}>
            <Typography variant="body2" sx={{ color: '#9CA3AF' }}>
              {hasFilters ? 'No change plans match your search or filters' : subTab === 0 ? 'No pending approvals' : 'No change plans found'}
            </Typography>
          </Box>
        ) : (
          <Paper elevation={0} sx={{ border: '1px solid #E5E7EB', borderRadius: 2, display: 'flex', flexDirection: 'column', flex: 1, overflow: 'hidden' }}>
            <TableContainer sx={{ flex: 1, overflow: 'auto' }}>
              <Table stickyHeader size="small">
                <TableHead>
                  <TableRow>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Change #</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Title</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Status</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Priority</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Type</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Created By</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Submitted</TableCell>
                    <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Planned Start</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.slice(page * rowsPerPage, page * rowsPerPage + rowsPerPage).map((c) => {
                    const isSelected = selected?.id === c.id;
                    return (
                      <TableRow
                        key={c.id} hover selected={isSelected} onClick={() => openDrawer(c)}
                        sx={{ cursor: 'pointer', backgroundColor: isSelected ? '#EEF2FF' : undefined, borderLeft: isSelected ? '3px solid #27235C' : '3px solid transparent', '&:hover': { backgroundColor: '#F5F5FF' } }}
                      >
                        <TableCell><Typography variant="caption" sx={{ fontFamily: 'monospace', fontWeight: 700, color: '#27235C' }}>{c.changeNumber}</Typography></TableCell>
                        <TableCell><Typography variant="body2" sx={{ fontWeight: 500, maxWidth: 200, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{c.title}</Typography></TableCell>
                        <TableCell><ChangeStatusChip status={c.status} /></TableCell>
                        <TableCell><PriorityChip priority={c.priority} /></TableCell>
                        <TableCell><ChangeTypeChip changeType={c.changeType} /></TableCell>
                        <TableCell><Typography variant="caption">{c.createdBySpName ?? '—'}</Typography></TableCell>
                        <TableCell><Typography variant="caption">{fmtShort(c.submittedAt)}</Typography></TableCell>
                        <TableCell><Typography variant="caption">{fmtShort(c.plannedStartTime)}</Typography></TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
            </TableContainer>
            <CustomPagination
              count={rows.length}
              page={page}
              onPageChange={newPage => setPage(newPage)}
              rowsPerPage={rowsPerPage}
              onRowsPerPageChange={(value) => { setRowsPerPage(value); setPage(0); }}
              rowsPerPageOptions={[5, 10, 25, 50]}
            />
          </Paper>
        )}
      </Box>

      {/* ── Change Detail Drawer ── */}
      <Drawer
        anchor="right"
        open={drawerOpen}
        onClose={closeDrawer}
        PaperProps={{ sx: { width: { xs: '100vw', sm: 460 }, backgroundColor: '#F7F8FC', boxShadow: '-4px 0 32px rgba(0,0,0,0.12)', top: '64px', height: 'calc(100% - 64px)' } }}
      >
        {detailLoading ? (
          <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', height: '100%' }}>
            <CircularProgress size={32} />
          </Box>
        ) : selected && (
          <ChangeDetailPanel
            change={detail ?? selected}
            onClose={closeDrawer}
            onRefresh={handleRefresh}
            currentUserId={user?.userId ?? user?.id ?? 1}
            isManager={true}
          />
        )}
      </Drawer>
    </Box>
  );
}

// ─── Freeze Windows Section ───────────────────────────────────────────────────
// open / setOpen are now controlled by the parent (ITSMManagerChangePage)
// refreshKey increments from parent to trigger a reload
function FreezeWindowsSection({ user, onFreezeWindowsChange, open, setOpen, refreshKey }) {
  const [windows, setWindows] = useState([]);
  const [active, setActive] = useState([]);
  // Name fallback for the "Created By" column when the API sends no name
  const getUserName = useUserNames(windows.map((w) => w.createdByManagerId));
  const [loading, setLoading] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [errors, setErrors] = useState({});
  const [saving, setSaving] = useState(false);
  const [deleting, setDeleting] = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('All');

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [allRes, activeRes] = await Promise.all([getAllFreezeWindows(), getActiveFreezeWindows()]);
      const allData = allRes.data?.data ?? [];
      const activeData = activeRes.data?.data ?? [];
      setWindows(allData);
      setActive(activeData);
      onFreezeWindowsChange?.(activeData);
    } catch {
      toast.error('Failed to load freeze windows');
    } finally {
      setLoading(false);
    }
  }, [onFreezeWindowsChange]);

  // Reload whenever the parent increments refreshKey
  useEffect(() => { load(); }, [load, refreshKey]);

  const validate = () => {
    const e = {};
    if (!form.reason) e.reason = 'Reason is required';
    if (form.reason === 'OTHER' && !form.customReason.trim())
      e.customReason = 'Please specify a reason';
    if (!form.freezeStart) e.freezeStart = 'Freeze start is required';
    if (!form.freezeEnd) e.freezeEnd = 'Freeze end is required';
    if (form.freezeStart && form.freezeStart < nowLocalInput())
      e.freezeStart = 'Freeze start cannot be in the past';
    if (form.freezeEnd && form.freezeEnd < nowLocalInput())
      e.freezeEnd = 'Freeze end cannot be in the past';
    else if (form.freezeStart && form.freezeEnd && form.freezeEnd <= form.freezeStart)
      e.freezeEnd = 'End must be after start';
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const handleCreate = async () => {
    if (!validate()) return;
    setSaving(true);
    try {
      await createFreezeWindow({
        reasonCode: form.reason,
        reasonDetail: form.reason === 'OTHER' ? form.customReason.trim() : null,
        freezeStart: form.freezeStart + ':00',
        freezeEnd: form.freezeEnd + ':00',
        createdByManagerId: user?.userId ?? user?.id ?? 1,
      });
      toast.success('Freeze window created and all users notified');
      setOpen(false);
      setForm(EMPTY_FORM);
      load();
    } catch (e) {
      toast.error(e?.response?.data?.message || 'Failed to create freeze window');
    } finally {
      setSaving(false);
    }
  };

  const handleCloseDialog = () => {
    setOpen(false);
    setForm(EMPTY_FORM);
    setErrors({});
  };

  // Delete icon only opens the confirmation modal; the API call runs on confirm
  const handleDelete = (fw) => setDeleteTarget(fw);

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    const id = deleteTarget.id;
    setDeleting(id);
    try {
      await deleteFreezeWindow(id);
      toast.success('Freeze window deleted');
      setDeleteTarget(null);
      load();
    } catch {
      toast.error('Failed to delete freeze window');
      setDeleteTarget(null);
    } finally {
      setDeleting(null);
    }
  };

  const filteredWindows = windows.filter((fw) => {
    if (statusFilter !== 'All' && freezeStatusOf(fw) !== statusFilter) return false;
    if (search.trim()) {
      const q = search.toLowerCase();
      return (
        fw.reasonLabel?.toLowerCase().includes(q) ||
        fw.reasonDetail?.toLowerCase().includes(q) ||
        (fw.createdByManagerName || getUserName(fw.createdByManagerId, 'Manager')).toLowerCase().includes(q)
      );
    }
    return true;
  });

  return (
    <Box sx={{ flex: 1, overflow: 'auto' }}>
      {/* Search + filter */}
      <Stack direction="row" spacing={1.5} sx={{ mb: 2, mt: 1, flexWrap: 'wrap' }} alignItems="center">
        <TextField
          size="small"
          placeholder="Search by reason or created by…"
          value={search}
          onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          InputProps={{ startAdornment: <InputAdornment position="start"><SearchIcon fontSize="small" sx={{ color: '#9CA3AF' }} /></InputAdornment> }}
          sx={{ flex: '1 1 200px', maxWidth: 340 }}
        />
        <FormControl size="small" sx={{ minWidth: 130 }}>
          <InputLabel>Status</InputLabel>
          <Select label="Status" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0); }}>
            {FREEZE_STATUSES.map((st) => <MenuItem key={st} value={st}>{st === 'All' ? 'All Statuses' : st}</MenuItem>)}
          </Select>
        </FormControl>
        <Typography variant="caption" sx={{ color: '#9CA3AF', ml: 'auto !important' }}>
          {filteredWindows.length} record{filteredWindows.length !== 1 ? 's' : ''}
        </Typography>
      </Stack>

      {/* Table */}
      {loading ? (
        <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}><CircularProgress size={36} /></Box>
      ) : filteredWindows.length === 0 ? (
        <Box sx={{ textAlign: 'center', py: 8 }}>
          <AcUnitIcon sx={{ fontSize: 48, color: '#E5E7EB', mb: 1 }} />
          <Typography variant="body2" sx={{ color: '#9CA3AF' }}>
            {windows.length > 0 ? 'No freeze windows match your search or filter' : 'No freeze windows defined'}
          </Typography>
        </Box>
      ) : (
        <Paper elevation={0} sx={{ border: '1px solid #E5E7EB', borderRadius: 2, display: 'flex', flexDirection: 'column' }}>
          <TableContainer>
            <Table size="small">
              <TableHead>
                <TableRow>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Status</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Reason</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Freeze Start</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Freeze End</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Created By</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Notified</TableCell>
                  <TableCell sx={{ fontWeight: 700, color: '#374151', fontSize: '0.75rem' }}>Created</TableCell>
                  <TableCell />
                </TableRow>
              </TableHead>
              <TableBody>
                {filteredWindows.slice(page * rowsPerPage, page * rowsPerPage + rowsPerPage).map((fw) => (
                  <TableRow key={fw.id} hover>
                    <TableCell><FreezeStatusChip fw={fw} /></TableCell>
                    <TableCell>
                      <Typography variant="body2" sx={{ maxWidth: 260, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        {fw.reasonLabel}{fw.reasonDetail ? ` — ${fw.reasonDetail}` : ''}
                      </Typography>
                    </TableCell>
                    <TableCell><Typography variant="caption">{fmt(fw.freezeStart)}</Typography></TableCell>
                    <TableCell><Typography variant="caption">{fmt(fw.freezeEnd)}</Typography></TableCell>
                    <TableCell><Typography variant="caption">{fw.createdByManagerName ?? getUserName(fw.createdByManagerId, 'Manager')}</Typography></TableCell>
                    <TableCell><NotifChip sent={fw.notificationSent} /></TableCell>
                    <TableCell><Typography variant="caption">{fmtShort(fw.createdAt)}</Typography></TableCell>
                    <TableCell>
                      <Tooltip title="Delete freeze window">
                        <IconButton size="small" color="error" disabled={deleting === fw.id} onClick={() => handleDelete(fw)}>
                          {deleting === fw.id ? <CircularProgress size={16} /> : <DeleteIcon fontSize="small" />}
                        </IconButton>
                      </Tooltip>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
          <CustomPagination
            count={filteredWindows.length}
            page={page}
            onPageChange={newPage => setPage(newPage)}
            rowsPerPage={rowsPerPage}
            onRowsPerPageChange={(value) => { setRowsPerPage(value); setPage(0); }}
            rowsPerPageOptions={[5, 10, 25, 50]}
          />
        </Paper>
      )}

      {/* ── Create Dialog ── controlled by parent via open/setOpen props */}
      <Dialog open={open} onClose={handleCloseDialog} maxWidth="sm" fullWidth>
        <DialogTitle sx={{ fontWeight: 700, color: '#27235C' }}>
          <Stack direction="row" alignItems="center" spacing={1}>
            <AcUnitIcon sx={{ color: '#27235C' }} />
            <span>New Freeze Window</span>
          </Stack>
        </DialogTitle>
        <Divider />
        <DialogContent sx={{ pt: 2.5 }}>
          <Stack spacing={2.5}>
            <FormControl fullWidth size="small" required error={!!errors.reason} sx={fieldSx}>
              <InputLabel id="itsm-freeze-reason-label">Reason</InputLabel>
              <Select
                labelId="itsm-freeze-reason-label"
                label="Reason"
                value={form.reason}
                onChange={(e) => setForm((f) => ({ ...f, reason: e.target.value, customReason: e.target.value === 'OTHER' ? f.customReason : '' }))}
              >
                {FREEZE_WINDOW_REASONS.map((opt) => (
                  <MenuItem key={opt.value} value={opt.value}>{opt.label}</MenuItem>
                ))}
              </Select>
              {errors.reason && (
                <Typography variant="caption" sx={{ color: '#D32F2F', ml: '14px', mt: '3px' }}>
                  {errors.reason}
                </Typography>
              )}
            </FormControl>
            {form.reason === 'OTHER' && (
              <TextField
                fullWidth size="small" label="Specify Reason" required multiline rows={2}
                value={form.customReason} onChange={(e) => setForm((f) => ({ ...f, customReason: e.target.value }))}
                error={!!errors.customReason} helperText={errors.customReason} sx={fieldSx}
              />
            )}
            <DateTime12Field
              label="Freeze Start" required
              value={form.freezeStart}
              onChange={(v) => setForm((f) => ({ ...f, freezeStart: v }))}
              error={!!errors.freezeStart} helperText={errors.freezeStart}
              minDate={todayLocalDate()}
            />
            <DateTime12Field
              label="Freeze End" required
              value={form.freezeEnd}
              onChange={(v) => setForm((f) => ({ ...f, freezeEnd: v }))}
              error={!!errors.freezeEnd} helperText={errors.freezeEnd}
              minDate={(form.freezeStart || todayLocalDate()).slice(0, 10)}
            />
            <Paper elevation={0} sx={{ p: 1.5, backgroundColor: '#FEF3C7', borderRadius: 2 }}>
              <Typography variant="caption" sx={{ color: '#92400E' }}>
                ⚠ Creating a freeze window will automatically notify all users via email.
              </Typography>
            </Paper>
          </Stack>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={handleCloseDialog} sx={{ color: '#6B7280' }}>Cancel</Button>
          <Button
            variant="contained" onClick={handleCreate} disabled={saving}
            sx={{ backgroundColor: '#27235C', '&:hover': { backgroundColor: '#1B193F' } }}
          >
            {saving ? <CircularProgress size={16} color="inherit" /> : 'Create Freeze Window'}
          </Button>
        </DialogActions>
      </Dialog>

      {/* ── Delete confirmation modal ── */}
      <ConfirmDialog
        open={Boolean(deleteTarget)}
        severity="error"
        title="Confirm Delete"
        message={deleteTarget
          ? `Are you sure you want to delete this freeze window (${deleteTarget.reasonLabel || 'Freeze window'}, ${fmt(deleteTarget.freezeStart)} → ${fmt(deleteTarget.freezeEnd)})? All users will be notified by email that it was cancelled.`
          : ''}
        confirmLabel="Confirm Delete"
        cancelLabel="Cancel"
        loading={Boolean(deleting)}
        onConfirm={confirmDelete}
        onCancel={() => { if (!deleting) setDeleteTarget(null); }}
      />
    </Box>
  );
}

// ─── Main Page ────────────────────────────────────────────────────────────────
export default function ITSMManagerChangePage() {
  const { user } = useAuth();
  const [mainTab, setMainTab] = useState(0);
  const [activeFreezeWindows, setActiveFreezeWindows] = useState([]);

  // Lifted state: controls the "New Freeze Window" dialog from the page header
  const [freezeOpen, setFreezeOpen] = useState(false);
  // Incrementing this tells FreezeWindowsSection to reload
  const [freezeRefreshKey, setFreezeRefreshKey] = useState(0);

  const loadActiveFreezeWindows = useCallback(async () => {
    try {
      const res = await getActiveFreezeWindows();
      setActiveFreezeWindows(res.data?.data ?? []);
    } catch {}
  }, []);

  useEffect(() => { loadActiveFreezeWindows(); }, [loadActiveFreezeWindows]);

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: 'calc(100vh - 64px)', overflow: 'hidden' }}>

      {/* ── Page Header ── */}
      <Box sx={{ p: 2, pb: 0, flexShrink: 0 }}>
        <Stack direction="row" justifyContent="space-between" alignItems="flex-start" sx={{ mb: 2 }}>
          <Box>
            <Typography variant="h5" sx={{ fontWeight: 700, color: '#27235C' }}>Change Management</Typography>
            <Typography variant="body2" sx={{ color: '#6B7280' }}>
              Review change plan approvals and manage deployment freeze windows
            </Typography>
          </Box>

          <Stack direction="row" alignItems="center" spacing={2}>
            {/* Active freeze window badges */}
            {activeFreezeWindows.length > 0 && (
              <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" justifyContent="flex-end" sx={{ maxWidth: 400 }}>
                {activeFreezeWindows.map((fw) => {
                  const reasonText = fw.reasonLabel ?? '';
                  return (
                  <Tooltip key={fw.id} title={`${reasonText} · ${fmt(fw.freezeStart)} → ${fmt(fw.freezeEnd)}`} placement="bottom-end">
                    <Chip
                      icon={<AcUnitIcon sx={{ fontSize: '14px !important' }} />}
                      label={`Freeze: ${reasonText.length > 28 ? reasonText.substring(0, 28) + '…' : reasonText}`}
                      size="small"
                      sx={{ backgroundColor: '#DBEAFE', color: '#1E40AF', fontWeight: 600, fontSize: '0.72rem', height: 26, border: '1px solid #93C5FD', '& .MuiChip-icon': { color: '#1E40AF' }, cursor: 'default' }}
                    />
                  </Tooltip>
                  );
                })}
              </Stack>
            )}

            {/* "New Freeze Window" + Refresh — only visible on the Freeze Windows tab */}
            {mainTab === 1 && (
              <Stack direction="row" spacing={1} alignItems="center">
                <Tooltip title="Refresh">
                  <IconButton
                    onClick={() => setFreezeRefreshKey((k) => k + 1)}
                    size="small"
                    sx={{ width: 36, height: 36, border: '1px solid #E5E7EB', borderRadius: '8px' }}
                  >
                    <RefreshIcon fontSize="small" />
                  </IconButton>
                </Tooltip>
                <Button
                  variant="contained"
                  startIcon={<AddIcon />}
                  onClick={() => setFreezeOpen(true)}
                  sx={{ backgroundColor: '#27235C', borderRadius: '8px', fontWeight: 600, fontSize: '0.82rem', '&:hover': { backgroundColor: '#1B193F' } }}
                >
                  New Freeze Window
                </Button>
              </Stack>
            )}
          </Stack>
        </Stack>

        {/* ── Main Tabs ── */}
        <Tabs
          value={mainTab}
          onChange={(_, v) => setMainTab(v)}
          sx={{ borderBottom: '2px solid #E5E7EB', minHeight: 44 }}
          TabIndicatorProps={{ style: { backgroundColor: '#27235C' } }}
        >
          <Tab
            icon={<FactCheckIcon fontSize="small" />} iconPosition="start" label="Change Approvals"
            sx={{ minHeight: 44, fontSize: '0.85rem', fontWeight: 600, gap: 0.5, color: mainTab === 0 ? '#27235C' : '#6B7280' }}
          />
          <Tab
            icon={<AcUnitIcon fontSize="small" />} iconPosition="start"
            label={
              <Stack direction="row" alignItems="center" spacing={0.75}>
                <span>Freeze Windows</span>
                {activeFreezeWindows.length > 0 && (
                  <Box sx={{ px: 0.75, py: 0.1, backgroundColor: '#1E40AF', color: '#fff', borderRadius: 10, fontSize: '0.6rem', fontWeight: 700, lineHeight: 1.6 }}>
                    {activeFreezeWindows.length}
                  </Box>
                )}
              </Stack>
            }
            sx={{ minHeight: 44, fontSize: '0.85rem', fontWeight: 600, gap: 0.5, color: mainTab === 1 ? '#27235C' : '#6B7280' }}
          />
        </Tabs>
      </Box>

      {/* ── Tab Content ── */}
      <Box sx={{ flex: 1, display: 'flex', flexDirection: 'column', overflow: 'hidden', p: 2, pt: 2 }}>
        {mainTab === 0 && <ApprovalsSection user={user} />}
        {mainTab === 1 && (
          <FreezeWindowsSection
            user={user}
            onFreezeWindowsChange={setActiveFreezeWindows}
            open={freezeOpen}
            setOpen={setFreezeOpen}
            refreshKey={freezeRefreshKey}
          />
        )}
      </Box>
    </Box>
  );
}
