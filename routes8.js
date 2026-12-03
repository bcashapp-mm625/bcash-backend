// Admin-only user tags, internal notes and a user list CSV export. Additive: no existing table or route changes.
// Notes and tags never reach the user's phone. The export is a POST so the audit log records it (GETs are not logged).
module.exports = function (app, { pool, auth, adminOnly, apiLimiter }) {
  const wrap = fn => (req, res) => fn(req, res).catch(e => { console.error(e); res.status(500).json({ error: 'خطأ في السيرفر' }); });
  let ready = null;
  const ensure = () => ready || (ready = pool.query(
    'create table if not exists admin_user_notes (user_id uuid primary key, tags text[] not null default \'{}\', note text not null default \'\', updated_by text not null default \'\', updated_at timestamptz not null default now())'
  ).catch(e => { ready = null; throw e; }));
  const UUID = /^[0-9a-f-]{36}$/i;
  const cleanTags = t => [...new Set((Array.isArray(t) ? t : []).map(x => String(x).trim().replace(/^#/, '').slice(0, 24)).filter(Boolean))].slice(0, 12);

  app.get('/api/v1/admin/users/:id/notes', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    if (!UUID.test(req.params.id)) return res.status(400).json({ error: 'رقم مستخدم غلط' });
    await ensure();
    const r = await pool.query('select tags, note, updated_by, updated_at from admin_user_notes where user_id=$1', [req.params.id]);
    res.json(r.rowCount ? r.rows[0] : { tags: [], note: '', updated_by: '', updated_at: null });
  }));

  app.put('/api/v1/admin/users/:id/notes', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    if (!UUID.test(req.params.id)) return res.status(400).json({ error: 'رقم مستخدم غلط' });
    const b = req.body || {};
    if (b.note !== undefined && typeof b.note !== 'string') return res.status(400).json({ error: 'الملاحظة لازم تكون نص' });
    if (b.tags !== undefined && !Array.isArray(b.tags)) return res.status(400).json({ error: 'الوسوم لازم تكون قايمة' });
    const u = await pool.query('select 1 from users where id=$1', [req.params.id]);
    if (!u.rowCount) return res.status(404).json({ error: 'المستخدم مش موجود' });
    await ensure();
    const cur = await pool.query('select tags, note from admin_user_notes where user_id=$1', [req.params.id]);
    const tags = b.tags === undefined ? (cur.rowCount ? cur.rows[0].tags : []) : cleanTags(b.tags);
    const note = b.note === undefined ? (cur.rowCount ? cur.rows[0].note : '') : b.note.trim().slice(0, 2000);
    await pool.query(
      'insert into admin_user_notes (user_id, tags, note, updated_by, updated_at) values ($1,$2,$3,$4,now()) on conflict (user_id) do update set tags=excluded.tags, note=excluded.note, updated_by=excluded.updated_by, updated_at=now()',
      [req.params.id, tags, note, req.user.email || '']);
    // audit meta: what changed, without copying the note text
    req._auditMeta = JSON.stringify({ tags, note_len: note.length }).slice(0, 400);
    res.json({ ok: true, tags, note });
  }));

  // tags of all users in one call, for list filters. Never breaks the users list: failure returns an empty map.
  app.get('/api/v1/admin/user-tags', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    const ok = await ensure().then(() => true, () => false);
    if (!ok) return res.json({ tags: {} });
    const r = await pool.query("select user_id, tags from admin_user_notes limit 20000");
    const tags = {};
    r.rows.forEach(x => { if (Array.isArray(x.tags) && x.tags.length) tags[x.user_id] = x.tags; });
    res.json({ tags });
  }));

  // CSV cells starting with = + - @ are prefixed so Excel does not run them as formulas.
  const cell = v => { let s = v === null || v === undefined ? '' : String(v); if (/^[=+\-@\t\r]/.test(s)) s = "'" + s; return '"' + s.replace(/"/g, '""') + '"'; };
  app.post('/api/v1/admin/users/export', apiLimiter, auth, adminOnly, wrap(async (req, res) => {
    // export must not depend on the notes table: if it cannot be created, export without tags
    const hasNotes = await ensure().then(() => true, () => false);
    const r = await pool.query(
      hasNotes ? 'select u.id, u.email, u.created_at, u.blocked, u.tx_count, u.income, u.expense, u.subs_enabled, u.old_enabled, coalesce(n.tags, \'{}\') as tags from users u left join admin_user_notes n on n.user_id=u.id order by u.created_at desc limit 20000'
        : 'select u.id, u.email, u.created_at, u.blocked, u.tx_count, u.income, u.expense, u.subs_enabled, u.old_enabled from users u order by u.created_at desc limit 20000');
    const head = ['id', 'email', 'created', 'blocked', 'tx_count', 'income', 'expense', 'subs_enabled', 'old_enabled', 'tags'];
    const lines = [head.join(',')].concat(r.rows.map(u => [u.id, u.email, u.created_at instanceof Date ? u.created_at.toISOString() : u.created_at, u.blocked, u.tx_count, Number(u.income), Number(u.expense), u.subs_enabled, u.old_enabled, (u.tags || []).join(' ')].map(cell).join(',')));
    req._auditMeta = JSON.stringify({ rows: r.rows.length });
    const csv = '\ufeff' + lines.join('\r\n') + '\r\n';
    // the admin app asks for JSON; a browser or script gets the raw CSV
    if (String(req.headers.accept || '').includes('application/json')) return res.json({ csv, rows: r.rows.length });
    res.set('content-type', 'text/csv; charset=utf-8').send(csv);
  }));
};
