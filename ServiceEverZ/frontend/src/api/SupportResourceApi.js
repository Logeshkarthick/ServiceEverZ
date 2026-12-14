// FILE: src/api/supportResourceApi.js
//
// Support Resource Availability Management
// Lets an ITSM Manager view all support resources and mark them
// On Leave / Available so tickets are not auto-assigned to them.
//
// Backed by ticket-service: /api/support-resources/**

import { ticketAxios } from './axiosInstance';

/** GET /api/support-resources?status=AVAILABLE|ON_LEAVE (status optional) */
export const getSupportResources = (status) =>
  ticketAxios.get('/api/support-resources', { params: status ? { status } : {} });

/** POST /api/support-resources */
export const createSupportResource = (body) =>
  ticketAxios.post('/api/support-resources', body);

/** PUT /api/support-resources/{resourceId}/status  Body: { status, updatedBy, updatedByName } */
export const updateSupportResourceStatus = (resourceId, body) =>
  ticketAxios.put(`/api/support-resources/${resourceId}/status`, body);

/** PUT /api/support-resources/{resourceId}/mark-on-leave?updatedBy=&updatedByName= */
export const markResourceOnLeave = (resourceId, updatedBy, updatedByName) =>
  ticketAxios.put(`/api/support-resources/${resourceId}/mark-on-leave`, null, {
    params: { updatedBy, updatedByName },
  });

/** PUT /api/support-resources/{resourceId}/mark-available?updatedBy=&updatedByName= */
export const markResourceAvailable = (resourceId, updatedBy, updatedByName) =>
  ticketAxios.put(`/api/support-resources/${resourceId}/mark-available`, null, {
    params: { updatedBy, updatedByName },
  });

/** GET /api/support-resources/on-leave/user-ids — used by auto-assignment to exclude users */
export const getUserIdsOnLeave = () =>
  ticketAxios.get('/api/support-resources/on-leave/user-ids');

/** GET /api/support-resources/{userId}/eligible */
export const isUserEligibleForAssignment = (userId) =>
  ticketAxios.get(`/api/support-resources/${userId}/eligible`);
