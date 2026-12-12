'use strict';

const { execFile } = require('node:child_process');
const { promisify } = require('node:util');
const { shell } = require('electron');

const execFileAsync = promisify(execFile);

const WINDOWS_ACTIONS = new Set([
  'open_application',
  'open_url',
  'type_text',
  'press_keys',
]);

function escapeSendKeys(text) {
  return String(text || '').replace(/[+^%~(){}[\]]/g, (ch) => `{${ch}}`);
}

async function sendKeys(keys) {
  const script =
    '$ws = New-Object -ComObject WScript.Shell; Start-Sleep -Milliseconds 350; $ws.SendKeys($env:VJ_AI_SENDKEYS)';
  await execFileAsync(
    'powershell.exe',
    ['-NoProfile', '-NonInteractive', '-Command', script],
    {
      windowsHide: true,
      env: { ...process.env, VJ_AI_SENDKEYS: keys },
      timeout: 15000,
    }
  );
}

async function execute(name, args) {
  const safeArgs = args && typeof args === 'object' ? args : {};
  if (name === 'open_url') {
    const rawUrl = String(safeArgs.url || '').trim();
    let parsed;
    try {
      parsed = new URL(rawUrl);
    } catch {
      throw new Error('Only normal http/https URLs can be opened.');
    }
    if (!['http:', 'https:'].includes(parsed.protocol) || !parsed.hostname) {
      throw new Error('Only normal http/https URLs can be opened.');
    }
    await shell.openExternal(rawUrl);
    return `Opened ${rawUrl} in the default browser.`;
  }

  if (name === 'open_application') {
    const target = String(safeArgs.target || '').trim();
    if (!target) {
      throw new Error('No application target was provided.');
    }
    await execFileAsync(
      'powershell.exe',
      [
        '-NoProfile',
        '-NonInteractive',
        '-Command',
        'Start-Process -FilePath $env:VJ_AI_TARGET',
      ],
      {
        windowsHide: true,
        env: { ...process.env, VJ_AI_TARGET: target },
        timeout: 15000,
      }
    );
    return `Started ${target}.`;
  }

  if (name === 'type_text') {
    await sendKeys(escapeSendKeys(safeArgs.text || ''));
    return 'Typed text into the currently focused application.';
  }

  if (name === 'press_keys') {
    const keys = String(safeArgs.keys || '').trim();
    if (!keys) {
      throw new Error('No keys were provided.');
    }
    await sendKeys(keys);
    return `Pressed ${keys}.`;
  }

  throw new Error(`Unsupported action: ${name}`);
}

module.exports = {
  WINDOWS_ACTIONS,
  execute,
};
