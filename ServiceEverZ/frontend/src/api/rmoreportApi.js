import { rmoAxios } from './axiosInstance';
 
const BASE = '/api/v1/rmo/reports/project-status';
 
const cleanParams = (params = {}) =>
  Object.fromEntries(
    Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '')
  );
 
export const rmoreportApi = {
  getProjectStatusReport: (filters = {}) =>
    rmoAxios.get(BASE, { params: cleanParams(filters) }),
 
  getProjectStatusSummary: (filters = {}) =>
    rmoAxios.get(`${BASE}/summary`, { params: cleanParams(filters) }),
 
  getFilterOptions: () => rmoAxios.get(`${BASE}/filter-options`),
 
  exportCsv: (filters = {}) =>
    rmoAxios.get(`${BASE}/export/csv`, { params: cleanParams(filters), responseType: 'blob' }),
 
  exportExcel: (filters = {}) =>
    rmoAxios.get(`${BASE}/export/excel`, { params: cleanParams(filters), responseType: 'blob' }),
 
  exportPdf: (filters = {}) =>
    rmoAxios.get(`${BASE}/export/pdf`, { params: cleanParams(filters), responseType: 'blob' }),
};
 
export const downloadBlobResponse = (response, fallbackName) => {
  const disposition = response.headers?.['content-disposition'];
  let filename = fallbackName;
  if (disposition) {
    const match = disposition.match(/filename="?([^"]+)"?/);
    if (match?.[1]) filename = match[1];
  }
  const url = window.URL.createObjectURL(new Blob([response.data]));
  const link = document.createElement('a');
  link.href = url;
  link.setAttribute('download', filename);
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.URL.revokeObjectURL(url);
};
 
export const PROJECT_STATUS_OPTIONS = ['ACTIVE', 'ON_HOLD', 'COMPLETED', 'CLOSED', 'INACTIVE'];
 