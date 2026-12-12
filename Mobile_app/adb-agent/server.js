'use strict';

const crypto = require('node:crypto');
const fs = require('node:fs');
const http = require('node:http');
const os = require('node:os');
const path = require('node:path');

const { AdbController } = require('./adbController');
const providers = require('./providers');

const PORT = Number(process.env.PORT) || 3900;
const PUBLIC_DIR = path.join(__dirname, 'public');
const DATA_DIR = path.join(__dirname, 'data');
const SETTINGS_PATH = path.join(DATA_DIR, 'settings.json');

const adb = new AdbController();

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.png': 'image/png',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
};

function loadSettings() {
  try {
    if (!fs.existsSync(SETTINGS_PATH)) return { externalModels: [], keys: {} };
    const parsed = JSON.parse(fs.readFileSync(SETTINGS_PATH, 'utf8'));
    return {
      externalModels: Array.isArray(parsed.externalModels) ? parsed.externalModels : [],
      keys: parsed.keys && typeof parsed.keys === 'object' ? parsed.keys : {},
    };
  } catch {
    return { externalModels: [], keys: {} };
  }
}

function saveSettings(settings) {
  fs.mkdirSync(DATA_DIR, { recursive: true });
  fs.writeFileSync(SETTINGS_PATH, JSON.stringify(settings, null, 2), 'utf8');
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let raw = '';
    req.on('data', (chunk) => {
      raw += chunk;
      if (raw.length > 2 * 1024 * 1024) {
        reject(new Error('Request body too large'));
        req.destroy();
      }
    });
    req.on('end', () => {
      try {
        resolve(raw ? JSON.parse(raw) : {});
      } catch {
        reject(new Error('Invalid JSON payload'));
      }
    });
    req.on('error', reject);
  });
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data);
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function serveStatic(reqPath, res) {
  const safePath = reqPath === '/' ? '/index.html' : reqPath;
  const resolved = path.resolve(PUBLIC_DIR, `.${safePath}`);
  if (!resolved.startsWith(PUBLIC_DIR)) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }
  if (!fs.existsSync(resolved) || fs.statSync(resolved).isDirectory()) {
    res.writeHead(404);
    res.end('Not found');
    return;
  }
  const ext = path.extname(resolved).toLowerCase();
  res.writeHead(200, { 'Content-Type': MIME_TYPES[ext] || 'application/octet-stream' });
  fs.createReadStream(resolved).pipe(res);
}

async function handleApi(req, res, urlObj) {
  const pathname = urlObj.pathname;

  if (req.method === 'GET' && pathname === '/api/constants') {
    return sendJson(res, 200, {
      providerDefaults: providers.PROVIDER_DEFAULTS,
      providerLabels: providers.PROVIDER_LABELS,
      allowedTools: Array.from(providers.ALLOWED_TOOLS),
    });
  }

  if (req.method === 'GET' && pathname === '/api/device') {
    const info = await adb.getDeviceInfo();
    return sendJson(res, 200, info);
  }

  if (req.method === 'GET' && pathname === '/api/apps') {
    const thirdPartyOnly = urlObj.searchParams.get('thirdParty') === '1';
    const filter = urlObj.searchParams.get('filter') || '';
    const apps = await adb.listInstalledApps({ thirdPartyOnly, filter });
    return sendJson(res, 200, { apps });
  }

  if (req.method === 'GET' && pathname === '/api/screen') {
    const screen = await adb.readScreen();
    return sendJson(res, 200, screen);
  }

  if (req.method === 'GET' && pathname === '/api/models') {
    const models = [];
    let ollamaReady = false;
    let localStatus = '';
    try {
      const local = await providers.listOllamaModels();
      models.push(...local);
      ollamaReady = true;
      localStatus = `Ollama ready (${local.length} model${local.length === 1 ? '' : 's'})`;
    } catch (err) {
      localStatus = `Ollama offline (${err.message})`;
    }
    const settings = loadSettings();
    const externalModels = settings.externalModels.map((m) => ({
      ...m,
      hasKey: Boolean(settings.keys[m.credentialId]),
    }));
    models.push(...externalModels);
    return sendJson(res, 200, { models, externalModels, ollamaReady, localStatus });
  }

  if (req.method === 'POST' && pathname === '/api/models') {
    const body = await readJsonBody(req);
    const settings = loadSettings();
    const label = String(body.label || '').trim();
    const provider = String(body.provider || 'openai').trim();
    const model = String(body.model || '').trim();
    const endpoint = String(body.endpoint || '').trim().replace(/\/+$/, '');
    const apiKey = String(body.apiKey || '').trim();

    if (!label || !model || !endpoint) {
      return sendJson(res, 400, { error: 'Display name, Model ID, and API base URL are required.' });
    }
    if (!apiKey) {
      return sendJson(res, 400, { error: 'API key is required.' });
    }

    const credentialId = `api:${crypto.randomUUID()}`;
    settings.keys[credentialId] = apiKey;
    settings.externalModels.push({
      id: `external:${crypto.randomUUID()}`,
      label,
      provider,
      model,
      endpoint,
      credentialId,
    });
    saveSettings(settings);
    return sendJson(res, 200, { ok: true });
  }

  if (req.method === 'DELETE' && pathname.startsWith('/api/models/')) {
    const id = decodeURIComponent(pathname.slice('/api/models/'.length));
    const settings = loadSettings();
    const idx = settings.externalModels.findIndex((m) => m.id === id);
    if (idx >= 0) {
      const [removed] = settings.externalModels.splice(idx, 1);
      if (removed?.credentialId) delete settings.keys[removed.credentialId];
      saveSettings(settings);
    }
    return sendJson(res, 200, { ok: true });
  }

  if (req.method === 'POST' && pathname === '/api/chat') {
    const body = await readJsonBody(req);
    const { model, messages } = body;
    if (!model || !Array.isArray(messages)) {
      return sendJson(res, 400, { error: 'model and messages are required.' });
    }
    const settings = loadSettings();
    const apiKey = model.credentialId ? settings.keys[model.credentialId] : null;
    const result = await providers.complete(model, messages, apiKey);
    return sendJson(res, 200, result);
  }

  if (req.method === 'POST' && pathname === '/api/tool-result') {
    const body = await readJsonBody(req);
    const msg = providers.toolResultMessage(body.model, body.call, body.result);
    return sendJson(res, 200, { message: msg });
  }

  if (req.method === 'POST' && pathname === '/api/action') {
    const body = await readJsonBody(req);
    const name = String(body.name || '');
    if (!providers.ALLOWED_TOOLS.has(name)) {
      return sendJson(res, 400, { error: `Unsupported tool "${name}".` });
    }
    const result = await adb.executeTool(name, body.args || {});
    return sendJson(res, 200, { result });
  }

  return sendJson(res, 404, { error: 'API route not found' });
}

const server = http.createServer(async (req, res) => {
  try {
    const urlObj = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
    if (urlObj.pathname.startsWith('/api/')) {
      await handleApi(req, res, urlObj);
      return;
    }
    serveStatic(urlObj.pathname, res);
  } catch (error) {
    sendJson(res, 500, { error: error.message || String(error) });
  }
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Jarvis Mobile ADB Agent running at:`);
  console.log(`  Local:   http://localhost:${PORT}`);
  const nets = os.networkInterfaces();
  for (const list of Object.values(nets)) {
    for (const iface of list || []) {
      if (iface.family === 'IPv4' && !iface.internal) {
        console.log(`  Network: http://${iface.address}:${PORT}`);
      }
    }
  }
});
