// src/pages/itsm/FeedbackTemplateManager.jsx
// ITSM Manager — Create and manage dynamic feedback form templates
// linked to service catalog (service type / category / subcategory).

import React, { useState, useEffect, useCallback } from 'react';
import {
  Box, Typography, Paper, Button, IconButton, Chip, CircularProgress,
  Alert, Table, TableBody, TableCell, TableContainer, TableHead, TableRow,
  Dialog, DialogTitle, DialogContent, DialogActions,
  TextField, MenuItem, FormControlLabel, Switch, Tooltip,
  Divider, Stack, Select, FormControl, InputLabel, Autocomplete
} from '@mui/material';
import AddIcon from '@mui/icons-material/Add';
import EditIcon from '@mui/icons-material/Edit';
import DeleteIcon from '@mui/icons-material/Delete';
import DragIndicatorIcon from '@mui/icons-material/DragIndicator';
import RefreshIcon from '@mui/icons-material/Refresh';
import CloseIcon from '@mui/icons-material/Close';

import {
  getFeedbackTemplates,
  createFeedbackTemplate,
  updateFeedbackTemplate,
  toggleFeedbackTemplateActive,
  deleteFeedbackTemplate,
} from '../../api/csatApi';
import {
  getServiceTypes,
  getCategoriesByType,
  getSubcategoriesByCategory,
} from '../../api/serviceCatalogApi';
import toast from 'react-hot-toast';

// ── Design tokens ─────────────────────────────────────────────────────────────
const ACCENT = '#6366F1';
const BORDER = '#E2E8F0';
const TEXT_SECONDARY = '#64748B';
const SUCCESS = '#10B981';
const DANGER = '#EF4444';

const QUESTION_TYPES = [
  { value: 'RATING',           label: 'Star Rating (1–5)' },
  { value: 'TEXT',             label: 'Free Text' },
  { value: 'YES_NO',           label: 'Yes / No' },
  { value: 'MULTIPLE_CHOICE',  label: 'Multiple Choice' },
];

// ── Simple UUID replacement (avoids adding the uuid package) ──────────────────
const genId = () => Math.random().toString(36).slice(2) + Date.now().toString(36);

const newQuestion = (order) => ({
  id: genId(),
  questionText: '',
  questionType: 'RATING',
  required: true,
  options: [],
  order,
});

// ── Question Builder Row ──────────────────────────────────────────────────────
function QuestionRow({ question, index, onChange, onRemove }) {
  const set = (field, value) => onChange({ ...question, [field]: value });

  const setOption = (idx, val) => {
    const opts = [...(question.options || [])];
    opts[idx] = val;
    set('options', opts);
  };

  return (
    <Paper variant="outlined"
      sx={{ p: 2, mb: 2, borderRadius: 2, borderColor: BORDER }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mb: 1.5 }}>
        <DragIndicatorIcon sx={{ color: TEXT_SECONDARY, fontSize: 18 }} />
        <Typography variant="caption" fontWeight={700} color={TEXT_SECONDARY}>
          Q{index + 1}
        </Typography>
        <Box sx={{ flexGrow: 1 }} />
        <FormControlLabel
          control={
            <Switch size="small" checked={question.required}
              onChange={(e) => set('required', e.target.checked)} />
          }
          label={<Typography variant="caption">Required</Typography>}
        />
        <IconButton size="small" onClick={onRemove} sx={{ color: DANGER }}>
          <CloseIcon fontSize="small" />
        </IconButton>
      </Box>

      <Stack spacing={1.5}>
        <TextField fullWidth size="small" label="Question text"
          value={question.questionText}
          onChange={(e) => set('questionText', e.target.value)}
          placeholder="e.g. How satisfied were you with the resolution time?" />

        <FormControl size="small" fullWidth>
          <InputLabel>Question Type</InputLabel>
          <Select value={question.questionType} label="Question Type"
            onChange={(e) => set('questionType', e.target.value)}>
            {QUESTION_TYPES.map((t) => (
              <MenuItem key={t.value} value={t.value}>{t.label}</MenuItem>
            ))}
          </Select>
        </FormControl>

        {question.questionType === 'MULTIPLE_CHOICE' && (
          <Box sx={{ pl: 1 }}>
            <Typography variant="caption" color={TEXT_SECONDARY} display="block" gutterBottom>
              Options
            </Typography>
            {(question.options || []).map((opt, idx) => (
              <Box key={idx} sx={{ display: 'flex', gap: 1, mb: 1 }}>
                <TextField size="small" fullWidth value={opt}
                  onChange={(e) => setOption(idx, e.target.value)}
                  placeholder={`Option ${idx + 1}`} />
                <IconButton size="small"
                  onClick={() => set('options', question.options.filter((_, i) => i !== idx))}>
                  <CloseIcon fontSize="small" />
                </IconButton>
              </Box>
            ))}
            <Button size="small" sx={{ textTransform: 'none' }}
              onClick={() => set('options', [...(question.options || []), ''])}>
              + Add Option
            </Button>
          </Box>
        )}
      </Stack>
    </Paper>
  );
}

// ── Template Form Dialog ──────────────────────────────────────────────────────
function TemplateDialog({ open, onClose, onSave, initial }) {
  const [name,          setName]          = useState('');
  const [serviceType,   setServiceType]   = useState(null); // { id, name }
  const [category,      setCategory]      = useState(null); // { id, name }
  const [subcategory,   setSubcategory]   = useState(null); // { id, name }
  const [active,        setActive]        = useState(true);
  const [questions,     setQuestions]     = useState([newQuestion(0)]);

  const [serviceTypes,   setServiceTypes]   = useState([]);
  const [categories,     setCategories]     = useState([]);
  const [subcategories,  setSubcategories]  = useState([]);
  const [saving,         setSaving]         = useState(false);

  // Service Catalog API returns { id, name, active } for every level.
  const toOptions = (data) =>
    Array.isArray(data) ? data.map((x) => ({ id: x.id, name: x.name })) : [];

  // Make sure a previously saved value is still selectable even if it was
  // since deactivated in the Service Catalog.
  const withSelected = (options, selected) =>
    selected && !options.some((o) => String(o.id) === String(selected.id))
      ? [selected, ...options]
      : options;

  // Load service types each time the dialog opens (keeps values in sync with catalog)
  useEffect(() => {
    if (!open) return;
    getServiceTypes(true)
      .then((r) => setServiceTypes(toOptions(r.data)))
      .catch(() => setServiceTypes([]));
  }, [open]);

  // Cascade: type → categories
  useEffect(() => {
    if (!serviceType?.id) { setCategories([]); return; }
    let cancelled = false;
    getCategoriesByType(serviceType.id, true)
      .then((r) => { if (!cancelled) setCategories(toOptions(r.data)); })
      .catch(() => { if (!cancelled) setCategories([]); });
    return () => { cancelled = true; };
  }, [serviceType?.id]);

  // Cascade: category → subcategories
  useEffect(() => {
    if (!category?.id) { setSubcategories([]); return; }
    let cancelled = false;
    getSubcategoriesByCategory(category.id, true)
      .then((r) => { if (!cancelled) setSubcategories(toOptions(r.data)); })
      .catch(() => { if (!cancelled) setSubcategories([]); });
    return () => { cancelled = true; };
  }, [category?.id]);

  // Pre-fill when editing / reset when creating
  useEffect(() => {
    if (!open) return;
    if (initial) {
      setName(initial.templateName || '');
      setServiceType(initial.serviceTypeId
        ? { id: initial.serviceTypeId, name: initial.serviceTypeName || '' } : null);
      setCategory(initial.categoryId
        ? { id: initial.categoryId, name: initial.categoryName || '' } : null);
      setSubcategory(initial.subcategoryId
        ? { id: initial.subcategoryId, name: initial.subcategoryName || '' } : null);
      setActive(initial.active !== false);
      setQuestions(initial.questions?.length ? initial.questions : [newQuestion(0)]);
    } else {
      setName(''); setServiceType(null); setCategory(null); setSubcategory(null);
      setActive(true); setQuestions([newQuestion(0)]);
    }
  }, [initial, open]);

  const handleTypeChange = (_, val) => {
    setServiceType(val); setCategory(null); setSubcategory(null);
  };
  const handleCategoryChange = (_, val) => {
    setCategory(val); setSubcategory(null);
  };

  const addQuestion    = () => setQuestions((p) => [...p, newQuestion(p.length)]);
  const updateQ        = (i, q) => setQuestions((p) => p.map((old, j) => j === i ? q : old));
  const removeQ        = (i) => setQuestions((p) => p.filter((_, j) => j !== i));

  const handleSave = async () => {
    if (!name.trim())
      { toast.error('Template name is required'); return; }
    if (questions.some((q) => !q.questionText.trim()))
      { toast.error('All questions must have text'); return; }
    setSaving(true);
    try {
      await onSave({
        templateName:    name,
        serviceTypeId:   serviceType?.id   ?? null,
        serviceTypeName: serviceType?.name || null,
        categoryId:      category?.id      ?? null,
        categoryName:    category?.name    || null,
        subcategoryId:   subcategory?.id   ?? null,
        subcategoryName: subcategory?.name || null,
        active,
        questions: questions.map((q, i) => ({ ...q, order: i })),
      });
    } catch { /* error already toasted by caller */ }
    finally { setSaving(false); }
  };

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="md"
      PaperProps={{ sx: { borderRadius: 2 } }}>
      <DialogTitle sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <Typography fontWeight={700}>{initial ? 'Edit Template' : 'New Feedback Template'}</Typography>
        <IconButton onClick={onClose} size="small"><CloseIcon /></IconButton>
      </DialogTitle>

      <DialogContent dividers sx={{ p: 3 }}>
        {/* ── Basic Info ── */}
        <Typography variant="subtitle2" fontWeight={700} sx={{ mb: 1.5 }}>
          Template Details
        </Typography>

        <Stack spacing={2} sx={{ mb: 3 }}>
          <TextField fullWidth size="small" label="Template Name *"
            value={name} onChange={(e) => setName(e.target.value)}
            placeholder="e.g. Hardware Request Feedback" />

          {/* Service catalog cascade selects (searchable) */}
          <Box sx={{ display: 'flex', gap: 2 }}>
            <Autocomplete
              fullWidth size="small"
              options={withSelected(serviceTypes, serviceType)}
              value={serviceType}
              onChange={handleTypeChange}
              getOptionLabel={(o) => o?.name || ''}
              isOptionEqualToValue={(o, v) => String(o.id) === String(v.id)}
              noOptionsText="No service types found"
              renderInput={(params) => (
                <TextField {...params} label="Service Type (optional)"
                  placeholder="Search service type" />
              )} />

            <Autocomplete
              fullWidth size="small"
              disabled={!serviceType}
              options={withSelected(categories, category)}
              value={category}
              onChange={handleCategoryChange}
              getOptionLabel={(o) => o?.name || ''}
              isOptionEqualToValue={(o, v) => String(o.id) === String(v.id)}
              noOptionsText="No categories found"
              renderInput={(params) => (
                <TextField {...params} label="Category (optional)"
                  placeholder="Search category" />
              )} />

            <Autocomplete
              fullWidth size="small"
              disabled={!category}
              options={withSelected(subcategories, subcategory)}
              value={subcategory}
              onChange={(_, val) => setSubcategory(val)}
              getOptionLabel={(o) => o?.name || ''}
              isOptionEqualToValue={(o, v) => String(o.id) === String(v.id)}
              noOptionsText="No subcategories found"
              renderInput={(params) => (
                <TextField {...params} label="Subcategory (optional)"
                  placeholder="Search subcategory" />
              )} />
          </Box>

          <Typography variant="caption" color={TEXT_SECONDARY}>
            Scoping: leave fields empty to create a global template (applies to all tickets).
            More specific combinations take priority — subcategory &gt; category &gt; type &gt; global.
          </Typography>

          <FormControlLabel
            control={<Switch checked={active} onChange={(e) => setActive(e.target.checked)} />}
            label="Active" />
        </Stack>

        <Divider sx={{ mb: 2 }} />

        {/* ── Questions ── */}
        <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1.5 }}>
          <Typography variant="subtitle2" fontWeight={700}>
            Questions ({questions.length})
          </Typography>
          <Button size="small" startIcon={<AddIcon />} onClick={addQuestion}
            sx={{ textTransform: 'none', color: ACCENT }}>
            Add Question
          </Button>
        </Box>

        {questions.length === 0 && (
          <Alert severity="info" sx={{ mb: 2 }}>
            Add at least one question to this feedback template.
          </Alert>
        )}

        {questions.map((q, idx) => (
          <QuestionRow key={q.id} question={q} index={idx}
            onChange={(updated) => updateQ(idx, updated)}
            onRemove={() => removeQ(idx)} />
        ))}
      </DialogContent>

      <DialogActions sx={{ p: 2 }}>
        <Button onClick={onClose} sx={{ textTransform: 'none', color: TEXT_SECONDARY }}>
          Cancel
        </Button>
        <Button variant="contained" onClick={handleSave} disabled={saving}
          sx={{ textTransform: 'none', backgroundColor: ACCENT,
                '&:hover': { backgroundColor: '#4F46E5' } }}>
          {saving ? <CircularProgress size={18} color="inherit" /> : 'Save Template'}
        </Button>
      </DialogActions>
    </Dialog>
  );
}

// ── Main Page ─────────────────────────────────────────────────────────────────
export default function FeedbackTemplateManager() {
  const [templates,    setTemplates]    = useState([]);
  const [loading,      setLoading]      = useState(false);
  const [error,        setError]        = useState('');
  const [dialogOpen,   setDialogOpen]   = useState(false);
  const [editing,      setEditing]      = useState(null);
  const [deleteTarget, setDeleteTarget] = useState(null);

  const load = useCallback(async () => {
    setLoading(true); setError('');
    try {
      const res = await getFeedbackTemplates();
      setTemplates(res.data || []);
    } catch { setError('Failed to load feedback templates.'); }
    finally  { setLoading(false); }
  }, []);

  useEffect(() => { load(); }, [load]);

  const handleSave = async (body) => {
    try {
      if (editing) {
        await updateFeedbackTemplate(editing.templateId, body);
        toast.success('Template updated.');
      } else {
        await createFeedbackTemplate(body);
        toast.success('Template created.');
      }
      setDialogOpen(false); setEditing(null); load();
    } catch { toast.error('Failed to save template.'); throw new Error(); }
  };

  const handleToggle = async (tmpl) => {
    try {
      await toggleFeedbackTemplateActive(tmpl.templateId, !tmpl.active);
      toast.success(`Template ${!tmpl.active ? 'activated' : 'deactivated'}.`);
      load();
    } catch { toast.error('Failed to update status.'); }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    try {
      await deleteFeedbackTemplate(deleteTarget.templateId);
      toast.success('Template deleted.'); setDeleteTarget(null); load();
    } catch { toast.error('Failed to delete template.'); }
  };

  const scopeLabel = (t) => {
    const parts = [t.serviceTypeName, t.categoryName, t.subcategoryName].filter(Boolean);
    return parts.length ? parts.join(' › ') : 'Global (all tickets)';
  };

  return (
    <Box sx={{ p: 3, background: '#F8FAFC', minHeight: '90vh' }}>

      {/* ── Header ── */}
      <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', mb: 2.5 }}>
        <Box>
          <Typography sx={{ fontSize: '1.25rem', fontWeight: 800 }}>
            Feedback Template Manager
          </Typography>
          <Typography variant="body2" color={TEXT_SECONDARY}>
            Create customised feedback forms linked to service catalog entries.
            Templates are sent automatically when a ticket is closed.
          </Typography>
        </Box>
        <Stack direction="row" spacing={1}>
          <IconButton size="small" onClick={load} disabled={loading}
            sx={{ border: `1px solid ${BORDER}`, borderRadius: '6px', backgroundColor: '#fff' }}>
            <RefreshIcon fontSize="small" />
          </IconButton>
          <Button variant="contained" startIcon={<AddIcon />}
            onClick={() => { setEditing(null); setDialogOpen(true); }}
            sx={{ textTransform: 'none', backgroundColor: ACCENT, borderRadius: '8px',
                  '&:hover': { backgroundColor: '#4F46E5' } }}>
            New Template
          </Button>
        </Stack>
      </Box>

      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}

      {loading ? (
        <Box sx={{ display: 'flex', justifyContent: 'center', mt: 6 }}>
          <CircularProgress sx={{ color: ACCENT }} />
        </Box>
      ) : (
        <Paper elevation={0} sx={{ border: `1px solid ${BORDER}`, borderRadius: 2 }}>
          <TableContainer>
            <Table size="small">
              <TableHead>
                <TableRow>
                  {['Template Name', 'Service Catalog Scope', 'Questions', 'Status', 'Actions'].map((h) => (
                    <TableCell key={h}
                      sx={{ fontWeight: 700, fontSize: '0.7rem', textTransform: 'uppercase',
                            color: TEXT_SECONDARY, backgroundColor: '#F8FAFC',
                            borderBottom: `1px solid ${BORDER}`, py: 1 }}>
                      {h}
                    </TableCell>
                  ))}
                </TableRow>
              </TableHead>

              <TableBody>
                {templates.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={5} align="center"
                      sx={{ py: 6, color: TEXT_SECONDARY, fontSize: '0.85rem' }}>
                      No feedback templates yet. Click "New Template" to get started.
                    </TableCell>
                  </TableRow>
                ) : (
                  templates.map((t) => (
                    <TableRow key={t.templateId} hover>
                      <TableCell sx={{ fontWeight: 600, fontSize: '0.85rem', py: 1.25 }}>
                        {t.templateName}
                      </TableCell>
                      <TableCell sx={{ fontSize: '0.8rem', color: TEXT_SECONDARY, py: 1.25 }}>
                        {scopeLabel(t)}
                      </TableCell>
                      <TableCell sx={{ py: 1.25 }}>
                        <Chip label={`${(t.questions || []).length} question${(t.questions || []).length !== 1 ? 's' : ''}`}
                          size="small" sx={{ height: 20, fontSize: '0.7rem' }} />
                      </TableCell>
                      <TableCell sx={{ py: 1.25 }}>
                        <Chip
                          label={t.active ? 'Active' : 'Inactive'} size="small"
                          sx={{ height: 20, fontSize: '0.7rem', fontWeight: 700,
                                backgroundColor: t.active ? `${SUCCESS}18` : '#F1F5F9',
                                color: t.active ? SUCCESS : TEXT_SECONDARY }} />
                      </TableCell>
                      <TableCell sx={{ py: 1.25 }}>
                        <Stack direction="row" spacing={0.5} alignItems="center">
                          <Tooltip title={t.active ? 'Deactivate' : 'Activate'}>
                            <Switch size="small" checked={t.active}
                              onChange={() => handleToggle(t)}
                              sx={{ '& .MuiSwitch-switchBase.Mui-checked': { color: SUCCESS } }} />
                          </Tooltip>
                          <Tooltip title="Edit">
                            <IconButton size="small"
                              onClick={() => { setEditing(t); setDialogOpen(true); }}
                              sx={{ color: ACCENT }}>
                              <EditIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                          <Tooltip title="Delete">
                            <IconButton size="small" onClick={() => setDeleteTarget(t)}
                              sx={{ color: DANGER }}>
                              <DeleteIcon fontSize="small" />
                            </IconButton>
                          </Tooltip>
                        </Stack>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </TableContainer>
        </Paper>
      )}

      {/* Create / Edit Dialog */}
      <TemplateDialog
        open={dialogOpen}
        onClose={() => { setDialogOpen(false); setEditing(null); }}
        onSave={handleSave}
        initial={editing} />

      {/* Delete Confirm Dialog */}
      <Dialog open={!!deleteTarget} onClose={() => setDeleteTarget(null)} maxWidth="xs">
        <DialogTitle>Delete Template</DialogTitle>
        <DialogContent>
          <Typography>
            Are you sure you want to delete <b>{deleteTarget?.templateName}</b>?
            This cannot be undone.
          </Typography>
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setDeleteTarget(null)} sx={{ textTransform: 'none' }}>
            Cancel
          </Button>
          <Button onClick={handleDelete} color="error" variant="contained"
            sx={{ textTransform: 'none' }}>
            Delete
          </Button>
        </DialogActions>
      </Dialog>
    </Box>
  );
}
