'use strict';

const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

let electronSafeStorage = null;
try {
  ({ safeStorage: electronSafeStorage } = require('electron'));
} catch {
  electronSafeStorage = null;
}

const APP_NAME = 'Jarvis-AI Agent';
const SETTINGS_DIR = path.join(process.env.APPDATA || os.homedir(), APP_NAME);
const SETTINGS_FILE = path.join(SETTINGS_DIR, 'settings.json');
const SECRETS_FILE = path.join(SETTINGS_DIR, 'secrets.enc.json');
const sessionKeys = new Map();

function loadSettings() {
  if (!fs.existsSync(SETTINGS_FILE)) {
    return { external_models: [] };
  }
  try {
    const data = JSON.parse(fs.readFileSync(SETTINGS_FILE, 'utf8'));
    return { external_models: Array.isArray(data.external_models) ? data.external_models : [] };
  } catch {
    return { external_models: [] };
  }
}

function saveSettings(settings) {
  fs.mkdirSync(SETTINGS_DIR, { recursive: true });
  fs.writeFileSync(
    SETTINGS_FILE,
    JSON.stringify({ external_models: settings.external_models || [] }, null, 2),
    'utf8'
  );
}

function _loadSecretsMap() {
  if (!fs.existsSync(SECRETS_FILE)) {
    return {};
  }
  try {
    const data = JSON.parse(fs.readFileSync(SECRETS_FILE, 'utf8'));
    return data && typeof data === 'object' ? data : {};
  } catch {
    return {};
  }
}

function _saveSecretsMap(map) {
  fs.mkdirSync(SETTINGS_DIR, { recursive: true });
  fs.writeFileSync(SECRETS_FILE, JSON.stringify(map, null, 2), 'utf8');
}

function _readLegacyWinCredential(credentialId) {
  if (process.platform !== 'win32' || !credentialId) {
    return null;
  }
  const script = `
Add-Type -TypeDefinition @"
using System;
using System.Runtime.InteropServices;
using System.Text;
public class CredHelper {
  [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
  public struct CREDENTIAL {
    public uint Flags;
    public uint Type;
    public string TargetName;
    public string Comment;
    public System.Runtime.InteropServices.ComTypes.FILETIME LastWritten;
    public uint CredentialBlobSize;
    public IntPtr CredentialBlob;
    public uint Persist;
    public uint AttributeCount;
    public IntPtr Attributes;
    public string TargetAlias;
    public string UserName;
  }
  [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
  public static extern bool CredEnumerate(string Filter, int Flags, out int Count, out IntPtr Credentials);
  [DllImport("advapi32.dll")]
  public static extern void CredFree(IntPtr Buffer);
  public static string FindKey(string service, string user) {
    int count; IntPtr ptr;
    if (!CredEnumerate(null, 0, out count, out ptr)) return null;
    try {
      for (int i = 0; i < count; i++) {
        IntPtr cPtr = Marshal.ReadIntPtr(ptr, i * IntPtr.Size);
        CREDENTIAL cred = Marshal.PtrToStructure<CREDENTIAL>(cPtr);
        bool targetMatches = cred.TargetName == service || (cred.TargetName != null && cred.TargetName.EndsWith("@" + service));
        if (cred.Type == 1 && targetMatches && cred.UserName == user && cred.CredentialBlobSize > 0 && cred.CredentialBlob != IntPtr.Zero) {
          byte[] bytes = new byte[cred.CredentialBlobSize];
          Marshal.Copy(cred.CredentialBlob, bytes, 0, (int)cred.CredentialBlobSize);
          return Encoding.Unicode.GetString(bytes);
        }
      }
      return null;
    } finally {
      CredFree(ptr);
    }
  }
}
"@
$val = [CredHelper]::FindKey($env:VJ_CRED_SERVICE, $env:VJ_CRED_USER)
if ($val) { [Console]::Out.Write($val) }
`;
  try {
    const out = execFileSync(
      'powershell.exe',
      ['-NoProfile', '-NonInteractive', '-Command', script],
      {
        encoding: 'utf8',
        windowsHide: true,
        env: { ...process.env, VJ_CRED_SERVICE: APP_NAME, VJ_CRED_USER: credentialId },
        timeout: 5000,
      }
    );
    return out ? out.trim() : null;
  } catch {
    return null;
  }
}

function setApiKey(credentialId, key) {
  if (!credentialId) return;
  if (electronSafeStorage && electronSafeStorage.isEncryptionAvailable()) {
    const encrypted = electronSafeStorage.encryptString(key).toString('base64');
    const map = _loadSecretsMap();
    map[credentialId] = encrypted;
    _saveSecretsMap(map);
    sessionKeys.set(credentialId, key);
  } else {
    sessionKeys.set(credentialId, key);
  }
}

function getApiKey(credentialId) {
  if (!credentialId) return null;
  if (sessionKeys.has(credentialId)) {
    return sessionKeys.get(credentialId);
  }
  const map = _loadSecretsMap();
  const encrypted = map[credentialId];
  if (encrypted && electronSafeStorage && electronSafeStorage.isEncryptionAvailable()) {
    try {
      const plain = electronSafeStorage.decryptString(Buffer.from(encrypted, 'base64'));
      sessionKeys.set(credentialId, plain);
      return plain;
    } catch {
      // Fall through to legacy lookup if encrypted blob cannot be decrypted.
    }
  }
  const legacy = _readLegacyWinCredential(credentialId);
  if (legacy) {
    setApiKey(credentialId, legacy);
    return legacy;
  }
  return null;
}

function deleteApiKey(credentialId) {
  if (!credentialId) return;
  sessionKeys.delete(credentialId);
  const map = _loadSecretsMap();
  if (Object.prototype.hasOwnProperty.call(map, credentialId)) {
    delete map[credentialId];
    _saveSecretsMap(map);
  }
}

module.exports = {
  APP_NAME,
  SETTINGS_DIR,
  SETTINGS_FILE,
  loadSettings,
  saveSettings,
  setApiKey,
  getApiKey,
  deleteApiKey,
};
