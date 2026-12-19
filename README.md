# Jarvis-AI Agent — Python for Windows

A native Python/Qt desktop agent. It supports both local Ollama models and external OpenAI-compatible APIs, while requiring review and approval before any Windows or browser action.

## Run from source

1. Start local Ollama when using a local model: `ollama serve`
2. Install dependencies: `python -m pip install -r requirements.txt`
3. Run: `python app.py`

## Select a model

- **Local models:** Click **Refresh local models**. Every model returned by `ollama list` is selectable.
- **External API models:** Click **Manage API models** → **Add API model**, then enter a display name, model ID, OpenAI-compatible base URL, and API key.

Examples of API base URLs:

- OpenAI: `https://api.openai.com/v1`
- Groq: `https://api.groq.com/openai/v1`
- DeepSeek: `https://api.deepseek.com`

Model settings are saved in `%APPDATA%\Jarvis-AI Agent\settings.json`. API keys are never placed in that file; with `keyring` installed, they are stored in Windows Credential Manager. Without it, a key is retained only for the current app session.

## Build an EXE

```powershell
python -m pip install -r requirements-build.txt
.\build.ps1
```

The executable is produced at `release\Jarvis-AI-Agent.exe`.

## Action safety

Every Windows/browser tool call displays an approval card. For keyboard and text actions, verify that the intended app is focused before clicking **Approve & run**. The agent does not automatically submit job applications, send messages, upload files, or expose credentials.
