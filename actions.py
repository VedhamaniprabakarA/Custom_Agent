"""Narrow Windows actions. They are called only after a visible user approval."""
from __future__ import annotations

import os
import subprocess
import time
import urllib.parse
import webbrowser


class ActionError(RuntimeError):
    pass


def execute(name: str, args: dict) -> str:
    if name == "open_url":
        url = str(args.get("url", ""))
        parsed = urllib.parse.urlparse(url)
        if parsed.scheme not in {"http", "https"} or not parsed.netloc:
            raise ActionError("Only normal http/https URLs can be opened.")
        webbrowser.open(url)
        return f"Opened {url} in the default browser."
    if name == "open_application":
        target = str(args.get("target", "")).strip()
        if not target:
            raise ActionError("No application target was provided.")
        os.startfile(target)  # noqa: S606 - approval gate is in the UI.
        return f"Started {target}."
    if name == "type_text":
        _send_keys(_escape_sendkeys(str(args.get("text", ""))))
        return "Typed text into the currently focused application."
    if name == "press_keys":
        keys = str(args.get("keys", "")).strip()
        if not keys:
            raise ActionError("No keys were provided.")
        _send_keys(keys)
        return f"Pressed {keys}."
    raise ActionError(f"Unsupported action: {name}")


def _send_keys(keys: str) -> None:
    # The value is kept out of the command string so keys cannot alter the PowerShell program.
    env = {**os.environ, "VJ_AI_SENDKEYS": keys}
    script = "$ws = New-Object -ComObject WScript.Shell; Start-Sleep -Milliseconds 350; $ws.SendKeys($env:VJ_AI_SENDKEYS)"
    subprocess.run(["powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script], check=True, creationflags=subprocess.CREATE_NO_WINDOW, env=env)


def _escape_sendkeys(text: str) -> str:
    return "".join(f"{{{char}}}" if char in "+^%~(){}[]" else char for char in text)
