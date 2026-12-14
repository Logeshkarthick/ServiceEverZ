import React, { useState, useEffect, useMemo } from 'react';
import {
  Box, Typography, TextField, InputAdornment, Button,
  Dialog, DialogContent, DialogTitle, Chip, CircularProgress,
  Grid, IconButton, Select, MenuItem, FormControl,
  Pagination, PaginationItem, Tooltip, LinearProgress,
  DialogActions, DialogContentText,
} from '@mui/material';
import SearchIcon from '@mui/icons-material/Search';
import ClearIcon from '@mui/icons-material/Clear';
import AddIcon from '@mui/icons-material/Add';
import CloseIcon from '@mui/icons-material/Close';
import FilterListIcon from '@mui/icons-material/FilterList';
import AccessTimeIcon from '@mui/icons-material/AccessTime';
import CalendarTodayIcon from '@mui/icons-material/CalendarToday';
import EmptyPanel from '../../components/EmptyPanel';
import StatusBadge from '../../components/StatusBadge';
import ArticleForm from '../../components/support/ArticleForm';
import ArticleDetailPanel from '../../components/support/ArticleDetailPanel';
import { useAuth } from '../../context/AuthContext';
import {
  getAllArticles,
  getArticleById,
  getVersionHistory,
  getVersionById,
  submitForApproval,
  getCategories,
  activateArticle,
  deactivateArticle,
  deleteArticle,
  getArticleRatingSummary,
} from '../../api/kbApi';
import toast from '../../utils/toast';
import ConfirmDialog from '../../components/common/ConfirmDialog';
import '../../styles/global.css';

const ARTICLES_PER_PAGE = 8;

const TABS = ['All', 'Published', 'Under Review', 'Draft', 'Rejected'];
const TAB_STATUS = {
  All: null,
  Published: 'PUBLISHED',
  'Under Review': 'UNDER_REVIEW',
  Draft: 'DRAFT',
  Rejected: 'REJECTED',
};

/* ── helpers ── */
function estimateReadTime(article) {
  const raw = [article.summary, article.content, article.resolutionSteps]
    .filter(Boolean)
    .join(' ');
  const words = raw.replace(/<[^>]*>/g, '').split(/\s+/).filter(Boolean).length;
  return Math.max(1, Math.round(words / 200));
}

function formatDate(dateStr) {
  if (!dateStr) return '';
  try {
    const d = new Date(dateStr);
    return d.toLocaleDateString('en-US', { month: 'short', year: 'numeric' });
  } catch {
    return dateStr;
  }
}

/* ── Article Card ── */
function ArticleCard({ article, onClick }) {
  const readTime = estimateReadTime(article);
  const dateStr = formatDate(article.publishedAt || article.updatedAt || article.createdAt);

  return (
    <Box
      onClick={() => onClick(article)}
      sx={{
        background: '#fff',
        borderRadius: '12px',
        border: '1.5px solid #ebebf0',
        p: 2.5,
        cursor: 'pointer',
        display: 'flex',
        flexDirection: 'column',
        gap: 1.2,
        height: '100%',
        transition: 'box-shadow .18s, border-color .18s, transform .18s',
        '&:hover': {
          boxShadow: '0 4px 20px rgba(39,35,92,0.13)',
          borderColor: '#27235C',
          transform: 'translateY(-2px)',
        },
      }}
    >
      {/* Status chip */}
      <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
        {article.categoryName && (
          <Chip
            label={article.categoryName}
            size="small"
            sx={{ fontSize: 10, fontWeight: 700, height: 20, background: '#eeedf6', color: '#27235C', borderRadius: '10px' }}
          />
        )}
        {article.status && (
          <Box sx={{ ml: 'auto' }}>
            <StatusBadge status={article.status?.toString()} />
          </Box>
        )}
      </Box>

      {/* KB Number */}
      {article.kbNumber && (
        <Typography sx={{ fontSize: 11, fontWeight: 700, color: '#97247E', fontFamily: 'monospace' }}>
          {article.kbNumber}
        </Typography>
      )}

      {/* Title */}
      <Typography
        sx={{
          fontWeight: 700, fontSize: 14, color: '#1c1a3a',
          lineHeight: 1.45, flex: 1,
          display: '-webkit-box', WebkitLineClamp: 3,
          WebkitBoxOrient: 'vertical', overflow: 'hidden',
        }}
      >
        {article.title}
      </Typography>

      {/* Footer */}
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, mt: 'auto', pt: 1 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.4, color: '#888' }}>
          <AccessTimeIcon sx={{ fontSize: 13 }} />
          <Typography sx={{ fontSize: 12, color: '#888' }}>{readTime} min read</Typography>
        </Box>
        {dateStr && (
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.4, color: '#888' }}>
            <CalendarTodayIcon sx={{ fontSize: 13 }} />
            <Typography sx={{ fontSize: 12, color: '#888' }}>{dateStr}</Typography>
          </Box>
        )}
      </Box>
    </Box>
  );
}

/* ── Form Wrapper ── */
const FormWrapper = ({ children }) => (
  <Box
    sx={{
      minHeight: 'calc(100vh - 64px)',
      display: 'flex',
      justifyContent: 'center',
      alignItems: 'flex-start',
      p: { xs: 2, md: 4 },
    }}
  >
    <Box sx={{ width: '100%', maxWidth: '100%' }}>
      {children}
    </Box>
  </Box>
);

/* ── Main Page ── */
export default function SupportPersonnelPage() {
  const { user } = useAuth();
  const AUTHOR_ID = user?.userId ?? user?.id ?? null;

  const [tab, setTab] = useState('All');
  const [view, setView] = useState('list');
  const [articles, setArticles] = useState([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(false);
  const [page, setPage] = useState(1);
  const [editPrefill, setEditPrefill] = useState(null);
  const [categories, setCategories] = useState([]);
  const [selectedCategory, setSelectedCategory] = useState('');

  /* Modal state */
  const [modalOpen, setModalOpen] = useState(false);
  const [selected, setSelected] = useState(null);
  const [detail, setDetail] = useState(null);
  const [versions, setVersions] = useState([]);
  const [loadingDetail, setLoadingDetail] = useState(false);

  /* Ratings panel state */
  const [ratingsData, setRatingsData] = useState(null);
  const [ratingsOpen, setRatingsOpen] = useState(false);
  const [loadingRatings, setLoadingRatings] = useState(false);

  /* Confirm activate / deactivate dialog */
  const [confirmAction, setConfirmAction] = useState(null); // 'activate' | 'deactivate' | null
  const [actionLoading, setActionLoading] = useState(false);

  /* Confirm delete dialog */
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false);
  const [deletingId, setDeletingId] = useState(null);

  useEffect(() => { loadArticles(); }, [tab]);
  useEffect(() => { loadCategories(); }, []);

  const loadCategories = async () => {
    try {
      const res = await getCategories();
      setCategories(res.data?.data || res.data || []);
    } catch {}
  };

  const loadArticles = async () => {
    setLoading(true);
    try {
      const res = await getAllArticles();
      const list = res.data?.data || res.data || [];
      const statusFilter = TAB_STATUS[tab];
      setArticles(statusFilter ? list.filter(a => a.status?.toString() === statusFilter) : list);
    } catch {
      setArticles([]);
    }
    setLoading(false);
  };

  const selectArticle = async (article) => {
    setSelected(article);
    setModalOpen(true);
    setDetail(null);
    setVersions([]);
    setLoadingDetail(true);
    try {
      const [dr, vr] = await Promise.all([
        getArticleById(article.id),
        getVersionHistory(article.id, 'SUPPORT_PERSONNEL'),
      ]);
      setDetail(dr.data?.data || dr.data);
      setVersions(vr.data?.data || vr.data || []);
    } catch {
      setDetail(article);
      setVersions([]);
    }
    setLoadingDetail(false);
  };

  const handleEdit = async () => {
    if (currentVersion?.versionId && currentVersion.versionId !== detail?.currentVersionId) {
      try {
        const res = await getVersionById(currentVersion.versionId);
        const vd = res.data?.data || res.data;
        setEditPrefill({
          ...detail,
          title: vd.title,
          summary: vd.summary,
          changeSummary: vd.changeSummary,
          attachmentOriginalName: vd.attachmentOriginalName,
          attachmentMimeType: vd.attachmentMimeType,
          attachmentSizeBytes: vd.attachmentSizeBytes,
        });
      } catch {
        setEditPrefill(detail);
      }
    } else {
      setEditPrefill(detail);
    }
    setModalOpen(false);
    setView('edit');
  };

  const handleSubmitApproval = async () => {
    const submittableVersion = versions.find(
      v => v.state?.toString() === 'DRAFT' || v.state?.toString() === 'SENT_BACK'
    );
    const versionId = submittableVersion?.versionId || detail?.currentVersionId;
    if (!versionId) {
      toast.error('No version found to submit.');
      return;
    }
    try {
      await submitForApproval(detail.id, versionId);
      toast.success('Article submitted for approval!');
      setModalOpen(false);
      await loadArticles();
    } catch (e) {
      toast.error(e.response?.data?.message || 'Failed to submit for approval.');
    }
  };

  const handleEditSuccess = async () => {
    setEditPrefill(null);
    setView('list');
    await loadArticles();
  };

  const handleCreateSuccess = async () => {
    setView('list');
    await loadArticles();
  };

  // Buttons only open the confirmation dialog; the API call runs on confirm.
  const handleActivate = () => { if (detail) setConfirmAction('activate'); };
  const handleDeactivate = () => { if (detail) setConfirmAction('deactivate'); };

  const handleConfirmAction = async () => {
    if (!detail || !confirmAction) return;
    setActionLoading(true);
    try {
      if (confirmAction === 'activate') {
        await activateArticle(detail.id);
        toast.success('Article activated (PUBLISHED)!');
      } else {
        await deactivateArticle(detail.id);
        toast.success('Article deactivated (ARCHIVED)!');
      }
      setConfirmAction(null);
      setModalOpen(false);
      await loadArticles();
    } catch (e) {
      toast.error(e.response?.data?.message || `Failed to ${confirmAction} article.`);
      setConfirmAction(null);
    } finally {
      setActionLoading(false);
    }
  };

  const handleDeleteRequest = () => {
    setDeletingId(detail?.id);
    setConfirmDeleteOpen(true);
  };

  const handleDeleteConfirm = async () => {
    if (!deletingId) return;
    setConfirmDeleteOpen(false);
    try {
      await deleteArticle(deletingId);
      toast.success('Article deleted successfully!');
      setModalOpen(false);
      setDeletingId(null);
      await loadArticles();
    } catch (e) {
      toast.error(e.response?.data?.message || 'Failed to delete article.');
      setDeletingId(null);
    }
  };

  const handleViewRatings = async (articleId) => {
    setRatingsData(null);
    setRatingsOpen(true);
    setLoadingRatings(true);
    try {
      const res = await getArticleRatingSummary(articleId);
      setRatingsData(res.data?.data || res.data);
    } catch {
      toast.error('Failed to load ratings.');
      setRatingsOpen(false);
    }
    setLoadingRatings(false);
  };

  /* Derived detail state */
  const status = detail?.status?.toString();
  const isDraft = status === 'DRAFT';
  const isRejected = status === 'REJECTED';
  const canAddVersion = status === 'PUBLISHED';
  const currentVersion = versions.find(
    v => v.state?.toString() === 'DRAFT' || v.state?.toString() === 'SENT_BACK'
  ) || versions.find(v => v.versionId === detail?.currentVersionId);
  const hasDraftVersion = !!(
    currentVersion?.state?.toString() === 'DRAFT' ||
    currentVersion?.state?.toString() === 'SENT_BACK'
  );

  /* ── Filtered list (with robust category matching) ── */
  const filtered = useMemo(() => {
    return articles.filter(a => {
      /* search match */
      const matchesSearch =
        !search ||
        a.title?.toLowerCase().includes(search.toLowerCase()) ||
        a.kbNumber?.toLowerCase().includes(search.toLowerCase());

      /* category match — try both id and name */
      let matchesCategory = true;
      if (selectedCategory) {
        const selectedCat = categories.find(
          c => String(c.id ?? c.name) === selectedCategory
        );
        if (selectedCat) {
          const byId =
            a.categoryId !== undefined &&
            a.categoryId !== null &&
            String(a.categoryId) === String(selectedCat.id);
          const byName =
            a.categoryName &&
            selectedCat.name &&
            a.categoryName.trim().toLowerCase() === selectedCat.name.trim().toLowerCase();
          matchesCategory = byId || byName;
        } else {
          matchesCategory =
            String(a.categoryId) === selectedCategory ||
            a.categoryName === selectedCategory;
        }
      }

      return matchesSearch && matchesCategory;
    });
  }, [articles, search, selectedCategory, categories]);

  const totalPages = Math.ceil(filtered.length / ARTICLES_PER_PAGE);

  const pagedArticles = useMemo(() => {
    const start = (page - 1) * ARTICLES_PER_PAGE;
    return filtered.slice(start, start + ARTICLES_PER_PAGE);
  }, [filtered, page]);

  /* reset to page 1 whenever filter changes */
  useEffect(() => { setPage(1); }, [search, selectedCategory, tab]);

  /* ── Form views ── */
  if (view === 'edit' && detail) {
    return (
      <FormWrapper>
        <ArticleForm
          authorId={AUTHOR_ID}
          articleId={detail.id}
          versionId={currentVersion?.versionId || detail.currentVersionId}
          isEdit
          prefill={editPrefill || detail}
          onSuccess={handleEditSuccess}
          onCancel={() => setView('list')}
        />
      </FormWrapper>
    );
  }

  if (view === 'create') {
    return (
      <FormWrapper>
        <ArticleForm
          authorId={AUTHOR_ID}
          onSuccess={handleCreateSuccess}
          onCancel={() => setView('list')}
        />
      </FormWrapper>
    );
  }

  if (view === 'newVersion' && detail) {
    return (
      <FormWrapper>
        <ArticleForm
          authorId={AUTHOR_ID}
          articleId={detail.id}
          isNewVersion
          prefill={editPrefill || detail}
          onSuccess={handleEditSuccess}
          onCancel={() => setView('list')}
        />
      </FormWrapper>
    );
  }

  /* ── Selected category label (for result count) ── */
  const selectedCatLabel = selectedCategory
    ? categories.find(c => String(c.id ?? c.name) === selectedCategory)?.name
    : null;

  return (
    <Box sx={{ p: { xs: 2, md: 3 }, minHeight: 'calc(100vh - 64px)', background: '#f7f7fb' }}>

      {/* ── Page Header: title left, button right ── */}
      <Box sx={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', mb: 2.5 }}>
        <Box>
          <Typography variant="h2" sx={{ fontWeight: 800, color: '#282367', lineHeight: 1.3 }}>
            Knowledge Base
          </Typography>
          <Typography sx={{ fontSize: 13, color: '#6b6b8a', mt: 0.4 }}>
            Manage and publish knowledge articles
          </Typography>
        </Box>
        <Button
          variant="contained"
          startIcon={<AddIcon />}
          onClick={() => setView('create')}
          sx={{
            backgroundColor: '#97247E',
            '&:hover': { backgroundColor: '#7a1c65' },
            borderRadius: '50px',
            px: 2.5,
            flexShrink: 0,
            mt: 0.5,
          }}
        >
          New Article
        </Button>
      </Box>

      {/* ── Search + Category Filter (left-aligned) ── */}
      <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'center', mb: 2, flexWrap: 'wrap' }}>
        <TextField
          size="medium"
          placeholder="Search articles by title, KB number..."
          value={search}
          onChange={e => setSearch(e.target.value)}
          sx={{
            width: { xs: '100%', sm: 380 },
            background: '#fff',
            borderRadius: '50px',
            boxShadow: '0 2px 12px rgba(39,35,92,0.08)',
            '& .MuiOutlinedInput-root': {
              borderRadius: '50px',
              '& fieldset': { borderColor: '#dddde8' },
              '&:hover fieldset': { borderColor: '#27235C' },
              '&.Mui-focused fieldset': { borderColor: '#27235C' },
            },
          }}
          InputProps={{
            startAdornment: (
              <InputAdornment position="start">
                <SearchIcon sx={{ color: '#6b6b8a', fontSize: 22 }} />
              </InputAdornment>
            ),
            endAdornment: search ? (
              <InputAdornment position="end">
                <IconButton size="small" onClick={() => setSearch('')}>
                  <ClearIcon fontSize="small" />
                </IconButton>
              </InputAdornment>
            ) : null,
          }}
        />

        {/* Category Filter */}
        <FormControl size="small" sx={{ minWidth: 180, flexShrink: 0 }}>
          <Select
            displayEmpty
            value={selectedCategory}
            onChange={e => setSelectedCategory(e.target.value)}
            startAdornment={
              <InputAdornment position="start">
                <FilterListIcon sx={{ fontSize: 17, color: '#6b6b8a', mr: 0.5 }} />
              </InputAdornment>
            }
            sx={{
              borderRadius: '50px',
              background: '#fff',
              boxShadow: '0 2px 12px rgba(39,35,92,0.08)',
              '& .MuiOutlinedInput-notchedOutline': { borderColor: '#dddde8' },
              '&:hover .MuiOutlinedInput-notchedOutline': { borderColor: '#27235C' },
              '&.Mui-focused .MuiOutlinedInput-notchedOutline': { borderColor: '#27235C' },
              fontSize: 13,
            }}
          >
            <MenuItem value=""><em>All Categories</em></MenuItem>
            {categories.map(c => (
              <MenuItem key={c.id ?? c.name} value={String(c.id ?? c.name)}>
                {c.name}
              </MenuItem>
            ))}
          </Select>
        </FormControl>

        {/* Clear category chip */}
        {selectedCategory && selectedCatLabel && (
          <Chip
            label={`Category: ${selectedCatLabel}`}
            onDelete={() => setSelectedCategory('')}
            size="small"
            sx={{ background: '#eeedf6', color: '#27235C', fontWeight: 600, fontSize: 12 }}
          />
        )}
      </Box>

      {/* ── Status Tabs (left-aligned) ── */}
      <Box sx={{ mb: 2.5 }}>
        <div className="tab-bar">
          {TABS.map(t => (
            <div
              key={t}
              className={`tab ${tab === t ? 'active' : ''}`}
              onClick={() => { setTab(t); setSelected(null); setDetail(null); }}
            >
              {t}
            </div>
          ))}
        </div>
      </Box>

      {/* ── Result count ── */}
      {!loading && (
        <Typography sx={{ fontSize: 13, color: '#6b6b8a', mb: 2 }}>
          {filtered.length} article{filtered.length !== 1 ? 's' : ''}
          {selectedCatLabel && (
            <> in <strong>{selectedCatLabel}</strong></>
          )}
          {filtered.length > ARTICLES_PER_PAGE && (
            <> &nbsp;·&nbsp; Page {page} of {totalPages}</>
          )}
        </Typography>
      )}

      {/* ── Loading ── */}
      {loading && (
        <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}>
          <CircularProgress size={36} sx={{ color: '#27235C' }} />
        </Box>
      )}

      {/* ── Article Grid ── */}
      {!loading && pagedArticles.length > 0 && (
        <Grid container spacing={2}>
          {pagedArticles.map(a => (
            <Grid item xs={12} sm={6} md={4} lg={3} key={a.id}>
              <ArticleCard article={a} onClick={selectArticle} />
            </Grid>
          ))}
        </Grid>
      )}

      {/* ── Empty State ── */}
      {!loading && filtered.length === 0 && (
        <Box sx={{ textAlign: 'center', py: 8 }}>
          <Typography sx={{ fontSize: 40, mb: 1 }}>📭</Typography>
          <Typography sx={{ fontSize: 16, fontWeight: 600, color: '#1c1a3a', mb: 0.5 }}>
            No articles found
          </Typography>
          <Typography sx={{ fontSize: 13, color: '#888' }}>
            {selectedCategory || search
              ? 'Try a different search term or clear the filters.'
              : 'Create your first article to get started.'}
          </Typography>
        </Box>
      )}

      {/* ── Pagination ── */}
      {!loading && filtered.length > 0 && totalPages > 1 && (
        <Box sx={{ display: 'flex', justifyContent: 'center', mt: 4, mb: 1 }}>
          <Pagination
            count={totalPages}
            page={page}
            onChange={(_, value) => {
              setPage(value);
              window.scrollTo({ top: 0, behavior: 'smooth' });
            }}
            shape="rounded"
            renderItem={(item) => (
              <PaginationItem
                {...item}
                sx={{
                  '&.Mui-selected': {
                    backgroundColor: '#27235C',
                    color: '#fff',
                    fontWeight: 700,
                    '&:hover': { backgroundColor: '#1c1a3a' },
                  },
                  '&:hover': { backgroundColor: '#eeedf6' },
                  borderRadius: '8px',
                  fontWeight: 500,
                }}
              />
            )}
          />
        </Box>
      )}

      {/* ── Article Detail Modal ── */}
      <Dialog
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        maxWidth="md"
        fullWidth
        PaperProps={{
          sx: { borderRadius: '14px', overflow: 'hidden', maxHeight: '90vh' }
        }}
      >
        <DialogTitle
          sx={{
            display: 'flex', alignItems: 'center', justifyContent: 'space-between',
            background: 'linear-gradient(90deg,#27235C 0%,#97247E 100%)',
            color: '#fff', py: 1.5, px: 3,
          }}
        >
          <Typography sx={{ fontWeight: 700, fontSize: 15, color: '#fff' }}>
            Article Detail
          </Typography>
          <IconButton size="small" onClick={() => setModalOpen(false)} sx={{ color: '#fff' }}>
            <CloseIcon fontSize="small" />
          </IconButton>
        </DialogTitle>

        <DialogContent sx={{ p: 0, overflowY: 'auto' }}>
          {loadingDetail ? (
            <Box sx={{ display: 'flex', justifyContent: 'center', py: 6 }}>
              <CircularProgress size={32} sx={{ color: '#27235C' }} />
            </Box>
          ) : detail ? (
            <>
              <ArticleDetailPanel
                detail={detail}
                versions={versions}
                isDraft={isDraft}
                isRejected={isRejected}
                canAddVersion={canAddVersion}
                hasDraftVersion={hasDraftVersion}
                currentVersion={currentVersion}
                onEdit={handleEdit}
                onSubmitApproval={handleSubmitApproval}
                onNewVersion={() => { setModalOpen(false); setView('newVersion'); }}
              />
              {/* ── Article Lifecycle & Ratings Actions ── */}
              <Box sx={{ px: 2, pb: 2, pt: 1, display: 'flex', flexWrap: 'wrap', gap: 1.5, borderTop: '1px solid #ebebf0', mt: 1 }}>
                {/* Activate */}
                {(status === 'ARCHIVED' || status === 'EXPIRED' || status === 'REJECTED') && (
                  <Tooltip title="Set article back to PUBLISHED so end users can see it">
                    <Button
                      size="small"
                      variant="contained"
                      onClick={handleActivate}
                      sx={{ background: '#15803d', '&:hover': { background: '#166534' }, textTransform: 'none', fontWeight: 700, fontSize: 13 }}
                    >
                      ✅ Activate
                    </Button>
                  </Tooltip>
                )}
                {/* Deactivate */}
                {status === 'PUBLISHED' && (
                  <Tooltip title="Archive this article so end users can no longer see it">
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={handleDeactivate}
                      sx={{ borderColor: '#d97706', color: '#d97706', '&:hover': { borderColor: '#b45309', background: '#fffbeb' }, textTransform: 'none', fontWeight: 700, fontSize: 13 }}
                    >
                      🔕 Deactivate
                    </Button>
                  </Tooltip>
                )}
                {/* Delete */}
                {(status === 'DRAFT' || status === 'REJECTED' || status === 'ARCHIVED' || status === 'EXPIRED') && (
                  <Tooltip title="Permanently delete this article (cannot be undone)">
                    <Button
                      size="small"
                      variant="outlined"
                      onClick={handleDeleteRequest}
                      sx={{ borderColor: '#dc2626', color: '#dc2626', '&:hover': { borderColor: '#991b1b', background: '#fef2f2' }, textTransform: 'none', fontWeight: 700, fontSize: 13 }}
                    >
                      🗑 Delete
                    </Button>
                  </Tooltip>
                )}
                {/* Ratings */}
                <Tooltip title="View aggregated ratings and feedback for this article">
                  <Button
                    size="small"
                    variant="outlined"
                    onClick={() => handleViewRatings(detail.id)}
                    sx={{ borderColor: '#7c3aed', color: '#7c3aed', '&:hover': { borderColor: '#5b21b6', background: '#f5f3ff' }, textTransform: 'none', fontWeight: 700, fontSize: 13, ml: 'auto' }}
                  >
                    ⭐ Ratings & Feedback
                  </Button>
                </Tooltip>
              </Box>
            </>
          ) : null}
        </DialogContent>
      </Dialog>

      {/* ── Confirm Delete Dialog ── */}
      <Dialog open={confirmDeleteOpen} onClose={() => setConfirmDeleteOpen(false)} maxWidth="xs" fullWidth>
        <DialogTitle sx={{ fontWeight: 700, color: '#dc2626' }}>Delete Article?</DialogTitle>
        <DialogContent>
          <DialogContentText>
            This action is permanent and cannot be undone. The article and all its versions will be removed.
          </DialogContentText>
        </DialogContent>
        <DialogActions sx={{ px: 3, pb: 2 }}>
          <Button onClick={() => setConfirmDeleteOpen(false)} sx={{ textTransform: 'none' }}>Cancel</Button>
          <Button onClick={handleDeleteConfirm} variant="contained" sx={{ background: '#dc2626', '&:hover': { background: '#991b1b' }, textTransform: 'none', fontWeight: 700 }}>
            Yes, Delete
          </Button>
        </DialogActions>
      </Dialog>

      {/* ── Ratings Summary Dialog ── */}
      <Dialog open={ratingsOpen} onClose={() => setRatingsOpen(false)} maxWidth="sm" fullWidth>
        <DialogTitle sx={{ fontWeight: 700, color: '#27235C', display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
          ⭐ Ratings & Feedback Summary
          <IconButton size="small" onClick={() => setRatingsOpen(false)}><CloseIcon fontSize="small" /></IconButton>
        </DialogTitle>
        <DialogContent dividers>
          {loadingRatings ? (
            <Box sx={{ display: 'flex', justifyContent: 'center', py: 4 }}><CircularProgress size={28} sx={{ color: '#27235C' }} /></Box>
          ) : ratingsData ? (
            <Box>
              {/* Article info */}
              <Typography sx={{ fontSize: 12, color: '#97247E', fontWeight: 700, fontFamily: 'monospace', mb: 0.5 }}>{ratingsData.kbNumber}</Typography>
              <Typography sx={{ fontWeight: 700, fontSize: 15, color: '#1c1a3a', mb: 2 }}>{ratingsData.title}</Typography>
              {/* Summary row */}
              <Box sx={{ display: 'flex', gap: 3, mb: 3, flexWrap: 'wrap' }}>
                <Box sx={{ textAlign: 'center' }}>
                  <Typography sx={{ fontSize: 32, fontWeight: 800, color: '#27235C', lineHeight: 1 }}>
                    {ratingsData.averageRating != null ? ratingsData.averageRating.toFixed(1) : '—'}
                  </Typography>
                  <Typography sx={{ fontSize: 12, color: '#888', mt: 0.5 }}>Avg Rating</Typography>
                </Box>
                <Box sx={{ textAlign: 'center' }}>
                  <Typography sx={{ fontSize: 32, fontWeight: 800, color: '#27235C', lineHeight: 1 }}>{ratingsData.totalFeedbackCount}</Typography>
                  <Typography sx={{ fontSize: 12, color: '#888', mt: 0.5 }}>Total Reviews</Typography>
                </Box>
                <Box sx={{ textAlign: 'center' }}>
                  <Chip
                    label={ratingsData.qualityLabel}
                    size="small"
                    sx={{
                      fontWeight: 700, fontSize: 13, mt: 0.5,
                      background: ratingsData.qualityLabel === 'High' ? '#dcfce7' : ratingsData.qualityLabel === 'Medium' ? '#fef9c3' : ratingsData.qualityLabel === 'Low' ? '#fee2e2' : '#f3f4f6',
                      color: ratingsData.qualityLabel === 'High' ? '#15803d' : ratingsData.qualityLabel === 'Medium' ? '#a16207' : ratingsData.qualityLabel === 'Low' ? '#dc2626' : '#6b7280',
                    }}
                  />
                  <Typography sx={{ fontSize: 12, color: '#888', mt: 0.5 }}>Quality</Typography>
                </Box>
              </Box>
              {/* Rating distribution */}
              <Typography sx={{ fontWeight: 700, fontSize: 13, color: '#27235C', mb: 1.5 }}>Rating Breakdown</Typography>
              {ratingsData.ratingDistribution && [5, 4, 3, 2, 1].map(star => {
                const count = ratingsData.ratingDistribution[star] || 0;
                const pct = ratingsData.totalFeedbackCount > 0 ? (count / ratingsData.totalFeedbackCount) * 100 : 0;
                return (
                  <Box key={star} sx={{ display: 'flex', alignItems: 'center', gap: 1.5, mb: 1 }}>
                    <Typography sx={{ fontSize: 13, fontWeight: 600, color: '#555', minWidth: 32 }}>{star} ★</Typography>
                    <Box sx={{ flex: 1 }}>
                      <LinearProgress
                        variant="determinate"
                        value={pct}
                        sx={{ height: 8, borderRadius: 4, background: '#f3f4f6', '& .MuiLinearProgress-bar': { background: star >= 4 ? '#15803d' : star === 3 ? '#d97706' : '#dc2626', borderRadius: 4 } }}
                      />
                    </Box>
                    <Typography sx={{ fontSize: 12, color: '#888', minWidth: 28, textAlign: 'right' }}>{count}</Typography>
                  </Box>
                );
              })}
              {ratingsData.totalFeedbackCount === 0 && (
                <Typography sx={{ fontSize: 13, color: '#888', mt: 1, fontStyle: 'italic' }}>No feedback submitted yet for this article.</Typography>
              )}
            </Box>
          ) : null}
        </DialogContent>
      </Dialog>

      {/* Activate / Deactivate confirmation */}
      <ConfirmDialog
        open={Boolean(confirmAction)}
        severity={confirmAction === 'activate' ? 'info' : 'warning'}
        title={confirmAction === 'activate' ? 'Confirm Activation' : 'Confirm Deactivation'}
        message={
          confirmAction === 'activate'
            ? 'Are you sure you want to activate this article? It will be set to PUBLISHED and visible to end users.'
            : 'Are you sure you want to deactivate this article? It will be archived and end users will no longer see it.'
        }
        confirmLabel={confirmAction === 'activate' ? 'Confirm Activation' : 'Confirm Deactivation'}
        cancelLabel="Cancel"
        loading={actionLoading}
        onConfirm={handleConfirmAction}
        onCancel={() => { if (!actionLoading) setConfirmAction(null); }}
      />

    </Box>
  );
}
