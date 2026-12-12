'use strict';

const SYSTEM_PROMPT = `You are Jarvis Mobile AI Agent, an intelligent Android automation assistant.
You have tools to inspect and control all apps on the user's connected Android device.

How to handle common requests:
1. Maps & Directions (e.g. "open map location to somewhere and start directions"):
   - Call maps_directions(destination=..., mode="driving"|"walking"|"bicycling"|"transit", start_navigation=true|false).
   - Then wait_seconds(2) and read_screen() if needed to confirm routes or tap "Start".
2. Gmail / Email / Messaging (e.g. "open gmail application and read the latest mail"):
   - Call open_app(app="gmail").
   - Call wait_seconds(2) and read_screen() to inspect the inbox list.
   - Tap the latest email row using tap(index=...) and call wait_seconds(1) + read_screen() to read the full email content, then summarize it clearly for the user.
3. Any Other App:
   - Use open_app(app=...) or list_apps(filter=...) to find and launch the app, then read_screen() to see interactive elements, and tap / type_text / swipe / press_key to automate tasks.

Safety:
- Never send emails, submit purchases, delete data, or send messages without explaining and getting user approval first.
- Summarize what you see on screen concisely and accurately.`;

const PROVIDER_DEFAULTS = {
  openai: 'https://api.openai.com/v1',
  groq: 'https://api.groq.com/openai/v1',
  deepseek: 'https://api.deepseek.com',
  openrouter: 'https://openrouter.ai/api/v1',
  mistral: 'https://api.mistral.ai/v1',
  anthropic: 'https://api.anthropic.com/v1',
  gemini: 'https://generativelanguage.googleapis.com/v1beta',
  custom: 'https://your-provider.example/v1',
};

const PROVIDER_LABELS = {
  openai: 'OpenAI',
  groq: 'Groq',
  deepseek: 'DeepSeek',
  openrouter: 'OpenRouter',
  mistral: 'Mistral',
  anthropic: 'Anthropic (Claude)',
  gemini: 'Google (Gemini)',
  custom: 'Custom OpenAI-compatible API',
};

const TOOLS = [
  {
    type: 'function',
    function: {
      name: 'list_apps',
      description: 'List installed Android package names on the connected phone.',
      parameters: {
        type: 'object',
        properties: {
          thirdPartyOnly: { type: 'boolean', description: 'Only list user-installed apps.' },
          filter: { type: 'string', description: 'Optional substring filter (e.g. "mail", "map").' },
        },
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'open_app',
      description: 'Launch any installed Android application by common name (e.g. "gmail", "maps", "whatsapp", "youtube", "settings") or package name.',
      parameters: {
        type: 'object',
        properties: {
          app: { type: 'string', description: 'App name or package identifier.' },
        },
        required: ['app'],
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'maps_directions',
      description: 'Open Google Maps to show directions or start turn-by-turn navigation to a destination.',
      parameters: {
        type: 'object',
        properties: {
          destination: { type: 'string', description: 'Destination address or place name.' },
          origin: { type: 'string', description: 'Optional starting location (blank = current location).' },
          mode: { type: 'string', enum: ['driving', 'walking', 'bicycling', 'transit'] },
          start_navigation: { type: 'boolean', description: 'True to launch turn-by-turn navigation directly.' },
        },
        required: ['destination'],
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'open_url',
      description: 'Open an http or https URL on the Android device.',
      parameters: {
        type: 'object',
        properties: { url: { type: 'string' } },
        required: ['url'],
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'read_screen',
      description: 'Read all visible text, buttons, inputs, and element indexes from the current Android app screen.',
      parameters: { type: 'object', properties: {} },
    },
  },
  {
    type: 'function',
    function: {
      name: 'tap',
      description: 'Tap an element by its [index] from read_screen, or by x/y pixel coordinates.',
      parameters: {
        type: 'object',
        properties: {
          index: { type: 'integer', description: 'Element index from read_screen.' },
          x: { type: 'number' },
          y: { type: 'number' },
        },
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'type_text',
      description: 'Type text into the focused field or an element index from read_screen.',
      parameters: {
        type: 'object',
        properties: {
          text: { type: 'string' },
          index: { type: 'integer', description: 'Optional input element index to tap before typing.' },
          submit: { type: 'boolean', description: 'Press Enter after typing.' },
        },
        required: ['text'],
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'swipe',
      description: 'Swipe or scroll the screen (up, down, left, right, or explicit coordinates).',
      parameters: {
        type: 'object',
        properties: {
          direction: { type: 'string', enum: ['up', 'down', 'left', 'right'] },
          x1: { type: 'number' },
          y1: { type: 'number' },
          x2: { type: 'number' },
          y2: { type: 'number' },
          durationMs: { type: 'integer' },
        },
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'press_key',
      description: 'Press a hardware/navigation key: HOME, BACK, RECENTS, ENTER, DELETE.',
      parameters: {
        type: 'object',
        properties: {
          key: { type: 'string' },
        },
        required: ['key'],
      },
    },
  },
  {
    type: 'function',
    function: {
      name: 'wait_seconds',
      description: 'Wait briefly (0.2 to 10 seconds) for an app or screen transition to load.',
      parameters: {
        type: 'object',
        properties: {
          seconds: { type: 'number' },
        },
        required: ['seconds'],
      },
    },
  },
];

const ALLOWED_TOOLS = new Set(TOOLS.map((t) => t.function.name));

async function listOllamaModels(host = process.env.OLLAMA_HOST || 'http://127.0.0.1:11434') {
  const res = await fetch(`${host.replace(/\/+$/, '')}/api/tags`, {
    signal: AbortSignal.timeout(3000),
  });
  if (!res.ok) throw new Error(`Ollama returned HTTP ${res.status}`);
  const data = await res.json();
  return (data.models || [])
    .filter((m) => m.name)
    .map((m) => ({
      id: `ollama:${m.name}`,
      label: `${m.name} (Ollama Local)`,
      provider: 'ollama',
      model: m.name,
      endpoint: host.replace(/\/+$/, ''),
    }));
}

async function completeOpenAI(model, messages, apiKey) {
  const endpoint = `${model.endpoint.replace(/\/+$/, '')}/chat/completions`;
  const headers = { 'Content-Type': 'application/json' };
  if (apiKey) headers.Authorization = `Bearer ${apiKey}`;

  const res = await fetch(endpoint, {
    method: 'POST',
    headers,
    body: JSON.stringify({
      model: model.model,
      messages: [{ role: 'system', content: SYSTEM_PROMPT }, ...messages],
      tools: TOOLS,
      tool_choice: 'auto',
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data?.error?.message || `HTTP ${res.status}`);
  }
  const msg = data?.choices?.[0]?.message || {};
  const calls = (msg.tool_calls || []).map((tc) => ({
    id: tc.id || `call_${Date.now()}`,
    name: tc.function?.name || '',
    arguments: typeof tc.function?.arguments === 'string'
      ? JSON.parse(tc.function.arguments || '{}')
      : tc.function?.arguments || {},
  }));
  return {
    text: msg.content || '',
    calls,
    assistantMessage: {
      role: 'assistant',
      content: msg.content || '',
      ...(msg.tool_calls ? { tool_calls: msg.tool_calls } : {}),
    },
  };
}

async function completeOllama(model, messages) {
  const endpoint = `${(model.endpoint || 'http://127.0.0.1:11434').replace(/\/+$/, '')}/api/chat`;
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      model: model.model,
      stream: false,
      messages: [{ role: 'system', content: SYSTEM_PROMPT }, ...messages],
      tools: TOOLS,
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data?.error || `Ollama HTTP ${res.status}`);
  const msg = data?.message || {};
  const calls = (msg.tool_calls || []).map((tc, i) => ({
    id: `ollama_${Date.now()}_${i}`,
    name: tc.function?.name || '',
    arguments: tc.function?.arguments || {},
  }));
  return {
    text: msg.content || '',
    calls,
    assistantMessage: {
      role: 'assistant',
      content: msg.content || '',
      ...(msg.tool_calls ? { tool_calls: msg.tool_calls } : {}),
    },
  };
}

async function completeAnthropic(model, messages, apiKey) {
  const endpoint = `${model.endpoint.replace(/\/+$/, '')}/messages`;
  const tools = TOOLS.map((t) => ({
    name: t.function.name,
    description: t.function.description,
    input_schema: t.function.parameters,
  }));
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'x-api-key': apiKey || '',
      'anthropic-version': '2023-06-01',
    },
    body: JSON.stringify({
      model: model.model,
      max_tokens: 2048,
      system: SYSTEM_PROMPT,
      messages,
      tools,
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data?.error?.message || `Anthropic HTTP ${res.status}`);
  const blocks = data.content || [];
  const text = blocks.filter((b) => b.type === 'text').map((b) => b.text).join('\n');
  const calls = blocks
    .filter((b) => b.type === 'tool_use')
    .map((b) => ({ id: b.id, name: b.name, arguments: b.input || {} }));
  return {
    text,
    calls,
    assistantMessage: { role: 'assistant', content: blocks },
  };
}

async function completeGemini(model, messages, apiKey) {
  const base = model.endpoint.replace(/\/+$/, '');
  const endpoint = `${base}/models/${encodeURIComponent(model.model)}:generateContent?key=${encodeURIComponent(apiKey || '')}`;
  const contents = messages.map((m) => ({
    role: m.role === 'assistant' ? 'model' : 'user',
    parts: Array.isArray(m.parts) ? m.parts : [{ text: typeof m.content === 'string' ? m.content : JSON.stringify(m.content) }],
  }));
  const functionDeclarations = TOOLS.map((t) => ({
    name: t.function.name,
    description: t.function.description,
    parameters: t.function.parameters,
  }));

  const res = await fetch(endpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: SYSTEM_PROMPT }] },
      contents,
      tools: [{ functionDeclarations }],
    }),
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new Error(data?.error?.message || `Gemini HTTP ${res.status}`);
  const parts = data?.candidates?.[0]?.content?.parts || [];
  const text = parts.filter((p) => p.text).map((p) => p.text).join('\n');
  const calls = parts
    .filter((p) => p.functionCall)
    .map((p, i) => ({
      id: `gemini_${Date.now()}_${i}`,
      name: p.functionCall.name,
      arguments: p.functionCall.args || {},
    }));
  return {
    text,
    calls,
    assistantMessage: { role: 'assistant', parts },
  };
}

async function complete(model, messages, apiKey) {
  if (model.provider === 'ollama') return await completeOllama(model, messages);
  if (model.provider === 'anthropic') return await completeAnthropic(model, messages, apiKey);
  if (model.provider === 'gemini') return await completeGemini(model, messages, apiKey);
  return await completeOpenAI(model, messages, apiKey);
}

function toolResultMessage(model, call, result) {
  if (model.provider === 'anthropic') {
    return {
      role: 'user',
      content: [{ type: 'tool_result', tool_use_id: call.id, content: String(result) }],
    };
  }
  if (model.provider === 'gemini') {
    return {
      role: 'user',
      parts: [{ functionResponse: { name: call.name, response: { result: String(result) } } }],
    };
  }
  return {
    role: 'tool',
    tool_call_id: call.id,
    name: call.name,
    content: String(result),
  };
}

module.exports = {
  PROVIDER_DEFAULTS,
  PROVIDER_LABELS,
  ALLOWED_TOOLS,
  listOllamaModels,
  complete,
  toolResultMessage,
};
