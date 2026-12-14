// ── Pure helpers — zero hardcoded data ───────────────────────────

export const ALLOWED_EXTENSIONS = ['.jpg', '.jpeg', '.png', '.pdf', '.docx'];
export const MAX_FILE_BYTES     = 30 * 1024 * 1024;
export const ACCESS_TILL_ITEMS  = ['git', 'sonarqube'];
export const PAGE_SIZE          = 10;

export const requiresAccessTill = (itemName = '') =>
  ACCESS_TILL_ITEMS.some(k => itemName.toLowerCase().includes(k));

// Backend returns LocalDateTime with no timezone suffix — append Z so browser parses as UTC
const toUTC = (dt) => {
  if (!dt) return new Date(NaN);
  const s = typeof dt === 'string';
  return new Date(s && !dt.endsWith('Z') && !dt.includes('+') ? dt + 'Z' : dt);
};

// Date: MM/DD/YYYY, time: 4:35 PM (Relevantz design system spec)
export const formatDate = (dt) => {
  if (!dt) return '—';
  const d    = toUTC(dt);
  const mm   = String(d.getMonth() + 1).padStart(2, '0');
  const dd   = String(d.getDate()).padStart(2, '0');
  const yyyy = d.getFullYear();
  const h    = d.getHours();
  const min  = String(d.getMinutes()).padStart(2, '0');
  const ampm = h >= 12 ? 'PM' : 'AM';
  const h12  = h % 12 || 12;
  return `${mm}/${dd}/${yyyy}, ${h12}:${min} ${ampm}`;
};

export const formatDateOnly = (dt) => {
  if (!dt) return '—';
  const d  = toUTC(dt);
  const mm = String(d.getMonth() + 1).padStart(2, '0');
  const dd = String(d.getDate()).padStart(2, '0');
  return `${mm}/${dd}/${d.getFullYear()}`;
};

export const buildSubject = (cat, subcat, name) =>
  [cat, subcat, name].filter(Boolean).join(' | ');

export const validateFile = (file) => {
  if (!file) return null;
  const ext = '.' + file.name.split('.').pop().toLowerCase();
  if (!ALLOWED_EXTENSIONS.includes(ext))
    return `Invalid format. Allowed: ${ALLOWED_EXTENSIONS.join(', ')}`;
  if (file.size > MAX_FILE_BYTES) return 'File too large. Max 30 MB';
  return null;
};

export const validateMobile = (v) => {
  if (!v || v.trim() === '') return 'Mobile number is required';
  if (!/^[0-9]+$/.test(v)) return 'Phone number must contain only numbers';
  if (v.length !== 10) return 'Phone number must be exactly 10 digits';
  if (!/^[6-9]/.test(v)) return 'Enter a valid phone number';
  return null;
};

/* ── Rich-text auto-link ─────────────────────────────────────────────────────
   Turns typed/pasted URLs (http://, https://, www.) into clickable links. */
const URL_AT_END = /(https?:\/\/[^\s<>"']+|www\.[^\s<>"']+)$/i;
const URL_ANYWHERE = /(https?:\/\/[^\s<>"']+|www\.[^\s<>"']+)/gi;

const makeAnchor = (text) => {
  const a = document.createElement('a');
  a.href = /^https?:\/\//i.test(text) ? text : `https://${text}`;
  a.target = '_blank';
  a.rel = 'noopener noreferrer';
  a.textContent = text;
  return a;
};

/** Call from onInput when the user just typed a space: links the word before the caret. */
export const autoLinkTypedUrl = (root) => {
  const sel = window.getSelection();
  if (!root || !sel || !sel.rangeCount || !sel.isCollapsed) return false;
  const node = sel.anchorNode;
  if (!node || node.nodeType !== 3 || !root.contains(node) || node.parentNode.closest('a')) return false;
  const offset = sel.anchorOffset;
  const m = node.data.slice(0, offset).replace(/[\s\u00a0]$/, '').match(URL_AT_END);
  if (!m) return false;
  const end = offset - 1;
  const start = end - m[0].length;
  const r = document.createRange();
  r.setStart(node, start);
  r.setEnd(node, end);
  r.deleteContents();
  const a = makeAnchor(m[0]);
  r.insertNode(a);
  // put the caret back just after the typed space
  const after = a.nextSibling;
  const c = document.createRange();
  if (after && after.nodeType === 3) c.setStart(after, Math.min(1, after.length));
  else c.setStartAfter(a);
  c.collapse(true);
  sel.removeAllRanges();
  sel.addRange(c);
  return true;
};

/** Call on blur/paste: links every bare URL in the editor (caret position not needed). */
export const autoLinkAll = (root) => {
  if (!root) return false;
  const walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT);
  const nodes = [];
  while (walker.nextNode()) if (!walker.currentNode.parentNode.closest('a')) nodes.push(walker.currentNode);
  let changed = false;
  nodes.forEach((n) => {
    URL_ANYWHERE.lastIndex = 0;
    if (!URL_ANYWHERE.test(n.data)) return;
    URL_ANYWHERE.lastIndex = 0;
    const frag = document.createDocumentFragment();
    let last = 0, m;
    while ((m = URL_ANYWHERE.exec(n.data))) {
      frag.appendChild(document.createTextNode(n.data.slice(last, m.index)));
      frag.appendChild(makeAnchor(m[0]));
      last = m.index + m[0].length;
    }
    frag.appendChild(document.createTextNode(n.data.slice(last)));
    n.parentNode.replaceChild(frag, n);
    changed = true;
  });
  return changed;
};

export const getAckTimeLeft = (assignedAt) => {
  if (!assignedAt) return null;
  const diff = toUTC(assignedAt).getTime() + 30 * 60 * 1000 - Date.now();
  if (diff <= 0) return { label: 'TIMED OUT', timed: true };
  const m = Math.floor(diff / 60000);
  const s = Math.floor((diff % 60000) / 1000);
  return { label: `${m}m ${s}s remaining`, timed: false };
};
