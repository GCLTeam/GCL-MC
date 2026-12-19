/* ============================================================
   GCL 官网 · 滚动驱动动效
   —— 只做一件事：跟着滚动走。没有定时器轮播，没有 PPT 式翻页。
   1) 滚动进度条
   2) IntersectionObserver 出场（弹簧缓动 + 延迟）
   3) 视差分层（rAF 平滑跟随）
   4) iOS 分段控件筛选 + 哈希复制 + Toast
   ============================================================ */
(function () {
  'use strict';
  var doc = document.documentElement;
  var reduce = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };

  /* ---------- 首屏入场 ---------- */
  function boot() {
    requestAnimationFrame(function () {
      requestAnimationFrame(function () {
        document.body.classList.add('ready');
      });
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot);
  else boot();

  /* ---------- 顶部滚动进度条 + 导航状态 ---------- */
  var bar = $('#progress');
  var navwrap = $('.navwrap');
  function onScrollProgress() {
    var h = doc.scrollHeight - window.innerHeight;
    var y = window.scrollY || window.pageYOffset || 0;
    if (bar) bar.style.transform = 'scaleX(' + (h > 0 ? Math.min(1, Math.max(0, y / h)) : 0) + ')';
    if (navwrap) navwrap.classList.toggle('scrolled', y > 12);
  }

  /* ---------- 出场：IntersectionObserver ---------- */
  var revealEls = $$('[data-reveal]');
  if ('IntersectionObserver' in window && !reduce) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (e.isIntersecting) {
          e.target.classList.add('in');
          io.unobserve(e.target);
        }
      });
    }, { rootMargin: '0px 0px -8% 0px', threshold: 0.12 });
    revealEls.forEach(function (el) { io.observe(el); });
  } else {
    revealEls.forEach(function (el) { el.classList.add('in'); });
  }

  /* ---------- 视差分层：每个元素一个平滑跟随的位移 ---------- */
  var pxEls = reduce ? [] : $$('[data-parallax]').map(function (el) {
    return { el: el, k: parseFloat(el.getAttribute('data-parallax')) || 0.05, cur: 0 };
  });
  function tick() {
    var vh = window.innerHeight;
    var vc = vh / 2;
    for (var i = 0; i < pxEls.length; i++) {
      var p = pxEls[i];
      var r = p.el.getBoundingClientRect();
      if (r.bottom < -160 || r.top > vh + 160) continue;
      var c = r.top + r.height / 2;
      var target = (vc - c) * p.k;
      target = Math.max(-56, Math.min(56, target));
      p.cur += (target - p.cur) * 0.1;
      if (Math.abs(target - p.cur) < 0.05) p.cur = target;
      var extra = p.el.getAttribute('data-parallax-scale');
      p.el.style.transform = 'translate3d(0,' + p.cur.toFixed(2) + 'px,0)' + (extra ? ' scale(' + extra + ')' : '');
    }
  }
  var raf = null;
  function schedule() {
    if (raf) return;
    raf = requestAnimationFrame(function () {
      raf = null;
      onScrollProgress();
      if (pxEls.length) tick();
    });
  }
  window.addEventListener('scroll', schedule, { passive: true });
  window.addEventListener('resize', function () { layoutSeg(); schedule(); });
  onScrollProgress();

  /* ---------- iOS 分段控件 ---------- */
  var seg = $('.seg');
  var segRows = $$('.ioslist .irow[data-cat]');
  var segState = { ind: null, active: null };
  function moveSeg(btn) {
    if (!seg || !segState.ind) return;
    var pad = 2;
    segState.ind.style.width = btn.offsetWidth + 'px';
    segState.ind.style.transform = 'translateX(' + (btn.offsetLeft - pad) + 'px)';
  }
  function layoutSeg() {
    if (!seg || !segState.active) return;
    seg.setAttribute('data-instant', '1');
    moveSeg(segState.active);
    requestAnimationFrame(function () { requestAnimationFrame(function () { seg.removeAttribute('data-instant'); }); });
  }
  function applyFilter(cat) {
    segRows.forEach(function (row, i) {
      var show = cat === 'all' || row.getAttribute('data-cat') === cat;
      if (show) {
        row.hidden = false;
        row.classList.remove('pop');
        // 逐行错开一点点落下
        void row.offsetWidth;
        row.style.animationDelay = (i * 45) + 'ms';
        row.classList.add('pop');
      } else {
        row.hidden = true;
        row.classList.remove('pop');
        row.style.animationDelay = '';
      }
    });
  }
  if (seg) {
    seg.style.position = 'relative';
    var ind = document.createElement('span');
    ind.className = 'seg-ind';
    ind.setAttribute('aria-hidden', 'true');
    seg.insertBefore(ind, seg.firstChild);
    segState.ind = ind;
    var btns = $$('button', seg);
    segState.active = btns.filter(function (b) { return b.classList.contains('on'); })[0] || btns[0];
    btns.forEach(function (b) {
      b.addEventListener('click', function () {
        if (b === segState.active) return;
        btns.forEach(function (x) { x.classList.toggle('on', x === b); });
        segState.active = b;
        moveSeg(b);
        applyFilter(b.getAttribute('data-filter'));
      });
    });
    // 字体与布局就绪后校正滑块位置
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(function () { requestAnimationFrame(layoutSeg); });
    }
    window.addEventListener('load', function () { requestAnimationFrame(layoutSeg); });
    requestAnimationFrame(layoutSeg);
    setTimeout(layoutSeg, 300);
  }

  /* ---------- Toast ---------- */
  var toastEl = document.createElement('div');
  toastEl.id = 'toast';
  toastEl.setAttribute('role', 'status');
  toastEl.setAttribute('aria-live', 'polite');
  document.body.appendChild(toastEl);
  var toastTimer = null;
  function toast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { toastEl.classList.remove('show'); }, 1900);
  }

  /* ---------- 「即将开放」按钮：不跳转，只提示 ---------- */
  $$('[data-soon]').forEach(function (btn) {
    btn.addEventListener('click', function (e) {
      e.preventDefault();
      toast(btn.getAttribute('data-soon'));
    });
  });

  /* ---------- 复制 SHA-256 ---------- */
  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      return navigator.clipboard.writeText(text);
    }
    return new Promise(function (resolve, reject) {
      try {
        var ta = document.createElement('textarea');
        ta.value = text;
        ta.setAttribute('readonly', '');
        ta.style.position = 'fixed';
        ta.style.opacity = '0';
        document.body.appendChild(ta);
        ta.select();
        var ok = document.execCommand('copy');
        document.body.removeChild(ta);
        ok ? resolve() : reject(new Error('copy failed'));
      } catch (e) { reject(e); }
    });
  }
  $$('[data-copy]').forEach(function (btn) {
    btn.addEventListener('click', function () {
      var val = btn.getAttribute('data-copy');
      var label = btn.getAttribute('data-label') || btn.textContent;
      copyText(val).then(function () {
        btn.classList.add('done');
        btn.textContent = '已复制';
        toast('已复制到剪贴板');
        setTimeout(function () { btn.classList.remove('done'); btn.textContent = label; }, 1800);
      }).catch(function () {
        toast('复制失败，请手动选择文本');
      });
    });
  });
})();