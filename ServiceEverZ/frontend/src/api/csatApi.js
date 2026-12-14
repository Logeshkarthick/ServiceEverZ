// src/api/csatApi.js
// Sub-module 02 — Feedback (CSAT) + Template Management

import { ticketAxios } from './axiosInstance';
import axios from 'axios';

const BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';

/** Public axios (no auth token) — used for feedback form accessed from email link */
const publicAxios = axios.create({
  baseURL: BASE,
  timeout: 15000,
  headers: { 'Content-Type': 'application/json' },
});

// ── Public (no auth) ──────────────────────────────────────────────────────────

/** Decode survey token from email link → returns pre-filled form data + templateId */
export const getSurveyForm = (token) =>
  publicAxios.get('/api/csat/survey-form', { params: { token } });

/**
 * Submit user feedback (dynamic answers + overall rating).
 * @param {Object} body  { ticketId?, ticketNumber?, requesterName?, requesterUserId?,
 *                         resolvedById, resolvedByName, categoryName,
 *                         rating, comments, anonymous, answersJson }
 */
export const submitFeedback = (body) =>
  publicAxios.post('/api/csat/submit', body);

/**
 * Resolve best-matching template for given catalog values.
 * Called publicly from FeedbackFormPage when templateId is in the token.
 */
export const resolveTemplate = (templateId) =>
  publicAxios.get(`/api/feedback-templates/${templateId}`);

// ── ITSM Manager (authenticated) ─────────────────────────────────────────────

/** Manually (re-)trigger a survey email for a closed ticket */
export const triggerFeedback = (id, mail) =>
  ticketAxios.post(`/api/csat/trigger/${id}?requesterEmail=${mail}`);

/** ITSM Manager dashboard — all CSAT records with filters */
export const getCsatDashboard = (filters = {}) =>
  ticketAxios.get('/api/csat/dashboard', { params: filters });

// ── Feedback Template CRUD (ITSM Manager) ────────────────────────────────────

/** List all feedback templates */
export const getFeedbackTemplates = () =>
  ticketAxios.get('/api/feedback-templates');

/** Get single template by ID */
export const getFeedbackTemplateById = (id) =>
  ticketAxios.get(`/api/feedback-templates/${id}`);

/**
 * Create a new feedback template.
 * @param {Object} body  { templateName, serviceTypeId?, serviceTypeName?,
 *                         categoryId?, categoryName?, subcategoryId?, subcategoryName?,
 *                         active, questions: QuestionDto[] }
 */
export const createFeedbackTemplate = (body) =>
  ticketAxios.post('/api/feedback-templates', body);

/** Update existing template */
export const updateFeedbackTemplate = (id, body) =>
  ticketAxios.put(`/api/feedback-templates/${id}`, body);

/** Toggle active/inactive status */
export const toggleFeedbackTemplateActive = (id, active) =>
  ticketAxios.patch(`/api/feedback-templates/${id}/toggle-active`, null, {
    params: { active },
  });

/** Delete template */
export const deleteFeedbackTemplate = (id) =>
  ticketAxios.delete(`/api/feedback-templates/${id}`);
