// src/pages/feedback/FeedbackFormPage.jsx
// Sub-module 02 — Dynamic Feedback Form
// Public page — accessed via email link with a ?token= parameter.
// No authentication required.
// Renders questions dynamically from the ITSM Manager-configured template.

import React, { useState, useEffect } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Box, Container, Paper, Typography, TextField, Button,
  Rating, FormControlLabel, Checkbox, CircularProgress,
  Alert, Divider, Chip, Stack, Radio, RadioGroup,
  FormControl, FormLabel, FormHelperText
} from '@mui/material';
import StarIcon from '@mui/icons-material/Star';
import CheckCircleOutlineIcon from '@mui/icons-material/CheckCircleOutline';
import InfoOutlinedIcon from '@mui/icons-material/InfoOutlined';
import { getSurveyForm, submitFeedback, resolveTemplate } from '../../api/csatApi';

const RATING_LABELS = {
  1: 'Very Dissatisfied',
  2: 'Dissatisfied',
  3: 'Neutral',
  4: 'Satisfied',
  5: 'Very Satisfied',
};

// ── Dynamic Question Renderer ──────────────────────────────────────────────────

function QuestionField({ question, value, onChange, error }) {
  const label = (
    <Typography variant="subtitle2" gutterBottom>
      {question.questionText}
      {question.required && <span style={{ color: 'red' }}> *</span>}
    </Typography>
  );

  switch (question.questionType) {
    case 'RATING':
      return (
        <Box sx={{ mb: 3 }}>
          {label}
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
            <Rating
              value={Number(value) || 0}
              onChange={(_, v) => onChange(String(v))}
              size="large"
              emptyIcon={<StarIcon style={{ opacity: 0.4 }} fontSize="inherit" />}
            />
            {value && (
              <Typography variant="body2" color="primary" fontWeight={600}>
                {RATING_LABELS[value] || value}
              </Typography>
            )}
          </Box>
          {error && <FormHelperText error>{error}</FormHelperText>}
        </Box>
      );

    case 'YES_NO':
      return (
        <Box sx={{ mb: 3 }}>
          <FormControl error={!!error}>
            <FormLabel>{label}</FormLabel>
            <RadioGroup
              row
              value={value || ''}
              onChange={(e) => onChange(e.target.value)}
            >
              <FormControlLabel value="Yes" control={<Radio size="small" />} label="Yes" />
              <FormControlLabel value="No" control={<Radio size="small" />} label="No" />
            </RadioGroup>
            {error && <FormHelperText>{error}</FormHelperText>}
          </FormControl>
        </Box>
      );

    case 'MULTIPLE_CHOICE':
      return (
        <Box sx={{ mb: 3 }}>
          <FormControl error={!!error}>
            <FormLabel>{label}</FormLabel>
            <RadioGroup
              value={value || ''}
              onChange={(e) => onChange(e.target.value)}
            >
              {(question.options || []).map((opt) => (
                <FormControlLabel
                  key={opt}
                  value={opt}
                  control={<Radio size="small" />}
                  label={opt}
                />
              ))}
            </RadioGroup>
            {error && <FormHelperText>{error}</FormHelperText>}
          </FormControl>
        </Box>
      );

    case 'TEXT':
    default:
      return (
        <Box sx={{ mb: 3 }}>
          {label}
          <TextField
            fullWidth
            multiline
            minRows={2}
            placeholder="Your answer..."
            value={value || ''}
            onChange={(e) => onChange(e.target.value)}
            error={!!error}
            helperText={error}
            inputProps={{ maxLength: 500 }}
          />
          <Typography variant="caption" color="text.secondary">
            {(value || '').length}/500
          </Typography>
        </Box>
      );
  }
}

// ── Main Page ─────────────────────────────────────────────────────────────────

export default function FeedbackFormPage() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token');

  const [ticketData, setTicketData] = useState(null);
  const [template, setTemplate] = useState(null);
  const [tokenLoading, setTokenLoading] = useState(true);
  const [tokenError, setTokenError] = useState('');

  // Dynamic answers keyed by questionId
  const [answers, setAnswers] = useState({});
  const [fieldErrors, setFieldErrors] = useState({});

  // Overall rating (always required as primary CSAT metric)
  const [overallRating, setOverallRating] = useState(0);
  const [hoverRating, setHoverRating] = useState(-1);
  const [comments, setComments] = useState('');
  const [anonymous, setAnonymous] = useState(false);

  const [submitting, setSubmitting] = useState(false);
  const [alreadySubmitted, setAlreadySubmitted] = useState(false);
  const [submitted, setSubmitted] = useState(false);
  const [submitError, setSubmitError] = useState('');

  // ── Load token data + template ─────────────────────────────────────────────
  useEffect(() => {
    if (!token) {
      setTokenError('Invalid feedback link. Please use the link from your email.');
      setTokenLoading(false);
      return;
    }

    getSurveyForm(token)
      .then(async (res) => {
        const data = res.data;
        setTicketData(data);

        // Load the template linked to this survey
        if (data.templateId) {
          try {
            const tmplRes = await resolveTemplate(data.templateId);
            setTemplate(tmplRes.data);
          } catch {
            // Template not found — form still works with just overall rating
            console.warn('[FeedbackForm] Template not found, using minimal form.');
          }
        }
      })
      .catch(() => setTokenError('This feedback link is invalid or has expired.'))
      .finally(() => setTokenLoading(false));
  }, [token]);

  // ── Answer handlers ────────────────────────────────────────────────────────
  const handleAnswer = (questionId, value) => {
    setAnswers((prev) => ({ ...prev, [questionId]: value }));
    setFieldErrors((prev) => ({ ...prev, [questionId]: '' }));
  };

  // ── Validate + Submit ──────────────────────────────────────────────────────
  const handleSubmit = async () => {
    if (submitting) return; // ignore repeated clicks
    const errors = {};
    if (!overallRating) errors['_overall'] = 'Please provide an overall rating.';

    // Validate required template questions
    if (template?.questions) {
      for (const q of template.questions) {
        if (q.required && !answers[q.id]) {
          errors[q.id] = 'This question is required.';
        }
      }
    }

    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      return;
    }

    setSubmitting(true);
    setSubmitError('');

    try {
      const body = {
        resolvedById: ticketData?.resolvedById,
        resolvedByName: ticketData?.resolvedByName,
        categoryName: ticketData?.categoryName,
        rating: overallRating,
        comments: comments.trim() || null,
        anonymous,
        answersJson: JSON.stringify(answers),
        ...(anonymous
          ? {}
          : {
              ticketId: ticketData?.ticketId,
              ticketNumber: ticketData?.ticketNumber,
              requesterName: ticketData?.requesterName,
              requesterUserId: ticketData?.requesterUserId,
            }),
        // Always include non-PII ticket fields even for anonymous
        ...(anonymous
          ? {
              ticketId: ticketData?.ticketId,
              ticketNumber: ticketData?.ticketNumber,
            }
          : {}),
      };

      await submitFeedback(body);
      setSubmitted(true);
    } catch (err) {
      const status = err?.response?.status;
      const serverMsg = err?.response?.data?.message;
      const isDuplicate =
        status === 409 ||
        /already/i.test(serverMsg || '') ||
        (!serverMsg && status >= 400 && status < 500);

      if (isDuplicate) {
        // Feedback for this ticket already exists: replace the form with a
        // single clear message instead of repeating an error.
        setAlreadySubmitted(true);
      } else {
        setSubmitError(
          serverMsg ||
          (err?.response
            ? 'Something went wrong while submitting your feedback. Please try again.'
            : 'Unable to reach the server. Please check your connection and try again.')
        );
      }
    } finally {
      setSubmitting(false);
    }
  };

  // ── States ─────────────────────────────────────────────────────────────────
  if (tokenLoading) {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '80vh' }}>
        <CircularProgress />
      </Box>
    );
  }

  if (tokenError) {
    return (
      <Container maxWidth="sm" sx={{ mt: 8 }}>
        <Alert severity="error">{tokenError}</Alert>
      </Container>
    );
  }

  if (submitted) {
    return (
      <Container maxWidth="sm" sx={{ mt: 8 }}>
        <Paper elevation={3} sx={{ p: 4, textAlign: 'center', borderRadius: 3 }}>
          <CheckCircleOutlineIcon sx={{ fontSize: 64, color: '#4caf50', mb: 2 }} />
          <Typography variant="h5" fontWeight={700} gutterBottom>
            Thank You for Your Feedback!
          </Typography>
          <Typography variant="body1" color="text.secondary">
            Your response has been recorded. We appreciate your input and will use it
            to improve our service.
          </Typography>
        </Paper>
      </Container>
    );
  }

  if (alreadySubmitted) {
    return (
      <Container maxWidth="sm" sx={{ mt: 8 }}>
        <Paper elevation={3} sx={{ p: 4, textAlign: 'center', borderRadius: 3 }}>
          <InfoOutlinedIcon sx={{ fontSize: 64, color: '#1976d2', mb: 2 }} />
          <Typography variant="h5" fontWeight={700} gutterBottom>
            Feedback Already Submitted
          </Typography>
          <Typography variant="body1" color="text.secondary">
            {ticketData?.ticketNumber
              ? `We've already received your feedback for ticket ${ticketData.ticketNumber}. `
              : "We've already received your feedback for this ticket. "}
            Thank you for taking the time to share it.
          </Typography>
        </Paper>
      </Container>
    );
  }

  // ── Form ───────────────────────────────────────────────────────────────────
  const questions = template?.questions || [];

  return (
    <Container maxWidth="sm" sx={{ mt: 6, mb: 6 }}>
      <Paper elevation={3} sx={{ p: { xs: 2, sm: 4 }, borderRadius: 3 }}>

        {/* Header */}
        <Box sx={{ textAlign: 'center', mb: 3 }}>
          <Typography variant="h5" fontWeight={700} gutterBottom>
            {template?.templateName || 'Service Desk Feedback'}
          </Typography>
          <Typography variant="body2" color="text.secondary">
            Help us improve by sharing your recent support experience.
          </Typography>
        </Box>

        <Divider sx={{ mb: 3 }} />

        {/* Ticket Info */}
        <Box sx={{ mb: 3 }}>
          <Typography variant="subtitle2" color="text.secondary" gutterBottom>
            Ticket Details
          </Typography>
          <Stack spacing={1}>
            <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap' }}>
              <Chip
                label={`Ticket: ${ticketData?.ticketNumber || 'N/A'}`}
                size="small"
                variant="outlined"
              />
              {ticketData?.categoryName && (
                <Chip
                  label={`Category: ${ticketData.categoryName}`}
                  size="small"
                  variant="outlined"
                />
              )}
            </Box>
            <Typography variant="body2">
              <b>Resolved by:</b> {ticketData?.resolvedByName || 'Support Team'}
            </Typography>
            {!anonymous && ticketData?.requesterName && (
              <Typography variant="body2">
                <b>Requester:</b> {ticketData.requesterName}
              </Typography>
            )}
          </Stack>
        </Box>

        <Divider sx={{ mb: 3 }} />

        {/* Overall Rating — always present */}
        <Box sx={{ mb: 3 }}>
          <Typography variant="subtitle2" gutterBottom>
            Overall Experience <span style={{ color: 'red' }}>*</span>
          </Typography>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
            <Rating
              value={overallRating}
              onChange={(_, v) => { setOverallRating(v); setFieldErrors(p => ({ ...p, _overall: '' })); }}
              onChangeActive={(_, v) => setHoverRating(v)}
              size="large"
              emptyIcon={<StarIcon style={{ opacity: 0.4 }} fontSize="inherit" />}
            />
            {(hoverRating !== -1 || overallRating !== 0) && (
              <Typography variant="body2" color="primary" fontWeight={600}>
                {RATING_LABELS[hoverRating !== -1 ? hoverRating : overallRating]}
              </Typography>
            )}
          </Box>
          {fieldErrors['_overall'] && (
            <Typography variant="caption" color="error">
              {fieldErrors['_overall']}
            </Typography>
          )}
        </Box>

        {/* Dynamic Template Questions */}
        {questions.length > 0 && (
          <>
            <Divider sx={{ mb: 3 }} />
            {[...questions]
              .sort((a, b) => (a.order ?? 0) - (b.order ?? 0))
              .map((q) => (
                <QuestionField
                  key={q.id}
                  question={q}
                  value={answers[q.id] || ''}
                  onChange={(val) => handleAnswer(q.id, val)}
                  error={fieldErrors[q.id]}
                />
              ))}
          </>
        )}

        {/* General Comments */}
        <Box sx={{ mb: 3 }}>
          <Typography variant="subtitle2" gutterBottom>
            Additional Comments (optional)
          </Typography>
          <TextField
            fullWidth
            multiline
            minRows={3}
            placeholder="Share anything else about your experience..."
            value={comments}
            onChange={(e) => setComments(e.target.value)}
            inputProps={{ maxLength: 1000 }}
          />
          <Typography variant="caption" color="text.secondary">
            {comments.length}/1000
          </Typography>
        </Box>

        {/* Anonymous toggle */}
        <Box sx={{ mb: 3, p: 2, backgroundColor: '#f5f5f5', borderRadius: 2 }}>
          <FormControlLabel
            control={
              <Checkbox
                checked={anonymous}
                onChange={(e) => setAnonymous(e.target.checked)}
                color="primary"
              />
            }
            label={
              <Box>
                <Typography variant="body2" fontWeight={600}>
                  Submit Anonymously
                </Typography>
                <Typography variant="caption" color="text.secondary">
                  If checked, your name will not be stored with this response.
                </Typography>
              </Box>
            }
          />
        </Box>

        {submitError && (
          <Alert severity="error" sx={{ mb: 2 }}>
            {submitError}
          </Alert>
        )}

        <Button
          variant="contained"
          fullWidth
          size="large"
          onClick={handleSubmit}
          disabled={submitting}
          sx={{ py: 1.5, borderRadius: 2 }}
        >
          {submitting ? <CircularProgress size={22} color="inherit" /> : 'Submit Feedback'}
        </Button>

        <Typography
          variant="caption"
          color="text.secondary"
          sx={{ display: 'block', textAlign: 'center', mt: 2 }}
        >
          Thank you, Service Desk Team
        </Typography>
      </Paper>
    </Container>
  );
}
