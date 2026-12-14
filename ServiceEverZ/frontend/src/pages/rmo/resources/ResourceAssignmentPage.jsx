// src/pages/rmo/resources/ResourceAssignmentPage.jsx
import React, { useEffect, useState, useMemo, useCallback } from 'react';
import { toast } from 'react-toastify';
import {
  Box, Card, Typography, TextField, InputAdornment, MenuItem,
  Grid, Button, Chip, Divider, Alert, IconButton, Tooltip,
  Table, TableHead, TableRow, TableCell, TableBody, TablePagination,
  Skeleton, Checkbox, Dialog, DialogTitle, DialogContent, DialogActions,
  CircularProgress, Avatar, FormControlLabel, Switch, LinearProgress,
  Collapse, Autocomplete,
} from '@mui/material';
import {
  Search, FilterList, People, PersonAdd, PersonRemove,
  Close, ExpandMore, ExpandLess, Refresh, SwapHoriz,
} from '@mui/icons-material';
import { rmoApi, fetchAdminDepartmentNames } from '../../../api/rmoApi';
import { formatName } from '../../../utils/formatters';
import PageHeader from '../../../components/common/PageHeader';
 
const STATUS_COLORS = {
  ACTIVE:            { bg: '#DCFCE7', color: '#15803D' },
  INACTIVE:          { bg: '#F3F4F6', color: '#6B7280' },
  DISABLED:          { bg: '#FEE2E2', color: '#B91C1C' },
  PENDINGACTIVATION: { bg: '#FEF9C3', color: '#854D0E' },
};
const MEMBERSHIP_COLORS = {
  PRIMARY:   { bg: '#EEF0FF', color: '#27235C' },
  SECONDARY: { bg: '#F3F4F6', color: '#6B7280' },
};
 
const UTIL_COLOR = (count) =>
  count === 0 ? '#24A148' : count === 1 ? '#E2B93B' : '#E01950';
 
 
// ── Bulk Action Bar ───────────────────────────────────────────────────────────
const BulkBar = ({ count, onAssign, onRemove, onClear, loading }) => (
  <Box sx={{
    position: 'fixed', bottom: 28, left: '50%', transform: 'translateX(-50%)', zIndex: 1100,
    background: '#1B193F', borderRadius: 3, px: 3, py: 1.5,
    display: 'flex', alignItems: 'center', gap: 2,
    boxShadow: '0 8px 40px rgba(27,25,63,0.35)',
  }}>
    <Typography sx={{ color: '#fff', fontSize: '0.85rem', fontWeight: 600 }}>
      {count} employee{count > 1 ? 's' : ''} selected
    </Typography>
    <Button size="small" variant="contained" color="secondary" startIcon={<PersonAdd sx={{ fontSize: 16 }} />}
      onClick={onAssign} disabled={loading} sx={{ fontSize: '0.78rem' }}>
      Assign to Project
    </Button>
    <Button size="small" variant="outlined" startIcon={<PersonRemove sx={{ fontSize: 16 }} />}
      onClick={onRemove} disabled={loading}
      sx={{ fontSize: '0.78rem', color: '#FCA5A5', borderColor: '#FCA5A544', '&:hover': { borderColor: '#FCA5A5' } }}>
      Remove Assignment
    </Button>
    <Button size="small" sx={{ fontSize: '0.78rem', color: 'rgba(255,255,255,0.5)' }}
      onClick={onClear} disabled={loading}>Clear</Button>
  </Box>
);
 

// Per-employee assignment status against a specific project (used in both the
// Assign and Remove dialogs so "already assigned / not assigned" always reads
// the same way, with the membership type called out explicitly).
const MembershipStatusRow = ({ user, existing }) => (
  <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', py: 0.5 }}>
    <Typography sx={{ fontSize: '0.8rem', color: '#374151' }}>
      {formatName(user.firstName, user.lastName)}
    </Typography>
    {existing ? (
      <Chip
        label={`Already assigned — ${existing.membershipType}`}
        size="small"
        sx={{ height: 20, fontSize: '0.68rem', fontWeight: 700,
          bgcolor: MEMBERSHIP_COLORS[existing.membershipType]?.bg || '#F3F4F6',
          color:   MEMBERSHIP_COLORS[existing.membershipType]?.color || '#6B7280' }}
      />
    ) : (
      <Chip label="Not assigned" size="small"
        sx={{ height: 20, fontSize: '0.68rem', fontWeight: 700, bgcolor: '#F3F4F6', color: '#9CA3AF' }} />
    )}
  </Box>
);

// Collapsible list of MembershipStatusRow — collapses by default once there
// are more than a handful of employees, so the dialog doesn't grow unbounded
// ("expand the card" for longer bulk selections).
const AssignmentStatusList = ({ rows, defaultOpen = true }) => {
  const [open, setOpen] = useState(rows.length <= 5 ? defaultOpen : false);
  if (!rows.length) return null;
  return (
    <Box sx={{ mt: 2, border: '1px solid #ECECF3', borderRadius: 2 }}>
      <Box
        role="button" tabIndex={0}
        onClick={() => setOpen((v) => !v)}
        onKeyDown={(e) => { if (e.key === 'Enter') setOpen((v) => !v); }}
        sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between',
          px: 1.5, py: 1, cursor: 'pointer' }}>
        <Typography sx={{ fontSize: '0.78rem', fontWeight: 700, color: '#1B193F' }}>
          Assignment status ({rows.length})
        </Typography>
        {open ? <ExpandLess sx={{ fontSize: 18, color: '#9CA3AF' }} /> : <ExpandMore sx={{ fontSize: 18, color: '#9CA3AF' }} />}
      </Box>
      <Collapse in={open}>
        <Divider />
        <Box sx={{ px: 1.5, py: 0.5, maxHeight: 220, overflowY: 'auto' }}>
          {rows.map(({ user, existing }) => (
            <MembershipStatusRow key={user.id} user={user} existing={existing} />
          ))}
        </Box>
      </Collapse>
    </Box>
  );
};


// Summarises how the selected employee(s) relate to a given project, for the
// "Select Project" dropdown — so the status is visible before a project is
// even chosen, not just after. Single employee → exact PRIMARY/SECONDARY/Not
// assigned. Multiple employees → a count breakdown.
const projectMembershipSummary = (project, selectedUsers, userProj) => {
  const statuses = selectedUsers.map((u) =>
    (userProj[u.id] || []).find(
      (m) => Number(m.projectId) === Number(project.id) && m.active !== false)?.membershipType || null
  );
  if (selectedUsers.length === 1) {
    return { text: statuses[0] || 'Not assigned', kind: statuses[0] || 'NONE' };
  }
  const primaryCount   = statuses.filter((t) => t === 'PRIMARY').length;
  const secondaryCount = statuses.filter((t) => t === 'SECONDARY').length;
  const assignedCount  = primaryCount + secondaryCount;
  if (!assignedCount) return { text: 'Not assigned', kind: 'NONE' };
  const parts = [];
  if (primaryCount)   parts.push(`${primaryCount} PRIMARY`);
  if (secondaryCount) parts.push(`${secondaryCount} SECONDARY`);
  return { text: `${assignedCount}/${selectedUsers.length} assigned — ${parts.join(', ')}`, kind: 'MIXED' };
};

const PROJECT_STATUS_SX = {
  PRIMARY:   { bgcolor: MEMBERSHIP_COLORS.PRIMARY.bg,   color: MEMBERSHIP_COLORS.PRIMARY.color },
  SECONDARY: { bgcolor: MEMBERSHIP_COLORS.SECONDARY.bg, color: MEMBERSHIP_COLORS.SECONDARY.color },
  MIXED:     { bgcolor: '#FEF9C3', color: '#854D0E' },
  NONE:      { bgcolor: '#F3F4F6', color: '#9CA3AF' },
};

// A <MenuItem> body: project name on the left, assignment-status chip on the right.
const ProjectOptionLabel = ({ project, selectedUsers, userProj }) => {
  const { text, kind } = projectMembershipSummary(project, selectedUsers, userProj);
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', width: '100%', gap: 1 }}>
      <Typography sx={{ fontSize: '0.85rem' }}>
        {project.projectName} {project.projectCode ? `(${project.projectCode})` : ''}
      </Typography>
      <Chip label={text} size="small"
        sx={{ height: 20, fontSize: '0.66rem', fontWeight: 700, flexShrink: 0, ...PROJECT_STATUS_SX[kind] }} />
    </Box>
  );
};

// Searchable project dropdown (type to filter by project name or code) — used by
// both the Assign and Remove dialogs.
const ProjectSelect = ({ projects, value, onChange, selectedUsers, userProj }) => {
  const selectedProject = projects.find((p) => Number(p.id) === Number(value)) || null;
  return (
    <Autocomplete
      fullWidth
      options={projects}
      value={selectedProject}
      onChange={(_, p) => onChange(p ? p.id : '')}
      getOptionLabel={(p) => `${p.projectName || ''}${p.projectCode ? ` (${p.projectCode})` : ''}`}
      isOptionEqualToValue={(a, b) => Number(a.id) === Number(b.id)}
      noOptionsText="No matching projects"
      autoHighlight
      renderOption={(props, p) => {
        const { key, ...rest } = props;
        return (
          <li key={p.id} {...rest}>
            <ProjectOptionLabel project={p} selectedUsers={selectedUsers} userProj={userProj} />
          </li>
        );
      }}
      renderInput={(params) => (
        <TextField {...params} label="Select Project" placeholder="Search by name or code…" />
      )}
      sx={{ mb: 2 }}
    />
  );
};

// ── Assign Dialog ─────────────────────────────────────────────────────────────
const AssignDialog = ({ open, onClose, onConfirm, projects, loading, selectedCount, selectedUsers = [], userProj = {} }) => {
  const [projectId, setProjectId]         = useState('');
  const [membershipType, setMembershipType] = useState('PRIMARY');

  useEffect(() => {
    if (open) setProjectId('');
  }, [open]);

  // Status of every selected employee against the chosen project — shown so the
  // RMO can see at a glance who is "Already assigned — PRIMARY/SECONDARY" and
  // who is "Not assigned" before confirming.
  const statusRows = projectId
    ? selectedUsers.map((u) => ({
        user: u,
        existing: (userProj[u.id] || []).find(
          (m) => Number(m.projectId) === Number(projectId) && m.active !== false),
      }))
    : [];

  // Selected employees who are already members of the chosen project. They cannot be
  // added again as SECONDARY (server rejects it), so flag them and skip them on assign.
  const conflicts = membershipType === 'SECONDARY'
    ? statusRows.filter((c) => c.existing)
    : [];
  const eligibleCount = selectedCount - conflicts.length;
  return (
    <Dialog open={open} onClose={onClose} maxWidth="xs" fullWidth>
      <DialogTitle sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', pb: 1 }}>
        <Typography fontWeight={700}>Assign to Project</Typography>
        <IconButton size="small" onClick={onClose}><Close fontSize="small" /></IconButton>
      </DialogTitle>
      <Divider />
      <DialogContent sx={{ pt: 2.5 }}>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Assigning <strong>{selectedCount} employee(s)</strong> to a project.
        </Typography>
        <ProjectSelect projects={projects} value={projectId} onChange={setProjectId}
          selectedUsers={selectedUsers} userProj={userProj} />
        <TextField select fullWidth label="Membership Type" value={membershipType}
          onChange={(e) => setMembershipType(e.target.value)}>
          <MenuItem value="PRIMARY">PRIMARY — Main project</MenuItem>
          <MenuItem value="SECONDARY">SECONDARY — Additional project</MenuItem>
        </TextField>
        <Alert severity="info" sx={{ mt: 2, borderRadius: 2, fontSize: '0.78rem' }}>
          A user can only have one PRIMARY project. Assigning PRIMARY will override the existing one.
        </Alert>
        {conflicts.length > 0 && (
          <Alert severity="warning" sx={{ mt: 2, borderRadius: 2, fontSize: '0.78rem' }}>
            {conflicts.length} selected employee(s) are already members of this project and will be skipped.
          </Alert>
        )}
        <AssignmentStatusList rows={statusRows} />
      </DialogContent>
      <Divider />
      <DialogActions sx={{ px: 3, py: 2, gap: 1 }}>
        <Button variant="outlined" onClick={onClose} disabled={loading}>Cancel</Button>
        <Button variant="contained" disabled={!projectId || loading || eligibleCount <= 0}
          onClick={() => onConfirm(Number(projectId), membershipType, conflicts.map((c) => c.user.id))}>
          {loading ? <CircularProgress size={18} color="inherit" /> : 'Assign'}
        </Button>
      </DialogActions>
    </Dialog>
  );
};
 

// ── Remove Dialog ─────────────────────────────────────────────────────────────
// Mirrors AssignDialog: pick a project, see per-employee status ("Already
// assigned — PRIMARY/SECONDARY" vs "Not assigned"), and only the employees who
// are actually assigned to that project get removed.
const RemoveDialog = ({ open, onClose, onConfirm, projects, loading, selectedCount, selectedUsers = [], userProj = {} }) => {
  const [projectId, setProjectId] = useState('');

  // Only offer projects that at least one selected employee is actually
  // assigned to — nothing else can be "removed".
  const removableProjects = useMemo(() => {
    const ids = new Set();
    selectedUsers.forEach((u) => {
      (userProj[u.id] || []).forEach((m) => { if (m.active !== false) ids.add(Number(m.projectId)); });
    });
    return projects.filter((p) => ids.has(Number(p.id)));
  }, [selectedUsers, userProj, projects]);

  useEffect(() => {
    if (open) setProjectId('');
  }, [open]);

  const statusRows = projectId
    ? selectedUsers.map((u) => ({
        user: u,
        existing: (userProj[u.id] || []).find(
          (m) => Number(m.projectId) === Number(projectId) && m.active !== false),
      }))
    : [];
  const eligible = statusRows.filter((r) => r.existing);

  return (
    <Dialog open={open} onClose={onClose} maxWidth="xs" fullWidth>
      <DialogTitle sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', pb: 1 }}>
        <Typography fontWeight={700}>Remove Assignment</Typography>
        <IconButton size="small" onClick={onClose}><Close fontSize="small" /></IconButton>
      </DialogTitle>
      <Divider />
      <DialogContent sx={{ pt: 2.5 }}>
        <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
          Removing <strong>{selectedCount} employee(s)</strong> from a project.
        </Typography>
        {removableProjects.length === 0 ? (
          <Alert severity="info" sx={{ borderRadius: 2, fontSize: '0.78rem' }}>
            None of the selected employee(s) are currently assigned to a project.
          </Alert>
        ) : (
          <ProjectSelect projects={removableProjects} value={projectId} onChange={setProjectId}
            selectedUsers={selectedUsers} userProj={userProj} />
        )}
        {projectId && eligible.length === 0 && (
          <Alert severity="info" sx={{ mt: 1, borderRadius: 2, fontSize: '0.78rem' }}>
            None of the selected employee(s) are assigned to this project.
          </Alert>
        )}
        <AssignmentStatusList rows={statusRows} />
      </DialogContent>
      <Divider />
      <DialogActions sx={{ px: 3, py: 2, gap: 1 }}>
        <Button variant="outlined" onClick={onClose} disabled={loading}>Cancel</Button>
        <Button variant="contained" color="error" disabled={!projectId || loading || eligible.length === 0}
          onClick={() => onConfirm(Number(projectId), eligible.map((e) => e.user.id))}>
          {loading ? <CircularProgress size={18} color="inherit" /> : `Remove (${eligible.length})`}
        </Button>
      </DialogActions>
    </Dialog>
  );
};

// ─── Main Page ────────────────────────────────────────────────────────────────
const ResourceAssignmentPage = () => {
  const [users,     setUsers]     = useState([]);
  const [projects,  setProjects]  = useState([]);
  const [userProj,  setUserProj]  = useState({}); // userId → ProjectMemberResponse[]
  const [loading,   setLoading]   = useState(true);
  const [error,     setError]     = useState('');
  const [success,   setSuccess]   = useState('');
  const [search,    setSearch]    = useState('');
  const [showFilters, setShowFilters] = useState(false);
  const [filterDept,   setFilterDept]   = useState('');
  const [adminDepts,   setAdminDepts]   = useState([]);   // departments created by Admin
  const [filterStatus, setFilterStatus] = useState('');
  const [onlyBench,    setOnlyBench]    = useState(false);
  const [selected,  setSelected]  = useState([]);
  const [page,      setPage]      = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [assignOpen,  setAssignOpen]  = useState(false);
  const [removeOpen,  setRemoveOpen]  = useState(false);
  const [secDialog,  setSecDialog]  = useState(null);   // employee whose secondary projects are shown
  const [actionLoading, setActionLoading] = useState(false);
 
  // Debounced search
  const [debouncedSearch, setDebouncedSearch] = useState('');
  useEffect(() => {
    const t = setTimeout(() => setDebouncedSearch(search), 300);
    return () => clearTimeout(t);
  }, [search]);
 
  const load = useCallback(async () => {
    setLoading(true); setError('');
    try {
      const [uRes, pRes] = await Promise.all([rmoApi.getUsers(), rmoApi.getProjects()]);
      const usersData    = uRes.data || [];
      const projectsData = pRes.data || [];
      setUsers(usersData);
      setProjects(projectsData);
 
      // Load project assignments for each user (in parallel, max 20)
      const sample = usersData.slice(0, 40);
      const results = await Promise.allSettled(
        sample.map((u) => rmoApi.getUserProjects(u.id).then((r) => ({ userId: u.id, data: r.data || [] })))
      );
      const map = {};
      results.forEach((r) => { if (r.status === 'fulfilled') map[r.value.userId] = r.value.data; });
      setUserProj(map);
    } catch {
      setError('Failed to load resource data.');
    } finally {
      setLoading(false);
    }
  }, []);
 
  useEffect(() => { load(); }, [load]);

  useEffect(() => {
    let cancelled = false;
    fetchAdminDepartmentNames().then((n) => { if (!cancelled) setAdminDepts(n); });
    return () => { cancelled = true; };
  }, []);

  const departmentOptions = useMemo(() => {
    const seen = new Map();
    [...adminDepts, ...users.map((u) => u.department)].forEach((d) => {
      const t = (d || '').toString().trim();
      if (t && !seen.has(t.toLowerCase())) seen.set(t.toLowerCase(), t);
    });
    return [...seen.values()].sort((a, b) => a.localeCompare(b));
  }, [adminDepts, users]);
 
  // ── Filtering ──────────────────────────────────────────────────────────────
  const filtered = useMemo(() => {
    const q = debouncedSearch.toLowerCase();
    return users.filter((u) => {
      const matchQ = !q || `${u.firstName} ${u.lastName} ${u.email} ${u.employeeId}`.toLowerCase().includes(q);
      const matchDept   = !filterDept   || (u.department || '').toLowerCase() === filterDept.toLowerCase();
      const matchStatus = !filterStatus || u.status     === filterStatus;
      const projs = userProj[u.id] || [];
      const hasPrimary = projs.some((p) => p.membershipType === 'PRIMARY' && p.active !== false);
      const matchBench  = !onlyBench || !hasPrimary;
      return matchQ && matchDept && matchStatus && matchBench;
    });
  }, [users, debouncedSearch, filterDept, filterStatus, onlyBench, userProj]);
 
  const paginated = useMemo(
    () => filtered.slice(page * rowsPerPage, page * rowsPerPage + rowsPerPage),
    [filtered, page, rowsPerPage]
  );
 
  const isAllSel = paginated.length > 0 && paginated.every((u) => selected.includes(u.id));
  const isIndet  = selected.length > 0 && !isAllSel;
  const toggleAll = (e) => setSelected(e.target.checked ? paginated.map((u) => u.id) : []);
  const toggleOne = (id) => setSelected((p) => p.includes(id) ? p.filter((s) => s !== id) : [...p, id]);
 
  const getProjectName = (pid) => {
    const p = projects.find((p) => p.id === pid);
    return p ? p.projectName : `#${pid}`;
  };
 
  const getPrimaryProject = (userId) => {
    const projs = userProj[userId] || [];
    const primary = projs.find((p) => p.membershipType === 'PRIMARY' && p.active !== false);
    return primary ? getProjectName(primary.projectId) : null;
  };
 
  const getSecondaryCount = (userId) =>
    (userProj[userId] || []).filter((p) => p.membershipType === 'SECONDARY' && p.active !== false).length;
 
  const getSecondaryProjects = (userId) =>
    (userProj[userId] || [])
      .filter((m) => m.membershipType === 'SECONDARY' && m.active !== false)
      .map((m) => ({ membership: m, project: projects.find((p) => p.id === m.projectId) || null }));

  const getTotalCount = (userId) =>
    (userProj[userId] || []).filter((p) => p.active !== false).length;
 
  // ── Bulk assign ────────────────────────────────────────────────────────────
  const handleBulkAssign = async (projectId, membershipType, skipIds = []) => {
    const toAssign = selected.filter((id) => !skipIds.includes(id));
    if (!toAssign.length) {
      toast.error('All selected employees are already members of this project.');
      return;
    }
    setActionLoading(true); setError(''); setSuccess('');
    try {
      await rmoApi.addProjectMembers(projectId, toAssign.map((userId) => ({ userId, membershipType })));
      toast.success(`${toAssign.length} employee(s) assigned successfully.`);
      setSelected([]);
      setAssignOpen(false);
      await load();
    } catch (err) {
      // The server message already contains the employee's name, e.g.
      // "The user ramadoss already assigned as primary in this project"
      const msg = err.response?.data?.message || 'Assignment failed.';
      toast.error(msg);
    } finally {
      setActionLoading(false);
    }
  };

  // ── Bulk remove ───────────────────────────────────────────────────────────
  const handleBulkRemove = async (projectId, userIds) => {
    if (!userIds.length) return;
    setActionLoading(true); setError(''); setSuccess('');
    try {
      const results = await Promise.allSettled(
        userIds.map((userId) => rmoApi.removeProjectMember(projectId, userId))
      );
      const failed = results.filter((r) => r.status === 'rejected').length;
      const succeeded = userIds.length - failed;
      if (succeeded) toast.success(`${succeeded} employee(s) removed from the project.`);
      if (failed) toast.error(`${failed} removal(s) failed.`);
      setSelected([]);
      setRemoveOpen(false);
      await load();
    } catch {
      toast.error('Failed to remove assignment(s).');
    } finally {
      setActionLoading(false);
    }
  };
 
  const activeFilters = [filterDept, filterStatus, onlyBench].filter(Boolean).length;
 
  return (
    <Box sx={{ pb: selected.length ? 10 : 0 }}>
      <PageHeader
        title="Resource Assignment"
        subtitle={`${filtered.length} of ${users.length} employees`}
        breadcrumbs={[{ label: 'RMO', path: '/rmo/dashboard' }, { label: 'Resources' }]}
        actions={
          <Button variant="outlined" size="small" startIcon={<Refresh />}
            onClick={load} disabled={loading} sx={{ borderColor: '#E5E7EB', color: '#374151' }}>
            Refresh
          </Button>
        }
      />
 
      {error   && <Alert severity="error"   sx={{ mb: 2, borderRadius: 2 }}>{error}</Alert>}
      {success && <Alert severity="success" sx={{ mb: 2, borderRadius: 2 }} onClose={() => setSuccess('')}>{success}</Alert>}
  {/* Search + Filters */}
      <Card sx={{ mb: 2 }}>
        <Box sx={{ p: 2, display: 'flex', gap: 1.5, alignItems: 'center', flexWrap: 'wrap' }}>
          <TextField
            placeholder="Search by name, ID, email…" value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            sx={{ flex: 1, minWidth: 220 }}
            InputProps={{
              startAdornment: <InputAdornment position="start"><Search sx={{ fontSize: 17, color: '#9CA3AF' }} /></InputAdornment>,
              endAdornment: search ? <InputAdornment position="end"><IconButton size="small" onClick={() => setSearch('')}><Close sx={{ fontSize: 15 }} /></IconButton></InputAdornment> : null,
            }}
          />
          <FormControlLabel
            control={<Switch checked={onlyBench} onChange={(e) => { setOnlyBench(e.target.checked); setPage(0); }} size="small" sx={{ '& .MuiSwitch-switchBase.Mui-checked': { color: '#97247E' }, '& .MuiSwitch-switchBase.Mui-checked + .MuiSwitch-track': { bgcolor: '#97247E' } }} />}
            label={<Typography sx={{ fontSize: '0.8rem', fontWeight: 500 }}>unAssigned</Typography>}
          />
          <Button
            variant={showFilters || activeFilters > 0 ? 'contained' : 'outlined'} size="small"
            startIcon={<FilterList />}
            endIcon={showFilters ? <ExpandLess sx={{ fontSize: 16 }} /> : <ExpandMore sx={{ fontSize: 16 }} />}
            onClick={() => setShowFilters((v) => !v)}>
            Filters {activeFilters > 0 ? `(${activeFilters})` : ''}
          </Button>
          {activeFilters > 0 && (
            <Button size="small" sx={{ color: '#E01950' }}
              onClick={() => { setFilterDept(''); setFilterStatus(''); setOnlyBench(false); }}>
              Clear
            </Button>
          )}
        </Box>
        <Collapse in={showFilters}>
          <Divider />
          <Box sx={{ p: 2 }}>
            <Grid container spacing={2}>
              <Grid item xs={12} sm={4}>
                <TextField select fullWidth label="Department" value={filterDept}
                  onChange={(e) => { setFilterDept(e.target.value); setPage(0); }}>
                  <MenuItem value="">All Departments</MenuItem>
                  {departmentOptions.map((d) => <MenuItem key={d} value={d}>{d}</MenuItem>)}
                </TextField>
              </Grid>
              <Grid item xs={12} sm={4}>
                <TextField select fullWidth label="Status" value={filterStatus}
                  onChange={(e) => { setFilterStatus(e.target.value); setPage(0); }}>
                  <MenuItem value="">All Statuses</MenuItem>
                  {['ACTIVE','INACTIVE','DISABLED','PENDINGACTIVATION'].map((s) => (
                    <MenuItem key={s} value={s}>{s.replace('_', ' ')}</MenuItem>
                  ))}
                </TextField>
              </Grid>
            </Grid>
          </Box>
        </Collapse>
      </Card>
 
      {/* Employee Table */}
      <Card>
        <Box sx={{ overflowX: 'auto' }}>
          <Table stickyHeader>
            <TableHead>
              <TableRow>
                <TableCell padding="checkbox">
                  <Checkbox indeterminate={isIndet} checked={isAllSel} onChange={toggleAll} size="small" />
                </TableCell>
                {['Employee', 'Department', 'Designation', 'Status', 'Primary Project', 'Secondary', 'Load', 'Actions'].map((h) => (
                  <TableCell key={h}>{h}</TableCell>
                ))}
              </TableRow>
            </TableHead>
            <TableBody>
              {loading
                ? Array(8).fill(0).map((_, i) => (
                    <TableRow key={i}>
                      {Array(9).fill(0).map((__, j) => (
                        <TableCell key={j}><Skeleton variant="text" width="80%" /></TableCell>
                      ))}
                    </TableRow>
                  ))
                : paginated.length === 0
                ? (
                    <TableRow>
                      <TableCell colSpan={9} align="center" sx={{ py: 7 }}>
                        <Typography variant="body2" color="text.secondary">
                          {debouncedSearch || activeFilters || onlyBench
                            ? 'No employees match your filters.'
                            : 'No employees found.'}
                        </Typography>
                      </TableCell>
                    </TableRow>
                  )
                : paginated.map((u) => {
                    const primary  = getPrimaryProject(u.id);
                    const secCount = getSecondaryCount(u.id);
                    const total    = getTotalCount(u.id);
                    const utilColor = UTIL_COLOR(total);
                    return (
                      <TableRow key={u.id} hover selected={selected.includes(u.id)}
                        sx={{ '&.Mui-selected': { bgcolor: 'rgba(151,36,126,0.04)' } }}>
                        <TableCell padding="checkbox">
                          <Checkbox checked={selected.includes(u.id)} onChange={() => toggleOne(u.id)} size="small" />
                        </TableCell>
                        <TableCell>
                          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
                            <Avatar sx={{ width: 32, height: 32, fontSize: '0.72rem', fontWeight: 700,
                              background: 'linear-gradient(135deg,#27235cec,#97247ef9)' }}>
                              {u.firstName?.[0]}{u.lastName?.[0]}
                            </Avatar>
                            <Box>
                              <Typography sx={{ fontSize: '0.85rem', fontWeight: 600, color: '#1B193F' }}>
                                {formatName(u.firstName, u.lastName)}
                              </Typography>
                              <Typography sx={{ fontSize: '0.7rem', color: '#9CA3AF', fontFamily: 'monospace' }}>
                                #{u.employeeId || u.id}
                              </Typography>
                            </Box>
                          </Box>
                        </TableCell>
                        <TableCell><Typography sx={{ fontSize: '0.825rem' }}>{u.department || '—'}</Typography></TableCell>
                        <TableCell><Typography sx={{ fontSize: '0.825rem' }}>{u.designation || '—'}</Typography></TableCell>
                        <TableCell>
                          <Chip label={u.status?.replace('_', ' ') || 'ACTIVE'} size="small"
                            sx={{ height: 20, fontSize: '0.68rem', fontWeight: 700,
                              bgcolor: STATUS_COLORS[u.status]?.bg || '#F3F4F6',
                              color:   STATUS_COLORS[u.status]?.color || '#6B7280',
                              border: `1px solid ${STATUS_COLORS[u.status]?.color || '#6B7280'}30` }} />
                        </TableCell>
                        <TableCell>
                          {primary
                            ? <Typography sx={{ fontSize: '0.8rem', color: '#1B193F', fontWeight: 500 }}>{primary}</Typography>
                            : <Typography sx={{ fontSize: '0.78rem', color: '#9CA3AF', fontStyle: 'italic' }}>Not assigned</Typography>
                          }
                        </TableCell>
                        <TableCell>
                          {secCount > 0 ? (
                            <Tooltip title="Click to view projects">
                              <Typography
                                role="button" tabIndex={0}
                                onClick={() => setSecDialog(u)}
                                onKeyDown={(e) => { if (e.key === 'Enter') setSecDialog(u); }}
                                sx={{ fontSize: '0.825rem', color: '#97247E', fontWeight: 600, cursor: 'pointer',
                                  textDecoration: 'underline', display: 'inline-block', '&:hover': { color: '#27235C' } }}>
                                {`${secCount} project${secCount > 1 ? 's' : ''}`}
                              </Typography>
                            </Tooltip>
                          ) : (
                            <Typography sx={{ fontSize: '0.825rem', color: '#9CA3AF' }}>—</Typography>
                          )}
                        </TableCell>
                        <TableCell sx={{ minWidth: 100 }}>
                          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                            <LinearProgress
                              variant="determinate"
                              value={Math.min(total * 33, 100)}
                              sx={{ flex: 1, height: 6, borderRadius: 3, bgcolor: '#F0F0F5',
                                '& .MuiLinearProgress-bar': { bgcolor: utilColor, borderRadius: 3 } }}
                            />
                            <Typography sx={{ fontSize: '0.72rem', fontWeight: 700, color: utilColor, minWidth: 12 }}>
                              {total}
                            </Typography>
                          </Box>
                        </TableCell>
                        <TableCell>
                          <Box sx={{ display: 'flex', gap: 0.5 }}>
                            <Tooltip title="Assign to project">
                              <IconButton size="small" sx={{ color: '#97247E' }}
                                onClick={() => { setSelected([u.id]); setAssignOpen(true); }}>
                                <PersonAdd sx={{ fontSize: 17 }} />
                              </IconButton>
                            </Tooltip>
                            <Tooltip title={total > 0 ? 'Remove from project' : 'No active assignment to remove'}>
                              <span>
                                <IconButton size="small" sx={{ color: '#E01950' }} disabled={total === 0}
                                  onClick={() => { setSelected([u.id]); setRemoveOpen(true); }}>
                                  <PersonRemove sx={{ fontSize: 17 }} />
                                </IconButton>
                              </span>
                            </Tooltip>
                          </Box>
                        </TableCell>
                      </TableRow>
                    );
                  })
              }
            </TableBody>
          </Table>
        </Box>
        <Divider />
        <TablePagination
          component="div" count={filtered.length} page={page} rowsPerPage={rowsPerPage}
          onPageChange={(_, p) => setPage(p)}
          onRowsPerPageChange={(e) => { setRowsPerPage(+e.target.value); setPage(0); }}
          rowsPerPageOptions={[10, 25, 50]}
        />
      </Card>
 
      {/* Bulk bar */}
      {selected.length > 0 && !assignOpen && !removeOpen && !secDialog && (
        <BulkBar
          count={selected.length}
          onAssign={() => setAssignOpen(true)}
          onRemove={() => setRemoveOpen(true)}
          onClear={() => { setSelected([]); setAssignOpen(false); setRemoveOpen(false); }}
          loading={actionLoading}
        />
      )}
 
      {/* Secondary projects details */}
      <Dialog open={!!secDialog} onClose={() => setSecDialog(null)} maxWidth="sm" fullWidth>
        <DialogTitle sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', pb: 1 }}>
          <Box>
            <Typography variant="h6" fontWeight={700}>Secondary Projects</Typography>
            {secDialog && (
              <Typography variant="body2" color="text.secondary">
                {formatName(secDialog.firstName, secDialog.lastName)} · #{secDialog.employeeId || secDialog.id}
              </Typography>
            )}
          </Box>
          <IconButton size="small" onClick={() => setSecDialog(null)}><Close /></IconButton>
        </DialogTitle>
        <DialogContent dividers>
          {secDialog && getSecondaryProjects(secDialog.id).map(({ membership, project }) => (
            <Box key={membership.projectId} sx={{ border: '1px solid #ECECF3', borderRadius: 2, p: 2, mb: 1.5 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 0.5 }}>
                <Typography sx={{ fontWeight: 700, color: '#1B193F' }}>
                  {project?.projectName || `Project #${membership.projectId}`}
                </Typography>
                {project?.status && <Chip size="small" label={String(project.status).replace('_', ' ')} />}
              </Box>
              {[
                ['Project code', project?.projectCode],
                ['Department', project?.department],
                ['Client', project?.client],
                ['Business unit', project?.businessUnit],
                ['Region', project?.region],
                ['Engagement', project?.engagementModel && String(project.engagementModel).replaceAll('_', ' ')],
                ['Assigned on', membership.assignedAt && String(membership.assignedAt).slice(0, 10)],
              ].filter(([, v]) => v).map(([k, v]) => (
                <Typography key={k} variant="body2" color="text.secondary">
                  <Box component="span" sx={{ display: 'inline-block', minWidth: 110, color: '#9CA3AF' }}>{k}</Box>{v}
                </Typography>
              ))}
            </Box>
          ))}
        </DialogContent>
        <DialogActions sx={{ px: 3, py: 2 }}>
          <Button variant="outlined" onClick={() => setSecDialog(null)}>Close</Button>
        </DialogActions>
      </Dialog>

      {/* Assign Dialog */}
      <AssignDialog
        open={assignOpen}
        onClose={() => { setAssignOpen(false); if (selected.length === 1) setSelected([]); }}
        onConfirm={handleBulkAssign}
        projects={projects.filter((p) => p.status === 'ACTIVE')}
        loading={actionLoading}
        selectedCount={selected.length}
        selectedUsers={users.filter((u) => selected.includes(u.id))}
        userProj={userProj}
      />

      {/* Remove Dialog */}
      <RemoveDialog
        open={removeOpen}
        onClose={() => { setRemoveOpen(false); if (selected.length === 1) setSelected([]); }}
        onConfirm={handleBulkRemove}
        projects={projects}
        loading={actionLoading}
        selectedCount={selected.length}
        selectedUsers={users.filter((u) => selected.includes(u.id))}
        userProj={userProj}
      />
    </Box>
  );
};
 
export default ResourceAssignmentPage;
 