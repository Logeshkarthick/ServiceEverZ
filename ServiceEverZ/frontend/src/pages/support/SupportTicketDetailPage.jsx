import React, { useEffect, useState, useRef, useCallback } from 'react';
import { createPortal } from 'react-dom';
import InternalNotesPanel from '../../components/collaboration/InternalNotesPanel';
import {
  Box, Paper, Typography, Stack, Tab, Tabs, Divider,
  TextField, Button, CircularProgress, Avatar, Chip, Alert,
  Dialog, DialogTitle, DialogContent, DialogActions,
  IconButton, Tooltip, Badge, LinearProgress, Skeleton,
  Menu, MenuItem, Fade, Collapse, Switch, FormControlLabel
} from '@mui/material';
import ArrowBackIcon from '@mui/icons-material/ArrowBack';
import SendIcon from '@mui/icons-material/Send';
import TimerIcon from '@mui/icons-material/Timer';
import PauseCircleIcon from '@mui/icons-material/PauseCircle';
import ErrorOutlineIcon from '@mui/icons-material/ErrorOutline';
import ChatBubbleOutlineIcon from '@mui/icons-material/ChatBubbleOutline';
import HistoryIcon from '@mui/icons-material/History';
import EditIcon from '@mui/icons-material/Edit';
import PersonAddIcon from '@mui/icons-material/PersonAdd';
import CheckCircleIcon from '@mui/icons-material/CheckCircle';
import CloseIcon from '@mui/icons-material/Close';
import ReplayIcon from '@mui/icons-material/Replay';
import ForwardToInboxIcon from '@mui/icons-material/ForwardToInbox';
import StickyNote2Icon from '@mui/icons-material/StickyNote2';
import ReplyIcon from '@mui/icons-material/Reply';
import AssignmentIcon from '@mui/icons-material/Assignment';
import TaskAltIcon from '@mui/icons-material/TaskAlt';
import AlarmIcon from '@mui/icons-material/Alarm';
import ThumbUpAltIcon from '@mui/icons-material/ThumbUpAlt';
import WorkIcon from '@mui/icons-material/Work';
import MoreHorizIcon from '@mui/icons-material/MoreHoriz';
import AttachFileIcon from '@mui/icons-material/AttachFile';
import LinkIcon from '@mui/icons-material/Link';
import PersonIcon from '@mui/icons-material/Person';
import FlagIcon from '@mui/icons-material/Flag';
import AccessTimeIcon from '@mui/icons-material/AccessTime';
import GroupIcon from '@mui/icons-material/Group';
import WarningAmberIcon from '@mui/icons-material/WarningAmber';
import StorageIcon from '@mui/icons-material/Storage';
import TimelineIcon from '@mui/icons-material/Timeline';
import { useNavigate, useParams } from 'react-router-dom';
import toast from '../../utils/toast';
import {
  getTicketById,
  getTicketComments,
  getTicketHistory,
  addComment,
  getTicketSla,
  updateTicketStatus,
  reopenTicket,
  pauseTicket,
  resumeTicket,
  editComment,
  toggleCommentReaction,
  getTicketCommentsForUser,
} from '../../api/ticketApi';
import TicketStatusChip from '../../components/common/TicketStatusChip';
import { updateAllowUserReply } from '../../api/ticketApi';
import { InputAdornment } from '@mui/material';
import PlayArrowIcon from '@mui/icons-material/PlayArrow';
import DownloadIcon from '@mui/icons-material/Download';
import ReplyAllIcon from '@mui/icons-material/ReplyAll';
import { triggerFeedback } from '../../api/csatApi';
import { useAuth } from '../../context/AuthContext';
import TicketHierarchyPanel from '../../components/tickets/TicketHierarchyPanel';
import TicketRelationshipsPanel from '../../components/tickets/TicketRelationshipsPanel';
import SplitTicketDialog from '../../components/tickets/SplitTicketDialog';
import { positionalKeys } from 'framer-motion';
import { TicketAutoCloseState } from '../../components/itsm/AutoCloseConfigPanel';
import ResolveSection from './ResolutionSection';

/* ─── Constants ─────────────────────────────────────────────── */
const PRIORITY_CONFIG = {
  LOW: { color: '#24A148', bg: '#EDFAF2', border: '#B7EAC9', dot: '🟢' },
  MEDIUM: { color: '#E2B93B', bg: '#FDF8EC', border: '#F0DFA0', dot: '🟡' },
  HIGH: { color: '#E85D26', bg: '#FEF0EB', border: '#F8C4A9', dot: '🟠' },
  CRITICAL: { color: '#E01950', bg: '#FDEDF2', border: '#F4A7BB', dot: '🔴' },
};

const STATUS_ACTIONS = {
  OPEN: ['assign', 'inprogress', 'resolve', 'close'],
  ASSIGNED: ['inprogress', 'resolve', 'close'],
  IN_PROGRESS: ['resolve', 'close', 'onhold'],
  ON_HOLD: ['inprogress', 'resolve', 'close'],
  PENDING_USER_ACK: ['close'],
  RESOLVED: ['close', 'reopen'],
  CLOSED: ['reopen'],
  REOPENED: ['assign', 'inprogress', 'resolve', 'close'],
};

const COMMENT_ALLOWED = ['OPEN', 'ASSIGNED', 'IN_PROGRESS', 'ON_HOLD', 'REOPENED'];
const fmtDate = (d) => d ? new Date(d).toLocaleString('en-US', { month: 'short', day: 'numeric', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : '—';
const fmtShortDate = (d) => d ? new Date(d).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }) : '—';

function pad(n) { return String(n).padStart(2, '0'); }
function formatDuration(totalSeconds) {
  const abs = Math.abs(totalSeconds);
  const h = Math.floor(abs / 3600);
  const m = Math.floor((abs % 3600) / 60);
  const s = abs % 60;
  const sign = totalSeconds < 0 ? '-' : '';
  return `${sign}${h > 0 ? `${pad(h)}h ` : ''}${pad(m)}m ${pad(s)}s`;
}

/* ─── Sub-components ─────────────────────────────────────────── */
function PriorityBadge({ priority }) {
  const cfg = PRIORITY_CONFIG[priority] || PRIORITY_CONFIG.MEDIUM;
  return (
    <Box sx={{
      display: 'inline-flex', alignItems: 'center', gap: 0.6,
      px: 1.2, py: 0.35, borderRadius: '6px',
      backgroundColor: cfg.bg, border: `1px solid ${cfg.border}`,
    }}>
      <Box sx={{ width: 7, height: 7, borderRadius: '50%', backgroundColor: cfg.color }} />
      <Typography sx={{ fontSize: '0.72rem', fontWeight: 700, color: cfg.color, textTransform: 'uppercase', letterSpacing: '0.06em' }}>
        {priority || 'Medium'}
      </Typography>
    </Box>
  );
}

function SidebarMetaRow({ icon, label, value, valueColor }) {
  return (
    <Stack direction="row" spacing={1.5} alignItems="flex-start" sx={{ py: 0.8 }}>
      <Box sx={{ color: '#9CA3AF', mt: 0.15, flexShrink: 0, display: 'flex' }}>{icon}</Box>
      <Box sx={{ flex: 1, minWidth: 0 }}>
        <Typography sx={{ fontSize: '0.7rem', color: '#9CA3AF', textTransform: 'uppercase', letterSpacing: '0.06em', mb: 0.2 }}>
          {label}
        </Typography>
        <Typography sx={{ fontSize: '0.82rem', fontWeight: 600, color: valueColor || '#1F2937', wordBreak: 'break-word' }}>
          {value || '—'}
        </Typography>
      </Box>
    </Stack>
  );
}

const REACTION_OPTIONS = [
  { key: 'LIKE',         emoji: '👍', label: 'Like' },
  { key: 'ACKNOWLEDGED', emoji: '✅', label: 'Acknowledged' },
  { key: 'THANKS',       emoji: '🙏', label: 'Thanks' },
];

// ── EmojiPickerPortal ──────────────────────────────────────────────────────────
// Renders the emoji picker pill into document.body via a React Portal so it
// is never clipped or obscured by any ancestor overflow/stacking context.
// Uses position:fixed so scrollY/scrollX are irrelevant — viewport coords only.

function EmojiPickerPortal({ anchorRef, commentId, myReactions = [], onToggle, isOwnMessage, visible, onPickerMouseEnter, onPickerMouseLeave }) {
  const activeKey = myReactions?.[0] ?? null;
  const [style, setStyle] = React.useState(null);

  React.useLayoutEffect(() => {
    if (!visible || !anchorRef.current) { setStyle(null); return; }

    const rect = anchorRef.current.getBoundingClientRect();
    const PILL_H = 44;
    const GAP    = 6;

    // Prefer above the bubble; drop below only when there is no room
    const placeAbove = rect.top >= PILL_H + GAP;
    const top  = placeAbove ? rect.top - PILL_H - GAP : rect.bottom + GAP;

    // Align pill to the right edge of own-messages, left edge of others
    const posStyle = isOwnMessage
      ? { right: window.innerWidth - rect.right }   // right-anchor
      : { left: rect.left };                         // left-anchor

    setStyle({ top, ...posStyle, placeAbove });
  }, [visible, anchorRef, isOwnMessage]);

  if (!visible || !style) return null;

  const slideDir = style.placeAbove ? '8px' : '-8px';

  return createPortal(
    <Box
      onMouseEnter={onPickerMouseEnter}
      onMouseLeave={onPickerMouseLeave}
      sx={{
        position: 'fixed',
        top:   style.top,
        left:  style.left  !== undefined ? style.left  : 'unset',
        right: style.right !== undefined ? style.right : 'unset',
        display: 'flex',
        alignItems: 'center',
        gap: '2px',
        px: '8px',
        py: '4px',
        borderRadius: '20px',
        backgroundColor: '#FFFFFF',
        boxShadow: '0 4px 20px rgba(0,0,0,0.15)',
        border: '1px solid #E5E7EB',
        zIndex: 9999,
        pointerEvents: 'auto',
        animation: 'pickerFade 0.15s ease forwards',
        '@keyframes pickerFade': {
          from: { opacity: 0, transform: `translateY(${slideDir})` },
          to:   { opacity: 1, transform: 'translateY(0)' },
        },
      }}
    >
      {REACTION_OPTIONS.map(({ key, emoji, label }) => {
        const isActive = activeKey === key;
        return (
          <Box
            key={key}
            title={label}
            onClick={(e) => { e.stopPropagation(); onToggle(commentId, key); onPickerMouseLeave?.(); }}
            sx={{
              fontSize: '1.4rem',
              lineHeight: 1,
              px: '5px',
              py: '3px',
              borderRadius: '50%',
              cursor: 'pointer',
              userSelect: 'none',
              transition: 'transform 0.12s ease, background 0.12s ease',
              backgroundColor: isActive ? '#EEF0FB' : 'transparent',
              outline: isActive ? '2px solid #27235C' : 'none',
              outlineOffset: '1px',
              '&:hover': { transform: 'scale(1.4)', backgroundColor: '#F3F4F6' },
            }}
          >
            {emoji}
          </Box>
        );
      })}
    </Box>,
    document.body
  );
}

// ── ReactionBadges ─────────────────────────────────────────────────────────────
// Always-visible reaction count badges rendered in normal flow below the bubble.
function ReactionBadges({ commentId, reactionCounts = {}, myReactions = [], onToggle, isOwnMessage }) {
  const activeKey    = myReactions?.[0] ?? null;
  const hasReactions = REACTION_OPTIONS.some(({ key }) => (reactionCounts[key] ?? 0) > 0);
  if (!hasReactions) return null;

  return (
    <Box
      sx={{
        display: 'flex',
        gap: 0.5,
        flexWrap: 'wrap',
        mt: 0.75,
        justifyContent: isOwnMessage ? 'flex-end' : 'flex-start',
      }}
    >
      {REACTION_OPTIONS.map(({ key, emoji }) => {
        const count    = reactionCounts[key] ?? 0;
        if (count === 0) return null;
        const isActive = activeKey === key;
        return (
          <Box
            key={key}
            onClick={() => onToggle(commentId, key)}
            title={`${count} reaction${count !== 1 ? 's' : ''}`}
            sx={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 0.4,
              px: 0.8,
              py: 0.2,
              borderRadius: '10px',
              fontSize: '0.85rem',
              cursor: 'pointer',
              userSelect: 'none',
              border: `1.5px solid ${isActive ? '#27235C' : '#E5E7EB'}`,
              backgroundColor: isActive ? '#EEF0FB' : '#F9FAFB',
              transition: 'all 0.15s ease',
              '&:hover': { borderColor: '#27235C', backgroundColor: '#EEF0FB' },
            }}
          >
            <span>{emoji}</span>
            <Typography component="span" sx={{ fontSize: '0.75rem', fontWeight: 600, color: isActive ? '#27235C' : '#6B7280', lineHeight: 1 }}>
              {count}
            </Typography>
          </Box>
        );
      })}
    </Box>
  );
}

function CommentBubble({ comment, isOwnMessage, userId, onEdit, onToggleReaction }) {
  const [editMode, setEditMode]         = React.useState(false);
  const [editText, setEditText]         = React.useState(comment.comment);
  const [saving,   setSaving]           = React.useState(false);
  const [isHovered, setIsHovered]       = useState(false);
  const bubbleRef                       = useRef(null); // anchor for portal picker
  const leaveTimerRef                   = useRef(null); // debounce leave so picker stays open

  const handleMouseEnter = () => {
    clearTimeout(leaveTimerRef.current);
    setIsHovered(true);
  };
  const handleMouseLeave = () => {
    // 200 ms grace period — lets the user move mouse from bubble to the picker pill
    leaveTimerRef.current = setTimeout(() => setIsHovered(false), 200);
  };
  // Clean up on unmount
  React.useEffect(() => () => clearTimeout(leaveTimerRef.current), []);

  // 15-min edit window check (client-side guard; server also enforces)
  const canEdit = isOwnMessage && (() => {
    const created = new Date(comment.createdAt);
    return Date.now() - created.getTime() < 15 * 60 * 1000;
  })();

  const handleSave = async () => {
    if (!editText.trim()) return;
    setSaving(true);
    try {
      await onEdit(comment.id, editText.trim());
      setEditMode(false);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Stack
      direction="row"
      spacing={1.5}
      sx={{
        width: '100%',
        mb: 2.5,
        justifyContent: isOwnMessage ? 'flex-end' : 'flex-start',
      }}
    >
      {!isOwnMessage && (
        <Avatar
          sx={{
            width: 34,
            height: 34,
            flexShrink: 0,
            background: 'linear-gradient(135deg, #97247E 0%, #C45AA8 100%)',
            fontSize: '0.78rem',
            fontWeight: 700,
          }}
        >
          {comment.authorName?.[0]?.toUpperCase() ?? 'U'}
        </Avatar>
      )}

      {/* Entire message column is the hover zone */}
      <Box
        sx={{ maxWidth: '75%', minWidth: 120 }}
        onMouseEnter={handleMouseEnter}
        onMouseLeave={handleMouseLeave}
      >
        {/* Author + timestamp */}
        <Box sx={{ mb: 0.8 }}>
          <Typography
            sx={{
              fontSize: '0.8rem',
              fontWeight: 700,
              color: '#1F2937',
              textAlign: isOwnMessage ? 'right' : 'left',
            }}
          >
            {comment.authorName}
          </Typography>
          <Typography
            sx={{
              fontSize: '0.72rem',
              color: '#9CA3AF',
              mt: 0.2,
              textAlign: isOwnMessage ? 'right' : 'left',
            }}
          >
            {fmtDate(comment.createdAt)}
            {comment.edited && (
              <Box
                component="span"
                sx={{ ml: 0.8, color: '#B0B7C3', fontStyle: 'italic' }}
              >
                (edited {fmtDate(comment.editedAt)})
              </Box>
            )}
          </Typography>
        </Box>

        {/* Bubble (ref used as anchor for portal picker) */}
        <Box ref={bubbleRef} sx={{ position: 'relative' }}>
          {/* Comment body / edit mode */}
          <Box
            sx={{
              p: 1.8,
              borderRadius: isOwnMessage ? '12px 4px 12px 12px' : '4px 12px 12px 12px',
              backgroundColor: isOwnMessage ? '#EEF0FB' : '#FFFFFF',
              border: `1px solid ${isOwnMessage ? '#C7C9E8' : '#E5E7EB'}`,
              boxShadow: isHovered ? '0 2px 8px rgba(0,0,0,0.10)' : '0 1px 4px rgba(0,0,0,0.05)',
              transition: 'box-shadow 0.15s ease',
            }}
          >
            {editMode ? (
              <Stack spacing={1}>
                <TextField
                  multiline
                  minRows={2}
                  maxRows={6}
                  value={editText}
                  onChange={(e) => setEditText(e.target.value)}
                  size="small"
                  fullWidth
                  autoFocus
                  sx={{ '& .MuiOutlinedInput-root': { fontSize: '0.85rem', borderRadius: '8px' } }}
                />
                <Stack direction="row" spacing={1} justifyContent="flex-end">
                  <Button
                    size="small"
                    variant="outlined"
                    onClick={() => { setEditMode(false); setEditText(comment.comment); }}
                    sx={{ fontSize: '0.75rem', borderRadius: '6px' }}
                  >
                    Cancel
                  </Button>
                  <Button
                    size="small"
                    variant="contained"
                    onClick={handleSave}
                    disabled={saving || !editText.trim()}
                    sx={{ fontSize: '0.75rem', borderRadius: '6px', backgroundColor: '#27235C', '&:hover': { backgroundColor: '#1B193F' } }}
                  >
                    {saving ? 'Saving…' : 'Save'}
                  </Button>
                </Stack>
              </Stack>
            ) : (
              <Box>
                <Typography sx={{ fontSize: '0.85rem', whiteSpace: 'pre-wrap', lineHeight: 1.6, color: '#374151' }}>
                  {comment.comment}
                </Typography>
                {/* Edit link — only own comments within 15 min */}
                {canEdit && !editMode && (
                  <Box
                    onClick={() => setEditMode(true)}
                    sx={{
                      mt: 0.5,
                      fontSize: '0.72rem',
                      color: '#9CA3AF',
                      cursor: 'pointer',
                      textAlign: 'right',
                      '&:hover': { color: '#27235C', textDecoration: 'underline' },
                    }}
                  >
                    Edit
                  </Box>
                )}
              </Box>
            )}
          </Box>

          {/* Portal picker — floats above/below the bubble, never overlaps text */}
          <EmojiPickerPortal
            anchorRef={bubbleRef}
            commentId={comment.id}
            myReactions={comment.myReactions}
            onToggle={onToggleReaction}
            isOwnMessage={isOwnMessage}
            visible={isHovered}
            onPickerMouseEnter={handleMouseEnter}
            onPickerMouseLeave={handleMouseLeave}
          />
        </Box>

        {/* Reaction badges — always visible in normal flow below the bubble */}
        <ReactionBadges
          commentId={comment.id}
          reactionCounts={comment.reactionCounts}
          myReactions={comment.myReactions}
          onToggle={onToggleReaction}
          isOwnMessage={isOwnMessage}
        />
      </Box>

      {isOwnMessage && (
        <Avatar
          sx={{
            width: 34,
            height: 34,
            flexShrink: 0,
            background: 'linear-gradient(135deg, #27235C 0%, #524F7D 100%)',
            fontSize: '0.78rem',
            fontWeight: 700,
          }}
        >
          {comment.authorName?.[0]?.toUpperCase() ?? 'M'}
        </Avatar>
      )}
    </Stack>
  );
}

/* ─── Modern Connected History Row Component ───────────────────── */
function InteractiveHistoryRow({ event, isLast, index, prevStatus }) {
  const createdAt = new Date(event.createdAt);
  const date = createdAt.toLocaleDateString('en-US', { day: '2-digit', month: 'short', year: 'numeric' });
  const time = createdAt.toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit' });
  
  const isSystem = event.changedBy === 0;
  const actor = isSystem ? 'System Engine' : event.createdByName || 'Support Agent';

  return (
    <Box sx={{ display: 'flex', position: 'relative' }}>
      
      {/* Dynamic Connector Track and Pipeline Nodes */}
      <Stack alignItems="center" sx={{ mr: 3, flexShrink: 0 }}>
        <Box
          sx={{
            width: 32,
            height: 32,
            borderRadius: '50%',
            backgroundColor: isSystem ? '#F1F5F9' : '#EEF2FF',
            border: `2px solid ${isSystem ? '#94A3B8' : '#4F46E5'}`,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            color: isSystem ? '#64748B' : '#4F46E5',
            zIndex: 2,
            boxShadow: '0 2px 8px rgba(0,0,0,0.04)',
            transition: 'all 0.2s ease',
          }}
        >
          {isSystem ? <StorageIcon sx={{ fontSize: 15 }} /> : <PersonIcon sx={{ fontSize: 16 }} />}
        </Box>

        {!isLast && (
          <Box
            sx={{
              width: 2,
              flexGrow: 1,
              background: `linear-gradient(to bottom, ${isSystem ? '#94A3B8' : '#4F46E5'} 0%, #E2E8F0 100%)`,
              my: 0.5,
              minHeight: 50,
            }}
          />
        )}
      </Stack>

      {/* Interactive Activity Box Card */}
      <Paper
        elevation={0}
        sx={{
          flex: 1,
          p: 2,
          mb: isLast ? 0 : 3,
          borderRadius: '12px',
          border: '1px solid #E2E8F0',
          backgroundColor: '#FFF',
          transition: 'all 0.25s cubic-bezier(0.4, 0, 0.2, 1)',
          '&:hover': {
            borderColor: isSystem ? '#64748B' : '#4F46E5',
            transform: 'translateX(4px)',
            boxShadow: '0 4px 12px rgba(0,0,0,0.03)'
          }
        }}
      >
        <Stack direction={{ xs: 'column', sm: 'row' }} justifyContent="space-between" alignItems={{ xs: 'flex-start', sm: 'center' }} spacing={1} sx={{ mb: 1 }}>
          <Stack direction="row" spacing={1} alignItems="center">
            <Typography sx={{ fontSize: '0.8rem', fontWeight: 700, color: '#1E293B' }}>
              {actor}
            </Typography>
            <Chip 
              label={isSystem ? 'Automated' : 'Agent Action'} 
              size="small" 
              sx={{ 
                height: 18, 
                fontSize: '0.65rem', 
                fontWeight: 600,
                backgroundColor: isSystem ? '#F8FAFC' : '#EFF6FF',
                color: isSystem ? '#64748B' : '#2563EB'
              }} 
            />
          </Stack>
          <Typography sx={{ fontSize: '0.72rem', color: '#94A3B8', fontWeight: 500 }}>
            {date} • {time}
          </Typography>
        </Stack>

        <Typography sx={{ fontSize: '0.85rem', color: '#334155', fontWeight: 500, mb: 1.5, lineHeight: 1.5 }}>
          {event.remarks}
        </Typography>

        {/* Dynamic State Pipeline Transition Badge */}
        {event.status && (
          <Stack direction="row" alignItems="center" spacing={1} sx={{ mt: 1 }}>
            <Typography variant="caption" sx={{ color: '#94A3B8', fontWeight: 600, textTransform: 'uppercase', fontSize: '0.68rem' }}>
              State Progression:
            </Typography>
            <Stack direction="row" alignItems="center" spacing={0.8}>
              {prevStatus && prevStatus !== event.status && (
                <>
                  <span style={{ fontSize: '0.72rem', color: '#64748B', fontWeight: 700, opacity: 0.7 }}>
                    {prevStatus.replace('_', ' ')}
                  </span>
                  <Typography variant="caption" sx={{ color: '#94A3B8', fontWeight: 800 }}>➔</Typography>
                </>
              )}
              <TicketStatusChip status={event.status} />
            </Stack>
          </Stack>
        )}
      </Paper>
    </Box>
  );
}

/* ─── SLA Timer ─────────────────────────────────────────────── */
function SlaTimerCard({ ticket }) {
  const [secondsRemaining, setSecondsRemaining] = useState(null);
  const [slaData, setSlaData] = useState(null);
  const [loadingSla, setLoadingSla] = useState(true);
  const intervalRef = useRef(null);
  const isOnHold = ticket.status === 'ON_HOLD';

  const isResolved = ticket.status === 'RESOLVED';
  const isPaused = ticket.status === 'ON_HOLD';
  const isClosed = ticket.status === 'CLOSED';
  const noSlaStatus = isClosed || isResolved;

  useEffect(() => {
    if (noSlaStatus) { setLoadingSla(false); return; }
    getTicketSla(ticket.id)
      .then(({ data }) => { setSlaData(data); setSecondsRemaining(data.remainingSeconds ?? null); })
      .catch(() => { })
      .finally(() => setLoadingSla(false));
  }, [ticket.id, ticket.status]);

  useEffect(() => {
    if (isOnHold || secondsRemaining === null || noSlaStatus) { clearInterval(intervalRef.current); return; }
    intervalRef.current = setInterval(() => setSecondsRemaining(p => p !== null ? p - 1 : null), 1000);
    return () => clearInterval(intervalRef.current);
  }, [isOnHold, secondsRemaining === null, noSlaStatus]);

  if (noSlaStatus || loadingSla || !slaData) return null;

  const isBreached = secondsRemaining !== null && secondsRemaining < 0;
  const isWarning = !isBreached && secondsRemaining !== null && secondsRemaining < 3600;
  const timerColor = isBreached ? '#E01950' : isWarning ? '#E2B93B' : '#24A148';
  const timerBg = isBreached ? '#FDEDF2' : isWarning ? '#FDF8EC' : '#EDFAF2';

  const pct = slaData.totalSeconds
    ? Math.max(0, Math.min(100, (secondsRemaining / slaData.totalSeconds) * 100))
    : null;

  return (
    <Paper
      sx={{
        p: 2.5,
        borderRadius: '14px',
        border: `1.5px solid ${timerColor}20`,
        backgroundColor: timerBg,
        boxShadow: `0 4px 16px ${timerColor}18`,
      }}
    >
      <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1.5 }}>
        {isPaused ? (
          <PauseCircleIcon sx={{ color: '#9CA3AF', fontSize: 18 }} />
        ) : isBreached ? (
          <WarningAmberIcon sx={{ color: '#E01950', fontSize: 18 }} />
        ) : (
          <TimerIcon sx={{ color: timerColor, fontSize: 18 }} />
        )}
        <Typography
          sx={{
            fontWeight: 700,
            color: '#374151',
            fontSize: '0.75rem',
            textTransform: 'uppercase',
            letterSpacing: '0.08em',
          }}
        >
          SLA Countdown
        </Typography>
        <Box sx={{ ml: 'auto !important' }}>
          <Chip
            label={isBreached ? 'Breached' : isWarning ? 'Warning' : isPaused ? 'Paused' : 'On Track'}
            size="small"
            sx={{
              height: 18,
              fontSize: '0.6rem',
              fontWeight: 700,
              backgroundColor: `${timerColor}20`,
              color: timerColor,
            }}
          />
        </Box>
      </Stack>

      <Typography
        sx={{
          fontSize: '1.7rem',
          fontWeight: 800,
          color: timerColor,
          letterSpacing: '0.03em',
          fontFamily: '"JetBrains Mono", monospace',
          lineHeight: 1,
        }}
      >
        {secondsRemaining !== null ? formatDuration(secondsRemaining) : '—'}
      </Typography>

      {pct !== null && (
        <Box sx={{ mt: 1.5 }}>
          <LinearProgress
            variant="determinate"
            value={isBreached ? 100 : pct}
            sx={{
              height: 5,
              borderRadius: 3,
              backgroundColor: `${timerColor}25`,
              '& .MuiLinearProgress-bar': { backgroundColor: timerColor, borderRadius: 3 },
            }}
          />
        </Box>
      )}

      <Divider sx={{ my: 1.5, borderColor: `${timerColor}25` }} />
      <Stack spacing={0.5}>
        <Stack direction="row" justifyContent="space-between">
          <Typography sx={{ fontSize: '0.72rem', color: '#6B7280' }}>Deadline</Typography>
          <Typography sx={{ fontSize: '0.72rem', fontWeight: 600, color: '#374151' }}>
            {fmtDate(slaData.deadline)}
          </Typography>
        </Stack>
        {slaData.policyName && (
          <Stack direction="row" justifyContent="space-between">
            <Typography sx={{ fontSize: '0.72rem', color: '#6B7280' }}>Policy</Typography>
            <Typography sx={{ fontSize: '0.72rem', fontWeight: 600, color: '#374151' }}>
              {slaData.policyName}
            </Typography>
          </Stack>
        )}
      </Stack>

      {isPaused && ticket.holdReason && (
        <Box sx={{ mt: 1.5, p: 1.2, borderRadius: '10px', backgroundColor: '#fff', border: '1px solid #E5E7EB' }}>
          <Typography sx={{ fontSize: '0.68rem', color: '#9CA3AF', textTransform: 'uppercase', letterSpacing: '0.06em', mb: 0.3 }}>
            Hold Reason
          </Typography>
          <Typography sx={{ fontSize: '0.78rem', color: '#374151', wordBreak: 'break-word' }}>
            {ticket.holdReason}
          </Typography>
        </Box>
      )}
    </Paper>
  );
}

/* ─── Reopen Modal ──────────────────────────────────────────── */
function ReopenModal({ open, onClose, onConfirm, loading }) {
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);

  const MIN_LENGTH = 20;
  const tooShort = reason.trim().length > 0 && reason.trim().length < MIN_LENGTH;
  const isEmpty = reason.trim().length === 0;
  const hasError = touched && (isEmpty || tooShort);

  const handleClose = () => { setReason(''); setTouched(false); onClose(); };
  const handleSubmit = () => {
    setTouched(true);
    if (isEmpty || tooShort) return;
    onConfirm(reason.trim());
    setReason('');
    setTouched(false);
  };

  return (
    <Dialog
      open={open}
      onClose={handleClose}
      maxWidth="sm"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: '16px',
          boxShadow: '0 20px 60px rgba(0,0,0,0.18)',
          border: '1px solid #E5E7EB',
        }
      }}
    >
      <DialogTitle sx={{ p: 0 }}>
        <Stack direction="row" alignItems="center" justifyContent="space-between"
          sx={{ px: 3, pt: 3, pb: 2, borderBottom: '1px solid #F3F4F6' }}>
          <Stack direction="row" spacing={1.5} alignItems="center">
            <Box sx={{
              width: 38, height: 38, borderRadius: '10px',
              backgroundColor: '#F8EDFB', display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <ReplayIcon sx={{ color: '#97247E', fontSize: 20 }} />
            </Box>
            <Box>
              <Typography sx={{ fontWeight: 700, fontSize: '1rem', color: '#111827' }}>
                Reopen Ticket
              </Typography>
              <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>
                Please provide a reason to reopen this ticket
              </Typography>
            </Box>
          </Stack>
          <IconButton onClick={handleClose} size="small" sx={{ color: '#9CA3AF' }}>
            <CloseIcon fontSize="small" />
          </IconButton>
        </Stack>
      </DialogTitle>

      <DialogContent sx={{ px: 3, pt: 2.5, pb: 1 }}>
        <Alert
          severity="info"
          icon={<ReplayIcon fontSize="small" />}
          sx={{
            mb: 2.5, borderRadius: '10px', fontSize: '0.82rem',
            backgroundColor: '#EFF6FF', color: '#1D4ED8',
            border: '1px solid #BFDBFE',
            '& .MuiAlert-icon': { color: '#3B82F6' },
          }}
        >
          Reopening this ticket will set its status back to <strong>Open</strong> and notify the assigned technician.
        </Alert>

        <Typography sx={{ fontSize: '0.83rem', fontWeight: 600, color: '#374151', mb: 1 }}>
          Reason for Reopening <Box component="span" sx={{ color: '#E01950' }}>*</Box>
        </Typography>

        <TextField
          multiline
          minRows={4}
          maxRows={8}
          fullWidth
          placeholder="Describe why this ticket needs to be reopened (minimum 20 characters)..."
          value={reason}
          onChange={e => { setReason(e.target.value); setTouched(true); }}
          error={hasError}
          helperText={
            hasError
              ? isEmpty
                ? 'A reason is required to reopen this ticket.'
                : `Reason is too short. Please enter at least ${MIN_LENGTH} characters (${reason.trim().length}/${MIN_LENGTH}).`
              : `${reason.trim().length} characters entered${reason.trim().length < MIN_LENGTH ? ` (minimum ${MIN_LENGTH})` : ''}`
          }
          FormHelperTextProps={{
            sx: {
              fontSize: '0.76rem',
              color: hasError ? '#E01950' : reason.trim().length >= MIN_LENGTH ? '#24A148' : '#9CA3AF',
              mt: 0.8,
            }
          }}
          sx={{
            '& .MuiOutlinedInput-root': {
              borderRadius: '10px',
              fontSize: '0.87rem',
              '&.Mui-error fieldset': { borderColor: '#E01950' },
              '&:not(.Mui-error) fieldset': {
                borderColor: reason.trim().length >= MIN_LENGTH ? '#24A148' : '#E5E7EB'
              },
            },
          }}
        />

        <Box sx={{ mt: 1.5 }}>
          <LinearProgress
            variant="determinate"
            value={Math.min(100, (reason.trim().length / MIN_LENGTH) * 100)}
            sx={{
              height: 3, borderRadius: 2,
              backgroundColor: '#F3F4F6',
              '& .MuiLinearProgress-bar': {
                backgroundColor: reason.trim().length >= MIN_LENGTH ? '#24A148' : '#E2B93B',
                borderRadius: 2,
              }
            }}
          />
        </Box>
      </DialogContent>

      <DialogActions sx={{ px: 3, py: 2.5, borderTop: '1px solid #F3F4F6', gap: 1 }}>
        <Button
          onClick={handleClose}
          variant="outlined"
          sx={{
            borderColor: '#E5E7EB', color: '#6B7280', borderRadius: '9px',
            '&:hover': { backgroundColor: '#F9FAFB', borderColor: '#D1D5DB' }
          }}
        >
          Cancel
        </Button>
        <Button
          onClick={handleSubmit}
          variant="contained"
          disabled={loading}
          startIcon={loading ? <CircularProgress size={14} color="inherit" /> : <ReplayIcon />}
          sx={{
            backgroundColor: '#97247E', borderRadius: '9px',
            '&:hover': { backgroundColor: '#7B1D68' },
            '&:disabled': { backgroundColor: '#D1D5DB' },
          }}
        >
          {loading ? 'Reopening…' : 'Reopen Ticket'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── Hold Modal ────────────────────────────────────────────── */
function HoldModal({ open, onClose, onConfirm, loading }) {
  const [reason, setReason] = useState('');
  const [touched, setTouched] = useState(false);

  const MIN_LENGTH = 10;
  const tooShort = reason.trim().length > 0 && reason.trim().length < MIN_LENGTH;
  const isEmpty = reason.trim().length === 0;
  const hasError = touched && (isEmpty || tooShort);

  const handleClose = () => { setReason(''); setTouched(false); onClose(); };
  const handleSubmit = () => {
    setTouched(true);
    if (isEmpty || tooShort) return;
    onConfirm(reason.trim());
    setReason('');
    setTouched(false);
  };

  return (
    <Dialog
      open={open}
      onClose={handleClose}
      maxWidth="sm"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: '16px',
          boxShadow: '0 20px 60px rgba(0,0,0,0.18)',
          border: '1px solid #E5E7EB',
        }
      }}
    >
      <DialogTitle sx={{ p: 0 }}>
        <Stack direction="row" alignItems="center" justifyContent="space-between"
          sx={{ px: 3, pt: 3, pb: 2, borderBottom: '1px solid #F3F4F6' }}>
          <Stack direction="row" spacing={1.5} alignItems="center">
            <Box sx={{
              width: 38, height: 38, borderRadius: '10px',
              backgroundColor: '#F3F4F6', display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <PauseCircleIcon sx={{ color: '#6B7280', fontSize: 20 }} />
            </Box>
            <Box>
              <Typography sx={{ fontWeight: 700, fontSize: '1rem', color: '#111827' }}>
                Hold SLA Timer
              </Typography>
              <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>
                Please provide a reason for putting this ticket on hold
              </Typography>
            </Box>
          </Stack>
          <IconButton onClick={handleClose} size="small" sx={{ color: '#9CA3AF' }}>
            <CloseIcon fontSize="small" />
          </IconButton>
        </Stack>
      </DialogTitle>

      <DialogContent sx={{ px: 3, pt: 2.5, pb: 1 }}>
        <Alert
          severity="info"
          icon={<PauseCircleIcon fontSize="small" />}
          sx={{
            mb: 2.5, borderRadius: '10px', fontSize: '0.82rem',
            backgroundColor: '#EFF6FF', color: '#1D4ED8',
            border: '1px solid #BFDBFE',
            '& .MuiAlert-icon': { color: '#3B82F6' },
          }}
        >
          The SLA timer will pause and the ticket status will change to <strong>On Hold</strong>.
          When resumed, the timer continues from where it was held — the hold duration is excluded
          from the SLA calculation. Your ITSM Manager will be able to see this reason.
        </Alert>

        <Typography sx={{ fontSize: '0.83rem', fontWeight: 600, color: '#374151', mb: 1 }}>
          Reason for Hold <Box component="span" sx={{ color: '#E01950' }}>*</Box>
        </Typography>

        <TextField
          multiline
          minRows={3}
          maxRows={6}
          fullWidth
          placeholder="Describe why this ticket needs to be put on hold (minimum 10 characters)..."
          value={reason}
          onChange={e => { setReason(e.target.value); setTouched(true); }}
          error={hasError}
          helperText={
            hasError
              ? isEmpty
                ? 'A reason is required to hold this ticket.'
                : `Reason is too short. Please enter at least ${MIN_LENGTH} characters (${reason.trim().length}/${MIN_LENGTH}).`
              : `${reason.trim().length} characters entered${reason.trim().length < MIN_LENGTH ? ` (minimum ${MIN_LENGTH})` : ''}`
          }
          FormHelperTextProps={{
            sx: {
              fontSize: '0.76rem',
              color: hasError ? '#E01950' : reason.trim().length >= MIN_LENGTH ? '#24A148' : '#9CA3AF',
              mt: 0.8,
            }
          }}
          sx={{
            '& .MuiOutlinedInput-root': {
              borderRadius: '10px',
              fontSize: '0.87rem',
              '&.Mui-error fieldset': { borderColor: '#E01950' },
              '&:not(.Mui-error) fieldset': {
                borderColor: reason.trim().length >= MIN_LENGTH ? '#24A148' : '#E5E7EB'
              },
            },
          }}
        />
      </DialogContent>

      <DialogActions sx={{ px: 3, py: 2.5, borderTop: '1px solid #F3F4F6', gap: 1 }}>
        <Button
          onClick={handleClose}
          variant="outlined"
          sx={{
            borderColor: '#E5E7EB', color: '#6B7280', borderRadius: '9px',
            '&:hover': { backgroundColor: '#F9FAFB', borderColor: '#D1D5DB' }
          }}
        >
          Cancel
        </Button>
        <Button
          onClick={handleSubmit}
          variant="contained"
          disabled={loading}
          startIcon={loading ? <CircularProgress size={14} color="inherit" /> : <PauseCircleIcon />}
          sx={{
            backgroundColor: '#6B7280', borderRadius: '9px',
            '&:hover': { backgroundColor: '#4B5563' },
            '&:disabled': { backgroundColor: '#D1D5DB' },
          }}
        >
          {loading ? 'Holding…' : 'Hold Ticket'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

/* ─── Attachment Preview Modal ──────────────────────────────── */
function AttachmentPreviewModal({ open, onClose, attachment }) {
  const [objectUrl, setObjectUrl] = useState(null);
 
  useEffect(() => {
    if (!attachment?.file) { setObjectUrl(null); return; }
    const byteChars = atob(attachment.file);
    const byteArray = new Uint8Array(byteChars.length);
    for (let j = 0; j < byteChars.length; j++) byteArray[j] = byteChars.charCodeAt(j);
    const blob = new Blob([byteArray], { type: attachment.mimeType || 'application/octet-stream' });
    const url = URL.createObjectURL(blob);
    setObjectUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [attachment]);
 
  const handleDownload = () => {
    if (!objectUrl || !attachment) return;
    const link = document.createElement('a');
    link.href = objectUrl;
    link.download = attachment.filename || 'attachment';
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
  };
 
  const isImage = attachment?.mimeType?.startsWith('image/');
  const isPdf   = attachment?.mimeType === 'application/pdf';
 
  return (
    <Dialog
      open={open}
      onClose={onClose}
      maxWidth="lg"
      fullWidth
      PaperProps={{
        sx: {
          borderRadius: '16px',
          overflow: 'hidden',
          boxShadow: '0 24px 64px rgba(0,0,0,0.22)',
          border: '1px solid #E5E7EB',
          height: '90vh',
          display: 'flex',
          flexDirection: 'column',
        }
      }}
    >
      <DialogTitle sx={{ p: 0 }}>
        <Stack
          direction="row"
          alignItems="center"
          justifyContent="space-between"
          sx={{ px: 3, py: 2, borderBottom: '1px solid #F3F4F6', backgroundColor: '#FAFAFA' }}
        >
          <Stack direction="row" spacing={1.5} alignItems="center">
            <Box sx={{
              width: 36, height: 36, borderRadius: '10px',
              backgroundColor: '#EEF2FF', display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <AttachFileIcon sx={{ fontSize: 18, color: '#4F46E5' }} />
            </Box>
            <Box>
              <Typography sx={{ fontWeight: 700, fontSize: '0.95rem', color: '#111827', maxWidth: 500, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                {attachment?.filename || 'Attachment'}
              </Typography>
              <Typography sx={{ fontSize: '0.72rem', color: '#9CA3AF', mt: 0.2 }}>
                {attachment?.mimeType || 'Unknown type'}
              </Typography>
            </Box>
          </Stack>
          <Stack direction="row" spacing={1} alignItems="center">
            <Button
              variant="outlined"
              size="small"
              startIcon={<DownloadIcon />}
              onClick={handleDownload}
              sx={{
                borderRadius: '8px', borderColor: '#E5E7EB', color: '#374151', fontSize: '0.78rem',
                '&:hover': { borderColor: '#27235C', color: '#27235C', backgroundColor: '#F5F5FF' },
              }}
            >
              Download
            </Button>
            <IconButton onClick={onClose} size="small" sx={{ color: '#9CA3AF', '&:hover': { backgroundColor: '#F3F4F6' } }}>
              <CloseIcon fontSize="small" />
            </IconButton>
          </Stack>
        </Stack>
      </DialogTitle>
 
      <DialogContent sx={{ flex: 1, p: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', backgroundColor: '#F1F5F9', overflow: 'hidden' }}>
        {!objectUrl ? (
          <CircularProgress size={36} sx={{ color: '#27235C' }} />
        ) : isImage ? (
          <Box sx={{ width: '100%', height: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', p: 3, overflow: 'auto' }}>
            <img
              src={objectUrl}
              alt={attachment?.filename}
              style={{ maxWidth: '100%', maxHeight: '100%', objectFit: 'contain', borderRadius: 8, boxShadow: '0 8px 32px rgba(0,0,0,0.15)' }}
            />
          </Box>
        ) : isPdf ? (
          <iframe
            src={objectUrl}
            title={attachment?.filename}
            style={{ width: '100%', height: '100%', border: 'none', display: 'block' }}
          />
        ) : (
          <Stack alignItems="center" spacing={2.5}>
            <Box sx={{ width: 72, height: 72, borderRadius: '20px', backgroundColor: '#E5E7EB', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
              <AttachFileIcon sx={{ fontSize: 34, color: '#9CA3AF' }} />
            </Box>
            <Box sx={{ textAlign: 'center' }}>
              <Typography sx={{ fontWeight: 700, color: '#374151', mb: 0.5 }}>Preview not available</Typography>
              <Typography sx={{ fontSize: '0.83rem', color: '#9CA3AF' }}>This file type cannot be previewed. Download it to view.</Typography>
            </Box>
            <Button variant="contained" startIcon={<DownloadIcon />} onClick={handleDownload}
              sx={{ backgroundColor: '#27235C', borderRadius: '10px', '&:hover': { backgroundColor: '#1B193F' } }}>
              Download File
            </Button>
          </Stack>
        )}
      </DialogContent>
    </Dialog>
  );
}
 

/* ─── Empty Tab State ─────────────────────────────────────────── */
function EmptyState({ icon, title, subtitle }) {
  return (
    <Stack alignItems="center" justifyContent="center" sx={{ py: 6, px: 3 }}>
      <Box sx={{
        width: 56, height: 56, borderRadius: '16px',
        backgroundColor: '#F3F4F6', display: 'flex', alignItems: 'center', justifyContent: 'center',
        mb: 2, color: '#9CA3AF',
      }}>
        {icon}
      </Box>
      <Typography sx={{ fontWeight: 600, color: '#374151', mb: 0.5 }}>{title}</Typography>
      <Typography sx={{ fontSize: '0.83rem', color: '#9CA3AF', textAlign: 'center' }}>{subtitle}</Typography>
    </Stack>
  );
}

/* ─── CSV Export ─────────────────────────────────────────────── */
function exportTicketCSV(ticket, comments, history) {
  const ticketRows = [
    ['Field', 'Value'],
    ['Ticket Number', ticket.ticketNumber || ''],
    ['Subject', `"${(ticket.subject || '').replace(/"/g, '""')}"`],
    ['Status', ticket.status || ''],
    ['Priority', ticket.priority || ''],
    ['Type', ticket.type || ''],
    ['Category', ticket.category || ''],
    ['Sub-Category', ticket.subCategory || ''],
    ['Requester', ticket.requesterName || ''],
    ['Assignee', ticket.assigneeName || 'Unassigned'],
    ['Created At', ticket.createdAt ? new Date(ticket.createdAt).toLocaleString() : ''],
    ['Updated At', ticket.updatedAt ? new Date(ticket.updatedAt).toLocaleString() : ''],
    ['SLA Deadline', ticket.slaDeadline ? new Date(ticket.slaDeadline).toLocaleString() : ''],
    ['Description', `"${(ticket.description || '').replace(/"/g, '""')}"`],
    ['Resolution Notes', `"${(ticket.resolutionNotes || '').replace(/"/g, '""')}"`],
  ];
  const commentRows = [
    [], ['--- COMMENTS ---'],
    ['Author', 'Role', 'Comment', 'Date'],
    ...comments.map(c => [
      c.authorName || 'Support Agent', c.authorRole || '',
      `"${(c.comment || '').replace(/"/g, '""')}"`,
      c.createdAt ? new Date(c.createdAt).toLocaleString() : '',
    ]),
  ];
  const historyRows = [
    [], ['--- HISTORY ---'],
    ['Remarks', 'Status', 'Changed By', 'Date'],
    ...history.map(h => [
      `"${(h.remarks || '').replace(/"/g, '""')}"`, h.status || '',
      h.createdByName || (h.changedBy === 0 ? 'System' : 'Support Agent'),
      h.createdAt ? new Date(h.createdAt).toLocaleString() : '',
    ]),
  ];
  const csv = [...ticketRows, ...commentRows, ...historyRows].map(r => r.join(',')).join('\n');
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url; a.download = `ticket-${ticket.ticketNumber || ticket.id}.csv`; a.click();
  URL.revokeObjectURL(url);
}

/* ─── Tabs Content ───────────────────────────────────────────── */
 const MAX_CHARS = 100;

// ── Context-aware quick reply suggestions (Support Agent) ─────────────────────
// Returns 3-5 most relevant replies based on ticket status and last comment role.
function getSupportQuickReplies(ticketStatus, lastComment) {
  const lastRole = lastComment?.authRole || null;
  const lastText = (lastComment?.comment || '').toLowerCase();

  // Closure stage
  if (ticketStatus === 'CLOSED') {
    return [
      { label: 'Ticket closed',               text: 'Ticket closed.' },
      { label: 'Resolved and closed',         text: 'The ticket has been resolved and closed.' },
      { label: 'Thank you',                   text: 'Thank you.' },
    ];
  }

  // Resolution stage — ticket is resolved or support just sent a resolution
  if (
    ticketStatus === 'RESOLVED' ||
    (lastRole === 'SUPPORT_PERSONNEL' &&
      (lastText.includes('resolved') || lastText.includes('completed') || lastText.includes('access has been granted')))
  ) {
    return [
      { label: 'Closing ticket',              text: 'Closing the ticket as the issue is resolved.' },
      { label: 'Ticket closed',               text: 'Ticket closed.' },
      { label: 'Resolved and closed',         text: 'The ticket has been resolved and closed.' },
      { label: 'Thank you',                   text: 'Thank you.' },
    ];
  }

  // Work in progress — IN_PROGRESS or ON_HOLD
  if (ticketStatus === 'IN_PROGRESS' || ticketStatus === 'ON_HOLD') {
    return [
      { label: 'Issue identified, fixing',    text: 'Issue identified. Working on a fix.' },
      { label: 'Fix being applied',           text: 'A fix is being applied.' },
      { label: 'Will update shortly',         text: 'We will update you shortly.' },
      { label: 'Issue resolved — verify',     text: 'The issue has been resolved. Please verify.' },
      { label: 'Change completed',            text: 'The requested change has been completed.' },
    ];
  }

  // User replied with a complaint — still facing issue
  if (
    lastRole !== 'SUPPORT_PERSONNEL' &&
    (lastText.includes('still') || lastText.includes('not fixed') || lastText.includes('reopen'))
  ) {
    return [
      { label: 'Investigating again',         text: 'The issue is under investigation.' },
      { label: 'Issue identified, fixing',    text: 'Issue identified. Working on a fix.' },
      { label: 'Will update shortly',         text: 'We will update you shortly.' },
      { label: 'Could you confirm the issue', text: 'Could you please confirm the issue?' },
      { label: 'Provide screenshot',          text: 'Please provide a screenshot.' },
    ];
  }

  // OPEN / ASSIGNED / REOPENED — initial acknowledgement / investigation
  return [
    { label: 'Checking the issue',            text: 'Checking the issue.' },
    { label: 'Investigating',                 text: 'Investigating the issue.' },
    { label: 'Reviewing details',             text: 'Reviewing the details.' },
    { label: 'Confirm the issue?',            text: 'Could you please confirm the issue?' },
    { label: 'Share error message',           text: 'Please share the error message.' },
  ];
}

function ConversationsTab({
  comments,
  setComments,
  ticket,
  commentText,
  setCommentText,
  onAddComment,
  submitting,
  commentsEndRef,
  allowUserReply,
  onToggleUserReply,
  user,
}) {
  const canComment = COMMENT_ALLOWED.includes(ticket?.status);
  const charCount = commentText.length;
  const isEmpty = commentText.trim().length === 0;

  // Derive context-aware quick replies for support agent
  const lastComment = comments.length > 0 ? comments[comments.length - 1] : null;
  const quickReplies = getSupportQuickReplies(ticket?.status, lastComment);

  // Quick reply: insert template text into the text box
  const handleQuickReply = (templateText) => {
    if (templateText.length <= MAX_CHARS) {
      setCommentText(templateText);
    } else {
      setCommentText(templateText.slice(0, MAX_CHARS));
    }
  };
 
  const getCounterColor = () => {
    if (charCount >= MAX_CHARS) return '#EF4444';
    if (charCount >= MAX_CHARS * 0.8) return '#F59E0B';
    return '#9CA3AF';
  };
 
  const getBorderColor = (isHover = false) => {
    if (charCount >= MAX_CHARS) return '#EF4444';
    if (charCount > 0) return isHover ? '#1A9A3C' : '#24A148';
    return isHover ? '#D1D5DB' : '#E5E7EB';
  };
 
  const getHelperText = () => {
    if (isEmpty) return 'Reply cannot be empty';
    return '';
  };
 
  const getHelperColor = () => {
    if (isEmpty) return '#9CA3AF';
    if (charCount >= MAX_CHARS) return '#EF4444';
    return '#24A148';
  };

  // Edit comment handler (support personnel, own comments, within 15 min)
  const handleEditComment = async (commentId, newBody) => {
    try {
      await editComment(commentId, { body: newBody, requesterId: user?.userId });
      // Refresh to get updated editedAt / isEdited from server
      const { data } = await getTicketCommentsForUser(ticket?.id, user?.userId);
      setComments(data);
      toast.success('Comment updated');
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to edit comment');
    }
  };

  // Toggle / replace reaction — one active reaction per user per message.
  // If same emoji → remove it. If different emoji → remove old first, then add new.
  const handleToggleReaction = async (commentId, emoji) => {
    if (!user?.userId) return;

    // Snapshot current state for rollback on error
    const snapshot      = comments.find((c) => c.id === commentId);
    const currentActive = snapshot?.myReactions?.[0] ?? null;
    const isSame        = currentActive === emoji;

    // Optimistic update
    setComments((prev) =>
      prev.map((c) => {
        if (c.id !== commentId) return c;
        const newMyReactions = isSame ? [] : [emoji];
        const updatedCounts  = { ...(c.reactionCounts ?? {}) };
        if (currentActive && !isSame) {
          updatedCounts[currentActive] = Math.max(0, (updatedCounts[currentActive] ?? 1) - 1);
        }
        if (!isSame) {
          updatedCounts[emoji] = (updatedCounts[emoji] ?? 0) + 1;
        } else {
          updatedCounts[emoji] = Math.max(0, (updatedCounts[emoji] ?? 1) - 1);
        }
        return { ...c, myReactions: newMyReactions, reactionCounts: updatedCounts };
      })
    );

    try {
      let finalData;

      if (!isSame && currentActive) {
        // Remove the existing reaction first, then add the new one
        await toggleCommentReaction(commentId, { userId: user.userId, emoji: currentActive });
        const { data } = await toggleCommentReaction(commentId, { userId: user.userId, emoji });
        finalData = data;
      } else {
        // Simple toggle (add if none, remove if same)
        const { data } = await toggleCommentReaction(commentId, { userId: user.userId, emoji });
        finalData = data;
      }

      // Reconcile with authoritative server response
      setComments((prev) =>
        prev.map((c) =>
          c.id === commentId
            ? { ...c, reactionCounts: finalData.reactionCounts, myReactions: finalData.myReactions }
            : c
        )
      );
    } catch {
      // Roll back optimistic update
      setComments((prev) =>
        prev.map((c) =>
          c.id === commentId
            ? { ...c, reactionCounts: snapshot?.reactionCounts, myReactions: snapshot?.myReactions }
            : c
        )
      );
      toast.error('Failed to update reaction');
    }
  };
 
  return (
    <Box sx={{ p: 3 }}>
      {/* Comments List */}
      {comments.length === 0 ? (
        <EmptyState
          icon={<ChatBubbleOutlineIcon />}
          title="No conversations yet"
          subtitle="Replies and notes will appear here"
        />
      ) : (
        <Box
          sx={{
            mb: 2.5,
            maxHeight: 460,
            overflowY: 'auto',
            pr: 1,
            '&::-webkit-scrollbar': { width: 4 },
            '&::-webkit-scrollbar-track': { backgroundColor: 'transparent' },
            '&::-webkit-scrollbar-thumb': { backgroundColor: '#E5E7EB', borderRadius: 4 },
          }}
        >
          {comments.map((c, i) => {
            const isSupport = c.authRole === 'SUPPORT_PERSONNEL';
            return (
              <CommentBubble
                key={c.id || i}
                comment={c}
                isOwnMessage={isSupport}
                userId={user?.userId}
                onEdit={handleEditComment}
                onToggleReaction={handleToggleReaction}
              />
            );
          })}
          <div ref={commentsEndRef} />
        </Box>
      )}
 
      {/* Comment Input Section */}
      {canComment && (
        <>
          <Divider sx={{ mb: 2 }} />
 
          {/* Allow User Reply Toggle */}
          <Stack
            direction="row"
            alignItems="center"
            justifyContent="space-between"
            sx={{
              mb: 2,
              p: 1.5,
              borderRadius: '10px',
              backgroundColor: allowUserReply ? '#EDFAF2' : '#F8F8FC',
              border: `1px solid ${allowUserReply ? '#B7EAC9' : '#E5E7EB'}`,
            }}
          >
            <Stack direction="row" spacing={1} alignItems="center">
              <ReplyAllIcon
                sx={{ fontSize: 18, color: allowUserReply ? '#24A148' : '#9CA3AF' }}
              />
              <Box>
                <Typography
                  sx={{
                    fontSize: '0.82rem',
                    fontWeight: 700,
                    color: allowUserReply ? '#1A5C34' : '#374151',
                  }}
                >
                  Allow End-User Reply
                </Typography>
                <Typography
                  sx={{
                    fontSize: '0.72rem',
                    color: allowUserReply ? '#24A148' : '#9CA3AF',
                  }}
                >
                  {allowUserReply ? 'User can reply to this ticket' : 'User reply is disabled'}
                </Typography>
              </Box>
            </Stack>
            <Switch
              checked={allowUserReply}
              onChange={onToggleUserReply}
              size="small"
              sx={{
                '& .MuiSwitch-switchBase.Mui-checked': { color: '#24A148' },
                '& .MuiSwitch-switchBase.Mui-checked + .MuiSwitch-track': {
                  backgroundColor: '#24A148',
                },
              }}
            />
          </Stack>

          {/* ── Quick Reply Suggestions (context-aware, support agent) ── */}
          <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" sx={{ mb: 1.5 }}>
            <Typography sx={{ fontSize: '0.75rem', color: '#6B7280', flexShrink: 0 }}>Quick reply:</Typography>
            {quickReplies.map((t) => (
              <Box
                key={t.label}
                onClick={() => handleQuickReply(t.text)}
                sx={{
                  fontSize: '0.73rem',
                  px: 1.2,
                  py: 0.4,
                  borderRadius: '8px',
                  border: '1px solid #E5E7EB',
                  backgroundColor: '#F9FAFB',
                  color: '#374151',
                  cursor: 'pointer',
                  userSelect: 'none',
                  '&:hover': { borderColor: '#27235C', color: '#27235C', backgroundColor: '#EEF0FB' },
                  transition: 'all 0.15s ease',
                }}
              >
                {t.label}
              </Box>
            ))}
          </Stack>
 
          {/* Text Input */}
          <Stack spacing={1.5}>
            <Typography sx={{ fontSize: '0.8rem', fontWeight: 600, color: '#374151' }}>
              Add Reply / Note
            </Typography>
 
            <TextField
              multiline
              minRows={3}
              maxRows={8}
              placeholder="Type your reply or internal note here..."
              value={commentText}
              onChange={(e) => {
                if (e.target.value.length <= MAX_CHARS) {
                  setCommentText(e.target.value);
                }
              }}
              fullWidth
              variant="outlined"
              InputProps={{
                endAdornment: (
                  <InputAdornment
                    position="end"
                    sx={{ alignSelf: 'flex-end', mb: 1.2, mr: 0.5 }}
                  >
                    <Typography
                      sx={{
                        fontSize: '0.72rem',
                        fontWeight: 600,
                        color: getCounterColor(),
                        transition: 'color 0.2s ease',
                      }}
                    >
                      {charCount}/{MAX_CHARS}
                    </Typography>
                  </InputAdornment>
                ),
              }}
              helperText={getHelperText()}
              FormHelperTextProps={{
                sx: {
                  fontSize: '0.74rem',
                  color: getHelperColor(),
                  mt: 0.5,
                },
              }}
              sx={{
                '& .MuiOutlinedInput-root': {
                  borderRadius: '10px',
                  fontSize: '0.87rem',
                  alignItems: 'flex-start',
                  '& fieldset': {
                    borderColor: getBorderColor(),
                    transition: 'border-color 0.2s ease',
                  },
                  '&:hover fieldset': {
                    borderColor: getBorderColor(true),
                  },
                  '&.Mui-focused fieldset': {
                    borderColor: charCount >= MAX_CHARS ? '#EF4444' : '#24A148',
                  },
                },
              }}
            />
 
            {/* Send Button */}
            <Stack direction="row" justifyContent="flex-end" spacing={1}>
              <Button
                variant="contained"
                endIcon={
                  submitting
                    ? <CircularProgress size={13} color="inherit" />
                    : <SendIcon />
                }
                onClick={onAddComment}
                disabled={submitting || isEmpty || charCount >= MAX_CHARS}
                sx={{
                  backgroundColor: '#27235C',
                  borderRadius: '8px',
                  fontSize: '0.82rem',
                  '&:hover': { backgroundColor: '#1B193F' },
                  '&.Mui-disabled': {
                    backgroundColor: '#E5E7EB',
                    color: '#9CA3AF',
                  },
                }}
              >
                {submitting ? 'Sending…' : 'Send Reply'}
              </Button>
            </Stack>
          </Stack>
        </>
      )}
    </Box>
  );
}

function DetailsTab({ ticket }) {
  const rows = [
    { label: 'Ticket Number', value: ticket.ticketNumber },
    { label: 'Status', value: <TicketStatusChip status={ticket.status} /> },
    { label: 'Priority', value: <PriorityBadge priority={ticket.priority} /> },
    { label: 'Type', value: ticket.type },
    { label: 'Category', value: ticket.category },
    { label: 'Sub-Category', value: ticket.subCategory },
    { label: 'Item', value: ticket.item },
    { label: 'Requester', value: ticket.requesterName },
    { label: 'Assignee', value: ticket.assigneeName || 'Unassigned' },
    { label: 'Mode', value: ticket.mode },
    { label: 'Location', value: ticket.location },
    { label: 'Phone', value: ticket.mobileNumber },
    { label: 'Created At', value: fmtDate(ticket.createdAt) },
    { label: 'Last Updated', value: fmtDate(ticket.updatedAt) },
    { label: 'SLA Deadline', value: fmtDate(ticket.slaDeadline) },
  ].filter(r => r.value !== null && r.value !== undefined && r.value !== '—' && r.value !== '');

  return (
    <Box sx={{ p: 3 }}>
      <Typography sx={{ fontWeight: 700, color: '#111827', fontSize: '0.85rem', mb: 2, textTransform: 'uppercase', letterSpacing: '0.07em' }}>
        Request Details
      </Typography>
      <Paper variant="outlined" sx={{ borderRadius: '12px', overflow: 'hidden', borderColor: '#E5E7EB' }}>
        {rows.map((row, i) => (
          <Stack key={i} direction="row" alignItems="center"
            sx={{
              px: 2.5, py: 1.5,
              borderBottom: i < rows.length - 1 ? '1px solid #F3F4F6' : 'none',
              '&:hover': { backgroundColor: '#FAFAFA' },
              transition: 'background-color 0.15s',
            }}>
            <Typography sx={{ fontSize: '0.78rem', color: '#6B7280', width: 160, flexShrink: 0 }}>
              {row.label}
            </Typography>
            {typeof row.value === 'string'
              ? <Typography sx={{ fontSize: '0.85rem', fontWeight: 500, color: '#1F2937' }}>{row.value}</Typography>
              : row.value
            }
          </Stack>
        ))}
      </Paper>

      {ticket.description && (
        <Box sx={{ mt: 3 }}>
          <Typography sx={{ fontWeight: 700, color: '#111827', fontSize: '0.85rem', mb: 1.5, textTransform: 'uppercase', letterSpacing: '0.07em' }}>Description</Typography>
          <Box sx={{ p: 2.5, backgroundColor: '#F9FAFB', borderRadius: '12px', border: '1px solid #E5E7EB' }}>
            <Typography sx={{ fontSize: '0.87rem', color: '#374151', lineHeight: 1.7, whiteSpace: 'pre-wrap' }}>
              {ticket.description}
            </Typography>
          </Box>
        </Box>
      )}

      {ticket.resolutionNotes && (
        <Box sx={{ mt: 3 }}>
          <Typography sx={{ fontWeight: 700, color: '#111827', fontSize: '0.85rem', mb: 1.5, textTransform: 'uppercase', letterSpacing: '0.07em' }}>Resolution Notes</Typography>
          <Box sx={{ p: 2.5, backgroundColor: '#EDFAF2', borderRadius: '12px', border: '1px solid #B7EAC9' }}>
            <Typography sx={{ fontSize: '0.87rem', color: '#1A5C34', lineHeight: 1.7, whiteSpace: 'pre-wrap' }}>
              {ticket.resolutionNotes}
            </Typography>
          </Box>
        </Box>
      )}
    </Box>
  );
}

function ResolutionTab({ ticket }) {
  if (!ticket.resolutionNotes) {
    return (
      <Box sx={{ p: 3 }}>
        <EmptyState
          icon={<CheckCircleIcon />}
          title="No resolution recorded"
          subtitle="Resolution notes will appear here when the ticket is resolved"
        />
      </Box>
    );
  }
  return (
    <Box sx={{ p: 3 }}>
      <Box sx={{ p: 2.5, backgroundColor: '#EDFAF2', borderRadius: '12px', border: '1px solid #B7EAC9' }}>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1.5 }}>
          <CheckCircleIcon sx={{ color: '#24A148', fontSize: 18 }} />
          <Typography sx={{ fontWeight: 700, color: '#1A5C34', fontSize: '0.85rem' }}>Resolution</Typography>
        </Stack>
        <Typography sx={{ fontSize: '0.87rem', color: '#1A5C34', lineHeight: 1.7, whiteSpace: 'pre-wrap' }}>
          {ticket.resolutionNotes}
        </Typography>
      </Box>
    </Box>
  );
}

/* ─── Fully Redesigned Interactive Worklog Tab ────────────────── */
function WorklogTab({ history }) {
  if (!history || history.length === 0) {
    return (
      <Box sx={{ p: 3 }}>
        <EmptyState
          icon={<WorkIcon />}
          title="No worklog entries"
          subtitle="Activity and time logs will appear here"
        />
      </Box>
    );
  }

  // Order chronologically to construct lifecycle progression paths correctly
  const ascendingHistory = [...history].sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt));

  return (
    <Box sx={{ p: { xs: 2.5, md: 4 }, backgroundColor: '#F8FAFC' }}>
      
      {/* Dynamic Activity Header Metadata */}
      <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ mb: 4 }}>
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <TimelineIcon sx={{ color: '#4F46E5', fontSize: 20 }} />
          <Typography sx={{ fontWeight: 800, fontSize: '0.9rem', color: '#1E293B', textTransform: 'uppercase', letterSpacing: '0.06em' }}>
            Lifecycle Progression Pipeline
          </Typography>
        </Stack>
        <Chip 
          label={`${history.length} Event Logs`} 
          size="small" 
          sx={{ fontWeight: 700, fontSize: '0.72rem', backgroundColor: '#E0E7FF', color: '#4338CA', px: 0.5 }} 
        />
      </Stack>

      <Box sx={{ position: 'relative', pl: { xs: 0, sm: 1 } }}>
        {ascendingHistory.map((event, idx) => {
          // Identify previous system status states safely
          const prevStatus = idx > 0 ? ascendingHistory[idx - 1].status : null;
          const isLast = idx === ascendingHistory.length - 1;

          return (
            <InteractiveHistoryRow
              key={event.history_id || idx}
              event={event}
              isLast={isLast}
              index={idx}
              prevStatus={prevStatus}
            />
          );
        })}
      </Box>
    </Box>
  );
}

function HierarchyTab({ ticket, user, splitOpen, setSplitOpen }) {
  const { id } = useParams();
  const loadAll = useCallback(async () => {
    try {
      const [{ data: t }, { data: c }, { data: h }] = await Promise.all([
        getTicketById(id),
        getTicketComments(id),
        getTicketHistory(id),
      ]);
    } catch (err) {
      toast.error('Failed to load ticket');
    }
  }, [id]);

  const isClosed = ticket.status === "CLOSED";
  return (
    <Box>
      <Box sx={{ display: 'flex', justifyContent: 'end', marginRight: '3%', marginTop: '1%' }}>
        {isClosed ? '' : <ActionButton
          label="Split Ticket"
          icon={<LinkIcon />}
          color="#27235C"
          variant="outlined"
          onClick={() => setSplitOpen(true)}
        />}
      </Box>
      <TicketHierarchyPanel ticketId={ticket.id} />
      <TicketRelationshipsPanel ticketId={ticket.id} currentUserId={user?.userId} />
      <SplitTicketDialog
        open={splitOpen}
        onClose={() => setSplitOpen(false)}
        parentTicket={ticket}
        currentUserId={user?.userId}
        onSplitSuccess={() => { loadAll(); }}
      />
    </Box>
  );
}

/* ─── Action Button Component ──────────────────────────────── */
function ActionButton({ label, icon, onClick, color = '#27235C', disabled, variant = 'outlined', loading }) {
  return (
    <Button
      onClick={onClick}
      disabled={disabled || loading}
      variant={variant}
      size="small"
      startIcon={loading ? <CircularProgress size={13} color="inherit" /> : icon}
      sx={{
        borderRadius: '8px',
        fontSize: '0.78rem',
        fontWeight: 600,
        py: 0.75,
        px: 1.8,
        whiteSpace: 'nowrap',
        ...(variant === 'contained' ? {
          backgroundColor: color,
          color: '#fff',
          '&:hover': { backgroundColor: color, filter: 'brightness(0.88)' },
        } : {
          borderColor: '#E5E7EB',
          color: color || '#374151',
          '&:hover': { backgroundColor: `${color}10`, borderColor: color },
        }),
      }}
    >
      {loading ? 'Loading…' : label}
    </Button>
  );
}

/* ─── Main Page Component ─────────────────────────────────────────────── */
const TABS = [
  { label: 'Conversations', icon: <ChatBubbleOutlineIcon fontSize="small" /> },
  { label: 'Details', icon: <AssignmentIcon fontSize="small" /> },
  { label: 'Resolution', icon: <CheckCircleIcon fontSize="small" /> },
  { label: 'History', icon: <WorkIcon fontSize="small" /> },
  { label: 'Notes', icon: <StickyNote2Icon fontSize="small" /> },
  { label: 'Ticket Hierarchy', icon: <StickyNote2Icon fontSize="small" /> },
];

export default function SupportTicketDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();

  const [ticket, setTicket] = useState(null);
  const [comments, setComments] = useState([]);
  const [history, setHistory] = useState([]);
  const [tab, setTab] = useState(0);
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState('');
  const [splitOpen, setSplitOpen] = useState(false);

  const [commentText, setCommentText] = useState('');
  const [submittingComment, setSubmittingComment] = useState(false);

  const [reopenModal, setReopenModal] = useState(false);
  const [reopenLoading, setReopenLoading] = useState(false);

  const [holdModal, setHoldModal] = useState(false);
  const [holdLoading, setHoldLoading] = useState(false);
  const [resumeLoading, setResumeLoading] = useState(false);

  const [allowUserReply, setAllowUserReply] = useState(true);
  const [previewAttachment, setPreviewAttachment] = useState(null);
 
  const commentsEndRef = useRef(null);

  const loadAll = useCallback(async () => {
    try {
      const [{ data: t }, { data: c }, { data: h }] = await Promise.all([
        getTicketById(id),
        getTicketCommentsForUser(id, user?.userId),
        getTicketHistory(id),
      ]);
      setTicket(t);
      setComments(c);
      setHistory(h);
    } catch (err) {
      toast.error('Failed to load ticket');
      return;
    } finally {
      setLoading(false);
    }

    try {
      const { data: r } = await getAllowUserReply(id);
      setAllowUserReply(r);
    } catch {
      setAllowUserReply(true);
    }
  }, [id]);

  useEffect(() => { loadAll(); }, [loadAll]);
  useEffect(() => {
    if (tab === 0) commentsEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [tab, comments]);

  const handleAddComment = async () => {
    const trimmed = commentText.trim();
    if (!trimmed) return;
    setSubmittingComment(true);
    try {
      await addComment(id, { body: trimmed, authorId: user?.userId, authorName: user?.fullName, authorRole: user?.roles?.[0] });
      setCommentText('');
      toast.success('Comment added');
      const { data } = await getTicketCommentsForUser(id, user?.userId);
      setComments(data);
    } catch (err) {
      toast.error(err.response?.data?.error || 'Failed to add comment');
    } finally {
      setSubmittingComment(false);
    }
  };

  const handleStatusUpdate = async (newStatus, label) => {
    setActionLoading(newStatus);
    if (newStatus === 'RESOLVED') {
      let res = await triggerFeedback(id, 'deepak.mani@relevantz.com');
      toast.success(res.data);
    }
    try {
      await updateTicketStatus(id, {
        status: newStatus,
        changedBy: user?.fullName || user?.email || 'Support Agent',
        changedById: user?.userId || 1,
        requesterEmail: ticket?.requesterEmail || '',
      });
      toast.success(`Ticket ${label}`);
      await loadAll();
    } catch (err) {
      toast.error(err.response?.data?.message || `Failed to ${label.toLowerCase()}`);
    } finally {
      setActionLoading('');
    }
  };

  const handleReopen = async (reason) => {
    setReopenLoading(true);
    try {
      await reopenTicket(id, { reason, requestedBy: 'Support Agent' });
      toast.success('Ticket reopened successfully');
      setReopenModal(false);
      await loadAll();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to reopen ticket');
    } finally {
      setReopenLoading(false);
    }
  };

  const handleHold = async (reason) => {
    setHoldLoading(true);
    try {
      await pauseTicket(id, {
        reason,
        changedBy: user?.fullName || user?.email || 'Support Agent',
        changedById: user?.userId || 1,
      });
      toast.success('SLA timer held');
      setHoldModal(false);
      await loadAll();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to hold ticket');
    } finally {
      setHoldLoading(false);
    }
  };

  const handleResumeTicket = async () => {
    setResumeLoading(true);
    try {
      await resumeTicket(id, {
        changedBy: user?.fullName || user?.email || 'Support Agent',
        changedById: user?.userId || 1,
      });
      toast.success('SLA timer resumed');
      await loadAll();
    } catch (err) {
      toast.error(err.response?.data?.message || 'Failed to resume ticket');
    } finally {
      setResumeLoading(false);
    }
  };

  if (loading) {
    return (
      <Box sx={{ p: { xs: 2, md: 3 } }}>
        <Skeleton variant="rounded" width={240} height={36} sx={{ mb: 2, borderRadius: '10px' }} />
        <Paper sx={{ p: 3, borderRadius: '16px', mb: 2 }}>
          <Skeleton variant="rounded" width="60%" height={28} sx={{ mb: 1.5, borderRadius: '8px' }} />
          <Skeleton variant="rounded" width="35%" height={18} sx={{ borderRadius: '8px' }} />
        </Paper>
        <Stack direction={{ xs: 'column', lg: 'row' }} spacing={2.5}>
          <Box sx={{ flex: 1 }}>
            <Skeleton variant="rounded" height={400} sx={{ borderRadius: '16px' }} />
          </Box>
          <Box sx={{ width: { lg: 300 }, flexShrink: 0 }}>
            <Skeleton variant="rounded" height={400} sx={{ borderRadius: '16px' }} />
          </Box>
        </Stack>
      </Box>
    );
  }

  if (!ticket) {
    return (
      <Box sx={{ p: 4 }}>
        <Alert severity="error" sx={{ borderRadius: '12px' }}>Ticket not found or access denied.</Alert>
      </Box>
    );
  }

  const availableActions = STATUS_ACTIONS[ticket.status] || [];
  const isResolved = ticket.status === "RESOLVED";
  // BUG FIX: Reopen was never rendered. Offer it for RESOLVED and CLOSED tickets.
  const canReopen = availableActions.includes('reopen');

  return (
    <Box sx={{ p: { xs: 2, md: 3 }, backgroundColor: '#F4F5F9', minHeight: '100vh' }}>
      
      {/* Top Navigation Bar */}
      <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ mb: 2.5 }}>
        <Stack direction="row" alignItems="center" spacing={1.5}>
          <IconButton
            onClick={() => navigate('/support/tickets')}
            size="small"
            sx={{
              backgroundColor: '#27235C', color: '#fff', borderRadius: '10px',
              width: 36, height: 36, '&:hover': { backgroundColor: '#1B193F' },
            }}
          >
            <ArrowBackIcon fontSize="small" />
          </IconButton>
          <Typography sx={{ color: '#6B7280', fontSize: '0.85rem' }}>Support / Tickets /</Typography>
          <Typography sx={{ color: '#27235C', fontSize: '0.85rem', fontWeight: 600 }}>{ticket.ticketNumber}</Typography>
        </Stack>
        <Button
          variant="outlined"
          startIcon={<DownloadIcon />}
          onClick={() => exportTicketCSV(ticket, comments, history)}
          sx={{
            borderColor: '#27235C', color: '#27235C', borderRadius: '9px',
            fontWeight: 600, fontSize: '0.82rem', '&:hover': { backgroundColor: '#EEF0FF', borderColor: '#27235C' },
          }}
        >
          Export CSV
        </Button>
      </Stack>

      {/* Primary Ticket Profile Header */}
      <Paper sx={{ p: { xs: 2, md: 3 }, borderRadius: '16px', mb: 2.5, boxShadow: '0 1px 8px rgba(0,0,0,0.06)', border: '1px solid #E5E7EB' }}>
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} alignItems={{ sm: 'flex-start' }}>
          <Box sx={{ flex: 1, minWidth: 0 }}>
            <Stack direction="row" spacing={1.5} alignItems="center" flexWrap="wrap" sx={{ mb: 1 }}>
              <Box sx={{ px: 1.2, py: 0.3, borderRadius: '6px', backgroundColor: '#EEF0FB', border: '1px solid #C7C9E8' }}>
                <Typography sx={{ fontSize: '0.72rem', fontWeight: 700, color: '#27235C', fontFamily: 'monospace' }}>{ticket.ticketNumber}</Typography>
              </Box>
              <TicketStatusChip status={ticket.status} />
              <PriorityBadge priority={ticket.priority} />
            </Stack>

            <Typography variant="h5" sx={{ fontWeight: 700, color: '#111827', fontSize: { xs: '1.1rem', md: '1.35rem' }, lineHeight: 1.35, mb: 1 }}>
              {ticket.subject}
            </Typography>

            <Stack direction="row" spacing={2.5} flexWrap="wrap" sx={{ gap: 1 }}>
              {ticket.requesterName && (
                <Stack direction="row" spacing={0.6} alignItems="center">
                  <PersonIcon sx={{ fontSize: 14, color: '#9CA3AF' }} />
                  <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}><Box component="span" sx={{ fontWeight: 600 }}>{ticket.requesterName}</Box></Typography>
                </Stack>
              )}
              {ticket.createdAt && (
                <Stack direction="row" spacing={0.6} alignItems="center">
                  <AccessTimeIcon sx={{ fontSize: 14, color: '#9CA3AF' }} />
                  <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>{fmtDate(ticket.createdAt)}</Typography>
                </Stack>
              )}
              {ticket.category && (
                <Stack direction="row" spacing={0.6} alignItems="center">
                  <FlagIcon sx={{ fontSize: 14, color: '#9CA3AF' }} />
                  <Typography sx={{ fontSize: '0.78rem', color: '#6B7280' }}>{ticket.category}</Typography>
                </Stack>
              )}
            </Stack>
          </Box>

          <Stack direction="row" flexWrap="wrap" spacing={1} sx={{ gap: 1, flexShrink: 0 }}>
            {isResolved && (
              <ActionButton
                label="Close" icon={<CloseIcon />} color="#E01950" variant="contained"
                loading={actionLoading === 'CLOSED'} onClick={() => handleStatusUpdate('CLOSED', 'Closed')}
              />
            )}
            {canReopen && (
              <ActionButton
                label="Reopen" icon={<ReplayIcon />} color="#97247E" variant="outlined"
                loading={reopenLoading} onClick={() => setReopenModal(true)}
              />
            )}
            {ticket.status === 'ON_HOLD' ? (
              <ActionButton
                label="Resume" icon={<PlayArrowIcon />} color="#24A148" variant="outlined"
                loading={resumeLoading} onClick={handleResumeTicket}
              />
            ) : (
              availableActions.includes('onhold') && (
                <ActionButton
                  label="Hold" icon={<PauseCircleIcon />} color="#6B7280" variant="outlined"
                  onClick={() => setHoldModal(true)}
                />
              )
            )}
            {availableActions.includes('resolve') && (
              <ResolveSection
                ticketId={Number(id)}
                supportPersonId={user?.userId}
                supportPersonName={user?.fullName || user?.email || 'Support'}
                onResolved={loadAll}
              />
            )}
          </Stack>
        </Stack>
      </Paper>

      {/* Main Multi-Tab Segment Layout */}
      <Stack direction={{ xs: 'column', lg: 'row' }} spacing={2.5} alignItems="flex-start">
        <Paper sx={{ flex: 1, borderRadius: '16px', overflow: 'hidden', boxShadow: '0 1px 8px rgba(0,0,0,0.06)', border: '1px solid #E5E7EB', minWidth: 0 }}>
          <Tabs
            value={tab} onChange={(_, v) => setTab(v)} variant="scrollable" scrollButtons="auto"
            sx={{
              borderBottom: '1px solid #F3F4F6', backgroundColor: '#FAFAFA', minHeight: 46,
              '& .MuiTab-root': {
                textTransform: 'none', fontWeight: 600, fontSize: '0.82rem', minHeight: 46, py: 0,
                display: 'flex', justifyContent: 'space-evenly', gap: '2px', alignItems: 'center', color: '#6B7280',
                '&.Mui-selected': { color: '#27235C' },
              },
              '& .MuiTabs-indicator': { backgroundColor: '#27235C', height: 2.5, borderRadius: '2px 2px 0 0' },
            }}
          >
            {TABS.map((t, i) => <Tab key={i} icon={t.icon} iconPosition="start" label={t.label} />)}
          </Tabs>

          {tab === 0 && (
            <ConversationsTab
              comments={comments} setComments={setComments} ticket={ticket} commentText={commentText} setCommentText={setCommentText}
              onAddComment={handleAddComment} submitting={submittingComment} commentsEndRef={commentsEndRef}
              allowUserReply={allowUserReply} user={user}
              onToggleUserReply={async () => {
                try {
                  const newValue = !allowUserReply;
                  await updateAllowUserReply(id, newValue);
                  setAllowUserReply(newValue);
                  toast.success(newValue ? "User reply enabled" : "User reply disabled");
                } catch (err) {
                  toast.error("Failed to update reply permission");
                }
              }}
            />
          )}
          {tab === 1 && <DetailsTab ticket={ticket} />}
          {tab === 2 && <ResolutionTab ticket={ticket} />}
          {tab === 3 && <WorklogTab history={history} />}
          {tab === 4 && <InternalNotesPanel ticketId={id} isClosed={ticket.status === "CLOSED"} />}
          {tab === 5 && <HierarchyTab ticket={ticket} user={user} splitOpen={splitOpen} setSplitOpen={setSplitOpen} />}
        </Paper>

        {/* Right Information Sidebar Component Frame */}
        <Stack spacing={2} sx={{ width: { xs: '100%', lg: 300 }, flexShrink: 0 }}>
          <SlaTimerCard ticket={ticket} />
          {ticket?.status === 'RESOLVED' && <TicketAutoCloseState ticketId={ticket.id} />}

          <Paper sx={{ p: 2.5, borderRadius: '14px', boxShadow: '0 1px 8px rgba(0,0,0,0.06)', border: '1px solid #E5E7EB' }}>
            <Typography sx={{ fontWeight: 700, fontSize: '0.75rem', color: '#374151', textTransform: 'uppercase', letterSpacing: '0.08em', mb: 1.5 }}>Ticket Info</Typography>
            <Divider sx={{ mb: 1.5, borderColor: '#F3F4F6' }} />
            <SidebarMetaRow icon={<FlagIcon sx={{ fontSize: 15 }} />} label="Status" value={<TicketStatusChip status={ticket.status} />} />
            <SidebarMetaRow icon={<WarningAmberIcon sx={{ fontSize: 15 }} />} label="Priority" value={<PriorityBadge priority={ticket.priority} />} />
            <SidebarMetaRow icon={<PersonIcon sx={{ fontSize: 15 }} />} label="Technician" value={ticket.assigneeName || 'Unassigned'} valueColor={ticket.assigneeName ? '#1F2937' : '#9CA3AF'} />
            <SidebarMetaRow icon={<GroupIcon sx={{ fontSize: 15 }} />} label="Group & Site" value={ticket.category} />
            <SidebarMetaRow icon={<AccessTimeIcon sx={{ fontSize: 15 }} />} label="Due By" value={ticket.slaDeadline ? (ticket.slaBreached ? `Overdue — ${fmtShortDate(ticket.slaDeadline)}` : fmtShortDate(ticket.slaDeadline)) : 'Not configured'} valueColor={ticket.slaBreached ? '#E01950' : undefined} />
          </Paper>

          <Paper sx={{ p: 2.5, borderRadius: '14px', boxShadow: '0 1px 8px rgba(0,0,0,0.06)', border: '1px solid #E5E7EB' }}>
              <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ mb: 1.5 }}>
                <Typography sx={{ fontWeight: 700, fontSize: '0.75rem', color: '#374151', textTransform: 'uppercase', letterSpacing: '0.08em' }}>Attachments</Typography>
                <Badge badgeContent={ticket.attachments?.length || 0} color="primary" sx={{ '& .MuiBadge-badge': { fontSize: '0.6rem', height: 16, minWidth: 16 } }}>
                  <AttachFileIcon sx={{ fontSize: 16, color: '#9CA3AF' }} />
                </Badge>
              </Stack>
              <Divider sx={{ mb: 1.5, borderColor: '#F3F4F6' }} />
              {ticket.attachments?.length > 0 ? (
                ticket.attachments.map((a, i) => (
                  <Stack key={a.attachmentID || i} direction="row" spacing={1} alignItems="center" justifyContent="space-between"
                    sx={{ py: 0.9, px: 1, borderRadius: '8px', '&:hover': { backgroundColor: '#F5F5FF' }, transition: 'background-color 0.15s' }}
                  >
                    <Stack direction="row" spacing={1} alignItems="center" sx={{ overflow: 'hidden', flex: 1, cursor: 'pointer' }}
                      onClick={() => setPreviewAttachment(a)}
                    >
                      <AttachFileIcon sx={{ fontSize: 14, color: '#9CA3AF', flexShrink: 0 }} />
                      <Typography sx={{ fontSize: '0.78rem', color: '#3B82F6', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', '&:hover': { textDecoration: 'underline' } }}>
                        {a.filename || `Attachment ${i + 1}`}
                      </Typography>
                    </Stack>
                    <Tooltip title="Download">
                      <IconButton size="small" onClick={() => {
                        const byteChars = atob(a.file);
                        const byteArray = new Uint8Array(byteChars.length);
                        for (let j = 0; j < byteChars.length; j++) byteArray[j] = byteChars.charCodeAt(j);
                        const blob = new Blob([byteArray], { type: a.mimeType || 'application/octet-stream' });
                        const url = URL.createObjectURL(blob);
                        const link = document.createElement('a');
                        link.href = url; link.download = a.filename || `attachment-${i + 1}`;
                        document.body.appendChild(link); link.click(); document.body.removeChild(link);
                        setTimeout(() => URL.revokeObjectURL(url), 1000);
                      }}>
                        <DownloadIcon sx={{ fontSize: 15, color: '#6B7280' }} />
                      </IconButton>
                    </Tooltip>
                  </Stack>
                ))
              ) : (
                <Typography sx={{ fontSize: '0.78rem', color: '#9CA3AF', textAlign: 'center', py: 1 }}>No attachments</Typography>
              )}
            </Paper>
 
            <AttachmentPreviewModal
              open={Boolean(previewAttachment)}
              onClose={() => setPreviewAttachment(null)}
              attachment={previewAttachment}
            />
   

          <Paper sx={{ p: 2.5, borderRadius: '14px', boxShadow: '0 1px 8px rgba(0,0,0,0.06)', border: '1px solid #E5E7EB' }}>
            <Typography sx={{ fontWeight: 700, fontSize: '0.75rem', color: '#374151', textTransform: 'uppercase', letterSpacing: '0.08em', mb: 1.5 }}>Requester</Typography>
            <Divider sx={{ mb: 1.5, borderColor: '#F3F4F6' }} />
            <Stack direction="row" spacing={1.5} alignItems="center">
              <Avatar sx={{ width: 40, height: 40, background: 'linear-gradient(135deg, #97247E 0%, #C45AA8 100%)', fontSize: '0.9rem', fontWeight: 700, boxShadow: '0 2px 8px rgba(151,36,126,0.25)' }}>
                {ticket.requesterName?.[0]?.toUpperCase() ?? '?'}
              </Avatar>
              <Box>
                <Typography sx={{ fontWeight: 700, fontSize: '0.87rem', color: '#111827' }}>{ticket.requesterName}</Typography>
                <Typography sx={{ fontSize: '0.75rem', color: '#6B7280' }}>Employee ID: {ticket.requesterId}</Typography>
              </Box>
            </Stack>
          </Paper>
        </Stack>
      </Stack>

      <ReopenModal open={reopenModal} onClose={() => setReopenModal(false)} onConfirm={handleReopen} loading={reopenLoading} />
      <HoldModal open={holdModal} onClose={() => setHoldModal(false)} onConfirm={handleHold} loading={holdLoading} />
    </Box>
  );
}