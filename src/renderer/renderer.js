'use strict';

const state = {
  constants: null,
  models: [],
  messages: [],
  activeModel: null,
  busy: false,
  waitingForActions: false,
  pendingCalls: [],
  pendingResults: [],
  externalModels: [],
  selectedExternalIndex: -1,
  editingIndex: null,
};

const el = {
  modelSelect: document.getElementById('model-select'),
  refreshModelsBtn: document.getElementById('refresh-models-btn'),
  manageModelsBtn: document.getElementById('manage-models-btn'),
  ollamaDot: document.getElementById('ollama-dot'),
  connectionStatus: document.getElementById('connection-status'),
  apiDot: document.getElementById('api-dot'),
  apiStatus: document.getElementById('api-status'),
  browserDot: document.getElementById('browser-dot'),
  browserStatus: document.getElementById('browser-status'),
  closeBrowserBtn: document.getElementById('close-browser-btn'),
  newChatBtn: document.getElementById('new-chat-btn'),
  activeModelChip: document.getElementById('active-model-chip'),
  statusPill: document.getElementById('status-pill'),
  statusText: document.getElementById('status-text'),
  transcript: document.getElementById('transcript'),
  promptInput: document.getElementById('prompt-input'),
  sendBtn: document.getElementById('send-btn'),

  managerModal: document.getElementById('manager-modal'),
  managerCloseX: document.getElementById('manager-close-x'),
  managerCloseBtn: document.getElementById('manager-close-btn'),
  externalModelList: document.getElementById('external-model-list'),
  addApiBtn: document.getElementById('add-api-btn'),
  editApiBtn: document.getElementById('edit-api-btn'),
  removeApiBtn: document.getElementById('remove-api-btn'),

  editModal: document.getElementById('edit-modal'),
  editTitle: document.getElementById('edit-title'),
  editCloseX: document.getElementById('edit-close-x'),
  editCancelBtn: document.getElementById('edit-cancel-btn'),
  editForm: document.getElementById('edit-model-form'),
  fieldName: document.getElementById('field-name'),
  fieldProvider: document.getElementById('field-provider'),
  fieldModel: document.getElementById('field-model'),
  fieldEndpoint: document.getElementById('field-endpoint'),
  fieldKey: document.getElementById('field-key'),
  formError: document.getElementById('form-error'),
};

function setStatus(label, mode = 'ready') {
  el.statusText.textContent = label;
  el.statusPill.className = `status-pill ${mode}`;
}

function setBusy(busy) {
  state.busy = busy;
  el.sendBtn.disabled = busy;
  el.promptInput.disabled = busy;
  el.modelSelect.disabled = busy;
  el.newChatBtn.disabled = busy;
}

function currentModel() {
  const idx = el.modelSelect.selectedIndex;
  if (idx >= 0 && idx < state.models.length) {
    return state.models[idx];
  }
  return null;
}

function updateSelectedModelChip() {
  const m = currentModel();
  el.activeModelChip.textContent = m ? m.label : 'No model selected';
}

function addBubble(role, text) {
  if (!text) return;
  const box = document.createElement('div');
  box.className = `bubble ${role === 'user' ? 'bubble-user' : 'bubble-assistant'}`;

  const who = document.createElement('div');
  who.className = 'bubble-role';
  who.textContent = role === 'user' ? 'YOU' : 'Jarvis-AI';

  const body = document.createElement('pre');
  body.className = 'bubble-body';
  body.textContent = text;

  box.append(who, body);
  el.transcript.appendChild(box);
  el.transcript.scrollTop = el.transcript.scrollHeight;
}

function addActionCard(call) {
  const isBrowser = state.constants.browserTools.includes(call.name);
  const card = document.createElement('div');
  card.className = 'action-card';

  const head = document.createElement('div');
  head.className = 'action-head';

  const title = document.createElement('div');
  title.className = 'action-title';
  title.textContent = `Approval required: ${call.name}`;

  const badge = document.createElement('span');
  badge.className = 'action-badge';
  badge.textContent = isBrowser ? 'BROWSER · MOUSE POINTER' : 'WINDOWS ACTION';

  head.append(title, badge);

  const argsPre = document.createElement('pre');
  argsPre.className = 'action-args';
  argsPre.textContent = JSON.stringify(call.arguments || {}, null, 2);

  const note = document.createElement('p');
  note.className = 'action-note';
  note.textContent = isBrowser
    ? 'Review the target and parameters carefully before approving. The automated browser will show an animated mouse pointer.'
    : 'Review the target and arguments carefully before approving. Typing and keyboard actions affect the currently focused app.';

  const btns = document.createElement('div');
  btns.className = 'action-buttons';

  const approveBtn = document.createElement('button');
  approveBtn.className = 'btn btn-primary';
  approveBtn.type = 'button';
  approveBtn.textContent = 'Approve & run';

  const declineBtn = document.createElement('button');
  declineBtn.className = 'btn btn-ghost';
  declineBtn.type = 'button';
  declineBtn.textContent = 'Decline';

  btns.append(approveBtn, declineBtn);
  card.append(head, argsPre, note, btns);

  const finish = (resultText) => {
    approveBtn.disabled = true;
    declineBtn.disabled = true;
    approveBtn.textContent = 'Approve & run';

    const resPre = document.createElement('pre');
    resPre.className = 'action-result';
    resPre.textContent = `Result: ${resultText}`;
    card.appendChild(resPre);
    el.transcript.scrollTop = el.transcript.scrollHeight;
    onActionDecided(call, resultText);
  };

  approveBtn.addEventListener('click', async () => {
    approveBtn.disabled = true;
    declineBtn.disabled = true;
    approveBtn.textContent = 'Running…';
    const result = await window.vjApi.executeAction(call.name, call.arguments || {});
    finish(result);
  });

  declineBtn.addEventListener('click', () => {
    finish('Action declined by the user.');
  });

  el.transcript.appendChild(card);
  el.transcript.scrollTop = el.transcript.scrollHeight;
}

async function refreshModels() {
  const prevId = currentModel()?.id || null;
  const res = await window.vjApi.refreshModels();
  state.models = res.models || [];

  for (const warn of res.warnings || []) {
    addBubble('assistant', warn);
  }

  el.modelSelect.innerHTML = '';
  for (const m of state.models) {
    const opt = document.createElement('option');
    opt.value = m.id;
    opt.textContent = m.label;
    el.modelSelect.appendChild(opt);
  }

  if (prevId) {
    const idx = state.models.findIndex((m) => m.id === prevId);
    if (idx >= 0) el.modelSelect.selectedIndex = idx;
  }

  el.ollamaDot.className = `dot ${res.ollamaReady ? 'dot-ok' : 'dot-warn'}`;
  el.connectionStatus.textContent = res.localStatus;

  const apiCount = state.models.filter((m) => m.provider !== 'ollama').length;
  el.apiDot.className = `dot ${apiCount > 0 ? 'dot-ok' : 'dot-idle'}`;
  el.apiStatus.textContent =
    apiCount > 0
      ? `${apiCount} cloud API model${apiCount === 1 ? '' : 's'} configured`
      : 'No cloud API models configured';

  updateSelectedModelChip();
}

async function askModel(overrideModel = null) {
  const selected = overrideModel || state.activeModel || currentModel();
  if (!selected) {
    addBubble('assistant', 'No model is selected.');
    return;
  }
  state.activeModel = selected;
  setStatus(`Thinking · ${selected.label}`, 'thinking');
  setBusy(true);

  try {
    const { text, calls, assistantMessage } = await window.vjApi.completeChat(
      selected,
      state.messages
    );
    state.messages.push(assistantMessage);
    addBubble('assistant', text);

    const allowed = new Set(state.constants.allowedTools);
    const validCalls = [];
    for (const call of calls || []) {
      if (!allowed.has(call.name)) {
        addBubble('assistant', `Blocked unsupported tool call: ${call.name}`);
      } else {
        validCalls.push(call);
      }
    }

    state.pendingCalls = validCalls;
    state.pendingResults = [];

    if (validCalls.length > 0) {
      state.waitingForActions = true;
      setBusy(true);
      setStatus('Waiting for approval', 'waiting');
      for (const call of validCalls) {
        addActionCard(call);
      }
    } else {
      state.waitingForActions = false;
      setBusy(false);
      setStatus('Ready', 'ready');
      if (!text && (!calls || calls.length === 0)) {
        addBubble('assistant', 'The provider returned an empty response. Please try again.');
      }
    }
  } catch (error) {
    setStatus('Model error', 'error');
    addBubble('assistant', `Model error: ${error.message || error}`);
    state.waitingForActions = false;
    setBusy(false);
  }
}

async function onActionDecided(call, result) {
  state.pendingResults.push({ call, result });
  if (state.pendingResults.length !== state.pendingCalls.length) {
    return;
  }

  const model = state.activeModel;
  if (!model) {
    addBubble('assistant', 'Could not continue: the original model is unavailable.');
    state.waitingForActions = false;
    setBusy(false);
    setStatus('Ready', 'ready');
    return;
  }

  for (const item of state.pendingResults) {
    const msg = await window.vjApi.toolResultMessage(model, item.call, item.result);
    state.messages.push(msg);
  }

  state.pendingCalls = [];
  state.pendingResults = [];
  state.waitingForActions = false;
  await askModel(model);
}

async function sendPrompt() {
  if (state.busy || state.waitingForActions) return;
  const text = el.promptInput.value.trim();
  if (!text) return;

  const model = currentModel();
  if (!model) {
    alert('Select a model or add an API model in Model Manager.');
    return;
  }

  el.promptInput.value = '';
  el.promptInput.style.height = 'auto';
  addBubble('user', text);
  state.messages.push({ role: 'user', content: text });
  await askModel(model);
}

function newConversation() {
  if (state.busy || state.waitingForActions) {
    alert('Wait for the current response and approved actions to finish.');
    return;
  }
  state.messages = [];
  state.pendingCalls = [];
  state.pendingResults = [];
  el.transcript.innerHTML = '';
  addBubble('assistant', 'New conversation started. How can I help?');
  setStatus('Ready', 'ready');
}

/* Model Manager Modal */
async function openModelManager() {
  await renderExternalList();
  el.managerModal.classList.remove('hidden');
}

function closeModelManager() {
  el.managerModal.classList.add('hidden');
}

async function renderExternalList() {
  state.externalModels = await window.vjApi.listExternalModels();
  if (state.selectedExternalIndex >= state.externalModels.length) {
    state.selectedExternalIndex = state.externalModels.length - 1;
  }
  if (state.selectedExternalIndex < 0 && state.externalModels.length > 0) {
    state.selectedExternalIndex = 0;
  }

  el.externalModelList.innerHTML = '';
  if (state.externalModels.length === 0) {
    const empty = document.createElement('div');
    empty.className = 'model-list-empty';
    empty.textContent = 'No external API models saved yet. Click "Add API model" to connect OpenAI, Groq, Gemini, Claude, or others.';
    el.externalModelList.appendChild(empty);
    el.editApiBtn.disabled = true;
    el.removeApiBtn.disabled = true;
    return;
  }

  el.editApiBtn.disabled = false;
  el.removeApiBtn.disabled = false;

  state.externalModels.forEach((item, index) => {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = `model-list-item ${index === state.selectedExternalIndex ? 'selected' : ''}`;

    const providerLabel = state.constants.providerLabels[item.provider] || item.provider;
    const title = document.createElement('div');
    title.className = 'model-item-title';
    title.textContent = `${item.label || 'Unnamed'} — ${item.model || ''}`;

    const meta = document.createElement('div');
    meta.className = 'model-item-meta';
    meta.textContent = `[${providerLabel}] · ${item.endpoint || ''}`;

    btn.append(title, meta);
    btn.addEventListener('click', () => {
      state.selectedExternalIndex = index;
      renderExternalList();
    });
    el.externalModelList.appendChild(btn);
  });
}

function openEditModal(index = null) {
  state.editingIndex = index;
  const existing = index !== null ? state.externalModels[index] : null;
  el.editTitle.textContent = existing ? 'Edit API model' : 'Add API model';
  el.formError.classList.add('hidden');

  const providerId = existing?.provider || 'openai';
  el.fieldName.value = existing?.label || '';
  el.fieldProvider.value = state.constants.providerDefaults[providerId] ? providerId : 'openai';
  el.fieldModel.value = existing?.model || '';
  el.fieldEndpoint.value =
    existing?.endpoint ||
    state.constants.providerDefaults[providerId] ||
    state.constants.providerDefaults.openai;
  el.fieldKey.value = '';

  el.editModal.classList.remove('hidden');
  el.fieldName.focus();
}

function closeEditModal() {
  el.editModal.classList.add('hidden');
}

function onProviderChanged() {
  const providerId = el.fieldProvider.value;
  const knownDefaults = new Set(
    Object.values(state.constants.providerDefaults).map((u) => u.replace(/\/+$/, ''))
  );
  const current = el.fieldEndpoint.value.trim().replace(/\/+$/, '');
  if (!current || knownDefaults.has(current)) {
    el.fieldEndpoint.value =
      state.constants.providerDefaults[providerId] || state.constants.providerDefaults.custom;
  }
}

async function handleSaveModel(event) {
  event.preventDefault();
  el.formError.classList.add('hidden');
  try {
    await window.vjApi.saveExternalModel({
      index: state.editingIndex,
      item: {
        label: el.fieldName.value.trim(),
        provider: el.fieldProvider.value,
        model: el.fieldModel.value.trim(),
        endpoint: el.fieldEndpoint.value.trim(),
      },
      apiKey: el.fieldKey.value.trim(),
    });
    closeEditModal();
    await renderExternalList();
    await refreshModels();
  } catch (error) {
    el.formError.textContent = error.message || String(error);
    el.formError.classList.remove('hidden');
  }
}

async function handleRemoveModel() {
  const idx = state.selectedExternalIndex;
  if (idx < 0 || idx >= state.externalModels.length) return;
  const item = state.externalModels[idx];
  if (!confirm(`Remove ${item.label || 'this model'} and its saved API key?`)) {
    return;
  }
  await window.vjApi.removeExternalModel(idx);
  state.selectedExternalIndex = Math.max(0, idx - 1);
  await renderExternalList();
  await refreshModels();
}

async function init() {
  state.constants = await window.vjApi.getConstants();

  for (const [id, label] of Object.entries(state.constants.providerLabels)) {
    const opt = document.createElement('option');
    opt.value = id;
    opt.textContent = label;
    el.fieldProvider.appendChild(opt);
  }

  el.modelSelect.addEventListener('change', updateSelectedModelChip);
  el.refreshModelsBtn.addEventListener('click', refreshModels);
  el.manageModelsBtn.addEventListener('click', openModelManager);
  el.newChatBtn.addEventListener('click', newConversation);
  el.sendBtn.addEventListener('click', sendPrompt);

  el.promptInput.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      sendPrompt();
    }
  });
  el.promptInput.addEventListener('input', () => {
    el.promptInput.style.height = 'auto';
    el.promptInput.style.height = `${Math.min(el.promptInput.scrollHeight, 180)}px`;
  });

  el.closeBrowserBtn.addEventListener('click', async () => {
    await window.vjApi.closeBrowser();
  });

  window.vjApi.onBrowserStatus((status) => {
    if (status?.active) {
      el.browserDot.className = 'dot dot-ok';
      el.browserStatus.textContent = status.url
        ? `Browser: ${status.url}`
        : 'Browser pointer: Active';
      el.closeBrowserBtn.classList.remove('hidden');
    } else {
      el.browserDot.className = 'dot dot-idle';
      el.browserStatus.textContent = 'Browser pointer: Idle';
      el.closeBrowserBtn.classList.add('hidden');
    }
  });

  el.managerCloseX.addEventListener('click', closeModelManager);
  el.managerCloseBtn.addEventListener('click', closeModelManager);
  el.addApiBtn.addEventListener('click', () => openEditModal(null));
  el.editApiBtn.addEventListener('click', () => {
    if (state.selectedExternalIndex >= 0) openEditModal(state.selectedExternalIndex);
  });
  el.removeApiBtn.addEventListener('click', handleRemoveModel);

  el.editCloseX.addEventListener('click', closeEditModal);
  el.editCancelBtn.addEventListener('click', closeEditModal);
  el.fieldProvider.addEventListener('change', onProviderChanged);
  el.editForm.addEventListener('submit', handleSaveModel);

  await refreshModels();
  addBubble(
    'assistant',
    'Ready. Select a local or API model, then ask me to help. I will request approval before running Windows or browser actions.'
  );
  setStatus('Ready', 'ready');
}

init();
