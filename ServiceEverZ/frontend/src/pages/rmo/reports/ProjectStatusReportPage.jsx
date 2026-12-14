import React, { useState, useEffect, useCallback, useMemo } from 'react';
import {
  Box, Grid, Card, CardContent, Typography, Chip, Button,
  TextField, MenuItem, Table, TableHead, TableRow,
  TableCell, TableBody, TablePagination, Skeleton, Alert,
  Collapse, Stack, InputAdornment, Menu, Divider, TableContainer,
} from '@mui/material';
import {
  Search, FilterList, ExpandLess, ExpandMore, Refresh,
  FolderSpecial, PlayCircleOutline, PauseCircleOutline,
  CheckCircleOutline, CancelOutlined, Groups, Download,
  PictureAsPdf, TableChart, InsertDriveFileOutlined, ErrorOutline,
} from '@mui/icons-material';
import { motion } from 'framer-motion';
 
import PageHeader from '../../../components/common/PageHeader';
import { rmoreportApi, downloadBlobResponse, PROJECT_STATUS_OPTIONS } from '../../../api/rmoreportApi';
import { formatDate } from '../../../utils/formatters';
 
const C = {
  navy: '#27235C',
  purple: '#97247E',
  accent: '#AC5098',
  red: '#E01950',
  green: '#24A148',
  yellow: '#E2B93B',
  blue: '#1976d2',
  gray: '#6B7280',
};
 
const STATUS_CFG = {
  ACTIVE: { bg: '#ECFDF5', color: '#24A148', label: 'Active' },
  COMPLETED: { bg: '#EFF6FF', color: '#1976d2', label: 'Completed' },
  CLOSED: { bg: '#FFF1F3', color: '#E01950', label: 'Closed' },
  INACTIVE: { bg: '#F4F5F9', color: '#6B7280', label: 'Inactive' },
};
 
const StatusChip = ({ status }) => {
  const cfg = STATUS_CFG[status] || STATUS_CFG.INACTIVE;
  return (
    <Chip
      label={cfg.label}
      size="small"
      sx={{
        bgcolor: cfg.bg, color: cfg.color, fontWeight: 700,
        fontSize: '0.7rem', height: 22, border: `1px solid ${cfg.color}30`,
      }}
    />
  );
};
 
const SummaryCard = ({ title, value, icon: Icon, color, loading, delay = 0 }) => (
  <motion.div
    initial={{ opacity: 0, y: 20 }}
    animate={{ opacity: 1, y: 0 }}
    transition={{ delay, duration: 0.4, ease: [0.22, 1, 0.36, 1] }}
    style={{ height: '100%' }}
  >
    <Card sx={{ height: '100%', border: `1.5px solid ${color}22`, position: 'relative', overflow: 'hidden' }}>
      <Box sx={{
        position: 'absolute', top: 0, right: 0, width: 80, height: 80,
        background: `radial-gradient(circle, ${color}18 0%, transparent 70%)`,
      }} />
      <CardContent sx={{ position: 'relative' }}>
        <Stack direction="row" alignItems="center" justifyContent="space-between" mb={1}>
          <Box sx={{
            width: 38, height: 38, borderRadius: 2, display: 'flex',
            alignItems: 'center', justifyContent: 'center', bgcolor: `${color}18`,
          }}>
            <Icon sx={{ fontSize: 20, color }} />
          </Box>
        </Stack>
        <Typography sx={{ fontSize: '0.75rem', fontWeight: 600, color: C.gray, mb: 0.5 }}>
          {title}
        </Typography>
        {loading ? (
          <Skeleton width={50} height={32} />
        ) : (
          <Typography sx={{ fontSize: '1.6rem', fontWeight: 800, color: C.navy }}>
            {value ?? 0}
          </Typography>
        )}
      </CardContent>
    </Card>
  </motion.div>
);
 
const ProjectStatusReportPage = () => {
  const [summary, setSummary] = useState(null);
  const [summaryLoading, setSummaryLoading] = useState(true);
 
  const [rows, setRows] = useState([]);
  const [totalElements, setTotalElements] = useState(0);
  const [tableLoading, setTableLoading] = useState(true);
  const [error, setError] = useState('');
 
  const [filterOptions, setFilterOptions] = useState({ clients: [], businessUnits: [], departments: [] });
 
  const [search, setSearch] = useState('');
  const [showFilters, setShowFilters] = useState(false);
  const [filters, setFilters] = useState({
    status: '', client: '', department: '', businessUnit: '',
    startDate: '', endDate: '',
  });
 
  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [sortBy, setSortBy] = useState('projectName');
  const [sortDir, setSortDir] = useState('asc');
 
  const [exportAnchor, setExportAnchor] = useState(null);
  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState('');
 
  const activeFilterCount = Object.values(filters).filter(Boolean).length;
 
  const queryParams = useMemo(() => ({
    projectName: search || undefined,
    ...filters,
    page,
    size: rowsPerPage,
    sortBy,
    sortDir,
  }), [search, filters, page, rowsPerPage, sortBy, sortDir]);
 
  const summaryParams = useMemo(() => ({
    projectName: search || undefined,
    ...filters,
  }), [search, filters]);
 
  const loadTable = useCallback(async () => {
    setTableLoading(true);
    setError('');
    try {
      const res = await rmoreportApi.getProjectStatusReport(queryParams);
      setRows(res.data?.content || []);
      setTotalElements(res.data?.totalElements || 0);
    } catch (err) {
      setError(err?.response?.data?.message || 'Failed to load the Project Status Report.');
      setRows([]);
    } finally {
      setTableLoading(false);
    }
  }, [queryParams]);
 
  const loadSummary = useCallback(async () => {
    setSummaryLoading(true);
    try {
      const res = await rmoreportApi.getProjectStatusSummary(summaryParams);
      setSummary(res.data || null);
    } catch {
      setSummary(null);
    } finally {
      setSummaryLoading(false);
    }
  }, [summaryParams]);
 
  useEffect(() => {
    rmoreportApi.getFilterOptions()
      .then((res) => setFilterOptions(res.data || {}))
      .catch(() => setFilterOptions({ clients: [], businessUnits: [], departments: [] }));
  }, []);
 
  useEffect(() => { loadTable(); }, [loadTable]);
  useEffect(() => { loadSummary(); }, [loadSummary]);
 
  const handleFilterChange = (field) => (e) => {
    setPage(0);
    setFilters((f) => ({ ...f, [field]: e.target.value }));
  };
 
  const clearFilters = () => {
    setFilters({ status: '', client: '', department: '', businessUnit: '', startDate: '', endDate: '' });
    setPage(0);
  };
 
  const handleSort = (field) => {
    if (sortBy === field) setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'));
    else { setSortBy(field); setSortDir('asc'); }
  };
 
  const handleExport = async (format) => {
    setExportAnchor(null);
    setExporting(true);
    setExportError('');
    try {
      const params = { projectName: search || undefined, ...filters, sortBy, sortDir };
      let res, fallback;
      if (format === 'csv') { res = await rmoreportApi.exportCsv(params); fallback = 'project-status-report.csv'; }
      else if (format === 'excel') { res = await rmoreportApi.exportExcel(params); fallback = 'project-status-report.xlsx'; }
      else { res = await rmoreportApi.exportPdf(params); fallback = 'project-status-report.pdf'; }
      downloadBlobResponse(res, fallback);
    } catch (err) {
      setExportError(err?.response?.data?.message || `Failed to export ${format.toUpperCase()}.`);
    } finally {
      setExporting(false);
    }
  };
 
  const sortableHeader = (label, field, extraSx = {}) => (
    <TableCell
      onClick={() => handleSort(field)}
      sx={{
        cursor: 'pointer', userSelect: 'none', whiteSpace: 'nowrap',
        fontWeight: 700, bgcolor: '#F9FAFB',
        ...extraSx,
      }}
    >
      {label} {sortBy === field ? (sortDir === 'asc' ? '↑' : '↓') : ''}
    </TableCell>
  );
 
  return (
    <Box>
      <PageHeader
        title="Project Status Report"
        subtitle="Current health of all projects for stakeholders"
        actions={
          <Stack direction="row" spacing={1}>
            <Button
              variant="outlined"
              startIcon={<Refresh />}
              onClick={() => { loadTable(); loadSummary(); }}
            >
              Refresh
            </Button>
            <Button
              variant="contained"
              startIcon={<Download />}
              disabled={exporting}
              onClick={(e) => setExportAnchor(e.currentTarget)}
            >
              Export
            </Button>
            <Menu anchorEl={exportAnchor} open={!!exportAnchor} onClose={() => setExportAnchor(null)}>
              <MenuItem onClick={() => handleExport('csv')}>
                <InsertDriveFileOutlined sx={{ mr: 1, fontSize: 18 }} /> CSV
              </MenuItem>
              <MenuItem onClick={() => handleExport('excel')}>
                <TableChart sx={{ mr: 1, fontSize: 18 }} /> Excel
              </MenuItem>
              <MenuItem onClick={() => handleExport('pdf')}>
                <PictureAsPdf sx={{ mr: 1, fontSize: 18 }} /> PDF
              </MenuItem>
            </Menu>
          </Stack>
        }
      />
 
      {exportError && (
        <Alert severity="error" sx={{ mb: 2 }} onClose={() => setExportError('')}>
          {exportError}
        </Alert>
      )}
 
      <Grid container spacing={2.5} sx={{ mb: 3.5 }}>
        <Grid item xs={6} sm={4} md={2}>
          <SummaryCard title="Total Projects" value={summary?.totalProjects} icon={FolderSpecial} color={C.navy} loading={summaryLoading} delay={0} />
        </Grid>
        <Grid item xs={6} sm={4} md={2}>
          <SummaryCard title="Active" value={summary?.active} icon={PlayCircleOutline} color={C.green} loading={summaryLoading} delay={0.05} />
        </Grid>
        <Grid item xs={6} sm={4} md={2}>
          <SummaryCard title="Completed" value={summary?.completed} icon={CheckCircleOutline} color={C.blue} loading={summaryLoading} delay={0.15} />
        </Grid>
        <Grid item xs={6} sm={4} md={2}>
          <SummaryCard title="Closed" value={summary?.closed} icon={CancelOutlined} color={C.red} loading={summaryLoading} delay={0.2} />
        </Grid>
        <Grid item xs={6} sm={4} md={2}>
          <SummaryCard title="Total Members" value={summary?.totalMembers} icon={Groups} color={C.purple} loading={summaryLoading} delay={0.25} />
        </Grid>
      </Grid>
 
      <Card sx={{ mb: 2 }}>
        <CardContent sx={{ pb: showFilters ? 1 : 2 }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} alignItems={{ sm: 'center' }}>
            <TextField
              placeholder="Search by project name…"
              value={search}
              onChange={(e) => { setPage(0); setSearch(e.target.value); }}
              InputProps={{ startAdornment: <InputAdornment position="start"><Search sx={{ fontSize: 18 }} /></InputAdornment> }}
              sx={{ flex: 1 }}
            />
            <Button
              variant="outlined"
              startIcon={<FilterList />}
              endIcon={showFilters ? <ExpandLess /> : <ExpandMore />}
              onClick={() => setShowFilters((s) => !s)}
            >
              Filters {activeFilterCount > 0 && `(${activeFilterCount})`}
           </Button>
            {activeFilterCount > 0 && (
              <Button color="inherit" onClick={clearFilters}>Clear</Button>
            )}
          </Stack>
 
         <Collapse in={showFilters}>
            <Grid container spacing={1.5} sx={{ mt: 0.5 }}>
              <Grid item xs={12} sm={6} md={3}>
                <TextField select fullWidth label="Status" value={filters.status} onChange={handleFilterChange('status')}>
                  <MenuItem value="">All Statuses</MenuItem>
                  {PROJECT_STATUS_OPTIONS.map((s) => (
                    <MenuItem key={s} value={s}>{STATUS_CFG[s]?.label || s}</MenuItem>
                  ))}
                </TextField>
              </Grid>
              <Grid item xs={12} sm={6} md={3}>
                <TextField select fullWidth label="Client" value={filters.client} onChange={handleFilterChange('client')}>
                  <MenuItem value="">All Clients</MenuItem>
                  {filterOptions.clients?.map((c) => <MenuItem key={c} value={c}>{c}</MenuItem>)}
                </TextField>
              </Grid>
              <Grid item xs={12} sm={6} md={3}>
                <TextField select fullWidth label="Department" value={filters.department} onChange={handleFilterChange('department')}>
                  <MenuItem value="">All Departments</MenuItem>
                  {filterOptions.departments?.map((d) => <MenuItem key={d} value={d}>{d}</MenuItem>)}
                </TextField>
              </Grid>
              <Grid item xs={12} sm={6} md={3}>
                <TextField select fullWidth label="Business Unit" value={filters.businessUnit} onChange={handleFilterChange('businessUnit')}>
                  <MenuItem value="">All Business Units</MenuItem>
                  {filterOptions.businessUnits?.map((b) => <MenuItem key={b} value={b}>{b}</MenuItem>)}
                </TextField>
              </Grid>
              <Grid item xs={12} sm={6} md={3}>
                <TextField
                  fullWidth type="date" label="Start Date (from)" InputLabelProps={{ shrink: true }}
                  value={filters.startDate} onChange={handleFilterChange('startDate')}
                />
              </Grid>
              <Grid item xs={12} sm={6} md={3}>
                <TextField
                  fullWidth type="date" label="End Date (to)" InputLabelProps={{ shrink: true }}
                  value={filters.endDate} onChange={handleFilterChange('endDate')}
                />
              </Grid>
            </Grid>
          </Collapse>
        </CardContent>
      </Card>
 
      <Card>
        {error && (
          <Alert severity="error" icon={<ErrorOutline />} sx={{ m: 2 }}>
            {error}
          </Alert>
        )}
        <TableContainer
          sx={{
            maxHeight: 560,
            overflowX: 'auto',
            overflowY: 'auto',
            '&::-webkit-scrollbar': { width: '8px', height: '8px' },
            '&::-webkit-scrollbar-track': { background: 'transparent' },
            '&::-webkit-scrollbar-thumb': { background: '#D1D5DB', borderRadius: '10px' },
            '&::-webkit-scrollbar-thumb:hover': { background: '#9CA3AF' },
          }}
        >
          <Table stickyHeader sx={{ minWidth: 1400 }}>
            <TableHead>
              <TableRow>
                {sortableHeader('Project Code', 'projectCode', {
                  position: 'sticky', left: 0, zIndex: 3, bgcolor: '#F9FAFB',
                })}
                {sortableHeader('Project Name', 'projectName')}
                {sortableHeader('Client', 'client')}
                <TableCell sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>Resource Owner</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>L1 Manager</TableCell>
                <TableCell sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>L2 Manager</TableCell>
                {sortableHeader('Status', 'status')}
                {sortableHeader('Business Unit', 'businessUnit')}
                {sortableHeader('Department', 'department')}
                {sortableHeader('Start Date', 'startDate')}
                {sortableHeader('End Date', 'endDate')}
                <TableCell sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>Duration</TableCell>
                <TableCell align="center" sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>Total</TableCell>
                <TableCell align="center" sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>Primary</TableCell>
                <TableCell align="center" sx={{ fontWeight: 700, bgcolor: '#F9FAFB' }}>Secondary</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {tableLoading ? (
                Array.from({ length: rowsPerPage }).map((_, i) => (
                  <TableRow key={i}>
                    {Array.from({ length: 15 }).map((__, j) => (
                      <TableCell key={j}><Skeleton /></TableCell>
                    ))}
                  </TableRow>
                ))
              ) : rows.length === 0 ? (
                <TableRow>
                  <TableCell colSpan={15} align="center" sx={{ py: 6 }}>
                    <FolderSpecial sx={{ fontSize: 40, color: '#D1D5DB', mb: 1 }} />
                    <Typography color="text.secondary">
                      {activeFilterCount > 0 || search
                        ? 'No projects match your filters.'
                        : 'No project data available yet.'}
                    </Typography>
                  </TableCell>
                </TableRow>
              ) : (
                rows.map((r) => (
                  <TableRow key={r.projectId} hover>
                    <TableCell
                      sx={{
                        fontWeight: 600,
                        position: 'sticky', left: 0, zIndex: 1,
                        bgcolor: '#FFFFFF',
                        borderRight: '1px solid #F0F0F3',
                      }}
                    >
                      {r.projectCode}
                    </TableCell>
                    <TableCell>{r.projectName}</TableCell>
                    <TableCell>{r.client || '—'}</TableCell>
                    <TableCell>{r.resourceOwnerName || '—'}</TableCell>
                    <TableCell>{r.l1ManagerName || '—'}</TableCell>
                    <TableCell>{r.l2ManagerName || '—'}</TableCell>
                    <TableCell><StatusChip status={r.status} /></TableCell>
                    <TableCell>{r.businessUnit || '—'}</TableCell>
                    <TableCell>{r.department || '—'}</TableCell>
                    <TableCell>{r.startDate ? formatDate(r.startDate) : '—'}</TableCell>
                    <TableCell>{r.endDate ? formatDate(r.endDate) : '—'}</TableCell>
                    <TableCell>{r.durationDays != null ? `${r.durationDays}d` : '—'}</TableCell>
                    <TableCell align="center">{r.totalMembers}</TableCell>
                    <TableCell align="center">{r.primaryMembers}</TableCell>
                    <TableCell align="center">{r.secondaryMembers}</TableCell>
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </TableContainer>
        <Divider />
        <TablePagination
          component="div"
          count={totalElements}
          page={page}
          rowsPerPage={rowsPerPage}
          onPageChange={(_, p) => setPage(p)}
          onRowsPerPageChange={(e) => { setRowsPerPage(+e.target.value); setPage(0); }}
          rowsPerPageOptions={[10, 25, 50, 100]}
        />
      </Card>
    </Box>
  );
};
 
export default ProjectStatusReportPage;
 
 
 