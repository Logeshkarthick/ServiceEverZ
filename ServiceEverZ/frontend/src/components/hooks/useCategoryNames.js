import { useEffect, useState } from 'react';
import { tokenUtils } from '../../utils/tokenUtils';

// Base URL of the gateway that routes to service-catalog.
const GATEWAY = 'http://localhost:8080';
const CATEGORY_PATH    = () => `/api/service-catalog/categories`;
const SUBCATEGORY_PATH = (categoryId) => `/api/service-catalog/subcategories?categoryId=${categoryId}`;

const catCache = new Map();    // id -> name
const subCache = new Map();    // id -> name
let catListPromise = null;
const subListPromiseByCategory = new Map();

const authHeaders = () => ({
  'Content-Type': 'application/json',
  Authorization: `Bearer ${tokenUtils.getToken() || ''}`,
});

async function loadCategories() {
  if (catListPromise) return catListPromise;
  catListPromise = fetch(`${GATEWAY}${CATEGORY_PATH()}`, { headers: authHeaders() })
    .then((r) => (r.ok ? r.json() : Promise.reject(new Error(`HTTP ${r.status}`))))
    .then((json) => {
      const list = Array.isArray(json) ? json : (json?.data ?? []);
      list.forEach((c) => { if (c?.id != null && c?.name) catCache.set(String(c.id), c.name); });
    })
    .catch(() => { catListPromise = null; });
  return catListPromise;
}

async function loadSubcategories(categoryId) {
  const key = String(categoryId);
  if (subListPromiseByCategory.has(key)) return subListPromiseByCategory.get(key);
  const p = fetch(`${GATEWAY}${SUBCATEGORY_PATH(categoryId)}`, { headers: authHeaders() })
    .then((r) => (r.ok ? r.json() : Promise.reject(new Error(`HTTP ${r.status}`))))
    .then((json) => {
      const list = Array.isArray(json) ? json : (json?.data ?? []);
      list.forEach((s) => { if (s?.id != null && s?.name) subCache.set(String(s.id), s.name); });
    })
    .catch(() => { subListPromiseByCategory.delete(key); });
  subListPromiseByCategory.set(key, p);
  return p;
}

/** Returns human-readable category / sub-category names for an incident. */
export function useCategoryNames(incident) {
  const [names, setNames] = useState({ categoryName: null, subCategoryName: null });

  const catId = incident?.categoryId;
  const subId = incident?.subCategoryId;
  const catName = incident?.categoryName;
  const subName = incident?.subCategoryName;

  useEffect(() => {
    let cancelled = false;

    // Prefer whatever the incident API already returned.
    if (catName && subName) {
      setNames({ categoryName: catName, subCategoryName: subName });
      return;
    }

    (async () => {
      let resolvedCat = catName || null;
      let resolvedSub = subName || null;

      if (!resolvedCat && catId != null) {
        if (!catCache.has(String(catId))) await loadCategories();
        resolvedCat = catCache.get(String(catId)) || null;
      }
      if (!resolvedSub && subId != null) {
        if (!subCache.has(String(subId)) && catId != null) await loadSubcategories(catId);
        resolvedSub = subCache.get(String(subId)) || null;
      }
      if (!cancelled) setNames({ categoryName: resolvedCat, subCategoryName: resolvedSub });
    })();

    return () => { cancelled = true; };
  }, [catId, subId, catName, subName]);

  return names;
}
