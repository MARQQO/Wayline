// Wayline Arrows v4.0 — Theme Switcher + Interactive Mini Arrow Demo + Obstacles Catalog Filter
(function () {
  const THEMES = ["parchment", "obsidian", "sage"];
  const LABELS = { parchment: "Parchment", obsidian: "Obsidian", sage: "Sage" };

  function applyTheme(t) {
    document.documentElement.setAttribute("data-theme", t);
    localStorage.setItem("wayline_theme", t);
    document.querySelectorAll("[data-theme-toggle]").forEach((btn) => {
      btn.textContent = "Theme: " + LABELS[t];
    });
    if (window.__waylineRedraw) window.__waylineRedraw();
  }

  const saved = localStorage.getItem("wayline_theme");
  applyTheme(THEMES.includes(saved) ? saved : "parchment");

  document.addEventListener("click", (e) => {
    const btn = e.target.closest("[data-theme-toggle]");
    if (!btn) return;
    const cur = document.documentElement.getAttribute("data-theme") || "parchment";
    applyTheme(THEMES[(THEMES.indexOf(cur) + 1) % THEMES.length]);
  });

  // === Interactive Playable Hero Canvas ===
  const canvas = document.getElementById("wayline-demo");
  if (canvas) {
    const ctx = canvas.getContext("2d");
    const statusEl = document.getElementById("demo-status");
    const resetBtn = document.getElementById("demo-reset");

    const D = { R: [1, 0], L: [-1, 0], D: [0, 1], U: [0, -1] };
    const slash = { R: "U", U: "R", L: "D", D: "L" };
    const back = { R: "D", D: "R", L: "U", U: "L" };

    const COLS = 7, ROWS = 7;
    const INITIAL_OBS = [
      { x: 4, y: 1, t: "/" },
      { x: 1, y: 5, t: "P" },
      { x: 5, y: 4, t: "\\" }
    ];
    // Verified disjoint and 100% solvable 7x7 mini board
    const CLEAN_ARROWS = [
      { id: 1, c: [[0, 1], [1, 1], [2, 1]], d: "R", color: "primary" },
      { id: 2, c: [[3, 2], [3, 3], [3, 4]], d: "D", color: "gold" },
      { id: 3, c: [[1, 3], [1, 4]], d: "D", color: "secondary" },
      { id: 4, c: [[4, 4], [4, 3]], d: "U", color: "primary" },
      { id: 5, c: [[5, 2], [6, 2], [6, 3]], d: "D", color: "secondary" },
      { id: 6, c: [[2, 5], [3, 5], [4, 5]], d: "R", color: "primary" },
      { id: 7, c: [[2, 0], [3, 0], [4, 0]], d: "R", color: "gold" },
      { id: 8, c: [[2, 2], [2, 3]], d: "D", color: "secondary" },
      { id: 9, c: [[5, 5], [6, 5], [6, 6]], d: "L", color: "gold" }
    ];

    let arrows = [];
    let exiting = [];
    let bursts = [];
    let shake = null;
    let rafId = null;

    function resetDemo() {
      arrows = CLEAN_ARROWS.map((a) => ({ ...a, c: a.c.map((p) => [...p]) }));
      exiting = [];
      bursts = [];
      shake = null;
      if (statusEl) statusEl.textContent = `${arrows.length} arrows left — tap any clear arrow`;
      draw();
    }

    function themeVars() {
      const s = getComputedStyle(document.documentElement);
      return {
        bg: s.getPropertyValue("--surface").trim(),
        grid: s.getPropertyValue("--divider").trim(),
        primary: s.getPropertyValue("--arrow-primary").trim(),
        secondary: s.getPropertyValue("--arrow-secondary").trim(),
        gold: s.getPropertyValue("--arrow-gold").trim(),
        glass: s.getPropertyValue("--glass-stroke").trim(),
        portal: s.getPropertyValue("--portal-ring").trim(),
        error: "#D63B3B"
      };
    }

    function traceRay(arrow) {
      const occ = new Map();
      arrows.forEach((a) => a.c.forEach(([x, y]) => occ.set(`${x},${y}`, a.id)));
      const obs = new Map();
      INITIAL_OBS.forEach((o) => obs.set(`${o.x},${o.y}`, o));
      let d = arrow.d;
      let x = arrow.c[arrow.c.length - 1][0] + D[d][0];
      let y = arrow.c[arrow.c.length - 1][1] + D[d][1];
      const wp = [[arrow.c[arrow.c.length - 1][0], arrow.c[arrow.c.length - 1][1]]];
      const ev = [];
      let steps = 0;
      while (x >= 0 && x < COLS && y >= 0 && y < ROWS && steps++ < 60) {
        const o = obs.get(`${x},${y}`);
        if (o) {
          wp.push([x, y]);
          if (o.t === "P") {
            ev.push({ x, y, color: "#8E63C9" });
            return { ok: true, wp, absorbed: true, ev, dir: d };
          }
          ev.push({ x, y, color: "#2D9CDB" });
          d = o.t === "/" ? slash[d] : back[d];
          x += D[d][0]; y += D[d][1];
          continue;
        }
        if (occ.has(`${x},${y}`)) return { ok: false, hx: x, hy: y };
        x += D[d][0]; y += D[d][1];
      }
      wp.push([x + D[d][0] * 10, y + D[d][1] * 10]);
      return { ok: true, wp, absorbed: false, ev, dir: d };
    }

    function slicePath(pts, startD, endD) {
      const out = [];
      let acc = 0;
      for (let i = 0; i < pts.length - 1; i++) {
        const a = pts[i], b = pts[i + 1];
        const len = Math.hypot(b[0] - a[0], b[1] - a[1]);
        if (len < 1e-4) continue;
        const s0 = acc, s1 = acc + len;
        if (s1 >= startD && s0 <= endD) {
          const t0 = Math.max(0, Math.min(1, (startD - s0) / len));
          const t1 = Math.max(0, Math.min(1, (endD - s0) / len));
          if (!out.length) out.push([a[0] + (b[0] - a[0]) * t0, a[1] + (b[1] - a[1]) * t0]);
          out.push([a[0] + (b[0] - a[0]) * t1, a[1] + (b[1] - a[1]) * t1]);
        }
        acc = s1;
      }
      return out;
    }

    function drawArrow(pts, dir, color, cell, alpha = 1) {
      if (pts.length < 2) return;
      ctx.save();
      ctx.globalAlpha = alpha;
      ctx.strokeStyle = color;
      ctx.lineWidth = Math.max(4, cell * 0.23);
      ctx.lineCap = "round";
      ctx.lineJoin = "round";
      ctx.beginPath();
      ctx.moveTo(pts[0][0], pts[0][1]);
      for (let i = 1; i < pts.length; i++) ctx.lineTo(pts[i][0], pts[i][1]);
      ctx.stroke();

      const tip = pts[pts.length - 1];
      const [dx, dy] = D[dir];
      const px = -dy, py = dx;
      const hs = cell * 0.42;
      ctx.fillStyle = color;
      ctx.beginPath();
      ctx.moveTo(tip[0] + dx * hs * 0.55, tip[1] + dy * hs * 0.55);
      ctx.lineTo(tip[0] - dx * hs * 0.45 + px * hs * 0.52, tip[1] - dy * hs * 0.45 + py * hs * 0.52);
      ctx.lineTo(tip[0] - dx * hs * 0.2, tip[1] - dy * hs * 0.2);
      ctx.lineTo(tip[0] - dx * hs * 0.45 - px * hs * 0.52, tip[1] - dy * hs * 0.45 - py * hs * 0.52);
      ctx.closePath();
      ctx.fill();
      ctx.restore();
    }

    function draw() {
      const dpr = window.devicePixelRatio || 1;
      const rect = canvas.getBoundingClientRect();
      if (!rect.width) return;
      canvas.width = Math.round(rect.width * dpr);
      canvas.height = Math.round(rect.height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

      const v = themeVars();
      const pad = rect.width * 0.06;
      const cell = (rect.width - pad * 2) / COLS;
      const ox = pad, oy = pad;
      const now = performance.now();

      ctx.fillStyle = v.bg;
      ctx.fillRect(0, 0, rect.width, rect.height);

      // Grid lines
      ctx.strokeStyle = v.grid;
      ctx.lineWidth = 1;
      for (let i = 0; i <= COLS; i++) {
        ctx.beginPath(); ctx.moveTo(ox + i * cell, oy); ctx.lineTo(ox + i * cell, oy + ROWS * cell); ctx.stroke();
        ctx.beginPath(); ctx.moveTo(ox, oy + i * cell); ctx.lineTo(ox + COLS * cell, oy + i * cell); ctx.stroke();
      }

      // Obstacles
      INITIAL_OBS.forEach((o) => {
        const cx = ox + (o.x + 0.5) * cell;
        const cy = oy + (o.y + 0.5) * cell;
        if (o.t === "P") {
          ctx.fillStyle = "rgba(124, 84, 184, 0.20)";
          ctx.beginPath(); ctx.arc(cx, cy, cell * 0.40, 0, Math.PI * 2); ctx.fill();
          ctx.strokeStyle = v.portal; ctx.lineWidth = 3;
          ctx.beginPath(); ctx.arc(cx, cy, cell * 0.30, 0, Math.PI * 2); ctx.stroke();
          ctx.fillStyle = "#3E2A5C";
          ctx.beginPath(); ctx.arc(cx, cy, cell * 0.17, 0, Math.PI * 2); ctx.fill();
        } else {
          const r = cell * 0.38;
          ctx.fillStyle = "rgba(45,156,219,0.22)";
          ctx.strokeStyle = v.glass; ctx.lineWidth = 2;
          ctx.beginPath(); ctx.roundRect(cx - r, cy - r, r * 2, r * 2, cell * 0.14); ctx.fill(); ctx.stroke();
          const h = r * 0.65;
          ctx.lineWidth = 3.5; ctx.lineCap = "round";
          ctx.beginPath();
          if (o.t === "/") { ctx.moveTo(cx - h, cy + h); ctx.lineTo(cx + h, cy - h); }
          else { ctx.moveTo(cx - h, cy - h); ctx.lineTo(cx + h, cy + h); }
          ctx.stroke();
        }
      });

      const colorFor = (a) => a.color === "gold" ? v.gold : (a.color === "secondary" ? v.secondary : v.primary);

      // Active arrows
      arrows.forEach((a) => {
        let sx = 0, sy = 0;
        let col = colorFor(a);
        if (shake && shake.id === a.id) {
          const t = (now - shake.t0) / 340;
          if (t < 1) {
            const bump = Math.sin(t * Math.PI) * cell * 0.24;
            sx = D[a.d][0] * bump; sy = D[a.d][1] * bump;
            col = v.error;
          }
        }
        const pts = a.c.map(([x, y]) => [ox + (x + 0.5) * cell + sx, oy + (y + 0.5) * cell + sy]);
        drawArrow(pts, a.d, col, cell, 1);
      });

      // Exiting arrows
      exiting = exiting.filter((ex) => {
        const t = (now - ex.t0) / 560;
        if (t >= 1) return false;
        const eased = t * t * (2.2 - 1.2 * t);
        const full = [...ex.arrow.c, ...ex.wp.slice(1)];
        let tot = 0;
        for (let i = 0; i < full.length - 1; i++) tot += Math.hypot(full[i + 1][0] - full[i][0], full[i + 1][1] - full[i][1]);
        const adv = eased * (ex.absorbed ? tot : 10);
        const blen = ex.arrow.c.length - 1;
        const seg = slicePath(full, Math.min(adv, tot), ex.absorbed ? Math.min(adv + blen, tot) : adv + blen);
        if (seg.length >= 2) {
          const p0 = seg[seg.length - 2], p1 = seg[seg.length - 1];
          const dx = p1[0] - p0[0], dy = p1[1] - p0[1];
          const hd = Math.abs(dx) >= Math.abs(dy) ? (dx >= 0 ? "R" : "L") : (dy >= 0 ? "D" : "U");
          drawArrow(seg.map(([x, y]) => [ox + (x + 0.5) * cell, oy + (y + 0.5) * cell]), hd, colorFor(ex.arrow), cell, 1 - t * t);
        }
        return true;
      });

      // Particle bursts
      bursts = bursts.filter((b) => {
        const t = (now - b.t0) / 520;
        if (t >= 1) return false;
        const cx = ox + (b.x + 0.5) * cell, cy = oy + (b.y + 0.5) * cell;
        ctx.save();
        ctx.globalAlpha = 1 - t;
        ctx.strokeStyle = b.color;
        ctx.lineWidth = 2.5;
        ctx.beginPath(); ctx.arc(cx, cy, cell * (0.2 + t * 0.7), 0, Math.PI * 2); ctx.stroke();
        ctx.restore();
        return true;
      });

      if (shake && now - shake.t0 >= 360) shake = null;
      if (exiting.length || bursts.length || shake) {
        rafId = requestAnimationFrame(draw);
      } else {
        rafId = null;
      }
    }

    canvas.addEventListener("click", (e) => {
      const rect = canvas.getBoundingClientRect();
      const pad = rect.width * 0.06;
      const cell = (rect.width - pad * 2) / COLS;
      const gx = (e.clientX - rect.left - pad) / cell - 0.5;
      const gy = (e.clientY - rect.top - pad) / cell - 0.5;
      let best = null, bestD = 0.58;
      arrows.forEach((a) => a.c.forEach(([x, y]) => {
        const d = Math.hypot(gx - x, gy - y);
        if (d < bestD) { bestD = d; best = a; }
      }));
      if (!best) return;
      const res = traceRay(best);
      if (res.ok) {
        arrows = arrows.filter((a) => a.id !== best.id);
        exiting.push({ arrow: best, wp: res.wp, absorbed: res.absorbed, t0: performance.now() });
        res.ev.forEach((ev) => bursts.push({ x: ev.x, y: ev.y, color: ev.color, t0: performance.now() }));
        if (statusEl) {
          statusEl.textContent = arrows.length === 0 ? "Board cleared! Nice flow." : `${arrows.length} arrows left — keep going`;
        }
      } else {
        shake = { id: best.id, t0: performance.now() };
        bursts.push({ x: res.hx, y: res.hy, color: "#D63B3B", t0: performance.now() });
        if (statusEl) statusEl.textContent = "Blocked — clear another arrow first";
      }
      if (!rafId) rafId = requestAnimationFrame(draw);
    });

    if (resetBtn) resetBtn.addEventListener("click", resetDemo);
    window.__waylineRedraw = draw;
    window.addEventListener("resize", draw);
    resetDemo();
  }

  // === Obstacles Page Filter ===
  const searchEl = document.getElementById("obs-search");
  const chips = document.querySelectorAll("[data-family-filter]");
  const cards = document.querySelectorAll("[data-obs-card]");
  const countEl = document.getElementById("obs-visible-count");
  if (cards.length) {
    let activeFam = "all";
    function filterObs() {
      const q = (searchEl ? searchEl.value : "").trim().toLowerCase();
      let shown = 0;
      cards.forEach((card) => {
        const fam = card.getAttribute("data-family");
        const hay = card.getAttribute("data-search");
        const match = (activeFam === "all" || fam === activeFam) && (!q || hay.includes(q));
        card.style.display = match ? "" : "none";
        if (match) shown++;
      });
      if (countEl) countEl.textContent = `Showing ${shown} of ${cards.length} obstacles`;
    }
    if (searchEl) searchEl.addEventListener("input", filterObs);
    chips.forEach((chip) => chip.addEventListener("click", () => {
      activeFam = chip.getAttribute("data-family-filter");
      chips.forEach((c) => c.classList.toggle("active", c === chip));
      filterObs();
    }));
  }
})();
