// FILE: src/pages/problems/TrendingProblemsPage.jsx
//
// Trending Problems — Feature 3.
// Shows problems with the highest number of recurring (linked) incidents,
// sorted by linked incident count descending. Backed by
// GET /api/problems/trending (ProblemController#getTrendingProblems).

import React, { useState, useEffect, useCallback } from 'react';
import {
  Box, Typography, Stack, Table, TableBody, TableCell, TableContainer,
  TableHead, TableRow, Paper, CircularProgress, IconButton, Tooltip, Chip,
} from '@mui/material';
import RefreshIcon          from '@mui/icons-material/Refresh';
import TrendingUpIcon       from '@mui/icons-material/TrendingUp';
import LocalFireDepartmentIcon from '@mui/icons-material/LocalFireDepartment';

import { getTrendingProblems } from '../../api/problemApi';
import { ProblemStatusChip, PriorityChip } from '../../components/problem/ProblemStatusChip';
import ProblemDetailPanel from '../../components/problem/ProblemDetailPanel';
import { getProblemById } from '../../api/problemApi';
import toast from '../../utils/toast';

const fmt = (dt) => (dt ? new Date(dt).toLocaleString() : '—');

export default function TrendingProblemsPage() {
  const [rows, setRows]       = useState([]);
  const [loading, setLoading] = useState(false);
  const [selected, setSelected] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const res = await getTrendingProblems();
      setRows(res.data?.data ?? []);
    } catch (e) {
      toast.error(e?.response?.data?.message || 'Failed to load trending problems');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const openProblem = async (id) => {
    try {
      const res = await getProblemById(id);
      setSelected(res.data?.data ?? null);
    } catch {
      toast.error('Failed to open problem');
    }
  };

  const maxCount = rows.length ? Math.max(...rows.map((r) => r.linkedIncidentCount)) : 1;

  return (
    <Box sx={{ p: 3 }}>
      <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 2 }}>
        <Stack direction="row" spacing={1.25} alignItems="center">
          <LocalFireDepartmentIcon sx={{ color: '#E01950' }} />
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 700, color: '#27235C' }}>
              Trending Problems
            </Typography>
            <Typography variant="caption" sx={{ color: '#6B7280' }}>
              Problems ranked by the number of recurring incidents linked to them
            </Typography>
          </Box>
        </Stack>
        <Tooltip title="Refresh">
          <IconButton onClick={load}>
            <RefreshIcon />
          </IconButton>
        </Tooltip>
      </Stack>

      <TableContainer component={Paper} variant="outlined">
        <Table size="small">
          <TableHead>
            <TableRow sx={{ '& th': { fontWeight: 700, fontSize: '0.7rem', color: '#6B7280', background: '#F9FAFB', textTransform: 'uppercase' } }}>
              <TableCell>Problem ID</TableCell>
              <TableCell>Title</TableCell>
              <TableCell align="center">Linked Incidents</TableCell>
              <TableCell>Priority</TableCell>
              <TableCell>Status</TableCell>
              <TableCell>Last Incident Date</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {loading && (
              <TableRow>
                <TableCell colSpan={6} align="center" sx={{ py: 4 }}>
                  <CircularProgress size={22} />
                </TableCell>
              </TableRow>
            )}

            {!loading && rows.length === 0 && (
              <TableRow>
                <TableCell colSpan={6} align="center" sx={{ py: 4, color: '#9CA3AF' }}>
                  No trending problems — no problems currently have linked incidents.
                </TableCell>
              </TableRow>
            )}

            {!loading && rows.map((r) => (
              <TableRow
                key={r.id}
                hover
                onClick={() => openProblem(r.id)}
                sx={{ cursor: 'pointer' }}
              >
                <TableCell>
                  <Typography variant="body2" sx={{ fontFamily: 'monospace', fontWeight: 700, color: '#27235C' }}>
                    {r.problemNumber}
                  </Typography>
                </TableCell>
                <TableCell>
                  <Typography variant="body2" sx={{ fontWeight: 600 }}>{r.title}</Typography>
                </TableCell>
                <TableCell align="center">
                  <Chip
                    icon={r.linkedIncidentCount === maxCount ? <TrendingUpIcon sx={{ fontSize: 14 }} /> : undefined}
                    label={r.linkedIncidentCount}
                    size="small"
                    sx={{
                      fontWeight: 700,
                      backgroundColor: r.linkedIncidentCount === maxCount ? '#FEE2E2' : '#EDE9FE',
                      color: r.linkedIncidentCount === maxCount ? '#DC2626' : '#7C3AED',
                    }}
                  />
                </TableCell>
                <TableCell><PriorityChip priority={r.priority} /></TableCell>
                <TableCell><ProblemStatusChip status={r.status} /></TableCell>
                <TableCell>
                  <Typography variant="caption" sx={{ color: '#6B7280' }}>{fmt(r.lastIncidentDate)}</Typography>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>

      <ProblemDetailPanel
        problem={selected}
        onClose={() => setSelected(null)}
        onRefresh={() => { if (selected) openProblem(selected.id); load(); }}
      />
    </Box>
  );
}
