import { useEffect, useState } from 'react';
import { userApi } from '../../api/userApi';
import { tokenUtils } from '../../utils/tokenUtils';

// Module-level cache so each user is fetched only once per session
const nameCache = new Map();
const pending = new Map();

const pickName = (d) =>
  d?.fullName ||
  d?.name ||
  [d?.firstName, d?.lastName].filter(Boolean).join(' ') ||
  d?.username ||
  d?.email ||
  null;

const fetchName = (id) => {
  if (nameCache.has(id)) return Promise.resolve(nameCache.get(id));
  if (pending.has(id)) return pending.get(id);
  const p = userApi
    .getUserById(id)
    .then((res) => {
      const n = pickName(res?.data?.data ?? res?.data);
      if (n) nameCache.set(id, n);
      return n;
    })
    .catch(() => null)
    .finally(() => pending.delete(id));
  pending.set(id, p);
  return p;
};

/**
 * Resolves user IDs to display names.
 * Returns a function getName(id, fallbackLabel) -> string
 */
export default function useUserNames(ids) {
  const [names, setNames] = useState({});
  const key = [...new Set((ids || []).filter((i) => i != null && Number(i) > 0))]
    .sort()
    .join(',');

  useEffect(() => {
    if (!key) return;
    let cancelled = false;
    const me = tokenUtils.getUser();
    key.split(',').forEach(async (id) => {
      let n = null;
      if (me && String(me.userId) === id && me.fullName) n = me.fullName;
      if (!n) n = await fetchName(id);
      if (n && !cancelled) setNames((prev) => (prev[id] === n ? prev : { ...prev, [id]: n }));
    });
    return () => { cancelled = true; };
  }, [key]);

  return (id, fallbackLabel = 'User') =>
    id != null && Number(id) > 0
      ? names[String(id)] || nameCache.get(String(id)) || `${fallbackLabel} #${id}`
      : `${fallbackLabel} (unknown)`;
}
