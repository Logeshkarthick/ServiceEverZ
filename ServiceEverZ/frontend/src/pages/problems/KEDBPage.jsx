import React, { useState, useEffect, useCallback, useRef } from 'react';
import {
  Box, Typography, TextField, InputAdornment, Stack, Paper,
  Table, TableBody, TableCell, TableContainer, TableHead, TableRow,
  CircularProgress, Chip, IconButton, Divider, Tooltip,
  ToggleButtonGroup, ToggleButton, Link, Drawer, Tab, Tabs,
} from '@mui/material';
import SearchIcon        from '@mui/icons-material/Search';
import CloseIcon         from '@mui/icons-material/Close';
import RefreshIcon       from '@mui/icons-material/Refresh';
import BugReportIcon     from '@mui/icons-material/BugReport';
import BuildIcon         from '@mui/icons-material/Build';
import CheckCircleIcon   from '@mui/icons-material/CheckCircle';
import ContentCopyIcon   from '@mui/icons-material/ContentCopy';
import FilterListIcon    from '@mui/icons-material/FilterList';
import AttachFileIcon    from '@mui/icons-material/AttachFile';
import DownloadIcon      from '@mui/icons-material/Download';
import VisibilityIcon      from '@mui/icons-material/Visibility';
import InsertDriveFileIcon from '@mui/icons-material/InsertDriveFile';
import ImageIcon           from '@mui/icons-material/Image';
import PictureAsPdfIcon    from '@mui/icons-material/PictureAsPdf';
import FolderZipIcon       from '@mui/icons-material/FolderZip';
import {
  getAllKerRecords, searchKedb, getAllCategories,
  getProblemAttachments, getProblemAttachmentDownloadUrl,
} from '../../api/problemApi';
import AttachmentPreviewModal from '../../components/problem/AttachmentPreviewModel';
import toast from '../../utils/toast';

const fmt = (dt) => (dt ? new Date(dt).toLocaleDateString() : '—');
const fmtLong = (dt) => (dt ? new Date(dt).toLocaleString() : null);

// ── Attachment file-type helpers — same rules as the Problem panel's Attachments tab ──
function formatBytes(bytes) {
  if (!bytes) return '—';
  if (bytes < 1024)        return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function fileCategory(contentType = '') {
  if (contentType.startsWith('image/'))  return 'image';
  if (contentType === 'application/pdf') return 'pdf';
  if (contentType.includes('zip') || contentType.includes('compressed')) return 'archive';
  if (
    contentType.startsWith('text/') ||
    contentType === 'application/json' ||
    contentType === 'application/xml'
  ) return 'text';
  return 'other';
}

function FileTypeIcon({ contentType, size = 18 }) {
  const cat = fileCategory(contentType);
  const sx  = { fontSize: size };
  if (cat === 'image')   return <ImageIcon         sx={{ ...sx, color: '#2563EB' }} />;
  if (cat === 'pdf')     return <PictureAsPdfIcon  sx={{ ...sx, color: '#E01950' }} />;
  if (cat === 'archive') return <FolderZipIcon     sx={{ ...sx, color: '#D97706' }} />;
  return <InsertDriveFileIcon sx={{ ...sx, color: '#6B7280' }} />;
}

const ATTACHMENT_SECTIONS = [
  { value: 'ROOT_CAUSE',    label: 'Root Cause' },
  { value: 'WORKAROUND',    label: 'Workaround' },
  { value: 'PERMANENT_FIX', label: 'Permanent Fix' },
];

const SECTION_COLORS = {
  SOLUTION:      { color: '#374151', bg: '#F3F4F6' },
  ROOT_CAUSE:    { color: '#97247E', bg: '#F8EDFB' },
  WORKAROUND:    { color: '#D97706', bg: '#FEF3C7' },
  PERMANENT_FIX: { color: '#065F46', bg: '#D1FAE5' },
};

function sectionChip(section) {
  if (!section) return null;
  const cfg = SECTION_COLORS[section] || { color: '#6B7280', bg: '#F3F4F6' };
  return (
    <Chip
      label={section.replace(/_/g, ' ')}
      size="small"
      sx={{ backgroundColor: cfg.bg, color: cfg.color, fontWeight: 700, fontSize: '0.65rem', height: 20 }}
    />
  );
}

// ── Status Chip ────────────────────────────────────────────────────────────────
function StatusChip({ isActive }) {
  return (
    <Chip
      label={isActive ? 'Active' : 'Inactive'}
      size="small"
      sx={{
        backgroundColor: isActive ? '#D1FAE5' : '#E5E7EB',
        color: isActive ? '#065F46' : '#374151',
        fontWeight: 700,
        fontSize: '0.65rem',
      }}
    />
  );
}

// ── Detail Panel (right drawer) ────────────────────────────────────────────────
const Section = ({ title, icon, children }) => (
  <Box sx={{ mb: 2 }}>
    <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 0.75 }}>
      {icon && <Box sx={{ color: '#27235C', display: 'flex' }}>{icon}</Box>}
      <Typography
        variant="caption"
        sx={{ fontWeight: 700, color: '#27235C', textTransform: 'uppercase', letterSpacing: '0.08em' }}
      >
        {title}
      </Typography>
    </Stack>
    {children}
  </Box>
);

const InfoRow = ({ label, value }) => (
  <Stack direction="row" justifyContent="space-between" alignItems="flex-start" sx={{ py: 0.5 }}>
    <Typography variant="caption" sx={{ color: '#6B7280', minWidth: 130 }}>
      {label}
    </Typography>
    <Typography variant="caption" sx={{ fontWeight: 600, color: '#1A1A1A', textAlign: 'right', flex: 1 }}>
      {value ?? <span style={{ color: '#9CA3AF' }}>—</span>}
    </Typography>
  </Stack>
);

function KerDetailPanel({ ker, onClose }) {
  const [tab, setTab] = useState(0);
  const [attachments, setAttachments] = useState([]);
  const [attachmentsLoading, setAttachmentsLoading] = useState(false);
  const [sectionFilter, setSectionFilter]           = useState('ALL');
  const [previewOpen, setPreviewOpen]               = useState(false);
  const [previewAttachment, setPreviewAttachment]   = useState(null);
  const [previewBlobUrl, setPreviewBlobUrl]         = useState(null);
  const [previewTextContent, setPreviewTextContent] = useState(null);
  const [previewBlobLoading, setPreviewBlobLoading] = useState(false);

  // Reset to Details tab and clear the section filter whenever a different KER record is selected
  useEffect(() => { setTab(0); setSectionFilter('ALL'); }, [ker?.id]);

  // Attachments were uploaded against the Problem (RCA / workaround / permanent-fix
  // evidence) before it was closed and converted into this KER record. Surface them here
  // too so the closed problem's supporting files stay visible from the KEDB entry.
  // loadSeq guards against a slow response for a previously selected KER overwriting
  // the attachments of the one now showing.
  const loadSeq = useRef(0);
  const loadAttachments = useCallback(() => {
    const seq = ++loadSeq.current;
    if (!ker?.problemId) {
      setAttachments([]);
      return;
    }
    setAttachmentsLoading(true);
    getProblemAttachments(ker.problemId)
      .then((res) => {
        if (seq !== loadSeq.current) return;
        const list = res.data?.data ?? [];
        setAttachments(list.map((a) => ({
          ...a,
          downloadUrl: getProblemAttachmentDownloadUrl(ker.problemId, a.id),
        })));
      })
      .catch(() => { if (seq === loadSeq.current) setAttachments([]); })
      .finally(() => { if (seq === loadSeq.current) setAttachmentsLoading(false); });
  }, [ker?.problemId]);

  useEffect(() => { loadAttachments(); }, [loadAttachments]);

  // Fetch the file as a Blob so the preview modal gets an object URL with no
  // Content-Disposition: attachment header — otherwise PDFs auto-download instead of
  // rendering inline. Plain-text-ish files (text/*, JSON, XML) are read as text so
  // they render directly. Same behavior as the Problem panel's Attachments tab —
  // always opens the modal; never auto-downloads as a side effect of Preview.
  const openPreview = async (att) => {
    setPreviewAttachment(att);
    setPreviewOpen(true);
    setPreviewBlobUrl(null);
    setPreviewTextContent(null);

    const cat = fileCategory(att.contentType);
    if (cat === 'other' || cat === 'archive') {
      setPreviewBlobLoading(false);
      return;
    }

    setPreviewBlobLoading(true);
    try {
      const res = await fetch(att.downloadUrl, { credentials: 'include' });
      if (cat === 'text') {
        const text = await res.text();
        setPreviewTextContent(text);
      } else {
        const blob = await res.blob();
        const url  = URL.createObjectURL(blob);
        setPreviewBlobUrl(url);
      }
    } catch {
      setPreviewBlobUrl(null);
      setPreviewTextContent(null);
    } finally {
      setPreviewBlobLoading(false);
    }
  };

  const closePreview = () => {
    if (previewBlobUrl) URL.revokeObjectURL(previewBlobUrl);
    setPreviewBlobUrl(null);
    setPreviewTextContent(null);
    setPreviewOpen(false);
    setPreviewAttachment(null);
    setPreviewBlobLoading(false);
  };

  const tabs = ['Details', 'Attachments'];
  const attachmentCount = attachments.length;
  const filteredAttachments = sectionFilter === 'ALL'
    ? attachments
    : attachments.filter((a) => a.section === sectionFilter);

  // APP_BAR_HEIGHT must match the MUI AppBar height used in this app's layout.
  // The default MUI AppBar is 64 px on desktop and 56 px on mobile (xs).
  const APP_BAR_HEIGHT = { xs: 56, sm: 64 };

  return (
    <Drawer
      anchor="right"
      open={!!ker}
      onClose={onClose}
      // "temporary" variant overlays the page — table never shrinks
      variant="temporary"
      ModalProps={{
        keepMounted: true,
        // Offset the backdrop so it only covers the content area, not the navbar
        sx: {
          top: APP_BAR_HEIGHT,
          zIndex: (theme) => theme.zIndex.drawer,
        },
      }}
      PaperProps={{
        sx: {
          width: { xs: '100vw', sm: 540, md: 580 },
          // Push the drawer paper down below the top navbar
          top: APP_BAR_HEIGHT,
          height: { xs: `calc(100% - 56px)`, sm: `calc(100% - 64px)` },
          display: 'flex',
          flexDirection: 'column',
          overflow: 'hidden',
          boxShadow: '-8px 0 32px rgba(0,0,0,0.12)',
        },
      }}
    >
      {/* Guard: render nothing inside until a KER record is selected */}
      {ker && (
        <>
          {/* ── Header ── */}
          <Box
            sx={{
              px: 2.5,
              py: 2,
              borderBottom: '1px solid #E5E7EB',
              display: 'flex',
              alignItems: 'flex-start',
              justifyContent: 'space-between',
              flexShrink: 0,
              // Subtle gradient accent at top to signal it's an overlay panel
              backgroundImage: 'linear-gradient(180deg, #F8F7FF 0%, #fff 100%)',
            }}
          >
            <Box sx={{ flex: 1, pr: 1 }}>
              <Stack direction="row" alignItems="center" spacing={1} sx={{ mb: 0.5 }}>
                <Typography
                  variant="caption"
                  sx={{ fontFamily: 'monospace', color: '#27235C', fontWeight: 700, fontSize: '0.75rem' }}
                >
                  {ker.kerNumber}
                </Typography>
                <Tooltip title="Copy KER number">
                  <IconButton size="small" onClick={() => navigator.clipboard.writeText(ker.kerNumber)}>
                    <ContentCopyIcon sx={{ fontSize: 12, color: '#9CA3AF' }} />
                  </IconButton>
                </Tooltip>
              </Stack>
              <Typography variant="subtitle2" sx={{ fontWeight: 700, lineHeight: 1.3, fontSize: '0.9rem' }}>
                {ker.title}
              </Typography>
              <Stack direction="row" spacing={0.5} sx={{ mt: 0.75, flexWrap: 'wrap', gap: 0.5 }}>
                <StatusChip isActive={ker.isActive} />
              </Stack>
            </Box>
            <Stack direction="row" spacing={0.5}>
              <Tooltip title="Refresh">
                <IconButton size="small" onClick={loadAttachments}>
                  <RefreshIcon fontSize="small" sx={{ color: '#6B7280' }} />
                </IconButton>
              </Tooltip>
              <Tooltip title="Close panel">
                <IconButton onClick={onClose} size="small">
                  <CloseIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Stack>
          </Box>

          {/* ── Tabs ── */}
          <Tabs
            value={tab}
            onChange={(_, v) => setTab(v)}
            variant="fullWidth"
            sx={{
              borderBottom: '1px solid #E5E7EB',
              flexShrink: 0,
              '& .MuiTab-root': { fontSize: '0.75rem', fontWeight: 600, textTransform: 'none', minHeight: 40 },
              '& .Mui-selected': { color: '#27235C' },
              '& .MuiTabs-indicator': { backgroundColor: '#27235C' },
            }}
          >
            {tabs.map((label) => (
              <Tab
                key={label}
                label={
                  label === 'Attachments' && attachmentCount > 0 ? (
                    <Stack direction="row" spacing={0.5} alignItems="center">
                      <span>{label}</span>
                      <Box
                        component="span"
                        sx={{
                          px: 0.8, minWidth: 18, textAlign: 'center',
                          background: '#27235C', color: '#fff',
                          borderRadius: 10, fontSize: '0.6rem', fontWeight: 700,
                          lineHeight: '16px', display: 'inline-block',
                        }}
                      >
                        {attachmentCount}
                      </Box>
                    </Stack>
                  ) : label
                }
              />
            ))}
          </Tabs>

          {/* ── Tab Body — scrollable ── */}
          <Box sx={{ flex: 1, overflowY: 'auto' }}>

            {/* Details — KER info + Symptoms / Root Cause / Workaround / Permanent Fix */}
            {tab === 0 && (
              <Box sx={{ px: 2.5, py: 2 }}>

                <Section title="Details">
                  <InfoRow label="KER Number"    value={ker.kerNumber} />
                  <InfoRow label="Problem"       value={ker.problemNumber} />
                  <InfoRow label="Affected CI"   value={ker.affectedCi} />
                  <InfoRow label="Created By"    value={ker.createdBySpName} />
                  <InfoRow label="Created"       value={fmtLong(ker.createdAt)} />
                  {ker.resolvedAt && <InfoRow label="Resolved" value={fmtLong(ker.resolvedAt)} />}
                </Section>

                {ker.symptoms && (
                  <>
                    <Divider sx={{ my: 1.5 }} />
                    <Section title="Symptoms" icon={<BugReportIcon sx={{ fontSize: 14 }} />}>
                      <Typography variant="body2" sx={{ color: '#374151', lineHeight: 1.6, whiteSpace: 'pre-wrap' }}>
                        {ker.symptoms}
                      </Typography>
                    </Section>
                  </>
                )}

                {ker.rootCause && (
                  <>
                    <Divider sx={{ my: 1.5 }} />
                    <Section title="Root Cause" icon={<BugReportIcon sx={{ fontSize: 14 }} />}>
                      <Typography variant="body2" sx={{ color: '#374151', lineHeight: 1.6, whiteSpace: 'pre-wrap' }}>
                        {ker.rootCause}
                      </Typography>
                    </Section>
                  </>
                )}

                {ker.workaround && (
                  <>
                    <Divider sx={{ my: 1.5 }} />
                    <Section title="Workaround" icon={<BuildIcon sx={{ fontSize: 14 }} />}>
                      <Typography variant="body2" sx={{ color: '#374151', lineHeight: 1.6, whiteSpace: 'pre-wrap' }}>
                        {ker.workaround}
                      </Typography>
                    </Section>
                  </>
                )}

                {ker.permanentFix && (
                  <>
                    <Divider sx={{ my: 1.5 }} />
                    <Section title="Permanent Fix" icon={<CheckCircleIcon sx={{ fontSize: 14, color: '#059669' }} />}>
                      <Typography variant="body2" sx={{ color: '#374151', lineHeight: 1.6, whiteSpace: 'pre-wrap' }}>
                        {ker.permanentFix}
                      </Typography>
                    </Section>
                  </>
                )}
              </Box>
            )}

            {/* Attachments — carried over from the closed Problem this KER was created from.
                Read-only evidence (no upload/delete here — the record is historical).
                Same UI as the Problem panel's Attachments tab: section filter, file-type
                icon, section, size, uploaded date/by, and preview + download actions. */}
            {tab === 1 && (
              <Box sx={{ px: 2.5, py: 2 }}>
                {/* Section Filter chips */}
                <Stack direction="row" spacing={0.75} alignItems="center" sx={{ mb: 1.5, flexWrap: 'wrap' }}>
                  <Typography variant="caption" sx={{ color: '#6B7280', mr: 0.5 }}>Filter:</Typography>
                  {[{ value: 'ALL', label: 'All' }, ...ATTACHMENT_SECTIONS].map((s) => (
                    <Chip
                      key={s.value}
                      label={s.label}
                      size="small"
                      clickable
                      onClick={() => setSectionFilter(s.value)}
                      sx={{
                        height: 22, fontSize: '0.68rem',
                        fontWeight: sectionFilter === s.value ? 700 : 500,
                        backgroundColor: sectionFilter === s.value ? '#27235C' : '#F3F4F6',
                        color: sectionFilter === s.value ? '#fff' : '#374151',
                        '&:hover': { backgroundColor: sectionFilter === s.value ? '#27235C' : '#E5E7EB' },
                      }}
                    />
                  ))}
                </Stack>

                {attachmentsLoading ? (
                  <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}>
                    <CircularProgress size={26} />
                  </Box>
                ) : filteredAttachments.length === 0 ? (
                  <Box sx={{ textAlign: 'center', py: 5, border: '2px dashed #E5E7EB', borderRadius: '12px', backgroundColor: '#FAFAFA' }}>
                    <AttachFileIcon sx={{ fontSize: 36, color: '#D1D5DB', mb: 1 }} />
                    <Typography variant="body2" sx={{ color: '#9CA3AF' }}>
                      {attachments.length === 0 ? 'No attachments' : 'No attachments in this section'}
                    </Typography>
                  </Box>
                ) : (
                  <TableContainer
                    component={Paper}
                    elevation={0}
                    sx={{ border: '1px solid #E5E7EB', borderRadius: '10px', overflow: 'auto' }}
                  >
                    <Table size="small">
                      <TableHead>
                        <TableRow sx={{ backgroundColor: '#F9FAFB' }}>
                          <TableCell sx={{ width: 32, fontWeight: 700, fontSize: '0.7rem', color: '#374151' }} />
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.7rem', color: '#374151' }}>File Name</TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.7rem', color: '#374151' }}>Section</TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.7rem', color: '#374151' }}>Size</TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.7rem', color: '#374151' }}>Uploaded</TableCell>
                          <TableCell sx={{ fontWeight: 700, fontSize: '0.7rem', color: '#374151' }} align="right">Actions</TableCell>
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {filteredAttachments.map((att) => (
                          <TableRow key={att.id} hover sx={{ '&:hover': { backgroundColor: '#F8F8FE' } }}>
                            <TableCell sx={{ pl: 1.5 }}>
                              <FileTypeIcon contentType={att.contentType} size={16} />
                            </TableCell>
                            <TableCell>
                              <Typography
                                variant="caption"
                                sx={{ fontWeight: 600, color: '#1F2937', display: 'block', wordBreak: 'break-word' }}
                              >
                                {att.originalFileName}
                              </Typography>
                              <Typography variant="caption" sx={{ color: '#9CA3AF', fontSize: '0.63rem' }}>
                                {att.contentType}
                              </Typography>
                            </TableCell>
                            <TableCell>{sectionChip(att.section)}</TableCell>
                            <TableCell>
                              <Typography variant="caption" sx={{ color: '#6B7280' }}>{formatBytes(att.fileSize)}</Typography>
                            </TableCell>
                            <TableCell>
                              <Typography variant="caption" sx={{ color: '#6B7280' }}>
                                {att.uploadedAt ? new Date(att.uploadedAt).toLocaleDateString() : '—'}
                              </Typography>
                              {att.uploadedBySpName && (
                                <Typography variant="caption" sx={{ display: 'block', color: '#9CA3AF', fontSize: '0.63rem' }}>
                                  {att.uploadedBySpName}
                                </Typography>
                              )}
                            </TableCell>
                            <TableCell align="right" sx={{ pr: 1 }}>
                              <Stack direction="row" justifyContent="flex-end" spacing={0.5}>
                                <Tooltip title="Preview">
                                  <span>
                                    <IconButton
                                      size="small"
                                      disabled={previewBlobLoading && previewAttachment?.id === att.id}
                                      onClick={() => openPreview(att)}
                                      sx={{ color: '#2563EB' }}
                                    >
                                      {previewBlobLoading && previewAttachment?.id === att.id
                                        ? <CircularProgress size={14} />
                                        : <VisibilityIcon sx={{ fontSize: 16 }} />}
                                    </IconButton>
                                  </span>
                                </Tooltip>
                                <Tooltip title="Download">
                                  <IconButton
                                    size="small"
                                    component={Link}
                                    href={att.downloadUrl}
                                    target="_blank"
                                    rel="noopener"
                                    sx={{ color: '#27235C' }}
                                  >
                                    <DownloadIcon sx={{ fontSize: 16 }} />
                                  </IconButton>
                                </Tooltip>
                              </Stack>
                            </TableCell>
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  </TableContainer>
                )}
              </Box>
            )}
          </Box>

          {/* Preview Modal — receives blob URL / text so images, PDFs, and text
              files render inline, instead of downloading */}
          <AttachmentPreviewModal
            open={previewOpen}
            onClose={closePreview}
            attachment={previewAttachment}
            downloadUrl={previewAttachment?.downloadUrl}
            previewUrl={previewBlobUrl}
            previewText={previewTextContent}
            previewLoading={previewBlobLoading}
          />
        </>
      )}
    </Drawer>
  );
}

// ── Main Page ──────────────────────────────────────────────────────────────────
export default function KEDBPage() {
  const [records, setRecords]     = useState([]);
  const [categories, setCategories] = useState([]);
  const [loading, setLoading]     = useState(false);
  const [search, setSearch]       = useState('');
  const [statusFilter, setStatusFilter] = useState('all'); // 'all' | 'active' | 'inactive'
  const [categoryFilter, setCategoryFilter] = useState('all');
  const [selected, setSelected]   = useState(null);

  // ── Loaders ────────────────────────────────────────────────────────────────
  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [kerRes, catRes] = await Promise.all([
        getAllKerRecords(),
        getAllCategories(false),
      ]);
      setRecords(kerRes.data?.data ?? []);
      setCategories(catRes.data?.data ?? []);
    } catch {
      toast.error('Failed to load KEDB records');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  // ── Search ─────────────────────────────────────────────────────────────────
  const handleSearch = async (e) => {
    const val = e.target.value;
    setSearch(val);
    if (val.trim().length >= 3) {
      try {
        const res = await searchKedb(val.trim());
        setRecords(res.data?.data ?? []);
      } catch {}
    } else if (!val.trim()) {
      load();
    }
  };

  // ── Filtered list ──────────────────────────────────────────────────────────
  const displayed = records.filter((r) => {
    // Client-side search (< 3 chars)
    if (search.trim() && search.trim().length < 3) {
      const q = search.toLowerCase();
      const matchesSearch =
        r.title?.toLowerCase().includes(q) ||
        r.kerNumber?.toLowerCase().includes(q) ||
        r.problemNumber?.toLowerCase().includes(q) ||
        r.affectedCi?.toLowerCase().includes(q);
      if (!matchesSearch) return false;
    }

    // Status filter
    if (statusFilter === 'active' && !r.isActive) return false;
    if (statusFilter === 'inactive' && r.isActive) return false;

    // Category filter — KER records carry categoryName via the linked problem
    if (categoryFilter !== 'all' && r.categoryName !== categoryFilter) return false;

    return true;
  });

  // Unique category names from loaded records
  const categoryOptions = [...new Set(records.map((r) => r.categoryName).filter(Boolean))].sort();

  return (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: 'calc(100vh - 64px)', overflow: 'hidden' }}>

      {/* ── Page header ───────────────────────────────────────────────────── */}
      <Box sx={{ px: 3, pt: 3, pb: 2, flexShrink: 0 }}>
        <Stack direction="row" justifyContent="space-between" alignItems="center" sx={{ mb: 2 }}>
          <Box>
            <Typography variant="h5" sx={{ fontWeight: 700, color: '#27235C' }}>
              Known Error Database (KEDB)
            </Typography>
            <Typography variant="body2" sx={{ color: '#6B7280' }}>
              Catalogue of known errors with documented workarounds and permanent fixes
            </Typography>
          </Box>
          <Tooltip title="Refresh">
            <IconButton onClick={load} size="small" sx={{ border: '1px solid #E5E7EB' }}>
              <RefreshIcon fontSize="small" />
            </IconButton>
          </Tooltip>
        </Stack>

        {/* ── Toolbar: search + filters ──────────────────────────────────── */}
        <Stack direction="row" spacing={2} alignItems="center" flexWrap="wrap" sx={{ rowGap: 1 }}>
          {/* Search */}
          <TextField
            size="small"
            placeholder="Search by title, KER number, CI…"
            value={search}
            onChange={handleSearch}
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <SearchIcon fontSize="small" sx={{ color: '#9CA3AF' }} />
                </InputAdornment>
              ),
            }}
            sx={{ width: 340 }}
          />

          {/* Status filter */}
          <Stack direction="row" alignItems="center" spacing={0.5}>
            <FilterListIcon sx={{ fontSize: 16, color: '#6B7280' }} />
            <ToggleButtonGroup
              value={statusFilter}
              exclusive
              onChange={(_, v) => v && setStatusFilter(v)}
              size="small"
              sx={{
                '& .MuiToggleButton-root': {
                  px: 1.5, py: 0.4, fontSize: '0.72rem', textTransform: 'none', border: '1px solid #E5E7EB',
                  '&.Mui-selected': { backgroundColor: '#27235C', color: '#fff', borderColor: '#27235C' },
                  '&.Mui-selected:hover': { backgroundColor: '#1B193F' },
                },
              }}
            >
              <ToggleButton value="all">All</ToggleButton>
              <ToggleButton value="active">Active</ToggleButton>
              <ToggleButton value="inactive">Inactive</ToggleButton>
            </ToggleButtonGroup>
          </Stack>

          {/* Category filter — only shown when categories exist in the data */}
          {categoryOptions.length > 0 && (
            <ToggleButtonGroup
              value={categoryFilter}
              exclusive
              onChange={(_, v) => v && setCategoryFilter(v)}
              size="small"
              sx={{
                flexWrap: 'wrap',
                gap: 0.5,
                '& .MuiToggleButtonGroup-grouped': { borderRadius: '4px !important', border: '1px solid #E5E7EB !important' },
                '& .MuiToggleButton-root': {
                  px: 1.5, py: 0.4, fontSize: '0.72rem', textTransform: 'none',
                  '&.Mui-selected': { backgroundColor: '#EEF2FF', color: '#27235C', borderColor: '#27235C !important', fontWeight: 700 },
                },
              }}
            >
              <ToggleButton value="all">All Categories</ToggleButton>
              {categoryOptions.map((c) => (
                <ToggleButton key={c} value={c}>{c}</ToggleButton>
              ))}
            </ToggleButtonGroup>
          )}

          <Typography variant="caption" sx={{ color: '#9CA3AF', ml: 'auto !important' }}>
            {displayed.length} record{displayed.length !== 1 ? 's' : ''}
          </Typography>
        </Stack>
      </Box>

      {/* ── Body: table + optional detail panel ───────────────────────────── */}
      <Box sx={{ flex: 1, display: 'flex', overflow: 'hidden' }}>

        {/* Table area */}
        <Box sx={{ flex: 1, display: 'flex', flexDirection: 'column', overflow: 'hidden', px: 3, pb: 3 }}>
          {loading ? (
            <Box sx={{ display: 'flex', justifyContent: 'center', py: 8 }}>
              <CircularProgress />
            </Box>
          ) : displayed.length === 0 ? (
            <Paper elevation={0} sx={{ border: '1px solid #E5E7EB', borderRadius: 2, p: 6, textAlign: 'center' }}>
              <Typography variant="body2" sx={{ color: '#9CA3AF' }}>No KEDB records found</Typography>
            </Paper>
          ) : (
            <TableContainer
              component={Paper}
              elevation={0}
              sx={{ border: '1px solid #E5E7EB', borderRadius: 2, flex: 1, overflow: 'auto' }}
            >
              <Table stickyHeader size="small">
                <TableHead>
                  <TableRow>
                    <TableCell>KER Number</TableCell>
                    <TableCell>Problem</TableCell>
                    <TableCell>Title</TableCell>
                    <TableCell>Affected CI</TableCell>
                    <TableCell>Created By</TableCell>
                    <TableCell>Status</TableCell>
                    <TableCell>Date</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {displayed.map((ker) => {
                    const isSelected = selected?.id === ker.id;
                    return (
                      <TableRow
                        key={ker.id}
                        hover
                        selected={isSelected}
                        onClick={() => setSelected(isSelected ? null : ker)}
                        sx={{
                          cursor: 'pointer',
                          backgroundColor: isSelected ? '#EEF2FF' : undefined,
                          borderLeft: isSelected ? '3px solid #27235C' : '3px solid transparent',
                          '&:hover': { backgroundColor: '#F5F5FF' },
                        }}
                      >
                        <TableCell>
                          <Typography
                            variant="caption"
                            sx={{ fontFamily: 'monospace', fontWeight: 700, color: '#27235C' }}
                          >
                            {ker.kerNumber}
                          </Typography>
                        </TableCell>
                        <TableCell>
                          <Typography variant="caption" sx={{ fontFamily: 'monospace', color: '#6B7280' }}>
                            {ker.problemNumber}
                          </Typography>
                        </TableCell>
                        <TableCell>
                          <Typography
                            variant="body2"
                            sx={{
                              fontWeight: 500,
                              maxWidth: selected ? 160 : 280,
                              overflow: 'hidden',
                              textOverflow: 'ellipsis',
                              whiteSpace: 'nowrap',
                            }}
                          >
                            {ker.title}
                          </Typography>
                        </TableCell>
                        {/* <TableCell>
                          <Typography variant="caption">{ker.categoryName ?? '—'}</Typography>
                        </TableCell> */}
                        <TableCell>
                          <Typography variant="caption">{ker.affectedCi || '—'}</Typography>
                        </TableCell>
                        <TableCell>
                          <Typography variant="caption">{ker.createdBySpName || '—'}</Typography>
                        </TableCell>
                        <TableCell>
                          <StatusChip isActive={ker.isActive} />
                        </TableCell>
                        <TableCell>
                          <Typography variant="caption">{fmt(ker.createdAt)}</Typography>
                        </TableCell>
                      </TableRow>
                    );
                  })}
                </TableBody>
              </Table>
            </TableContainer>
          )}
        </Box>

        {/* Right detail panel */}
        {selected && (
          <KerDetailPanel
            ker={selected}
            onClose={() => setSelected(null)}
          />
        )}
      </Box>
    </Box>
  );
}
