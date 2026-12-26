'use strict';
/*
 * GCL Desktop「外观与 3D 绘画」（Q14：Canvas 2D 自绘，不引三方库；Q34：五类全上）
 * - 左：贴图编辑器（像素级：画笔/橡皮/吸管/粗细/16 色/撤销重做/网格），点哪改哪；
 * - 右：3D 立体预览（前后片带厚度，可拖动旋转翻面），点模型也能涂（屏幕点 → 仿射反变换 → 贴图像素）；
 * - 保存必须有像素（与进入时模板不同才能存）；存后自动设为当前贴图。
 */
(function () {
  const PALETTE = ['#FFFFFF', '#1C1C1E', '#8B8B8B', '#6B3FA0', '#2E8B57', '#D4AF37', '#B22222', '#3A7BD5', '#E67E22', '#40C4FF', '#B0E57C', '#FF7EB3', '#3DDC97', '#8B5A2B', '#F2D0B0', '#4048C8'];
  const TYPES = { skin: { w: 64, h: 64, title: '皮肤' }, cape: { w: 64, h: 32, title: '披风' }, totem: { w: 16, h: 16, title: '图腾' }, elytra: { w: 64, h: 32, title: '鞘翅' }, shulker: { w: 64, h: 64, title: '潜影盒' } };

  function loadPngImage(b64) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      img.onload = () => resolve(img);
      img.onerror = () => reject(new Error('PNG 解码失败'));
      img.src = 'data:image/png;base64,' + b64;
    });
  }

  class LookPainter {
    /**
     * @param {HTMLElement} root 容器
     * @param {{type:string, list:Function, load:Function, save:Function, activate:Function}} api
     */
    constructor(root, api) {
      this.root = root;
      this.api = api;
      this.type = 'skin';
      this.color = '#B22222';
      this.eraser = false;
      this.picker = false;
      this.brush = 2;
      this.yaw = -20; this.pitch = 10;
      this.undoStack = []; this.redoStack = [];
      this.template = null;
      this.render();
    }

    async render() {
      const t = TYPES[this.type];
      this.root.innerHTML = `
        <div class="row" style="margin-bottom:12px">
          ${Object.keys(TYPES).map((k) => `<button class="chip" data-type="${k}" aria-pressed="${k === this.type}">${TYPES[k].title}</button>`).join('')}
          <span class="grow"></span>
          <button class="btn sm" data-act="undo">撤销</button>
          <button class="btn sm" data-act="redo">重做</button>
          <button class="btn sm primary" data-act="save">保存</button>
        </div>
        <div class="paint-wrap">
          <div class="paint-canvas-box"><canvas class="paint-tex" width="${t.w}" height="${t.h}"></canvas></div>
          <div>
            <div class="card" style="margin-bottom:10px">
              <div class="row"><span class="muted">工具</span>
                <button class="chip" data-tool="brush" aria-pressed="true">画笔</button>
                <button class="chip" data-tool="eraser">橡皮</button>
                <button class="chip" data-tool="picker">吸管</button>
              </div>
              <div class="row" style="margin-top:8px"><span class="muted">粗细</span>
                ${[1, 2, 4, 8].map((b) => `<button class="chip" data-brush="${b}" aria-pressed="${b === this.brush}">${b}</button>`).join('')}
                <span class="grow"></span><span class="swatch big" id="paint-cur" style="background:${this.color}"></span>
              </div>
              <div class="palette" id="paint-pal">${PALETTE.map((c) => `<button class="swatch" data-color="${c}" style="background:${c}" aria-pressed="${c === this.color}" title="${c}"></button>`).join('')}</div>
            </div>
            <div class="paint-canvas-box" style="flex-direction:column;gap:6px">
              <canvas class="paint-3d" width="280" height="230"></canvas>
              <div class="row"><span class="dim" id="paint-info">单指涂画（2D 或 3D 模型均可）· 在 3D 预览上拖动旋转</span></div>
            </div>
            <div class="row" style="margin-top:8px">
              <button class="btn sm ghost" data-act="reset-view">正视</button>
              <button class="btn sm ghost" data-act="blank">清空为模板</button>
            </div>
          </div>
        </div>`;
      this.texCanvas = this.root.querySelector('.paint-tex');
      this.ctx = this.texCanvas.getContext('2d', { willReadFrequently: true });
      this.canvas3d = this.root.querySelector('.paint-3d');
      this.c3 = this.canvas3d.getContext('2d');
      this.info = this.root.querySelector('#paint-info');
      this.fitCanvas();
      this.bindEvents();
      await this.loadType(this.type);
    }

    fitCanvas() {
      const t = TYPES[this.type];
      const avail = Math.max(240, Math.min(560, window.innerWidth * 0.45));
      const scale = Math.max(2, Math.floor(avail / Math.max(t.w, t.h)));
      this.texCanvas.style.width = t.w * scale + 'px';
      this.texCanvas.style.height = t.h * scale + 'px';
    }

    async loadType(type) {
      this.type = type;
      const t = TYPES[type];
      // 取当前激活贴图；没有就生成空白模板（纯灰打底）
      this.img = new ImageData(t.w, t.h);
      const list = await this.api.list(type);
      const active = (list || []).find((x) => x.active);
      this.activeName = active ? active.name : null;
      if (active) {
        try {
          const b64 = await this.api.read(type, active.name);
          const img = await loadPngImage(b64);
          const c = document.createElement('canvas'); c.width = t.w; c.height = t.h;
          const cx = c.getContext('2d'); cx.drawImage(img, 0, 0, t.w, t.h);
          this.img = cx.getImageData(0, 0, t.w, t.h);
        } catch (_) { this.fillBlank(); }
      } else this.fillBlank();
      this.template = new Uint8ClampedArray(this.img.data);
      this.undoStack = []; this.redoStack = [];
      this.flush();
    }

    fillBlank() {
      const t = TYPES[this.type];
      const d = this.img.data;
      for (let i = 0; i < d.length; i += 4) { d[i] = d[i + 1] = d[i + 2] = 0; d[i + 3] = 0; }
      const box = (x0, y0, x1, y1, r, g, b) => {
        for (let y = Math.max(0, y0); y < Math.min(t.h, y1); y++) for (let x = Math.max(0, x0); x < Math.min(t.w, x1); x++) {
          const i = (y * t.w + x) * 4; d[i] = r; d[i + 1] = g; d[i + 2] = b; d[i + 3] = 255;
        }
      };
      if (this.type === 'skin') box(0, 0, t.w, t.h, 216, 216, 216);
      else if (this.type === 'totem') box(0, 0, t.w, t.h, 216, 216, 216);
      else if (this.type === 'shulker') box(0, 0, 64, 32, 176, 128, 192);
      else box(0, 0, this.type === 'cape' ? 22 : 24, this.type === 'cape' ? 17 : 22, 176, 176, 176);
    }

    flush() {
      const t = TYPES[this.type];
      this.ctx.putImageData(this.img, 0, 0);
      // 网格（每 8 像素）叠在贴图上
      this.ctx.save();
      this.ctx.globalAlpha = 0.14; this.ctx.strokeStyle = '#000'; this.ctx.lineWidth = 1 / Math.max(1, this.texCanvas.width / t.w) ;
      this.ctx.beginPath();
      for (let x = 8; x < t.w; x += 8) { this.ctx.moveTo(x + 0.5, 0); this.ctx.lineTo(x + 0.5, t.h); }
      for (let y = 8; y < t.h; y += 8) { this.ctx.moveTo(0, y + 0.5); this.ctx.lineTo(t.w, y + 0.5); }
      this.ctx.stroke();
      this.ctx.restore();
      this.draw3d();
    }

    snapshot() { return new Uint8ClampedArray(this.img.data); }
    pushUndo() {
      this.undoStack.push(this.snapshot());
      if (this.undoStack.length > 40) this.undoStack.shift();
      this.redoStack = [];
    }
    restore(arr) { this.img.data.set(arr); this.flush(); }
    undo() { if (!this.undoStack.length) return; this.redoStack.push(this.snapshot()); this.restore(this.undoStack.pop()); }
    redo() { if (!this.redoStack.length) return; this.undoStack.push(this.snapshot()); this.restore(this.redoStack.pop()); }

    // ── 涂色核心 ──
    dab(x, y) {
      const t = TYPES[this.type];
      if (x < 0 || y < 0 || x >= t.w || y >= t.h) return;
      const d = this.img.data;
      if (this.picker) {
        const i = (y * t.w + x) * 4;
        if (d[i + 3] !== 0) {
          this.color = '#' + [d[i], d[i + 1], d[i + 2]].map((v) => v.toString(16).padStart(2, '0')).join('');
          this.picker = false;
          this.root.querySelectorAll('[data-tool]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.tool === 'brush')));
          const cur = this.root.querySelector('#paint-cur'); if (cur) cur.style.background = this.color;
          this.root.querySelectorAll('[data-color]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.color.toUpperCase() === this.color.toUpperCase())));
        }
        return;
      }
      const r = (this.brush - 1) / 2;
      let rgba;
      if (this.eraser) rgba = [0, 0, 0, 0];
      else { const c = this.color; rgba = [parseInt(c.slice(1, 3), 16), parseInt(c.slice(3, 5), 16), parseInt(c.slice(5, 7), 16), 255]; }
      for (let dy = -r; dy <= r; dy++) for (let dx = -r; dx <= r; dx++) {
        const xx = x + dx; const yy = y + dy;
        if (xx < 0 || yy < 0 || xx >= t.w || yy >= t.h) continue;
        const i = (yy * t.w + xx) * 4;
        d[i] = rgba[0]; d[i + 1] = rgba[1]; d[i + 2] = rgba[2]; d[i + 3] = rgba[3];
      }
    }

    // ── 3D 预览（正面/背面两片带厚度，可旋转，可点涂）──
    faceMaps(w, h) {
      const t = TYPES[this.type];
      const mw = t.w / 16; const mh = t.h / 16; const dep = 0.09;
      const s = Math.min(w / (mw * 1.8), h / (mh * 1.8));
      const cx = w / 2; const cy = h / 2;
      const ry = this.yaw * Math.PI / 180; const rx = this.pitch * Math.PI / 180;
      const proj = (x, y, z) => {
        const x1 = x * Math.cos(ry) + z * Math.sin(ry);
        const z1 = -x * Math.sin(ry) + z * Math.cos(ry);
        const y2 = y * Math.cos(rx) - z1 * Math.sin(rx);
        const z2 = y * Math.sin(rx) + z1 * Math.cos(rx);
        const f = 6 / (6 - z2);
        return [cx + x1 * s * f, cy - y2 * s * f, z2];
      };
      const hw = mw / 2, hh = mh / 2;
      const faces = [];
      const mk = (pts, isFront) => {
        const p0 = proj(...pts[0]), p1 = proj(...pts[1]), p2 = proj(...pts[2]);
        const src = isFront ? [[0, 0], [t.w, 0], [t.w, t.h]] : [[t.w, 0], [0, 0], [0, t.h]];
        const dst = [[p0[0], p0[1]], [p1[0], p1[1]], [p2[0], p2[1]]];
        const depth = (proj(...pts[0])[2] + proj(...pts[1])[2] + proj(...pts[2])[2]) / 3;
        faces.push({ isFront, src, dst, depth, pts: [p0, p1, p2, [p0[0] + p2[0] - p1[0], p0[1] + p2[1] - p1[1]]] });
      };
      mk([[-hw, hh, dep], [hw, hh, dep], [hw, -hh, dep]], true);
      mk([[hw, hh, -dep], [-hw, hh, -dep], [-hw, -hh, -dep]], false);
      faces.sort((a, b) => a.depth - b.depth);
      return faces;
    }

    draw3d() {
      const c = this.c3; const w = this.canvas3d.width; const h = this.canvas3d.height; const t = TYPES[this.type];
      c.clearRect(0, 0, w, h);
      // 背景棋盘格
      for (let y = 0; y < h; y += 20) for (let x = 0; x < w; x += 20) { c.fillStyle = ((x / 20 + y / 20) & 1) ? '#1d1d21' : '#151517'; c.fillRect(x, y, 20, 20); }
      const off = document.createElement('canvas'); off.width = t.w; off.height = t.h;
      off.getContext('2d').putImageData(this.img, 0, 0);
      this.faces = this.faceMaps(w, h);
      for (const f of this.faces) {
        const m = affine(f.src, f.dst);
        if (!m) continue;
        c.save();
        c.beginPath();
        c.moveTo(f.pts[0][0], f.pts[0][1]); c.lineTo(f.pts[1][0], f.pts[1][1]); c.lineTo(f.pts[2][0], f.pts[2][1]); c.lineTo(f.pts[3][0], f.pts[3][1]); c.closePath();
        c.clip();
        c.setTransform(m[0], m[1], m[2], m[3], m[4], m[5]);
        c.imageSmoothingEnabled = false;
        c.drawImage(off, 0, 0);
        c.restore();
        c.strokeStyle = 'rgba(255,255,255,.22)'; c.lineWidth = 1.2; c.stroke();
      }
    }

    /** 3D 画布坐标 → [texX, texY]（落在哪个面上都算） */
    hit3d(x, y) {
      const t = TYPES[this.type];
      for (const f of [...(this.faces || [])].reverse()) {
        const inv = invertAffine(affine(f.src, f.dst));
        if (!inv) continue;
        const u = inv[0] * x + inv[1] * y + inv[2];
        const v = inv[3] * x + inv[4] * y + inv[5];
        if (u >= -0.5 && u <= t.w + 0.5 && v >= -0.5 && v <= t.h + 0.5) return [Math.min(t.w - 1, Math.max(0, Math.floor(u))), Math.min(t.h - 1, Math.max(0, Math.floor(v)))];
      }
      return null;
    }

    bindEvents() {
      const root = this.root;
      root.onclick = (e) => {
        const ty = e.target.closest('[data-type]');
        if (ty) { this.type = ty.dataset.type; this.render().then(() => this.loadType(this.type)); return; }
        const tool = e.target.closest('[data-tool]');
        if (tool) {
          this.eraser = tool.dataset.tool === 'eraser'; this.picker = tool.dataset.tool === 'picker';
          root.querySelectorAll('[data-tool]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.tool === tool.dataset.tool)));
          return;
        }
        const br = e.target.closest('[data-brush]');
        if (br) { this.brush = Number(br.dataset.brush); root.querySelectorAll('[data-brush]').forEach((b) => b.setAttribute('aria-pressed', String(Number(b.dataset.brush) === this.brush))); return; }
        const col = e.target.closest('[data-color]');
        if (col) { this.color = col.dataset.color; this.eraser = false; this.picker = false; const cur = root.querySelector('#paint-cur'); if (cur) cur.style.background = this.color; root.querySelectorAll('[data-color]').forEach((b) => b.setAttribute('aria-pressed', String(b === col))); root.querySelectorAll('[data-tool]').forEach((b) => b.setAttribute('aria-pressed', String(b.dataset.tool === 'brush'))); return; }
        const act = e.target.closest('[data-act]');
        if (act) {
          const a = act.dataset.act;
          if (a === 'undo') this.undo(); else if (a === 'redo') this.redo();
          else if (a === 'reset-view') { this.yaw = -20; this.pitch = 10; this.draw3d(); }
          else if (a === 'blank') { this.pushUndo(); this.img = new ImageData(TYPES[this.type].w, TYPES[this.type].h); this.fillBlank(); this.flush(); }
          else if (a === 'save') this.save();
        }
      };
      // 2D 画布：按下开始笔画，拖动连续 dab
      let drawing = false; let last = null;
      const toTex = (ev, cv) => {
        const r = cv.getBoundingClientRect();
        const sx = cv.width / r.width; const sy = cv.height / r.height;
        return [Math.floor((ev.clientX - r.left) * sx), Math.floor((ev.clientY - r.top) * sy)];
      };
      const line = (a, b) => {
        const dx = Math.abs(b[0] - a[0]); const dy = Math.abs(b[1] - a[1]);
        const n = Math.max(1, Math.max(dx, dy));
        for (let i = 0; i <= n; i++) this.dab(Math.round(a[0] + (b[0] - a[0]) * i / n), Math.round(a[1] + (b[1] - a[1]) * i / n));
      };
      this.texCanvas.addEventListener('pointerdown', (ev) => { drawing = true; this.texCanvas.setPointerCapture(ev.pointerId); this.pushUndo(); last = toTex(ev, this.texCanvas); this.dab(last[0], last[1]); this.flush(); });
      this.texCanvas.addEventListener('pointermove', (ev) => { if (!drawing) return; const p = toTex(ev, this.texCanvas); line(last, p); last = p; this.flush(); });
      this.texCanvas.addEventListener('pointerup', () => { drawing = false; });
      // 3D 画布：拖动旋转；按下不移动 → 涂色
      let mode = null; let startX = 0; let startY = 0; let lastYaw = 0; let lastPitch = 0; let moved = false;
      this.canvas3d.addEventListener('pointerdown', (ev) => {
        mode = 'down'; moved = false; startX = ev.clientX; startY = ev.clientY; lastYaw = this.yaw; lastPitch = this.pitch;
        this.canvas3d.setPointerCapture(ev.pointerId);
      });
      this.canvas3d.addEventListener('pointermove', (ev) => {
        if (mode !== 'down') return;
        const dx = ev.clientX - startX; const dy = ev.clientY - startY;
        if (!moved && Math.abs(dx) + Math.abs(dy) < 4) return;
        moved = true;
        this.yaw = lastYaw + dx * 0.5; this.pitch = Math.max(-80, Math.min(80, lastPitch + dy * 0.5));
        this.draw3d();
      });
      this.canvas3d.addEventListener('pointerup', (ev) => {
        if (mode === 'down' && !moved) {
          const r = this.canvas3d.getBoundingClientRect();
          const x = (ev.clientX - r.left) * (this.canvas3d.width / r.width);
          const y = (ev.clientY - r.top) * (this.canvas3d.height / r.height);
          const hit = this.hit3d(x, y);
          if (hit) { this.pushUndo(); this.dab(hit[0], hit[1]); this.flush(); }
        }
        mode = null;
      });
    }

    changedPixels() {
      const d = this.img.data; let n = 0;
      for (let i = 0; i < d.length; i++) if (d[i] !== this.template[i]) n++;
      return n;
    }

    async save() {
      if (this.changedPixels() === 0) { window.gclToast('还没有画任何内容（空白模板不能保存）'); return; }
      const off = document.createElement('canvas'); off.width = TYPES[this.type].w; off.height = TYPES[this.type].h;
      off.getContext('2d').putImageData(this.img, 0, 0);
      const b64 = off.toDataURL('image/png').split(',')[1];
      try {
        const r = await this.api.save(this.type, `${this.type}_${Date.now() % 10000000}.png`, b64);
        window.gclToast(`已保存并设为当前：${r.name}` + (r.warn ? '（' + r.warn + '）' : ''));
      } catch (e) { window.gclToast('保存失败：' + e.message); }
    }
  }

  // 3 点仿射：src[i] → dst[i]，返回 [a,b,c,d,e,f]（x' = a x + b y + c; y' = d x + e y + f）
  function affine(src, dst) {
    const [x0, y0] = src[0], [x1, y1] = src[1], [x2, y2] = src[2];
    const [u0, v0] = dst[0], [u1, v1] = dst[1], [u2, v2] = dst[2];
    const det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0);
    if (Math.abs(det) < 1e-9) return null;
    const a = ((u1 - u0) * (y2 - y0) - (u2 - u0) * (y1 - y0)) / det;
    const b = ((u2 - u0) * (x1 - x0) - (u1 - u0) * (x2 - x0)) / det;
    const c = u0 - a * x0 - b * y0;
    const d = ((v1 - v0) * (y2 - y0) - (v2 - v0) * (y1 - y0)) / det;
    const e = ((v2 - v0) * (x1 - x0) - (v1 - v0) * (x2 - x0)) / det;
    const f = v0 - d * x0 - e * y0;
    return [a, b, c, d, e, f];
  }
  function invertAffine(m) {
    if (!m) return null;
    const [a, b, c, d, e, f] = m;
    const det = a * e - b * d;
    if (Math.abs(det) < 1e-12) return null;
    const ia = e / det; const ib = -b / det; const id = -d / det; const ie = a / det;
    return [ia, ib, -(ia * c + ib * f), id, ie, -(id * c + ie * f)];
  }

  window.LookPainter = LookPainter;
  window.LOOK_TYPES = TYPES;
  window.LOOK_PALETTE = PALETTE;
  window.affine3 = affine; window.invertAffine3 = invertAffine;
})();