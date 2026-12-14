import React, { useEffect, useState, useRef } from 'react';
import { Box, Grid } from '@mui/material';
import {
  PersonAdd, CloudUpload, Layers, LocationOn, Add, Close,
} from '@mui/icons-material';
import { useNavigate } from 'react-router-dom';
import { motion, AnimatePresence } from 'framer-motion';

import PageHeader from '../../components/common/PageHeader';
import StatsCard from '../../components/dashboard/StatsCard';
import UserOverviewChart from '../../components/dashboard/UserOverviewChart';
import RoleDistributionChart from '../../components/dashboard/RoleDistributionChart';
import RecentActivityPanel from '../../components/dashboard/RecentActivityPanel';

import { userApi } from '../../api/userApi';
import { roleApi } from '../../api/roleApi';

/* ─────────────────────────────────────────────────────────────
   Quick-create menu items — mirrors USM feature cards
   `action` maps to the ?open= query param USM will read
───────────────────────────────────────────────────────────── */
const CREATE_ACTIONS = [
  {
    key: 'create_user',
    icon: PersonAdd,
    label: 'Create User',
    description: 'Add a new employee account',
    color: '#27235C',
    bg: '#EEEDF8',
    accent: '#4F4BA8',
    border: 'rgba(79,75,168,0.25)',
  },
  {
    key: 'bulk_upload',
    icon: CloudUpload,
    label: 'Bulk Upload',
    description: 'Import users via CSV',
    color: '#1565C0',
    bg: '#EDF4FB',
    accent: '#1976d2',
    border: 'rgba(25,118,210,0.25)',
  },
  {
    key: 'organisation',
    icon: Layers,
    label: 'Organisation',
    description: 'Manage departments & roles',
    color: '#97247E',
    bg: '#F9EFF7',
    accent: '#AC5098',
    border: 'rgba(172,80,152,0.25)',
  },
  {
    key: 'location',
    icon: LocationOn,
    label: 'Locations',
    description: 'Create & assign office locations',
    color: '#B45309',
    bg: '#FBF6E7',
    accent: '#E2B93B',
    border: 'rgba(228,185,59,0.35)',
  },
];

/* ─────────────────────────────────────────────────────────────
   Animated Create Dropdown
───────────────────────────────────────────────────────────── */
const CreateDropdown = () => {
  const [open, setOpen] = useState(false);
  const ref = useRef(null);
  const navigate = useNavigate();

  /* close on outside click */
  useEffect(() => {
    const handler = (e) => {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false);
    };
    document.addEventListener('mousedown', handler);
    return () => document.removeEventListener('mousedown', handler);
  }, []);

  const handleAction = (key) => {
    setOpen(false);
    navigate(`/users?open=${key}`);
  };

  return (
    <Box ref={ref} sx={{ position: 'relative', display: 'inline-block' }}>
      {/* Trigger button */}
      <motion.button
        onClick={() => setOpen((v) => !v)}
        whileHover={{ scale: 1.03 }}
        whileTap={{ scale: 0.97 }}
        style={{
          display: 'flex',
          alignItems: 'center',
          gap: 8,
          padding: '10px 20px',
          borderRadius: 12,
          border: 'none',
          cursor: 'pointer',
          fontFamily: 'inherit',
          fontWeight: 700,
          fontSize: '0.88rem',
          letterSpacing: '0.02em',
          background: 'linear-gradient(135deg, #27235C 0%, #4F4BA8 100%)',
          color: '#fff',
          boxShadow: open
            ? '0 0 0 3px rgba(79,75,168,0.3), 0 8px 24px rgba(39,35,92,0.35)'
            : '0 4px 14px rgba(39,35,92,0.35)',
          transition: 'box-shadow 0.2s',
        }}
      >
        <motion.span
          animate={{ rotate: open ? 45 : 0 }}
          transition={{ duration: 0.22, ease: 'easeInOut' }}
          style={{ display: 'flex', alignItems: 'center' }}
        >
          <Add sx={{ fontSize: 20, color: '#fff' }} />
        </motion.span>
        Create
      </motion.button>

      {/* Dropdown panel */}
      <AnimatePresence>
        {open && (
          <motion.div
            key="dropdown"
            initial={{ opacity: 0, y: -8, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -8, scale: 0.96 }}
            transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
            style={{
              position: 'absolute',
              top: 'calc(100% + 10px)',
              right: 0,
              zIndex: 1400,
              background: '#fff',
              borderRadius: 16,
              boxShadow:
                '0 20px 60px rgba(0,0,0,0.14), 0 4px 16px rgba(0,0,0,0.08)',
              padding: '10px',
              width: 252,
              border: '1px solid rgba(0,0,0,0.06)',
            }}
          >
            {/* Arrow notch */}
            <Box sx={{
              position: 'absolute',
              top: -6,
              right: 22,
              width: 12,
              height: 12,
              background: '#fff',
              border: '1px solid rgba(0,0,0,0.06)',
              borderRight: 'none',
              borderBottom: 'none',
              transform: 'rotate(45deg)',
              borderRadius: '2px 0 0 0',
            }} />

            <Box sx={{
              px: 1, pb: 1, pt: 0.5,
              fontSize: '0.68rem',
              fontWeight: 700,
              letterSpacing: '0.08em',
              textTransform: 'uppercase',
              color: '#9CA3AF',
            }}>
              Quick Actions
            </Box>

            {CREATE_ACTIONS.map((item, i) => {
              const Icon = item.icon;
              return (
                <motion.div
                  key={item.key}
                  initial={{ opacity: 0, x: -8 }}
                  animate={{ opacity: 1, x: 0 }}
                  transition={{ delay: i * 0.05, duration: 0.18 }}
                >
                  <Box
                    onClick={() => handleAction(item.key)}
                    sx={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: 1.5,
                      px: 1.5,
                      py: 1.25,
                      borderRadius: 2.5,
                      cursor: 'pointer',
                      transition: 'all 0.15s ease',
                      border: '1px solid transparent',
                      '&:hover': {
                        background: item.bg,
                        border: `1px solid ${item.border}`,
                        transform: 'translateX(2px)',
                      },
                    }}
                  >
                    {/* Icon bubble */}
                    <Box sx={{
                      width: 36,
                      height: 36,
                      borderRadius: 2,
                      background: item.bg,
                      border: `1.5px solid ${item.border}`,
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      flexShrink: 0,
                    }}>
                      <Icon sx={{ fontSize: 18, color: item.color }} />
                    </Box>

                    {/* Text */}
                    <Box>
                      <Box sx={{
                        fontSize: '0.82rem',
                        fontWeight: 700,
                        color: item.color,
                        lineHeight: 1.2,
                      }}>
                        {item.label}
                      </Box>
                      <Box sx={{
                        fontSize: '0.72rem',
                        color: '#6B7280',
                        mt: 0.2,
                        lineHeight: 1.3,
                      }}>
                        {item.description}
                      </Box>
                    </Box>
                  </Box>
                </motion.div>
              );
            })}
          </motion.div>
        )}
      </AnimatePresence>
    </Box>
  );
};

/* ─────────────────────────────────────────────────────────────
   Dashboard Page
───────────────────────────────────────────────────────────── */
const DashboardPage = () => {
  const [users, setUsers] = useState([]);
  const [roles, setRoles] = useState([]);
  const [userRolesMap, setUserRolesMap] = useState({});
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const load = async () => {
      try {
        const [uRes, rRes] = await Promise.allSettled([
          userApi.getAllUsers(),
          roleApi.getAllRoles(),
        ]);

        const u =
          uRes.status === 'fulfilled'
            ? uRes.value.data?.content || uRes.value.data || []
            : [];

        const r =
          rRes.status === 'fulfilled'
            ? rRes.value.data || []
            : [];

        const usersList = Array.isArray(u) ? u : [];

        setUsers(usersList);
        setRoles(Array.isArray(r) ? r : []);

        const results = await Promise.all(
          usersList.map(async (user) => {
            try {
              const res = await roleApi.getRolesForUser(user.id);
              return { userId: user.id, roles: res.data || [] };
            } catch {
              return { userId: user.id, roles: [] };
            }
          })
        );

        const map = {};
        results.forEach((r) => {
          map[r.userId] = r.roles;
        });

        setUserRolesMap(map);
      } catch (error) {
        console.error('Dashboard load failed:', error);
        setUsers([]);
        setRoles([]);
        setUserRolesMap({});
      } finally {
        setLoading(false);
      }
    };

    load();
  }, []);

  const getRoleName = (r) => r?.name || r?.roleName || r;

  const EXCLUDED_ROLES = new Set([
    'APPROVAL_MANAGER_L1',
    'APPROVAL_MANAGER_L2',
    'RESOURCE_OWNER',
  ]);

  const displayRoleCount = roles.filter(
    (r) => !EXCLUDED_ROLES.has(getRoleName(r))
  ).length;

  const total    = users.length;
  const active   = users.filter((u) => u.status === 'ACTIVE').length;
  const disabled = users.filter((u) => u.status === 'DISABLED').length;
  const pending  = users.filter((u) => u.status === 'PENDINGACTIVATION').length;

  const cards = [
    {
      label: 'Total Users',
      value: total,
      color: '#27235C',
      bg: '#EEF0FF',
      trend: 1,
      trendLabel: `${pending} pending activation`,
    },
    {
      label: 'Active Users',
      value: active,
      color: '#24A148',
      bg: '#ECFDF5',
      trend: 1,
      trendLabel: total
        ? `${Math.round((active / total) * 100)}% of total`
        : '',
    },
    {
      label: 'Disabled Users',
      value: disabled,
      color: '#E01950',
      bg: '#FFF1F3',
      trend: disabled > 0 ? -1 : 0,
      trendLabel: disabled ? `${disabled} disabled` : 'None disabled',
    },
    {
      label: 'Total Roles',
      value: displayRoleCount,
      color: '#97247E',
      bg: '#FDF4FB',
      trend: 0,
      trendLabel: 'System roles',
    },
  ];

  if (loading) {
    return <Box sx={{ p: 3 }}>Loading dashboard...</Box>;
  }

  return (
    <Box sx={{ bgcolor: '#F0F2F8', minHeight: '100vh', p: { xs: 2, md: 3 } }}>
      {/* ── Header row with Create dropdown ── */}
      <Box sx={{
        display: 'flex',
        alignItems: 'flex-start',
        justifyContent: 'space-between',
        flexWrap: 'wrap',
        gap: 2,
        mb: 0.5,
      }}>
        <PageHeader
          title="Dashboard"
          subtitle="Overview of users, roles, and access activity"
          breadcrumbs={[{ label: 'Dashboard' }]}
        />
        {/* Dropdown sits top-right; z-index keeps it above cards */}
        <Box sx={{ pt: { xs: 0, md: 1 }, zIndex: 10 }}>
          <CreateDropdown />
        </Box>
      </Box>

      {/* ── Stats Cards ── */}
      <Grid container spacing={2} sx={{ mb: 3 }}>
        {cards.map((card) => (
          <Grid item xs={12} sm={6} lg={3} key={card.label}>
            <StatsCard
              label={card.label}
              value={card.value}
              color={card.color}
              bg={card.bg}
              trend={card.trend}
              trendLabel={card.trendLabel}
            />
          </Grid>
        ))}
      </Grid>

      {/* ── Charts ── */}
      <Grid container spacing={2.5} sx={{ mb: 2.5 }}>
        <Grid item xs={12} md={7}>
          <UserOverviewChart users={users} />
        </Grid>
        <Grid item xs={12} md={5}>
          <RoleDistributionChart
            users={users}
            userRolesMap={userRolesMap}
          />
        </Grid>
      </Grid>

      {/* ── Recent Activity ── */}
      <Grid container>
        <Grid item xs={12}>
          <RecentActivityPanel users={users} roles={roles} />
        </Grid>
      </Grid>
    </Box>
  );
};

export default DashboardPage;
