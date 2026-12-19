'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { chromium } = require('playwright-core');

const BROWSER_TOOLS = new Set([
  'browser_open',
  'browser_click',
  'browser_drag',
  'browser_move',
  'browser_type',
  'browser_scroll',
  'browser_read',
  'browser_close',
]);

const OVERLAY_INIT_SCRIPT = () => {
  if (window.__vjPointerInstalled) return;
  window.__vjPointerInstalled = true;

  const ensureDom = () => {
    const host = document.body || document.documentElement;
    if (!host) return null;
    let root = document.getElementById('Jarvis-ai-pointer-root');
    if (root) return root;

    root = document.createElement('div');
    root.id = 'Jarvis-ai-pointer-root';
    root.style.cssText =
      'position:fixed;inset:0;pointer-events:none;z-index:2147483647;overflow:hidden;';

    const style = document.createElement('style');
    style.textContent = `
      #Jarvis-ai-cursor {
        position: fixed;
        left: 0;
        top: 0;
        width: 28px;
        height: 28px;
        transform: translate3d(-100px, -100px, 0);
        transition: transform 16ms linear;
        filter: drop-shadow(0 3px 10px rgba(0, 163, 254, 0.65));
        will-change: transform;
      }
      #Jarvis-ai-cursor.pressing svg {
        transform: scale(0.84);
      }
      #Jarvis-ai-cursor svg {
        transition: transform 90ms ease;
      }
      #Jarvis-ai-badge {
        position: fixed;
        left: 0;
        top: 0;
        transform: translate3d(-100px, -100px, 0);
        background: rgba(0, 0, 0, 0.92);
        color: #eef8ff;
        border: 1px solid rgba(0, 163, 254, 0.75);
        border-radius: 999px;
        padding: 3px 9px;
        font: 600 11px/1.3 "Segoe UI", system-ui, sans-serif;
        letter-spacing: 0.2px;
        box-shadow: 0 4px 12px rgba(0, 0, 0, 0.55);
        white-space: nowrap;
        opacity: 0;
        transition: opacity 120ms ease;
      }
      #Jarvis-ai-badge.visible {
        opacity: 1;
      }
      #Jarvis-ai-highlight {
        position: fixed;
        border: 2px solid #00A3FE;
        background: rgba(0, 163, 254, 0.14);
        border-radius: 6px;
        box-shadow: 0 0 0 2px rgba(0, 163, 254, 0.25);
        opacity: 0;
        transition: opacity 140ms ease;
      }
      #Jarvis-ai-highlight.visible {
        opacity: 1;
      }
      .Jarvis-ai-ripple {
        position: fixed;
        width: 18px;
        height: 18px;
        margin-left: -9px;
        margin-top: -9px;
        border-radius: 50%;
        border: 2.5px solid #FC1D95;
        background: rgba(252, 29, 149, 0.25);
        animation: vjAiRipple 460ms ease-out forwards;
      }
      @keyframes vjAiRipple {
        0% { transform: scale(0.4); opacity: 0.95; }
        100% { transform: scale(2.8); opacity: 0; }
      }
    `;
    root.appendChild(style);

    const svgLayer = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svgLayer.id = 'Jarvis-ai-drag-svg';
    svgLayer.style.cssText = 'position:fixed;inset:0;width:100%;height:100%;';
    const dragLine = document.createElementNS('http://www.w3.org/2000/svg', 'line');
    dragLine.id = 'Jarvis-ai-drag-line';
    dragLine.setAttribute('stroke', '#FC1D95');
    dragLine.setAttribute('stroke-width', '2.5');
    dragLine.setAttribute('stroke-dasharray', '6 5');
    dragLine.setAttribute('stroke-linecap', 'round');
    dragLine.style.display = 'none';
    const startDot = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
    startDot.id = 'Jarvis-ai-drag-dot';
    startDot.setAttribute('r', '5');
    startDot.setAttribute('fill', '#00A3FE');
    startDot.setAttribute('stroke', '#ffffff');
    startDot.setAttribute('stroke-width', '1.5');
    startDot.style.display = 'none';
    svgLayer.appendChild(dragLine);
    svgLayer.appendChild(startDot);
    root.appendChild(svgLayer);

    const highlight = document.createElement('div');
    highlight.id = 'Jarvis-ai-highlight';
    root.appendChild(highlight);

    const cursor = document.createElement('div');
    cursor.id = 'Jarvis-ai-cursor';
    cursor.innerHTML = `
      <svg width="28" height="28" viewBox="0 0 28 28" fill="none" xmlns="http://www.w3.org/2000/svg">
        <path d="M5 3L22.5 14.2L14.2 16.4L10.2 24L5 3Z" fill="#00A3FE" stroke="#ffffff" stroke-width="2" stroke-linejoin="round"/>
      </svg>
    `;
    root.appendChild(cursor);

    const badge = document.createElement('div');
    badge.id = 'Jarvis-ai-badge';
    root.appendChild(badge);

    host.appendChild(root);
    return root;
  };

  window.__vjPointer = {
    setPos(x, y, label = '', pressing = false) {
      const root = ensureDom();
      if (!root) return;
      const cursor = document.getElementById('Jarvis-ai-cursor');
      const badge = document.getElementById('Jarvis-ai-badge');
      if (cursor) {
        cursor.style.transform = `translate3d(${Math.round(x - 4)}px, ${Math.round(y - 3)}px, 0)`;
        cursor.classList.toggle('pressing', Boolean(pressing));
      }
      if (badge) {
        badge.style.transform = `translate3d(${Math.round(x + 18)}px, ${Math.round(y + 18)}px, 0)`;
        if (label) {
          badge.textContent = label;
          badge.classList.add('visible');
        } else {
          badge.classList.remove('visible');
        }
      }
    },
    ripple(x, y) {
      const root = ensureDom();
      if (!root) return;
      const el = document.createElement('div');
      el.className = 'Jarvis-ai-ripple';
      el.style.left = `${x}px`;
      el.style.top = `${y}px`;
      root.appendChild(el);
      setTimeout(() => el.remove(), 500);
    },
    highlightRect(rect) {
      ensureDom();
      const box = document.getElementById('Jarvis-ai-highlight');
      if (!box) return;
      if (!rect) {
        box.classList.remove('visible');
        return;
      }
      box.style.left = `${Math.max(0, rect.x - 3)}px`;
      box.style.top = `${Math.max(0, rect.y - 3)}px`;
      box.style.width = `${Math.max(0, rect.width + 6)}px`;
      box.style.height = `${Math.max(0, rect.height + 6)}px`;
      box.classList.add('visible');
    },
    setDragLine(x1, y1, x2, y2, active) {
      ensureDom();
      const line = document.getElementById('Jarvis-ai-drag-line');
      const dot = document.getElementById('Jarvis-ai-drag-dot');
      if (!line || !dot) return;
      if (!active) {
        line.style.display = 'none';
        dot.style.display = 'none';
        return;
      }
      line.setAttribute('x1', String(x1));
      line.setAttribute('y1', String(y1));
      line.setAttribute('x2', String(x2));
      line.setAttribute('y2', String(y2));
      dot.setAttribute('cx', String(x1));
      dot.setAttribute('cy', String(y1));
      line.style.display = 'block';
      dot.style.display = 'block';
    },
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', ensureDom, { once: true });
  } else {
    ensureDom();
  }
};

function findPlaywrightChromiumExecutable() {
  const pwDir = path.join(process.env.LOCALAPPDATA || os.homedir(), 'ms-playwright');
  if (!fs.existsSync(pwDir)) return null;
  try {
    const dirs = fs
      .readdirSync(pwDir)
      .filter((name) => name.startsWith('chromium-') && !name.includes('headless'))
      .sort()
      .reverse();
    for (const dir of dirs) {
      for (const rel of [
        path.join('chrome-win64', 'chrome.exe'),
        path.join('chrome-win', 'chrome.exe'),
      ]) {
        const candidate = path.join(pwDir, dir, rel);
        if (fs.existsSync(candidate)) return candidate;
      }
    }
  } catch {
    return null;
  }
  return null;
}

class BrowserController {
  constructor() {
    this.browser = null;
    this.context = null;
    this.page = null;
    this.cursor = { x: 640, y: 360 };
    this.onStatusChange = null;
  }

  isActive() {
    return Boolean(this.page && !this.page.isClosed());
  }

  _emitStatus(status) {
    if (typeof this.onStatusChange === 'function') {
      this.onStatusChange(status);
    }
  }

  async _ensurePage() {
    if (this.page && !this.page.isClosed()) {
      await this._ensureOverlay(this.page);
      return this.page;
    }

    const launchOpts = {
      headless: false,
      args: ['--disable-blink-features=AutomationControlled'],
    };

    const cachedExe = findPlaywrightChromiumExecutable();
    if (cachedExe) {
      this.browser = await chromium.launch({ ...launchOpts, executablePath: cachedExe });
    } else {
      try {
        this.browser = await chromium.launch({ ...launchOpts, channel: 'chrome' });
      } catch {
        this.browser = await chromium.launch({ ...launchOpts, channel: 'msedge' });
      }
    }

    this.browser.on('disconnected', () => {
      this.browser = null;
      this.context = null;
      this.page = null;
      this._emitStatus({ active: false, url: '' });
    });

    this.context = await this.browser.newContext({
      viewport: { width: 1280, height: 800 },
    });
    await this.context.addInitScript(OVERLAY_INIT_SCRIPT);
    this.page = await this.context.newPage();
    this.cursor = { x: 640, y: 360 };

    this.page.on('load', async () => {
      try {
        await this._ensureOverlay(this.page);
        await this.page.evaluate(({ x, y }) => {
          window.__vjPointer?.setPos(x, y, '');
        }, this.cursor);
        this._emitStatus({ active: true, url: this.page.url() });
      } catch {
        // Ignore transient navigation races.
      }
    });

    this.page.on('close', () => {
      this._emitStatus({ active: false, url: '' });
    });

    this._emitStatus({ active: true, url: 'about:blank' });
    return this.page;
  }

  async _ensureOverlay(page) {
    try {
      const installed = await page.evaluate(() => Boolean(window.__vjPointer));
      if (!installed) {
        await page.evaluate(OVERLAY_INIT_SCRIPT);
      }
    } catch {
      // Page may be mid-navigation.
    }
  }

  async _smoothMove(page, targetX, targetY, label = '', pressing = false, dragStart = null) {
    await this._ensureOverlay(page);
    const startX = this.cursor.x;
    const startY = this.cursor.y;
    const dist = Math.hypot(targetX - startX, targetY - startY);
    const steps = Math.max(12, Math.min(28, Math.round(dist / 24)));

    for (let i = 1; i <= steps; i += 1) {
      const t = i / steps;
      const eased = t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
      const cx = startX + (targetX - startX) * eased;
      const cy = startY + (targetY - startY) * eased;

      await page.mouse.move(cx, cy);
      await page.evaluate(
        ({ x, y, lbl, press, dStart }) => {
          window.__vjPointer?.setPos(x, y, lbl, press);
          if (dStart) {
            window.__vjPointer?.setDragLine(dStart.x, dStart.y, x, y, true);
          }
        },
        { x: cx, y: cy, lbl: label, press: pressing, dStart: dragStart }
      );
      await page.waitForTimeout(16);
    }

    this.cursor = { x: targetX, y: targetY };
  }

  async _resolveTarget(page, selector, x, y) {
    if (selector && String(selector).trim()) {
      const locator = page.locator(String(selector).trim()).first();
      await locator.waitFor({ state: 'visible', timeout: 8000 });
      await locator.scrollIntoViewIfNeeded();
      const box = await locator.boundingBox();
      if (!box) {
        throw new Error(`Could not locate bounding box for selector: ${selector}`);
      }
      return {
        x: box.x + box.width / 2,
        y: box.y + box.height / 2,
        rect: box,
      };
    }
    if (typeof x === 'number' && typeof y === 'number') {
      return { x, y, rect: null };
    }
    throw new Error('Provide either a selector or numeric (x, y) coordinates.');
  }

  async _summarizePage(page, maxText = 700) {
    await page.waitForLoadState('domcontentloaded').catch(() => {});
    const info = await page.evaluate((limitText) => {
      const title = document.title || '';
      const text = (document.body?.innerText || '').replace(/\s+/g, ' ').trim().slice(0, limitText);
      const els = [];
      const nodes = document.querySelectorAll(
        'a, button, input, textarea, select, [role="button"], [draggable="true"]'
      );
      for (const el of nodes) {
        if (els.length >= 16) break;
        const rect = el.getBoundingClientRect();
        if (rect.width < 4 || rect.height < 4) continue;
        if (rect.bottom < 0 || rect.top > window.innerHeight) continue;
        const tag = el.tagName.toLowerCase();
        const label = (
          el.innerText ||
          el.getAttribute('aria-label') ||
          el.getAttribute('placeholder') ||
          el.getAttribute('name') ||
          el.getAttribute('href') ||
          ''
        )
          .replace(/\s+/g, ' ')
          .trim()
          .slice(0, 42);
        if (!label && !['input', 'textarea', 'select'].includes(tag)) continue;
        let selector = tag;
        if (el.id) selector = `#${CSS.escape(el.id)}`;
        else if (el.getAttribute('name')) selector += `[name="${el.getAttribute('name')}"]`;
        const entry = {
          tag,
          label,
          selector,
          x: Math.round(rect.x + rect.width / 2),
          y: Math.round(rect.y + rect.height / 2),
        };
        if (el.draggable) entry.draggable = true;
        els.push(entry);
      }
      return { url: location.href, title, text, elements: els };
    }, maxText);
    return JSON.stringify(info);
  }

  async execute(name, rawArgs) {
    const args = rawArgs && typeof rawArgs === 'object' ? rawArgs : {};

    if (name === 'browser_close') {
      await this.close();
      return 'Closed the automated browser session.';
    }

    if (name === 'browser_open') {
      const rawUrl = String(args.url || '').trim();
      let parsed;
      try {
        parsed = new URL(rawUrl);
      } catch {
        throw new Error('Only normal http/https URLs can be opened.');
      }
      if (!['http:', 'https:'].includes(parsed.protocol) || !parsed.hostname) {
        throw new Error('Only normal http/https URLs can be opened.');
      }
      const page = await this._ensurePage();
      await page.goto(rawUrl, { waitUntil: 'domcontentloaded', timeout: 30000 });
      await this._ensureOverlay(page);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.setPos(x, y, 'Page ready');
        setTimeout(() => window.__vjPointer?.setPos(x, y, ''), 900);
      }, this.cursor);
      this._emitStatus({ active: true, url: page.url() });
      return await this._summarizePage(page);
    }

    if (!this.isActive()) {
      throw new Error('Automated browser is not open. Call browser_open first.');
    }
    const page = this.page;
    await this._ensureOverlay(page);

    if (name === 'browser_read') {
      return await this._summarizePage(page);
    }

    if (name === 'browser_move') {
      const target = await this._resolveTarget(page, args.selector, args.x, args.y);
      await page.evaluate((r) => window.__vjPointer?.highlightRect(r), target.rect);
      await this._smoothMove(page, target.x, target.y, 'Moving');
      await page.waitForTimeout(180);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.highlightRect(null);
        window.__vjPointer?.setPos(x, y, '');
      }, target);
      return `Moved mouse pointer to (${Math.round(target.x)}, ${Math.round(target.y)}).`;
    }

    if (name === 'browser_click') {
      const button = ['left', 'right', 'middle'].includes(args.button) ? args.button : 'left';
      const dbl = Boolean(args.double_click);
      const label = dbl ? 'Double Click' : button === 'right' ? 'Right Click' : 'Click';
      const target = await this._resolveTarget(page, args.selector, args.x, args.y);

      await page.evaluate((r) => window.__vjPointer?.highlightRect(r), target.rect);
      await this._smoothMove(page, target.x, target.y, label);
      await page.evaluate(({ x, y, lbl }) => {
        window.__vjPointer?.setPos(x, y, lbl, true);
        window.__vjPointer?.ripple(x, y);
      }, { x: target.x, y: target.y, lbl: label });

      if (dbl) {
        await page.mouse.dblclick(target.x, target.y, { button });
      } else {
        await page.mouse.click(target.x, target.y, { button });
      }
      await page.waitForTimeout(260);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.highlightRect(null);
        window.__vjPointer?.setPos(x, y, '', false);
      }, target);
      this._emitStatus({ active: true, url: page.url() });
      return await this._summarizePage(page);
    }

    if (name === 'browser_drag') {
      const start = await this._resolveTarget(page, args.source_selector, args.start_x, args.start_y);
      const end = await this._resolveTarget(page, args.target_selector, args.end_x, args.end_y);

      await page.evaluate((r) => window.__vjPointer?.highlightRect(r), start.rect);
      await this._smoothMove(page, start.x, start.y, 'Grabbing');
      await page.mouse.down();
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.setPos(x, y, 'Dragging', true);
        window.__vjPointer?.ripple(x, y);
      }, start);

      await page.evaluate((r) => window.__vjPointer?.highlightRect(r), end.rect);
      await this._smoothMove(page, end.x, end.y, 'Dragging', true, start);
      await page.mouse.up();

      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.setDragLine(0, 0, 0, 0, false);
        window.__vjPointer?.ripple(x, y);
        window.__vjPointer?.setPos(x, y, 'Dropped', false);
      }, end);
      await page.waitForTimeout(280);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.highlightRect(null);
        window.__vjPointer?.setPos(x, y, '', false);
      }, end);
      this._emitStatus({ active: true, url: page.url() });
      return await this._summarizePage(page);
    }

    if (name === 'browser_type') {
      const target = await this._resolveTarget(page, args.selector, null, null);
      await page.evaluate((r) => window.__vjPointer?.highlightRect(r), target.rect);
      await this._smoothMove(page, target.x, target.y, 'Typing');
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.setPos(x, y, 'Typing', true);
        window.__vjPointer?.ripple(x, y);
      }, target);
      await page.mouse.click(target.x, target.y);

      if (args.clear !== false) {
        await page.keyboard.press('Control+A');
        await page.keyboard.press('Backspace');
      }
      await page.keyboard.type(String(args.text || ''), { delay: 22 });
      if (args.submit) {
        await page.keyboard.press('Enter');
      }
      await page.waitForTimeout(220);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.highlightRect(null);
        window.__vjPointer?.setPos(x, y, '', false);
      }, target);
      this._emitStatus({ active: true, url: page.url() });
      return await this._summarizePage(page);
    }

    if (name === 'browser_scroll') {
      const dir = String(args.direction || 'down').toLowerCase();
      const amount = Number(args.amount) || 500;
      if (args.selector) {
        const target = await this._resolveTarget(page, args.selector, null, null);
        await this._smoothMove(page, target.x, target.y, 'Scrolling');
      } else {
        await this._smoothMove(page, this.cursor.x, this.cursor.y, 'Scrolling');
      }
      const dx = dir === 'left' ? -amount : dir === 'right' ? amount : 0;
      const dy = dir === 'up' ? -amount : dir === 'down' ? amount : 0;
      await page.mouse.wheel(dx, dy);
      await page.waitForTimeout(280);
      await page.evaluate(({ x, y }) => {
        window.__vjPointer?.setPos(x, y, '', false);
      }, this.cursor);
      return await this._summarizePage(page);
    }

    throw new Error(`Unsupported browser tool: ${name}`);
  }

  async close() {
    try {
      if (this.browser) {
        await this.browser.close();
      }
    } catch {
      // Ignore already closed.
    } finally {
      this.browser = null;
      this.context = null;
      this.page = null;
      this._emitStatus({ active: false, url: '' });
    }
  }
}

module.exports = {
  BROWSER_TOOLS,
  BrowserController,
};
