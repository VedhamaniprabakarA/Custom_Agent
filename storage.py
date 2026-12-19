"""Settings and credentials. API keys are excluded from the JSON settings file."""
from __future__ import annotations

import json
import os
from pathlib import Path

try:
    import keyring
except ImportError:  # During first-run before optional keyring installation.
    keyring = None


APP_NAME = "Jarvis-AI Agent"
SETTINGS_DIR = Path(os.environ.get("APPDATA", Path.home())) / APP_NAME
SETTINGS_FILE = SETTINGS_DIR / "settings.json"
_session_keys: dict[str, str] = {}


def load_settings() -> dict:
    if not SETTINGS_FILE.exists():
        return {"external_models": []}
    try:
        data = json.loads(SETTINGS_FILE.read_text(encoding="utf-8"))
        return {"external_models": data.get("external_models", [])}
    except (OSError, json.JSONDecodeError):
        return {"external_models": []}


def save_settings(settings: dict) -> None:
    SETTINGS_DIR.mkdir(parents=True, exist_ok=True)
    SETTINGS_FILE.write_text(json.dumps(settings, indent=2), encoding="utf-8")


def set_api_key(credential_id: str, key: str) -> None:
    if keyring:
        keyring.set_password(APP_NAME, credential_id, key)
    else:
        _session_keys[credential_id] = key


def get_api_key(credential_id: str | None) -> str | None:
    if not credential_id:
        return None
    if keyring:
        return keyring.get_password(APP_NAME, credential_id)
    return _session_keys.get(credential_id)


def delete_api_key(credential_id: str | None) -> None:
    if not credential_id:
        return
    _session_keys.pop(credential_id, None)
    if keyring:
        try:
            keyring.delete_password(APP_NAME, credential_id)
        except keyring.errors.PasswordDeleteError:
            pass
