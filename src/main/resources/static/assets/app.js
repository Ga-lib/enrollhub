/*
 * EnrollHub web client: a small dependency-free single-page app on top of the REST API.
 * Students browse and enroll, see their timetable and transcript; instructors grade their
 * rosters; admins open or close courses. Every rule is enforced by the API, and the UI only
 * shows what the API answers (including its error codes).
 */
(() => {
  'use strict';

  const DAYS = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];
  const app = document.getElementById('app');

  // ---------- helpers ----------

  const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[c]));
  const hhmm = (t) => (t || '').slice(0, 5);
  const shortDays = (days) => DAYS.filter((d) => days.includes(d)).map((d) => d.slice(0, 3)).join(' · ');
  const title = (s) => s.charAt(0) + s.slice(1).toLowerCase().replace('_', ' ');

  const icon = {
    book: '<path d="M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2z"/><path d="M4 19V5"/><path d="M9 7h6"/>',
    list: '<path d="M8 6h12M8 12h12M8 18h12"/><circle cx="4" cy="6" r="1"/><circle cx="4" cy="12" r="1"/><circle cx="4" cy="18" r="1"/>',
    calendar: '<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M3 10h18M8 3v4M16 3v4"/>',
    award: '<circle cx="12" cy="9" r="6"/><path d="M8.5 14 7 21l5-3 5 3-1.5-7"/>',
    users: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20c.5-3.5 3.2-5.5 6.5-5.5s6 2 6.5 5.5"/><path d="M16 4.5a3.5 3.5 0 0 1 0 7M18 14.5c2 .6 3.3 2.5 3.5 5.5"/>',
    logout: '<path d="M10 4H5v16h5M10 12h10M16 8l4 4-4 4"/>',
    swagger: '<path d="M8 4c-2 0-3 1-3 3v2c0 1.5-1 3-2 3 1 0 2 1.5 2 3v2c0 2 1 3 3 3M16 4c2 0 3 1 3 3v2c0 1.5 1 3 2 3-1 0-2 1.5-2 3v2c0 2-1 3-3 3"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    x: '<path d="M6 6l12 12M18 6 6 18"/>',
    trend: '<path d="M3 17l6-6 4 4 8-8"/><path d="M15 7h6v6"/>',
    check: '<path d="M5 12.5l5 5L19 7"/>',
    cap: '<path d="M3 10l9-5 9 5-9 5z"/><path d="M7 12.5V17c0 1.3 2.2 2.5 5 2.5s5-1.2 5-2.5v-4.5"/>'
  };
  const svg = (name, extra = '') => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" ${extra}>${icon[name]}</svg>`;

  function toast(kind, text, code) {
    const el = document.createElement('div');
    el.className = `toast ${kind}`;
    el.innerHTML = `<i>${kind === 'ok' ? '✓' : '!'}</i><div>${esc(text)}${code ? `<small>${esc(code)}</small>` : ''}</div>`;
    document.getElementById('toasts').appendChild(el);
    setTimeout(() => el.remove(), 4500);
  }

  function badge(status) {
    const tone = {
      ENROLLED: 'b-accent', WAITLISTED: 'b-warning', COMPLETED: 'b-success', DROPPED: 'b-neutral',
      OPEN: 'b-success', CLOSED: 'b-warning', ARCHIVED: 'b-neutral'
    }[status] || 'b-neutral';
    return `<span class="badge ${tone}">${esc(title(status))}</span>`;
  }

  // ---------- session & API ----------

  const session = {
    get() {
      try { return JSON.parse(sessionStorage.getItem('enrollhub')); } catch { return null; }
    },
    set(v) {
      try { sessionStorage.setItem('enrollhub', JSON.stringify(v)); } catch { /* private mode */ }
      memory = v;
    },
    clear() {
      try { sessionStorage.removeItem('enrollhub'); } catch { /* ignore */ }
      memory = null;
    }
  };
  let memory = session.get();
  const me = () => memory && memory.user;

  class ApiError extends Error {
    constructor(status, body) {
      super(body?.detail || `Request failed (${status})`);
      this.status = status;
      this.code = body?.code;
      this.errors = body?.errors;
    }
  }

  async function api(path, { method = 'GET', body } = {}) {
    const headers = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (memory?.token) headers.Authorization = `Bearer ${memory.token}`;
    const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    const text = await res.text();
    const data = text ? JSON.parse(text) : null;
    if (res.status === 401 && memory?.token) {
      session.clear();
      toast('warn', 'Your session has expired. Please sign in again.');
      route();
      throw new ApiError(401, data);
    }
    if (!res.ok) throw new ApiError(res.status, data);
    return data;
  }

  // ---------- routing ----------

  const pages = {
    STUDENT: [
      { id: 'catalogue', label: 'Course catalogue', icon: 'book', render: catalogue },
      { id: 'my-courses', label: 'My courses', icon: 'list', render: myCourses },
      { id: 'timetable', label: 'Timetable', icon: 'calendar', render: timetable },
      { id: 'transcript', label: 'Transcript', icon: 'award', render: transcript }
    ],
    INSTRUCTOR: [
      { id: 'teaching', label: 'My teaching', icon: 'users', render: (el) => catalogue(el, { mine: true }) },
      { id: 'catalogue', label: 'Course catalogue', icon: 'book', render: catalogue }
    ],
    ADMIN: [
      { id: 'catalogue', label: 'Courses', icon: 'book', render: catalogue }
    ]
  };

  window.addEventListener('hashchange', route);

  function route() {
    if (!me()) return loginPage();
    const list = pages[me().role];
    const wanted = location.hash.replace('#/', '');
    const page = list.find((p) => p.id === wanted) || list[0];
    shell(list, page);
  }

  function shell(list, page) {
    const u = me();
    app.innerHTML = `
      <div class="shell">
        <aside class="sidebar">
          <div class="brand">
            <div class="brand-logo">${svg('cap', 'width="20" height="20" stroke="#fff"')}</div>
            <div><b>EnrollHub</b><span>Course enrollment</span></div>
          </div>
          <div class="nav-label">MENU</div>
          ${list.map((p) => `<a class="nav-item ${p.id === page.id ? 'active' : ''}" href="#/${p.id}">${svg(p.icon)}${esc(p.label)}</a>`).join('')}
          <div class="nav-label" style="margin-top:14px">DEVELOPERS</div>
          <a class="nav-item" href="/swagger-ui.html" target="_blank" rel="noopener">${svg('swagger')}API docs</a>
          <div class="spacer"></div>
          <div class="user-card">
            <div class="who"><b>${esc(u.fullName)}</b><span>${esc(title(u.role))}</span></div>
            <button class="icon-btn" id="logout" title="Sign out" aria-label="Sign out">${svg('logout', 'width="18" height="18"')}</button>
          </div>
        </aside>
        <main class="main" id="page"></main>
      </div>`;
    document.getElementById('logout').onclick = () => {
      session.clear();
      location.hash = '';
      route();
    };
    const el = document.getElementById('page');
    Promise.resolve(page.render(el)).catch((ex) => {
      if (ex.status !== 401) {
        el.innerHTML = `<div class="card empty">Could not load this page: ${esc(ex.message)}</div>`;
      }
    });
  }

  // ---------- login ----------

  function loginPage() {
    app.innerHTML = `
      <div class="login">
        <section class="login-brand">
          <div class="row" style="gap:10px"><div class="brand-logo" style="background:rgba(255,255,255,.2)">${svg('cap', 'width="20" height="20" stroke="#fff"')}</div><b style="font-size:20px">EnrollHub</b></div>
          <div>
            <h1>Course enrollment without the spreadsheet chaos.</h1>
            <ul>
              <li>Prerequisites and credit limits checked instantly</li>
              <li>Fair, automatic waitlists when a course is full</li>
              <li>Timetable clash detection and GPA transcripts</li>
            </ul>
          </div>
          <span style="opacity:.75;font-size:12px">Spring Boot 3 · JWT · PostgreSQL</span>
        </section>
        <section class="login-form">
          <form id="login-form" autocomplete="on">
            <div><h2>Welcome back</h2><p class="muted" style="margin:4px 0 0">Sign in to manage your courses.</p></div>
            <label class="field">Email<input class="input" name="email" type="email" required autocomplete="username"></label>
            <label class="field">Password<input class="input" name="password" type="password" required autocomplete="current-password"></label>
            <div class="error-text" id="login-error"></div>
            <button class="btn primary" type="submit" style="justify-content:center;padding:11px">Sign in</button>
            <div class="demo">
              <b>Try a demo account</b>
              <div class="row">
                <button class="btn small" type="button" data-demo="student">Student</button>
                <button class="btn small" type="button" data-demo="instructor">Instructor</button>
                <button class="btn small" type="button" data-demo="admin">Admin</button>
              </div>
            </div>
          </form>
        </section>
      </div>`;
    const form = document.getElementById('login-form');
    const demos = {
      student: ['student@enrollhub.dev', 'Student#123'],
      instructor: ['instructor@enrollhub.dev', 'Teach#123'],
      admin: ['admin@enrollhub.dev', 'Admin#123']
    };
    form.querySelectorAll('[data-demo]').forEach((b) => {
      b.onclick = () => {
        const [email, pw] = demos[b.dataset.demo];
        form.email.value = email;
        form.password.value = pw;
        form.requestSubmit();
      };
    });
    form.onsubmit = async (e) => {
      e.preventDefault();
      const err = document.getElementById('login-error');
      err.textContent = '';
      try {
        const res = await api('/api/auth/login', {
          method: 'POST', body: { email: form.email.value, password: form.password.value }
        });
        session.set({ token: res.accessToken, user: res.user });
        location.hash = '';
        route();
      } catch (ex) {
        err.textContent = ex.message;
      }
    };
  }

  // ---------- catalogue ----------

  async function catalogue(el, { mine = false } = {}) {
    const u = me();
    el.innerHTML = `
      <div class="page-header">
        <div><h1>${mine ? 'My teaching' : u.role === 'ADMIN' ? 'Courses' : 'Course catalogue'}</h1>
        <p>${mine ? 'Your courses. Open a roster to grade students.' : u.role === 'STUDENT'
          ? 'Enroll in open courses. Full courses put you on a fair, first-come waitlist.'
          : 'All courses with live seat counts.'}</p></div>
        <div class="row">
          <input class="input search" id="q" placeholder="Search code or title…" aria-label="Search courses">
          <select class="input" id="term" aria-label="Term"></select>
        </div>
      </div>
      <div class="grid grid-3" id="cards"><div class="card muted">Loading courses…</div></div>`;

    const all = (await api('/api/courses?size=100&sort=code')).content;
    const terms = [...new Set(all.map((c) => c.term))].sort().reverse();
    const termSel = el.querySelector('#term');
    termSel.innerHTML = (mine ? '<option value="">All terms</option>' : '')
      + terms.map((t) => `<option>${esc(t)}</option>`).join('');
    const myEnrollments = u.role === 'STUDENT' ? await api('/api/me/enrollments') : [];

    const draw = () => {
      const q = el.querySelector('#q').value.trim().toLowerCase();
      const term = termSel.value;
      const list = all
        .filter((c) => !term || c.term === term)
        .filter((c) => !mine || c.instructor.id === u.id)
        .filter((c) => !q || c.code.toLowerCase().includes(q) || c.title.toLowerCase().includes(q));
      const cards = el.querySelector('#cards');
      cards.innerHTML = list.length ? list.map((c) => courseCard(c, myEnrollments)).join('')
        : '<div class="card empty" style="grid-column:1/-1">No courses match.</div>';
      cards.querySelectorAll('[data-enroll]').forEach((b) => { b.onclick = () => enroll(Number(b.dataset.enroll), el); });
      cards.querySelectorAll('[data-roster]').forEach((b) => { b.onclick = () => roster(all.find((c) => c.id === Number(b.dataset.roster))); });
      cards.querySelectorAll('[data-status]').forEach((s) => { s.onchange = () => setStatus(Number(s.dataset.status), s.value, el); });
    };
    el.querySelector('#q').oninput = draw;
    termSel.onchange = draw;
    draw();
  }

  function courseCard(c, myEnrollments) {
    const u = me();
    const pct = Math.min(100, Math.round((c.enrolled / c.capacity) * 100));
    const barClass = c.seatsLeft === 0 ? 'full' : pct >= 80 ? 'almost' : '';
    const mineE = myEnrollments.find((e) => e.courseId === c.id && ['ENROLLED', 'WAITLISTED', 'COMPLETED'].includes(e.status));
    let action = '';
    if (u.role === 'STUDENT') {
      if (mineE) {
        action = badge(mineE.status) + (mineE.waitlistPosition ? ` <span class="muted small">#${mineE.waitlistPosition}</span>` : '');
      } else if (c.status === 'OPEN') {
        action = `<button class="btn ${c.seatsLeft ? 'primary' : ''} small" data-enroll="${c.id}">${svg('plus')}${c.seatsLeft ? 'Enroll' : 'Join waitlist'}</button>`;
      } else {
        action = `<span class="muted small">Not open</span>`;
      }
    } else {
      const canRoster = u.role === 'ADMIN' || c.instructor.id === u.id;
      action = (canRoster ? `<button class="btn small" data-roster="${c.id}">${svg('users')}Roster</button>` : '')
        + (u.role === 'ADMIN' ? ` <select class="input" style="min-height:32px;padding:4px 8px" data-status="${c.id}" aria-label="Status of ${esc(c.code)}">
            ${['OPEN', 'CLOSED', 'ARCHIVED'].map((s) => `<option ${s === c.status ? 'selected' : ''} value="${s}">${title(s)}</option>`).join('')}
          </select>` : '');
    }
    return `
      <article class="card course">
        <div class="course-head">
          <div><div class="course-code">${esc(c.code)} · ${c.credits} credits</div><h3>${esc(c.title)}</h3>
          <div class="muted small">${esc(c.instructor.name)}</div></div>
          ${badge(c.status)}
        </div>
        <div class="facts">
          <div><span>Days</span><b>${esc(shortDays(c.schedule.days))}</b></div>
          <div><span>Time</span><b>${hhmm(c.schedule.start)}–${hhmm(c.schedule.end)}</b></div>
          <div><span>Term</span><b>${esc(c.term)}</b></div>
        </div>
        <div class="seats">
          <div class="row" style="justify-content:space-between"><span class="muted small">Seats</span>
            <b class="small">${c.enrolled}/${c.capacity}${c.waitlisted ? ` · ${c.waitlisted} waiting` : ''}</b></div>
          <div class="bar ${barClass}"><i style="width:${pct}%"></i></div>
        </div>
        ${c.prerequisites.length ? `<div class="prereq"><span class="muted">Requires</span>${c.prerequisites.map((p) => `<span class="chip" title="${esc(p.title)}">${esc(p.code)}</span>`).join('')}</div>` : ''}
        <div class="course-foot"><span></span><div class="row">${action}</div></div>
      </article>`;
  }

  async function enroll(courseId, el) {
    try {
      const e = await api(`/api/courses/${courseId}/enrollments`, { method: 'POST' });
      if (e.status === 'WAITLISTED') {
        toast('warn', `${e.courseCode} is full. You are #${e.waitlistPosition} on the waitlist.`);
      } else {
        toast('ok', `Enrolled in ${e.courseCode}.`);
      }
      catalogue(el);
    } catch (ex) {
      toast('err', ex.message, ex.code);
    }
  }

  async function setStatus(courseId, status, el) {
    try {
      const c = await api(`/api/courses/${courseId}/status`, { method: 'PATCH', body: { status } });
      toast('ok', `${c.code} is now ${title(c.status).toLowerCase()}.`);
      catalogue(el);
    } catch (ex) {
      toast('err', ex.message, ex.code);
    }
  }

  async function roster(course) {
    const dlg = document.createElement('dialog');
    document.body.appendChild(dlg);
    const load = async () => {
      const rows = await api(`/api/courses/${course.id}/roster`);
      dlg.innerHTML = `
        <div class="dialog-head">
          <div><div class="course-code">${esc(course.code)} · ${esc(course.term)}</div><h3>${esc(course.title)}</h3></div>
          <button class="btn ghost" data-close aria-label="Close">${svg('x')}</button>
        </div>
        <div class="dialog-body">
          ${rows.length ? `<table><thead><tr><th>Student</th><th>Status</th><th>Grade</th></tr></thead><tbody>
            ${rows.map((r) => `<tr>
              <td><b>${esc(r.studentName)}</b><div class="muted small">${esc(r.email)}</div></td>
              <td>${badge(r.status)}${r.waitlistPosition ? ` <span class="muted small">#${r.waitlistPosition}</span>` : ''}</td>
              <td>${r.status === 'WAITLISTED' ? '<span class="muted">—</span>' : `
                <select class="input" style="min-height:32px;padding:4px 8px" data-grade="${r.enrollmentId}" aria-label="Grade for ${esc(r.studentName)}">
                  <option value="">${r.grade ? '' : 'Set grade…'}</option>
                  ${['A', 'B', 'C', 'D', 'F'].map((g) => `<option ${g === r.grade ? 'selected' : ''}>${g}</option>`).join('')}
                </select>`}</td>
            </tr>`).join('')}
          </tbody></table>` : '<div class="empty">No students yet.</div>'}
        </div>`;
      dlg.querySelector('[data-close]').onclick = () => { dlg.close(); dlg.remove(); };
      dlg.querySelectorAll('[data-grade]').forEach((s) => {
        s.onchange = async () => {
          if (!s.value) return;
          try {
            await api(`/api/enrollments/${s.dataset.grade}/grade`, { method: 'PUT', body: { grade: s.value } });
            toast('ok', `Grade ${s.value} saved.`);
            load();
          } catch (ex) {
            toast('err', ex.message, ex.code);
          }
        };
      });
    };
    try {
      await load();
      dlg.showModal();
    } catch (ex) {
      dlg.remove();
      toast('err', ex.message, ex.code);
    }
  }

  // ---------- student pages ----------

  async function myCourses(el) {
    const list = await api('/api/me/enrollments');
    el.innerHTML = `
      <div class="page-header"><div><h1>My courses</h1><p>Dropping a course gives your seat to the next student on the waitlist.</p></div></div>
      <div class="card table-card">
        ${list.length ? `<table><thead><tr><th>Course</th><th>Term</th><th>Credits</th><th>Status</th><th>Grade</th><th></th></tr></thead><tbody>
          ${list.map((e) => `<tr>
            <td><b>${esc(e.courseCode)}</b><div class="muted small">${esc(e.courseTitle)}</div></td>
            <td>${esc(e.term)}</td><td>${e.credits}</td>
            <td>${badge(e.status)}${e.waitlistPosition ? ` <span class="muted small">#${e.waitlistPosition}</span>` : ''}</td>
            <td>${e.grade ? `<b>${esc(e.grade)}</b>` : '<span class="muted">—</span>'}</td>
            <td style="text-align:right">${['ENROLLED', 'WAITLISTED'].includes(e.status)
              ? `<button class="btn danger small" data-drop="${e.id}" data-code="${esc(e.courseCode)}">${svg('x')}Drop</button>` : ''}</td>
          </tr>`).join('')}
        </tbody></table>` : '<div class="empty">You are not enrolled in any course yet. Head to the catalogue.</div>'}
      </div>`;
    el.querySelectorAll('[data-drop]').forEach((b) => {
      b.onclick = async () => {
        if (!confirm(`Drop ${b.dataset.code}?`)) return;
        try {
          await api(`/api/enrollments/${b.dataset.drop}`, { method: 'DELETE' });
          toast('ok', `Dropped ${b.dataset.code}.`);
          myCourses(el);
        } catch (ex) {
          toast('err', ex.message, ex.code);
        }
      };
    });
  }

  async function timetable(el) {
    const terms = [...new Set((await api('/api/me/enrollments')).map((e) => e.term))].sort().reverse();
    const term = sessionTerm(terms);
    el.innerHTML = `
      <div class="page-header">
        <div><h1>Timetable</h1><p>Your weekly classes. Waitlisted courses appear once you get a seat.</p></div>
        <select class="input" id="tt-term" aria-label="Term">${terms.map((t) => `<option ${t === term ? 'selected' : ''}>${esc(t)}</option>`).join('')}</select>
      </div>
      <div id="tt"></div>`;
    el.querySelector('#tt-term').onchange = (e) => { sessionStorage.setItem('tt-term', e.target.value); timetable(el); };
    const box = el.querySelector('#tt');
    if (!term) {
      box.innerHTML = '<div class="card empty">No courses yet.</div>';
      return;
    }
    const data = await api(`/api/me/schedule?term=${encodeURIComponent(term)}`);
    const startH = 8;
    const endH = 18;
    const px = 52;
    const pad = 12; // room for the first and last hour labels
    const height = (endH - startH) * px + pad * 2;
    const minutes = (t) => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };
    let html = '<div class="tt"><div class="tt-head"></div>' + DAYS.map((d) => `<div class="tt-head">${d.slice(0, 3)}</div>`).join('');
    html += `<div class="tt-times" style="height:${height}px">`;
    for (let h = startH; h <= endH; h++) {
      html += `<span class="tt-label" style="top:${(h - startH) * px + pad}px">${String(h).padStart(2, '0')}:00</span>`;
    }
    html += '</div>';
    for (const day of DAYS) {
      html += `<div class="tt-col" style="height:${height}px">`;
      for (let h = startH; h <= endH; h++) html += `<div class="tt-line" style="top:${(h - startH) * px + pad}px"></div>`;
      for (const c of data.courses.filter((x) => x.days.includes(day))) {
        const top = (minutes(c.start) - startH * 60) / 60 * px + pad;
        const h = (minutes(c.end) - minutes(c.start)) / 60 * px;
        html += `<div class="tt-block" style="top:${top}px;height:${h - 2}px"><b>${esc(c.courseCode)}</b>${hhmm(c.start)}–${hhmm(c.end)}<div class="muted">${esc(c.instructor)}</div></div>`;
      }
      html += '</div>';
    }
    box.innerHTML = html + `</div><p class="muted small" style="margin-top:10px">${data.credits} credits enrolled in ${esc(data.term)}.</p>`;
  }

  function sessionTerm(terms) {
    const saved = sessionStorage.getItem('tt-term');
    return terms.includes(saved) ? saved : terms[0];
  }

  async function transcript(el) {
    const t = await api('/api/me/transcript');
    const kpi = (label, value, ico, color, soft) => `
      <div class="card kpi"><div class="ico" style="background:${soft};color:${color}">${svg(ico)}</div>
      <div><span>${label}</span><b>${value}</b></div></div>`;
    el.innerHTML = `
      <div class="page-header"><div><h1>Transcript</h1><p>${esc(t.studentName)} · GPA is credit-weighted on a 4.0 scale.</p></div></div>
      <div class="grid grid-4" style="margin-bottom:16px">
        ${kpi('GPA', t.gpa.toFixed(2), 'trend', 'var(--success)', 'var(--success-soft)')}
        ${kpi('Credits earned', t.creditsEarned, 'award', 'var(--accent)', 'var(--accent-soft)')}
        ${kpi('Courses completed', t.courses.length, 'check', 'var(--info)', 'var(--info-soft)')}
        ${kpi('Standing', t.gpa >= 3.5 ? "Dean's list" : t.gpa >= 2 ? 'Good' : t.courses.length ? 'Probation' : '—', 'cap', 'var(--warning)', 'var(--warning-soft)')}
      </div>
      <div class="card table-card">
        ${t.courses.length ? `<table><thead><tr><th>Term</th><th>Course</th><th>Credits</th><th>Grade</th></tr></thead><tbody>
          ${t.courses.map((c) => `<tr><td>${esc(c.term)}</td><td><b>${esc(c.courseCode)}</b> <span class="muted">${esc(c.courseTitle)}</span></td>
            <td>${c.credits}</td><td><span class="badge ${c.grade === 'F' ? 'b-danger' : 'b-success'}">${esc(c.grade)}</span></td></tr>`).join('')}
        </tbody></table>` : '<div class="empty">No completed courses yet.</div>'}
      </div>`;
  }

  route();
})();
