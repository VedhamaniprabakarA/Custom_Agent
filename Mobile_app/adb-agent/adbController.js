'use strict';

const { execFile } = require('node:child_process');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { promisify } = require('node:util');

const execFileAsync = promisify(execFile);

const COMMON_APP_PACKAGES = {
  gmail: 'com.google.android.gm',
  mail: 'com.google.android.gm',
  email: 'com.google.android.gm',
  maps: 'com.google.android.apps.maps',
  'google maps': 'com.google.android.apps.maps',
  navigation: 'com.google.android.apps.maps',
  youtube: 'com.google.android.youtube',
  chrome: 'com.android.chrome',
  browser: 'com.android.chrome',
  whatsapp: 'com.whatsapp',
  telegram: 'org.telegram.messenger',
  instagram: 'com.instagram.android',
  messages: 'com.google.android.apps.messaging',
  sms: 'com.google.android.apps.messaging',
  phone: 'com.google.android.dialer',
  dialer: 'com.google.android.dialer',
  contacts: 'com.google.android.contacts',
  settings: 'com.android.settings',
  camera: 'com.android.camera2',
  photos: 'com.google.android.apps.photos',
  gallery: 'com.google.android.apps.photos',
  calendar: 'com.google.android.calendar',
  clock: 'com.google.android.deskclock',
  alarm: 'com.google.android.deskclock',
  drive: 'com.google.android.apps.docs',
  'google drive': 'com.google.android.apps.docs',
  'play store': 'com.android.vending',
  playstore: 'com.android.vending',
  spotify: 'com.spotify.music',
  calculator: 'com.google.android.calculator',
  notes: 'com.google.android.keep',
  keep: 'com.google.android.keep',
};

const KEY_CODES = {
  HOME: '3',
  BACK: '4',
  CALL: '5',
  ENDCALL: '6',
  VOLUME_UP: '24',
  VOLUME_DOWN: '25',
  POWER: '26',
  CAMERA: '27',
  ENTER: '66',
  DELETE: '67',
  BACKSPACE: '67',
  MENU: '82',
  SEARCH: '84',
  APP_SWITCH: '187',
  RECENTS: '187',
};

const NAV_MODE_MAP = {
  driving: 'd',
  drive: 'd',
  car: 'd',
  walking: 'w',
  walk: 'w',
  bicycling: 'b',
  bike: 'b',
  cycling: 'b',
  two_wheeler: 'l',
  motorcycle: 'l',
};

function findAdbExecutable() {
  if (process.env.ADB_PATH && fs.existsSync(process.env.ADB_PATH)) {
    return process.env.ADB_PATH;
  }

  const localAppData = process.env.LOCALAPPDATA || path.join(os.homedir(), 'AppData', 'Local');
  const candidates = [
    path.join(localAppData, 'Android', 'Sdk', 'platform-tools', 'adb.exe'),
  ];

  const wingetDir = path.join(localAppData, 'Microsoft', 'WinGet', 'Packages');
  if (fs.existsSync(wingetDir)) {
    try {
      for (const entry of fs.readdirSync(wingetDir)) {
        if (entry.startsWith('Google.PlatformTools')) {
          candidates.push(path.join(wingetDir, entry, 'platform-tools', 'adb.exe'));
        }
      }
    } catch {
      // Ignore permission errors scanning WinGet packages.
    }
  }

  for (const candidate of candidates) {
    if (fs.existsSync(candidate)) {
      return candidate;
    }
  }
  return 'adb';
}

function unescapeXml(str) {
  return String(str || '')
    .replace(/&amp;/g, '&')
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#(\d+);/g, (_m, code) => String.fromCharCode(Number(code)))
    .replace(/&#x([0-9a-fA-F]+);/g, (_m, hex) => String.fromCharCode(parseInt(hex, 16)));
}

function parseBounds(boundsStr) {
  const m = /\[(\d+),(\d+)\]\[(\d+),(\d+)\]/.exec(boundsStr || '');
  if (!m) return null;
  const x1 = Number(m[1]);
  const y1 = Number(m[2]);
  const x2 = Number(m[3]);
  const y2 = Number(m[4]);
  return {
    x1,
    y1,
    x2,
    y2,
    cx: Math.round((x1 + x2) / 2),
    cy: Math.round((y1 + y2) / 2),
    width: Math.max(0, x2 - x1),
    height: Math.max(0, y2 - y1),
  };
}

function parseUiHierarchyXml(xml) {
  const nodes = [];
  const nodeRegex = /<node\b([^>]*?)\/?\s*>/g;
  const attrRegex = /([\w:-]+)="([^"]*)"/g;
  let match;
  while ((match = nodeRegex.exec(xml)) !== null) {
    const attrs = {};
    let attrMatch;
    while ((attrMatch = attrRegex.exec(match[1])) !== null) {
      attrs[attrMatch[1]] = unescapeXml(attrMatch[2]);
    }
    const text = (attrs.text || '').trim();
    const desc = (attrs['content-desc'] || '').trim();
    const resId = (attrs['resource-id'] || '').trim();
    const cls = (attrs.class || '').split('.').pop() || '';
    const clickable = attrs.clickable === 'true';
    const editable = attrs.editable === 'true' || cls === 'EditText';
    const scrollable = attrs.scrollable === 'true';
    const bounds = parseBounds(attrs.bounds);

    if (!bounds || (bounds.width === 0 && bounds.height === 0)) continue;
    if (!text && !desc && !clickable && !editable && !scrollable) continue;

    nodes.push({
      index: nodes.length,
      text,
      desc,
      resourceId: resId.includes(':id/') ? resId.split(':id/')[1] : resId,
      className: cls,
      clickable,
      editable,
      scrollable,
      bounds,
    });
  }
  return nodes;
}

function escapeAdbInputText(text) {
  return String(text || '')
    .replace(/\\/g, '\\\\')
    .replace(/ /g, '%s')
    .replace(/(["'`$&|;<>()\\*?\[\]{}!~#])/g, '\\$1');
}

class AdbController {
  constructor() {
    this.adbPath = findAdbExecutable();
    this.lastNodes = [];
    this.lastScreenSize = { width: 1080, height: 2400 };
  }

  async runAdb(args, timeoutMs = 15000) {
    try {
      const { stdout, stderr } = await execFileAsync(this.adbPath, args, {
        timeout: timeoutMs,
        maxBuffer: 8 * 1024 * 1024,
        windowsHide: true,
      });
      return { stdout: String(stdout || ''), stderr: String(stderr || '') };
    } catch (error) {
      const msg = error.stderr || error.message || String(error);
      throw new Error(`ADB error: ${msg.trim()}`);
    }
  }

  async getDeviceInfo() {
    const { stdout } = await this.runAdb(['devices', '-l']);
    const lines = stdout
      .split(/\r?\n/)
      .map((l) => l.trim())
      .filter((l) => l && !l.startsWith('List of devices'));

    const connected = lines.find((l) => /\bdevice\b/.test(l));
    const unauthorized = lines.find((l) => /\bunauthorized\b/.test(l));

    if (!connected) {
      return {
        connected: false,
        status: unauthorized
          ? 'Phone detected but USB debugging prompt is unauthorized. Tap Allow on your phone.'
          : 'No Android device detected. Connect phone via USB with USB Debugging enabled.',
        adbPath: this.adbPath,
      };
    }

    const serial = connected.split(/\s+/)[0];
    let model = 'Android Device';
    let androidVersion = '';
    try {
      const [mRes, vRes, wmRes] = await Promise.all([
        this.runAdb(['shell', 'getprop', 'ro.product.model']),
        this.runAdb(['shell', 'getprop', 'ro.build.version.release']),
        this.runAdb(['shell', 'wm', 'size']),
      ]);
      model = mRes.stdout.trim() || model;
      androidVersion = vRes.stdout.trim();
      const sizeMatch = /(\d+)x(\d+)/.exec(wmRes.stdout);
      if (sizeMatch) {
        this.lastScreenSize = {
          width: Number(sizeMatch[1]),
          height: Number(sizeMatch[2]),
        };
      }
    } catch {
      // Keep defaults if properties fail.
    }

    return {
      connected: true,
      serial,
      model,
      androidVersion,
      screenSize: this.lastScreenSize,
      adbPath: this.adbPath,
      status: `Connected: ${model}${androidVersion ? ` (Android ${androidVersion})` : ''}`,
    };
  }

  async listInstalledApps({ thirdPartyOnly = false, filter = '' } = {}) {
    const args = ['shell', 'pm', 'list', 'packages'];
    if (thirdPartyOnly) args.push('-3');
    const { stdout } = await this.runAdb(args);
    let packages = stdout
      .split(/\r?\n/)
      .map((l) => l.replace(/^package:/, '').trim())
      .filter(Boolean)
      .sort();

    if (filter) {
      const q = filter.toLowerCase();
      packages = packages.filter((pkg) => pkg.toLowerCase().includes(q));
    }
    return packages;
  }

  async resolvePackage(appQuery) {
    const raw = String(appQuery || '').trim();
    if (!raw) throw new Error('App name or package name is required.');

    const lower = raw.toLowerCase();
    if (COMMON_APP_PACKAGES[lower]) {
      return COMMON_APP_PACKAGES[lower];
    }

    if (/^[a-zA-Z0-9_]+(\.[a-zA-Z0-9_]+)+$/.test(raw)) {
      return raw;
    }

    const packages = await this.listInstalledApps();
    const exactLast = packages.find((p) => p.split('.').pop()?.toLowerCase() === lower);
    if (exactLast) return exactLast;

    const partial = packages.find((p) => p.toLowerCase().includes(lower));
    if (partial) return partial;

    throw new Error(`Could not find an installed app matching "${raw}". Try list_apps first.`);
  }

  async openApp({ app }) {
    const pkg = await this.resolvePackage(app);
    try {
      const resolved = await this.runAdb([
        'shell',
        'cmd',
        'package',
        'resolve-activity',
        '--brief',
        pkg,
      ]);
      const lines = resolved.stdout.trim().split(/\r?\n/).filter(Boolean);
      const component = lines[lines.length - 1];
      if (component && component.includes('/')) {
        await this.runAdb(['shell', 'am', 'start', '-n', component]);
        return `Opened ${pkg} (${component}).`;
      }
    } catch {
      // Fallback to monkey launcher below.
    }

    await this.runAdb([
      'shell',
      'monkey',
      '-p',
      pkg,
      '-c',
      'android.intent.category.LAUNCHER',
      '1',
    ]);
    return `Launched ${pkg}.`;
  }

  async mapsDirections({ destination, origin = '', mode = 'driving', start_navigation = false }) {
    const dest = String(destination || '').trim();
    if (!dest) throw new Error('Destination is required for maps_directions.');

    let uri;
    if (start_navigation) {
      const navMode = NAV_MODE_MAP[String(mode || 'driving').toLowerCase()] || 'd';
      uri = `google.navigation:q=${encodeURIComponent(dest)}&mode=${navMode}`;
    } else {
      const travelMode = ['driving', 'walking', 'bicycling', 'transit'].includes(
        String(mode || '').toLowerCase()
      )
        ? String(mode).toLowerCase()
        : 'driving';
      const params = new URLSearchParams({
        api: '1',
        destination: dest,
        travelmode: travelMode,
      });
      if (origin && origin.trim()) {
        params.set('origin', origin.trim());
      }
      uri = `https://www.google.com/maps/dir/?${params.toString()}`;
    }

    try {
      await this.runAdb([
        'shell',
        'am',
        'start',
        '-a',
        'android.intent.action.VIEW',
        '-d',
        uri,
        'com.google.android.apps.maps',
      ]);
    } catch {
      await this.runAdb([
        'shell',
        'am',
        'start',
        '-a',
        'android.intent.action.VIEW',
        '-d',
        uri,
      ]);
    }

    return `Opened Google Maps ${start_navigation ? 'turn-by-turn navigation' : 'directions'} to "${dest}" (${mode}). Use read_screen to verify or tap Start.`;
  }

  async openUrl({ url }) {
    const clean = String(url || '').trim();
    if (!/^https?:\/\//i.test(clean)) {
      throw new Error('Only http:// or https:// URLs are allowed.');
    }
    await this.runAdb([
      'shell',
      'am',
      'start',
      '-a',
      'android.intent.action.VIEW',
      '-d',
      clean,
    ]);
    return `Opened URL: ${clean}`;
  }

  async getForegroundApp() {
    try {
      const { stdout } = await this.runAdb([
        'shell',
        'dumpsys',
        'activity',
        'activities',
      ]);
      const m =
        /topResumedActivity=ActivityRecord\{[^\s]+\s+[^\s]+\s+([^\s\}]+)/.exec(stdout) ||
        /mResumedActivity: ActivityRecord\{[^\s]+\s+[^\s]+\s+([^\s\}]+)/.exec(stdout);
      return m ? m[1] : 'unknown';
    } catch {
      return 'unknown';
    }
  }

  async readScreen() {
    const remotePath = '/sdcard/jarvis_ui.xml';
    await this.runAdb(['shell', 'uiautomator', 'dump', remotePath], 20000);
    const { stdout } = await this.runAdb(['shell', 'cat', remotePath], 20000);
    const xmlStart = stdout.indexOf('<?xml');
    const xml = xmlStart >= 0 ? stdout.slice(xmlStart) : stdout;
    const nodes = parseUiHierarchyXml(xml);
    this.lastNodes = nodes;
    const foreground = await this.getForegroundApp();

    const compact = nodes.slice(0, 120).map((n) => {
      const flags = [
        n.clickable ? 'click' : '',
        n.editable ? 'edit' : '',
        n.scrollable ? 'scroll' : '',
      ]
        .filter(Boolean)
        .join(',');
      const label = [n.text, n.desc].filter(Boolean).join(' | ');
      return `[${n.index}] (${n.bounds.cx},${n.bounds.cy}) ${n.className}${flags ? ` [${flags}]` : ''}${n.resourceId ? ` #${n.resourceId}` : ''}: ${label || '(no text)'}`;
    });

    return {
      foreground,
      totalNodes: nodes.length,
      nodes,
      summary: `Foreground: ${foreground}\nElements (${nodes.length}, showing ${compact.length}):\n${compact.join('\n')}`,
    };
  }

  async tap({ index, x, y }) {
    let targetX = Number(x);
    let targetY = Number(y);
    if (typeof index === 'number' && Number.isInteger(index)) {
      const node = this.lastNodes[index];
      if (!node) {
        throw new Error(`Element index ${index} not found. Run read_screen first.`);
      }
      targetX = node.bounds.cx;
      targetY = node.bounds.cy;
    }
    if (!Number.isFinite(targetX) || !Number.isFinite(targetY)) {
      throw new Error('Provide either element index or valid x, y coordinates.');
    }
    await this.runAdb([
      'shell',
      'input',
      'tap',
      String(Math.round(targetX)),
      String(Math.round(targetY)),
    ]);
    return `Tapped at (${Math.round(targetX)}, ${Math.round(targetY)}).`;
  }

  async typeText({ text, index, submit = false }) {
    if (typeof index === 'number' && Number.isInteger(index)) {
      await this.tap({ index });
      await new Promise((r) => setTimeout(r, 350));
    }
    const clean = String(text || '');
    if (!clean) throw new Error('Text is required.');
    const escaped = escapeAdbInputText(clean);
    await this.runAdb(['shell', 'input', 'text', escaped]);
    if (submit) {
      await this.runAdb(['shell', 'input', 'keyevent', KEY_CODES.ENTER]);
    }
    return `Typed "${clean}"${submit ? ' and pressed Enter' : ''}.`;
  }

  async swipe({ direction = 'up', x1, y1, x2, y2, durationMs = 350 }) {
    const w = this.lastScreenSize.width || 1080;
    const h = this.lastScreenSize.height || 2400;

    let sx = Number(x1);
    let sy = Number(y1);
    let ex = Number(x2);
    let ey = Number(y2);

    if (![sx, sy, ex, ey].every(Number.isFinite)) {
      const dir = String(direction || 'up').toLowerCase();
      if (dir === 'up') {
        sx = Math.round(w * 0.5);
        sy = Math.round(h * 0.75);
        ex = Math.round(w * 0.5);
        ey = Math.round(h * 0.28);
      } else if (dir === 'down') {
        sx = Math.round(w * 0.5);
        sy = Math.round(h * 0.28);
        ex = Math.round(w * 0.5);
        ey = Math.round(h * 0.75);
      } else if (dir === 'left') {
        sx = Math.round(w * 0.85);
        sy = Math.round(h * 0.5);
        ex = Math.round(w * 0.15);
        ey = Math.round(h * 0.5);
      } else {
        sx = Math.round(w * 0.15);
        sy = Math.round(h * 0.5);
        ex = Math.round(w * 0.85);
        ey = Math.round(h * 0.5);
      }
    }

    await this.runAdb([
      'shell',
      'input',
      'swipe',
      String(Math.round(sx)),
      String(Math.round(sy)),
      String(Math.round(ex)),
      String(Math.round(ey)),
      String(Math.round(Number(durationMs) || 350)),
    ]);
    return `Swiped from (${Math.round(sx)}, ${Math.round(sy)}) to (${Math.round(ex)}, ${Math.round(ey)}).`;
  }

  async pressKey({ key }) {
    const k = String(key || '').trim().toUpperCase();
    const code = KEY_CODES[k] || (/^\d+$/.test(k) ? k : null);
    if (!code) {
      throw new Error(`Unsupported key "${key}". Supported: ${Object.keys(KEY_CODES).join(', ')}`);
    }
    await this.runAdb(['shell', 'input', 'keyevent', code]);
    return `Pressed key ${k} (keycode ${code}).`;
  }

  async executeTool(name, args = {}) {
    switch (name) {
      case 'list_apps': {
        const pkgs = await this.listInstalledApps(args);
        return `Installed packages (${pkgs.length}):\n${pkgs.slice(0, 150).join('\n')}`;
      }
      case 'open_app':
        return await this.openApp(args);
      case 'maps_directions':
        return await this.mapsDirections(args);
      case 'open_url':
        return await this.openUrl(args);
      case 'read_screen': {
        const res = await this.readScreen();
        return res.summary;
      }
      case 'tap':
        return await this.tap(args);
      case 'type_text':
        return await this.typeText(args);
      case 'swipe':
        return await this.swipe(args);
      case 'press_key':
        return await this.pressKey(args);
      case 'wait_seconds': {
        const sec = Math.min(Math.max(Number(args.seconds) || 1, 0.2), 10);
        await new Promise((r) => setTimeout(r, sec * 1000));
        return `Waited ${sec}s.`;
      }
      default:
        throw new Error(`Unsupported Android tool "${name}".`);
    }
  }
}

module.exports = {
  AdbController,
  COMMON_APP_PACKAGES,
  parseUiHierarchyXml,
};
