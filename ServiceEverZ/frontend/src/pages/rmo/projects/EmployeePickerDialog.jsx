// src/pages/rmo/projects/EmployeePickerDialog.jsx
// Shared by CreateProjectPage and EditProjectPage ("Managers" step popup).
//  - search box
//  - Department + Designation filters (designation list follows the chosen department)
//  - selectable page size: 5 / 10 / 15 / 20
import React, { useEffect, useMemo, useState } from 'react';
import {
  Box,
  Typography,
  TextField,
  MenuItem,
  Button,
  Alert,
  Avatar,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  List,
  ListItemButton,
  ListItemAvatar,
  ListItemText,
  InputAdornment,
  IconButton,
  Pagination,
  Chip,
} from '@mui/material';
import { Search, Close } from '@mui/icons-material';

export const PAGE_SIZE_OPTIONS = [5, 10, 15, 20];
const DEFAULT_PAGE_SIZE = 5;

// The user API returns departmentName / designationName; older payloads used department / designation.
export const deptOf = (u) => (u?.departmentName ?? u?.department ?? '').toString().trim();
export const desigOf = (u) => (u?.designationName ?? u?.designation ?? '').toString().trim();

const same = (a, b) => a.trim().toLowerCase() === b.trim().toLowerCase();

const uniqueSorted = (values) => {
  const seen = new Map();
  values.forEach((v) => {
    const t = (v || '').toString().trim();
    if (t && !seen.has(t.toLowerCase())) seen.set(t.toLowerCase(), t);
  });
  return [...seen.values()].sort((a, b) => a.localeCompare(b));
};

const EmployeePickerDialog = ({
  open,
  onClose,
  users = [],
  value,
  onSelect,
  title,
  departments = [],          // department names created by Admin (optional – merged with the users' departments)
  hideEmployeeIds = [],      // employee ids that must never be offered (e.g. system account)
}) => {
  const [query, setQuery] = useState('');
  const [department, setDepartment] = useState('');
  const [designation, setDesignation] = useState('');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);

  useEffect(() => {
    if (open) {
      setQuery('');
      setDepartment('');
      setDesignation('');
      setPage(1);
      setPageSize(DEFAULT_PAGE_SIZE);
    }
  }, [open]);

  const candidates = useMemo(
    () => users.filter((u) => !hideEmployeeIds.some((id) => String(id) === String(u.employeeId))),
    [users, hideEmployeeIds]
  );

  const departmentOptions = useMemo(
    () => uniqueSorted([...departments, ...candidates.map(deptOf)]),
    [departments, candidates]
  );

  // Designations follow the selected department (all designations when no department is selected).
  const designationOptions = useMemo(
    () =>
      uniqueSorted(
        candidates
          .filter((u) => !department || same(deptOf(u), department))
          .map(desigOf)
      ),
    [candidates, department]
  );

  const filteredUsers = useMemo(() => {
    const q = query.trim().toLowerCase();
    return candidates.filter((u) => {
      if (department && !same(deptOf(u), department)) return false;
      if (designation && !same(desigOf(u), designation)) return false;
      if (!q) return true;
      return [u.firstName, u.lastName, u.fullName, u.employeeId, u.email, desigOf(u), deptOf(u)]
        .filter(Boolean)
        .join(' ')
        .toLowerCase()
        .includes(q);
    });
  }, [candidates, query, department, designation]);

  const totalPages = Math.max(1, Math.ceil(filteredUsers.length / pageSize));
  const safePage = Math.min(page, totalPages);

  const pagedUsers = useMemo(() => {
    const start = (safePage - 1) * pageSize;
    return filteredUsers.slice(start, start + pageSize);
  }, [filteredUsers, safePage, pageSize]);

  const from = filteredUsers.length === 0 ? 0 : (safePage - 1) * pageSize + 1;
  const to = Math.min(safePage * pageSize, filteredUsers.length);

  const selectedUser = users.find((u) => u.id === value) || null;
  const hasFilters = Boolean(query || department || designation);

  const clearFilters = () => {
    setQuery('');
    setDepartment('');
    setDesignation('');
    setPage(1);
  };

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle sx={{ pb: 1 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          <Box>
            <Typography variant="h6" fontWeight={700}>{title}</Typography>
            <Typography variant="body2" color="text.secondary">
              Search or filter employees and select one.
            </Typography>
          </Box>
          <IconButton onClick={onClose}>
            <Close />
          </IconButton>
        </Box>
      </DialogTitle>

      <DialogContent dividers>
        <TextField
          fullWidth
          size="small"
          placeholder="Search by name, employee ID, email, designation, department"
          value={query}
          onChange={(e) => {
            setQuery(e.target.value);
            setPage(1);
          }}
          InputProps={{
            startAdornment: (
              <InputAdornment position="start">
                <Search fontSize="small" />
              </InputAdornment>
            ),
          }}
          sx={{ mb: 1.5 }}
        />

        <Box sx={{ display: 'flex', gap: 1.5, mb: 2, flexWrap: 'wrap', alignItems: 'center' }}>
          <TextField
            select
            size="small"
            label="Department"
            value={department}
            onChange={(e) => {
              setDepartment(e.target.value);
              setDesignation('');     // designation list changes with the department
              setPage(1);
            }}
            sx={{ flex: 1, minWidth: 160 }}
            SelectProps={{ MenuProps: { PaperProps: { sx: { maxHeight: 300 } } } }}
          >
            <MenuItem value="">All Departments</MenuItem>
            {departmentOptions.map((d) => (
              <MenuItem key={d} value={d}>{d}</MenuItem>
            ))}
          </TextField>

          <TextField
            select
            size="small"
            label="Designation"
            value={designation}
            onChange={(e) => {
              setDesignation(e.target.value);
              setPage(1);
            }}
            sx={{ flex: 1, minWidth: 160 }}
            SelectProps={{ MenuProps: { PaperProps: { sx: { maxHeight: 300 } } } }}
          >
            <MenuItem value="">All Designations</MenuItem>
            {designationOptions.map((d) => (
              <MenuItem key={d} value={d}>{d}</MenuItem>
            ))}
          </TextField>

          {hasFilters && (
            <Button size="small" onClick={clearFilters} sx={{ color: '#E01950' }}>
              Clear
            </Button>
          )}
        </Box>

        {selectedUser && (
          <Alert severity="info" sx={{ mb: 2, borderRadius: 2 }}>
            Selected: {selectedUser.firstName} {selectedUser.lastName} ({selectedUser.employeeId || 'N/A'})
          </Alert>
        )}

        <List sx={{ pt: 0 }}>
          {pagedUsers.length > 0 ? pagedUsers.map((u) => {
            const active = value === u.id;
            return (
              <ListItemButton
                key={u.id}
                selected={active}
                onClick={() => onSelect(u.id)}
                sx={{
                  mb: 1,
                  borderRadius: 2,
                  border: '1px solid',
                  borderColor: active ? '#97247E' : '#ECECF3',
                  bgcolor: active ? 'rgba(151,36,126,0.06)' : '#fff',
                  alignItems: 'flex-start',
                }}
              >
                <ListItemAvatar>
                  <Avatar sx={{ bgcolor: '#EEF0FF', color: '#27235C', fontWeight: 700 }}>
                    {u.firstName?.[0]}{u.lastName?.[0]}
                  </Avatar>
                </ListItemAvatar>
                <ListItemText
                  primaryTypographyProps={{ component: 'div' }}
                  secondaryTypographyProps={{ component: 'div' }}
                  primary={
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                      <Typography sx={{ fontWeight: 700, color: '#1B193F' }}>
                        {u.firstName} {u.lastName}
                      </Typography>
                      {active && <Chip size="small" color="secondary" label="Selected" />}
                    </Box>
                  }
                  secondary={
                    <Box sx={{ mt: 0.5 }}>
                      <Typography variant="body2" sx={{ color: '#6B7280' }}>
                        #{u.employeeId || 'N/A'} · {desigOf(u) || 'No designation'}
                      </Typography>
                      <Typography variant="body2" sx={{ color: '#9CA3AF' }}>
                        {deptOf(u) || 'No department'} {u.email ? `· ${u.email}` : ''}
                      </Typography>
                    </Box>
                  }
                />
              </ListItemButton>
            );
          }) : (
            <Alert severity="warning" sx={{ borderRadius: 2 }}>
              No employees found for the current search / filters.
            </Alert>
          )}
        </List>

        <Box
          sx={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            flexWrap: 'wrap',
            gap: 1.5,
            mt: 2,
          }}
        >
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
            <Typography variant="body2" color="text.secondary">Rows per page</Typography>
            <TextField
              select
              size="small"
              value={pageSize}
              onChange={(e) => {
                setPageSize(Number(e.target.value));
                setPage(1);
              }}
              sx={{ width: 84 }}
            >
              {PAGE_SIZE_OPTIONS.map((n) => (
                <MenuItem key={n} value={n}>{n}</MenuItem>
              ))}
            </TextField>
            <Typography variant="body2" color="text.secondary">
              {from}–{to} of {filteredUsers.length}
            </Typography>
          </Box>

          <Pagination
            page={safePage}
            count={totalPages}
            onChange={(_, val) => setPage(val)}
            color="secondary"
            shape="rounded"
          />
        </Box>
      </DialogContent>

      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button variant="outlined" onClick={onClose}>Close</Button>
      </DialogActions>
    </Dialog>
  );
};

export default EmployeePickerDialog;
