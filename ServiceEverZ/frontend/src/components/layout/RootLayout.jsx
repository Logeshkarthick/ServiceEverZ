// src/components/layout/RootLayout.jsx
import React, { useState } from 'react';
import { Outlet } from 'react-router-dom';
import { Box, useMediaQuery, useTheme } from '@mui/material';
import Sidebar, { SIDEBAR_WIDTH, COLLAPSED_W } from './Sidebar';
import Navbar from './Navbar';
 
const RootLayout = () => {
  const theme    = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down('md'));
  const [open, setOpen]       = useState(true);
  const [mobileOpen, setMob]  = useState(false);
 
  const toggleSidebar = () => {
    if (isMobile) setMob((p) => !p);
    else setOpen((p) => !p);
  };
 
  const sidebarW = isMobile ? 0 : (open ? SIDEBAR_WIDTH : COLLAPSED_W);
 
  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', backgroundColor: '#F4F5F9' }}>
      <Sidebar
        open={open}
        mobileOpen={mobileOpen}
        onMobileClose={() => setMob(false)}
      />
      <Box
        component="main"
        sx={{
          flexGrow: 1,
          // minWidth:0 lets this flex child shrink to the space beside the sidebar.
          // Without it, a wide table (e.g. User Management) forces <main> wider than
          // the viewport and the whole page scrolls/jumps left-right.
          minWidth: 0,
          transition: theme.transitions.create('margin-left', { duration: 250 }),
          display: 'flex', flexDirection: 'column',
          minHeight: '100vh',
        }}
      >
        <Navbar onMenuToggle={toggleSidebar} />
        <Box sx={{ flexGrow: 1, minWidth: 0, p: { xs: 2, md: 3 }, pt: { xs: 9.5, md: 10 } }}>
          <Outlet />
        </Box>
      </Box>
    </Box>
  );
};
 
export default RootLayout;
 