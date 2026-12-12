'use strict';

const crypto = require('node:crypto');
const path = require('node:path');
const { app, BrowserWindow, ipcMain } = require('electron');

const actions = require('./actions');
const { BROWSER_TOOLS, BrowserController } = require('./browser');
const providers = require('./providers');
const storage = require('./storage');

let mainWindow = null;
const browserController = new BrowserController();

browserController.onStatusChange = (status) => {
  if (mainWindow && !mainWindow.isDestroyed()) {
    mainWindow.webContents.send('browser:status', status);
  }
};

function createWindow() {
  mainWindow = new BrowserWindow({
    width: 1280,
    height: 840,
    minWidth: 960,
    minHeight: 640,
    title: 'VJ-AI Agent',
    icon: path.join(__dirname, '..', '..', 'logo', 'logo.png'),
    backgroundColor: '#000000',
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: false,
    },
  });

  mainWindow.loadFile(path.join(__dirname, '..', 'renderer', 'index.html'));
}

ipcMain.handle('app:getConstants', () => ({
  providerDefaults: providers.PROVIDER_DEFAULTS,
  providerLabels: providers.PROVIDER_LABELS,
  allowedTools: Array.from(providers.ALLOWED_TOOLS),
  windowsTools: Array.from(actions.WINDOWS_ACTIONS),
  browserTools: Array.from(BROWSER_TOOLS),
}));

ipcMain.handle('models:refresh', async () => {
  const models = [];
  let localStatus = '';
  let ollamaReady = false;
  try {
    const localModels = await providers.listOllamaModels();
    models.push(...localModels);
    localStatus = 'Ollama ready · local models available';
    ollamaReady = true;
  } catch (error) {
    localStatus = error.message;
  }

  const settings = storage.loadSettings();
  const warnings = [];
  for (const item of settings.external_models || []) {
    if (!item || !item.id || !item.model || !item.endpoint) {
      warnings.push('Skipped an invalid saved model configuration.');
      continue;
    }
    models.push({
      id: item.id,
      label: item.label || item.model,
      provider: item.provider || 'openai',
      model: item.model,
      endpoint: item.endpoint,
      credential_id: item.credential_id || null,
    });
  }

  return { models, localStatus, ollamaReady, warnings };
});

ipcMain.handle('models:listExternal', () => {
  const settings = storage.loadSettings();
  return settings.external_models || [];
});

ipcMain.handle('models:saveExternal', (_event, payload) => {
  const { index, item, apiKey } = payload || {};
  const settings = storage.loadSettings();
  const list = Array.isArray(settings.external_models) ? settings.external_models : [];
  const isEdit = typeof index === 'number' && index >= 0 && index < list.length;
  const previous = isEdit ? list[index] : {};

  const record = {
    id: previous.id || item.id || `external:${crypto.randomUUID()}`,
    label: String(item.label || '').trim(),
    provider: String(item.provider || 'openai').trim(),
    model: String(item.model || '').trim(),
    endpoint: String(item.endpoint || '').trim().replace(/\/+$/, ''),
    credential_id: previous.credential_id || item.credential_id || `api:${crypto.randomUUID()}`,
  };

  if (!record.label || !record.model || !record.endpoint) {
    throw new Error('Display name, Model ID, and API base URL are required.');
  }

  const cleanKey = String(apiKey || '').trim();
  if (!isEdit && !cleanKey) {
    throw new Error('Enter an API key before saving a new external model.');
  }
  if (cleanKey) {
    storage.setApiKey(record.credential_id, cleanKey);
  }

  if (isEdit) {
    list[index] = record;
  } else {
    list.push(record);
  }
  settings.external_models = list;
  storage.saveSettings(settings);
  return list;
});

ipcMain.handle('models:removeExternal', (_event, index) => {
  const settings = storage.loadSettings();
  const list = Array.isArray(settings.external_models) ? settings.external_models : [];
  if (typeof index !== 'number' || index < 0 || index >= list.length) {
    return list;
  }
  const [removed] = list.splice(index, 1);
  if (removed?.credential_id) {
    storage.deleteApiKey(removed.credential_id);
  }
  settings.external_models = list;
  storage.saveSettings(settings);
  return list;
});

ipcMain.handle('chat:complete', async (_event, { model, messages }) => {
  const apiKey = model?.credential_id ? storage.getApiKey(model.credential_id) : null;
  return await providers.complete(model, messages, apiKey);
});

ipcMain.handle('chat:toolResult', (_event, { model, call, result }) => {
  return providers.toolResultMessage(model, call, result);
});

ipcMain.handle('action:execute', async (_event, { name, args }) => {
  if (!providers.ALLOWED_TOOLS.has(name)) {
    return `Action blocked: unsupported tool '${name}'.`;
  }
  try {
    if (actions.WINDOWS_ACTIONS.has(name)) {
      return await actions.execute(name, args);
    }
    if (BROWSER_TOOLS.has(name)) {
      return await browserController.execute(name, args);
    }
    return `Action blocked: unsupported tool '${name}'.`;
  } catch (error) {
    return `Action failed: ${error.message}`;
  }
});

ipcMain.handle('browser:close', async () => {
  await browserController.close();
  return { active: false, url: '' };
});

app.whenReady().then(() => {
  createWindow();
  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) createWindow();
  });
});

app.on('before-quit', async () => {
  await browserController.close();
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') app.quit();
});
