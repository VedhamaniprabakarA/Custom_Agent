'use strict';

const AUTO_SAFE_TOOLS = new Set([
  'list_apps',
  'open_app',
  'maps_directions',
  'open_url',
  'read_screen',
  'swipe',
  'wait_seconds',
]);

const state = {
  constants: null,
  models: [],
  externalModels: [],
  messages: [],
  activeModel: null,
  busy: false,
};

const el = {
  deviceStatus: document.getElementById('device-status'),
  refreshDeviceBtn: document.getElementById('refresh-device-btn'),
  inspectBtn: document.getElementById('inspect-btn'),
  modelsBtn: document.getElementById('models-btn'),
  modelSelect: document.getElementById('model-select'),
  autoStepToggle: document.getElementById('auto-step-toggle'),
  newChatBtn: document.getElementById('new-chat-btn'),
  transcript: document.getElementById('transcript'),
  promptInput: document.getElementById('prompt-input'),
  statusText: document.getElementById('status-text'),
  sendBtn: document.getElementById('send-btn'),

  modelsModal: document.getElementById('models-modal'),
  closeModelsX: document.getElementById('close-models-x'),
  savedModelsList: document.getElementById('saved-models-list'),
  addModelForm: document.getElementById('add-model-form'),
  mLabel: document.getElementById('m-label'),
  mProvider: document.getElementById('m-provider'),
  mId: document.getElementById('m-id'),
  mEndpoint: document.getElementById('m-endpoint'),
  mKey: document.getElementById('m-key'),
  mError: document.getElementById('m-error'),

  inspectModal: document.getElementById('inspect-modal'),
  closeInspectX: document.getElementById('close-inspect-x'),
  tabScreenBtn: document.getElementById('tab-screen-btn'),
  tabAppsBtn: document.getElementById('tab-apps-btn'),
  inspectOutput: document.getElementById('inspect-output'),
};

async function api(path, options = {}) {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json', ...(options.headers || {}) },
    ...options,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
  return data;
}

function setStatus(text) {
  el.statusText.textContent = text;
}

function setBusy(busy) {
  state.busy = busy;
  el.sendBtn.disabled = busy;
  el.promptInput.disabled = busy;
  el.modelSelect.disabled = busy;
}

function currentModel() {
  return state.models[el.modelSelect.selectedIndex] || null;
}

function addBubble(role, text) {
  if (!text) return;
  const box = document.createElement('div');
  box.className = `bubble ${role === 'user' ? 'bubble-user' : ''}`;
  const who = document.createElement('div');
  who.className = 'bubble-role';
  who.textContent = role === 'user' ? 'YOU' : 'JARVIS MOBILE';
  const body = document.createElement('pre');
  body.className = 'bubble-body';
  body.textContent = text;
  box.append(who, body);
  el.transcript.appendChild(box);
  el.transcript.scrollTop = el.transcript.scrollHeight;
}

async function runToolWithCard(call, autoRun) {
  const card = document.createElement('div');
  card.className = 'action-card';

  const head = document.createElement('div');
  head.className = 'action-head';
  const title = document.createElement('div');
  title.className = 'action-title';
  title.textContent = `Android Action: ${call.name}`;
  const badge = document.createElement('span');
  badge.className = 'action-badge';
  badge.textContent = autoRun ? 'AUTO' : 'APPROVAL';
  head.append(title, badge);

  const argsPre = document.createElement('pre');
  argsPre.className = 'action-args';
  argsPre.textContent = JSON.stringify(call.arguments || {}, null, 2);

  card.append(head, argsPre);
  el.transcript.appendChild(card);
  el.transcript.scrollTop = el.transcript.scrollHeight;

  const execAndRender = async () => {
    setStatus(`Running ${call.name}…`);
    let resultText;
    try {
      const res = await api('/api/action', {
        method: 'POST',
        body: JSON.stringify({ name: call.name, args: call.arguments || {} }),
      });
      resultText = res.result;
    } catch (err) {
      resultText = `Action failed: ${err.message}`;
    }
    const resPre = document.createElement('pre');
    resPre.className = 'action-result';
    resPre.textContent = resultText;
    card.appendChild(resPre);
    el.transcript.scrollTop = el.transcript.scrollHeight;
    return resultText;
  };

  if (autoRun) {
    return await execAndRender();
  }

  return await new Promise((resolve) => {
    const btns = document.createElement('div');
    btns.className = 'action-btns';
    const approveBtn = document.createElement('button');
    approveBtn.className = 'btn-primary';
    approveBtn.textContent = 'Approve & run';
    const declineBtn = document.createElement('button');
    declineBtn.className = 'btn-ghost-sm';
    declineBtn.textContent = 'Decline';
    btns.append(approveBtn, declineBtn);
    card.appendChild(btns);

    approveBtn.addEventListener('click', async () => {
      approveBtn.disabled = true;
      declineBtn.disabled = true;
      resolve(await execAndRender());
    });
    declineBtn.addEventListener('click', () => {
      approveBtn.disabled = true;
      declineBtn.disabled = true;
      const resPre = document.createElement('pre');
      resPre.className = 'action-result';
      resPre.textContent = 'Action declined by the user.';
      card.appendChild(resPre);
      resolve('Action declined by the user.');
    });
  });
}

async function runAgentTurn(model, step = 0) {
  if (step > 12) {
    addBubble('assistant', 'Stopped after 12 automation steps to avoid an infinite loop.');
    return;
  }
  setStatus(`Thinking (${model.label})…`);
  const res = await api('/api/chat', {
    method: 'POST',
    body: JSON.stringify({ model, messages: state.messages }),
  });

  state.messages.push(res.assistantMessage);
  if (res.text) addBubble('assistant', res.text);

  const calls = res.calls || [];
  if (calls.length === 0) return;

  const autoEnabled = el.autoStepToggle.checked;
  for (const call of calls) {
    const autoRun = autoEnabled && AUTO_SAFE_TOOLS.has(call.name);
    const result = await runToolWithCard(call, autoRun);
    const msgRes = await api('/api/tool-result', {
      method: 'POST',
      body: JSON.stringify({ model, call, result }),
    });
    state.messages.push(msgRes.message);
  }

  await runAgentTurn(model, step + 1);
}

async function sendPrompt(overrideText = null) {
  if (state.busy) return;
  const text = (overrideText !== null ? overrideText : el.promptInput.value).trim();
  if (!text) return;
  const model = currentModel();
  if (!model) {
    alert('Select or add an AI model in Models first.');
    return;
  }

  if (overrideText === null) el.promptInput.value = '';
  addBubble('user', text);
  state.messages.push({ role: 'user', content: text });
  setBusy(true);
  try {
    await runAgentTurn(model);
    setStatus('Ready');
  } catch (err) {
    addBubble('assistant', `Error: ${err.message}`);
    setStatus('Error');
  } finally {
    setBusy(false);
  }
}

async function refreshDevice() {
  try {
    const info = await api('/api/device');
    el.deviceStatus.textContent = info.status;
    el.deviceStatus.style.color = info.connected ? '#00A3FE' : '#FC1D95';
  } catch (err) {
    el.deviceStatus.textContent = err.message;
    el.deviceStatus.style.color = '#FC1D95';
  }
}

async function refreshModels() {
  const prevId = currentModel()?.id;
  const data = await api('/api/models');
  state.models = data.models || [];
  state.externalModels = data.externalModels || [];

  el.modelSelect.innerHTML = '';
  if (state.models.length === 0) {
    const opt = document.createElement('option');
    opt.textContent = 'No models — click Models to add API key';
    el.modelSelect.appendChild(opt);
  } else {
    for (const m of state.models) {
      const opt = document.createElement('option');
      opt.value = m.id;
      opt.textContent = m.label;
      el.modelSelect.appendChild(opt);
    }
    const idx = state.models.findIndex((m) => m.id === prevId);
    if (idx >= 0) el.modelSelect.selectedIndex = idx;
  }

  el.savedModelsList.innerHTML = '';
  for (const m of state.externalModels) {
    const row = document.createElement('div');
    row.className = 'saved-row';
    row.innerHTML = `<span><strong>${m.label}</strong> · ${m.model}</span>`;
    const del = document.createElement('button');
    del.className = 'btn-ghost-sm';
    del.type = 'button';
    del.textContent = 'Remove';
    del.addEventListener('click', async () => {
      await api(`/api/models/${encodeURIComponent(m.id)}`, { method: 'DELETE' });
      await refreshModels();
    });
    row.appendChild(del);
    el.savedModelsList.appendChild(row);
  }
}

async function loadInspector(tab) {
  el.tabScreenBtn.classList.toggle('active', tab === 'screen');
  el.tabAppsBtn.classList.toggle('active', tab === 'apps');
  el.inspectOutput.textContent = 'Loading from Android device…';
  try {
    if (tab === 'screen') {
      const data = await api('/api/screen');
      el.inspectOutput.textContent = data.summary || 'Empty screen.';
    } else {
      const data = await api('/api/apps');
      el.inspectOutput.textContent = (data.apps || []).join('\n') || 'No apps returned.';
    }
  } catch (err) {
    el.inspectOutput.textContent = `Error: ${err.message}`;
  }
}

async function init() {
  state.constants = await api('/api/constants');
  for (const [id, label] of Object.entries(state.constants.providerLabels)) {
    const opt = document.createElement('option');
    opt.value = id;
    opt.textContent = label;
    el.mProvider.appendChild(opt);
  }
  el.mEndpoint.value = state.constants.providerDefaults[el.mProvider.value] || '';
  el.mProvider.addEventListener('change', () => {
    el.mEndpoint.value = state.constants.providerDefaults[el.mProvider.value] || '';
  });

  el.sendBtn.addEventListener('click', () => sendPrompt());
  el.promptInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      sendPrompt();
    }
  });

  el.newChatBtn.addEventListener('click', () => {
    if (state.busy) return;
    state.messages = [];
    el.transcript.innerHTML = '';
    addBubble('assistant', 'New mobile automation session started.');
  });

  document.querySelectorAll('.chip').forEach((btn) => {
    btn.addEventListener('click', () => sendPrompt(btn.dataset.prompt));
  });

  el.refreshDeviceBtn.addEventListener('click', async () => {
    await refreshDevice();
    await refreshModels();
  });

  el.modelsBtn.addEventListener('click', () => el.modelsModal.classList.remove('hidden'));
  el.closeModelsX.addEventListener('click', () => el.modelsModal.classList.add('hidden'));

  el.addModelForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    el.mError.classList.add('hidden');
    try {
      await api('/api/models', {
        method: 'POST',
        body: JSON.stringify({
          label: el.mLabel.value.trim(),
          provider: el.mProvider.value,
          model: el.mId.value.trim(),
          endpoint: el.mEndpoint.value.trim(),
          apiKey: el.mKey.value.trim(),
        }),
      });
      el.addModelForm.reset();
      el.mEndpoint.value = state.constants.providerDefaults[el.mProvider.value] || '';
      await refreshModels();
    } catch (err) {
      el.mError.textContent = err.message;
      el.mError.classList.remove('hidden');
    }
  });

  el.inspectBtn.addEventListener('click', () => {
    el.inspectModal.classList.remove('hidden');
    loadInspector('screen');
  });
  el.closeInspectX.addEventListener('click', () => el.inspectModal.classList.add('hidden'));
  el.tabScreenBtn.addEventListener('click', () => loadInspector('screen'));
  el.tabAppsBtn.addEventListener('click', () => loadInspector('apps'));

  await Promise.all([refreshDevice(), refreshModels()]);
  addBubble(
    'assistant',
    'Ready! Connect your Android phone with USB Debugging enabled, select a model, and ask me to automate Maps directions, read your latest Gmail, or control any installed app.'
  );
}

init();
