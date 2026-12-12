from __future__ import annotations

import sys
import uuid
from pathlib import Path
from typing import Any

from PySide6.QtCore import QObject, QThread, Signal, Qt
from PySide6.QtGui import QIcon, QPixmap
from PySide6.QtWidgets import (
    QApplication,
    QComboBox,
    QDialog,
    QDialogButtonBox,
    QFormLayout,
    QFrame,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QListWidget,
    QMainWindow,
    QMessageBox,
    QPushButton,
    QScrollArea,
    QTextEdit,
    QVBoxLayout,
    QWidget,
)

import actions
import providers
import storage


# Provider values must match the dispatch names in providers.py.
PROVIDER_DEFAULTS = {
    "openai": "https://api.openai.com/v1",
    "groq": "https://api.groq.com/openai/v1",
    "deepseek": "https://api.deepseek.com",
    "openrouter": "https://openrouter.ai/api/v1",
    "mistral": "https://api.mistral.ai/v1",
    "anthropic": "https://api.anthropic.com/v1",
    "gemini": "https://generativelanguage.googleapis.com/v1beta",
    "custom": "https://your-provider.example/v1",
}

PROVIDER_LABELS = {
    "openai": "OpenAI",
    "groq": "Groq",
    "deepseek": "DeepSeek",
    "openrouter": "OpenRouter",
    "mistral": "Mistral",
    "anthropic": "Anthropic (Claude)",
    "gemini": "Google (Gemini)",
    "custom": "Custom OpenAI-compatible API",
}

# Keep this list aligned with the tools declared in providers.py and actions.py.
ALLOWED_ACTIONS = {
    "open_application",
    "open_url",
    "type_text",
    "press_keys",
}


def get_logo_path() -> Path | None:
    """Return the path to logo/logo.png for source and bundled runs."""
    base_dir = Path(getattr(sys, "_MEIPASS", Path(__file__).resolve().parent))
    for candidate in (
        base_dir / "logo" / "logo.png",
        Path(__file__).resolve().parent / "logo" / "logo.png",
    ):
        if candidate.is_file():
            return candidate
    return None


class ChatWorker(QObject):
    """Runs network inference away from the GUI thread."""

    finished = Signal(str, object, object)
    failed = Signal(str)

    def __init__(
        self,
        model: providers.ModelConfig,
        messages: list[dict[str, Any]],
        api_key: str | None,
    ):
        super().__init__()
        self.model = model
        self.messages = messages
        self.api_key = api_key

    def run(self) -> None:
        try:
            text, calls, assistant_message = providers.complete(
                self.model,
                self.messages,
                self.api_key,
            )
            self.finished.emit(text, calls, assistant_message)
        except Exception as error:
            self.failed.emit(str(error))


class AddModelDialog(QDialog):
    """Add or edit a cloud model configuration."""

    def __init__(self, parent=None, existing: dict | None = None):
        super().__init__(parent)
        self.existing = existing or {}

        self.setWindowTitle(
            "Edit API model" if existing else "Add API model"
        )
        self.setMinimumWidth(500)

        layout = QVBoxLayout(self)
        form = QFormLayout()

        self.name = QLineEdit(self.existing.get("label", ""))
        self.model = QLineEdit(self.existing.get("model", ""))

        self.provider = QComboBox()
        for provider_id, label in PROVIDER_LABELS.items():
            self.provider.addItem(label, provider_id)

        current_provider = self.existing.get("provider", "openai")
        provider_index = self.provider.findData(current_provider)
        self.provider.setCurrentIndex(
            provider_index if provider_index >= 0 else 0
        )

        self.endpoint = QLineEdit(
            self.existing.get(
                "endpoint",
                PROVIDER_DEFAULTS.get(current_provider, PROVIDER_DEFAULTS["openai"]),
            )
        )

        self.key = QLineEdit()
        self.key.setEchoMode(QLineEdit.EchoMode.Password)
        self.key.setPlaceholderText(
            "Enter API key; leave blank to keep the saved key"
        )

        form.addRow("Display name", self.name)
        form.addRow("Provider", self.provider)
        form.addRow("Model ID", self.model)
        form.addRow("API base URL", self.endpoint)
        form.addRow("API key", self.key)
        layout.addLayout(form)

        hint = QLabel(
            "OpenAI, Groq, DeepSeek, OpenRouter, Mistral and Custom use "
            "OpenAI-compatible Chat Completions. Claude and Gemini use "
            "their native API formats. Use the exact model ID from the "
            "provider's documentation. API keys are stored through storage.py."
        )
        hint.setWordWrap(True)
        hint.setObjectName("hint")
        layout.addWidget(hint)

        self.provider.currentIndexChanged.connect(self.provider_changed)

        buttons = QDialogButtonBox(
            QDialogButtonBox.StandardButton.Save
            | QDialogButtonBox.StandardButton.Cancel
        )
        buttons.accepted.connect(self.accept)
        buttons.rejected.connect(self.reject)
        layout.addWidget(buttons)

    def provider_changed(self) -> None:
        provider_id = self.provider.currentData()
        # Change the endpoint automatically only if it is blank or still
        # equal to one of our known defaults. Preserve custom user URLs.
        known_defaults = {url.rstrip("/") for url in PROVIDER_DEFAULTS.values()}
        current_endpoint = self.endpoint.text().strip().rstrip("/")
        if not current_endpoint or current_endpoint in known_defaults:
            self.endpoint.setText(
                PROVIDER_DEFAULTS.get(provider_id, PROVIDER_DEFAULTS["custom"])
            )

    def value(self, existing: dict | None = None) -> dict:
        previous = existing or self.existing
        credential_id = previous.get("credential_id") or f"api:{uuid.uuid4()}"

        return {
            "id": previous.get("id") or f"external:{uuid.uuid4()}",
            "label": self.name.text().strip(),
            "provider": self.provider.currentData(),
            "model": self.model.text().strip(),
            "endpoint": self.endpoint.text().strip().rstrip("/"),
            "credential_id": credential_id,
        }

    def accept(self) -> None:
        if not self.name.text().strip():
            QMessageBox.warning(
                self, "Missing details", "Display name is required."
            )
            return
        if not self.model.text().strip():
            QMessageBox.warning(
                self, "Missing details", "Model ID is required."
            )
            return
        if not self.endpoint.text().strip():
            QMessageBox.warning(
                self, "Missing details", "API base URL is required."
            )
            return
        super().accept()


class ModelManager(QDialog):
    changed = Signal()

    def __init__(self, parent=None):
        super().__init__(parent)
        self.setWindowTitle("Model Manager")
        self.setMinimumSize(760, 430)

        layout = QVBoxLayout(self)
        layout.addWidget(QLabel("External API models"))

        self.model_list = QListWidget()
        layout.addWidget(self.model_list)

        buttons = QHBoxLayout()
        add_button = QPushButton("Add API model")
        edit_button = QPushButton("Edit")
        remove_button = QPushButton("Remove")

        buttons.addWidget(add_button)
        buttons.addWidget(edit_button)
        buttons.addWidget(remove_button)
        buttons.addStretch()
        layout.addLayout(buttons)

        close_button = QDialogButtonBox(
            QDialogButtonBox.StandardButton.Close
        )
        close_button.rejected.connect(self.reject)
        layout.addWidget(close_button)

        add_button.clicked.connect(self.add_model)
        edit_button.clicked.connect(self.edit_model)
        remove_button.clicked.connect(self.remove_model)

        self.refresh()

    @staticmethod
    def settings() -> dict:
        settings = storage.load_settings() or {}
        settings.setdefault("external_models", [])
        return settings

    def refresh(self) -> None:
        self.model_list.clear()
        for item in self.settings()["external_models"]:
            provider_id = item.get("provider", "openai")
            provider_label = PROVIDER_LABELS.get(provider_id, provider_id)
            self.model_list.addItem(
                f"{item.get('label', 'Unnamed')} — "
                f"{item.get('model', '')} [{provider_label}] — "
                f"{item.get('endpoint', '')}"
            )

    def selected_index(self) -> int:
        return self.model_list.currentRow()

    def add_model(self) -> None:
        dialog = AddModelDialog(self)
        if dialog.exec() != QDialog.DialogCode.Accepted:
            return

        item = dialog.value()
        api_key = dialog.key.text().strip()

        if not api_key:
            QMessageBox.warning(
                self,
                "API key required",
                "Enter an API key before saving a new external model.",
            )
            return

        try:
            storage.set_api_key(item["credential_id"], api_key)
            settings = self.settings()
            settings["external_models"].append(item)
            storage.save_settings(settings)
        except Exception as error:
            QMessageBox.critical(
                self, "Could not save model", str(error)
            )
            return

        self.refresh()
        self.changed.emit()

    def edit_model(self) -> None:
        index = self.selected_index()
        if index < 0:
            return

        settings = self.settings()
        current = settings["external_models"][index]
        dialog = AddModelDialog(self, current)

        if dialog.exec() != QDialog.DialogCode.Accepted:
            return

        item = dialog.value(current)
        new_key = dialog.key.text().strip()

        try:
            if new_key:
                storage.set_api_key(item["credential_id"], new_key)
            settings["external_models"][index] = item
            storage.save_settings(settings)
        except Exception as error:
            QMessageBox.critical(
                self, "Could not update model", str(error)
            )
            return

        self.refresh()
        self.changed.emit()

    def remove_model(self) -> None:
        index = self.selected_index()
        if index < 0:
            return

        settings = self.settings()
        item = settings["external_models"][index]
        answer = QMessageBox.question(
            self,
            "Remove model",
            f"Remove {item.get('label', 'this model')} and its saved API key?",
        )
        if answer != QMessageBox.StandardButton.Yes:
            return

        try:
            credential_id = item.get("credential_id")
            if credential_id:
                storage.delete_api_key(credential_id)
            del settings["external_models"][index]
            storage.save_settings(settings)
        except Exception as error:
            QMessageBox.critical(
                self, "Could not remove model", str(error)
            )
            return

        self.refresh()
        self.changed.emit()


class ActionCard(QFrame):
    decided = Signal(object, str)

    def __init__(self, call: providers.ToolCall, parent=None):
        super().__init__(parent)
        self.call = call
        self.setObjectName("actionCard")

        layout = QVBoxLayout(self)
        layout.addWidget(QLabel(f"Approval required: {call.name}"))

        args_label = QLabel(str(call.arguments))
        args_label.setTextFormat(Qt.TextFormat.PlainText)
        args_label.setWordWrap(True)
        args_label.setObjectName("toolArgs")
        layout.addWidget(args_label)

        note = QLabel(
            "Review the target and arguments carefully before approving. "
            "Typing and keyboard actions affect the currently focused app."
        )
        note.setWordWrap(True)
        note.setObjectName("hint")
        layout.addWidget(note)

        buttons = QHBoxLayout()
        self.approve_button = QPushButton("Approve & run")
        self.approve_button.setObjectName("approve")
        self.decline_button = QPushButton("Decline")
        buttons.addWidget(self.approve_button)
        buttons.addWidget(self.decline_button)
        buttons.addStretch()
        layout.addLayout(buttons)

        self.approve_button.clicked.connect(self.approve)
        self.decline_button.clicked.connect(self.decline)

    def approve(self) -> None:
        if self.call.name not in ALLOWED_ACTIONS:
            result = f"Action blocked: unsupported tool '{self.call.name}'."
        else:
            try:
                result = str(
                    actions.execute(self.call.name, self.call.arguments)
                )
            except Exception as error:
                result = f"Action failed: {error}"

        self.finish(result)

    def decline(self) -> None:
        self.finish("Action declined by the user.")

    def finish(self, result: str) -> None:
        self.approve_button.setEnabled(False)
        self.decline_button.setEnabled(False)

        done_label = QLabel(f"Result: {result}")
        done_label.setTextFormat(Qt.TextFormat.PlainText)
        done_label.setWordWrap(True)
        self.layout().addWidget(done_label)
        self.decided.emit(self.call, result)


class MainWindow(QMainWindow):
    def __init__(self):
        super().__init__()
        self.setWindowTitle("Jarvis AI Agent")
        self.resize(1250, 820)

        self.models: list[providers.ModelConfig] = []
        self.messages: list[dict[str, Any]] = []

        self.pending: list[providers.ToolCall] = []
        self.pending_results: list[tuple[providers.ToolCall, str]] = []

        self.active_model: providers.ModelConfig | None = None
        self.thread: QThread | None = None
        self.worker: ChatWorker | None = None
        self.waiting_for_actions = False

        self.setup_ui()
        self.refresh_models()
        self.add_bubble(
            "assistant",
            "Ready. Select a local or API model, then ask me to help. "
            "I will request approval before using Windows actions.",
        )

    def setup_ui(self) -> None:
        root = QWidget()
        self.setCentralWidget(root)

        root_layout = QHBoxLayout(root)
        root_layout.setContentsMargins(0, 0, 0, 0)

        sidebar = QFrame()
        sidebar.setObjectName("sidebar")
        sidebar.setFixedWidth(300)
        side_layout = QVBoxLayout(sidebar)

        brand_row = QHBoxLayout()
        brand_row.setContentsMargins(0, 8, 0, 22)
        brand_row.setSpacing(10)

        logo_path = get_logo_path()
        if logo_path is not None:
            logo_label = QLabel()
            logo_label.setObjectName("brandLogo")
            logo_label.setFixedSize(36, 36)
            pixmap = QPixmap(str(logo_path)).scaled(
                36,
                36,
                Qt.AspectRatioMode.KeepAspectRatioByExpanding,
                Qt.TransformationMode.SmoothTransformation,
            )
            logo_label.setPixmap(pixmap)
            brand_row.addWidget(logo_label)

        brand = QLabel("Jarvis-AI AGENT" if logo_path else "◆  Jarvis-AI AGENT")
        brand.setObjectName("brand")
        brand_row.addWidget(brand)
        brand_row.addStretch()
        side_layout.addLayout(brand_row)

        side_layout.addWidget(QLabel("ACTIVE MODEL"))
        self.model_box = QComboBox()
        self.model_box.currentIndexChanged.connect(self.model_changed)
        side_layout.addWidget(self.model_box)

        refresh_button = QPushButton("Refresh local models")
        refresh_button.clicked.connect(self.refresh_models)
        side_layout.addWidget(refresh_button)

        manage_button = QPushButton("Manage API models")
        manage_button.clicked.connect(self.manage_models)
        side_layout.addWidget(manage_button)

        self.connection = QLabel("Checking local models…")
        self.connection.setObjectName("hint")
        self.connection.setWordWrap(True)
        side_layout.addWidget(self.connection)

        side_layout.addStretch()

        safety = QLabel(
            "ACTION POLICY\n\n"
            "Windows and browser actions require your approval. "
            "Review every action before running it."
        )
        safety.setWordWrap(True)
        safety.setObjectName("safety")
        side_layout.addWidget(safety)

        self.new_button = QPushButton("New conversation")
        self.new_button.clicked.connect(self.new_conversation)
        side_layout.addWidget(self.new_button)

        root_layout.addWidget(sidebar)

        content = QWidget()
        content_layout = QVBoxLayout(content)
        content_layout.setContentsMargins(28, 24, 28, 24)

        header = QHBoxLayout()
        title = QLabel("Jarvis-AI Agent")
        title.setObjectName("title")
        header.addWidget(title)
        header.addStretch()

        self.status = QLabel("")
        self.status.setObjectName("hint")
        header.addWidget(self.status)
        content_layout.addLayout(header)

        self.scroll = QScrollArea()
        self.scroll.setWidgetResizable(True)

        self.transcript = QWidget()
        self.transcript_layout = QVBoxLayout(self.transcript)
        self.transcript_layout.setAlignment(Qt.AlignmentFlag.AlignTop)
        self.scroll.setWidget(self.transcript)
        content_layout.addWidget(self.scroll)

        composer = QHBoxLayout()
        self.prompt = QTextEdit()
        self.prompt.setPlaceholderText(
            "Ask Agent to research, write, navigate, or operate Windows…"
        )
        self.prompt.setFixedHeight(80)

        self.send_button = QPushButton("Send")
        self.send_button.setObjectName("send")
        self.send_button.clicked.connect(self.send)

        composer.addWidget(self.prompt)
        composer.addWidget(self.send_button)
        content_layout.addLayout(composer)

        root_layout.addWidget(content)

    def refresh_models(self) -> None:
        selected_id = (
            self.current_model().id if self.current_model() else None
        )
        self.models = []

        try:
            self.models.extend(providers.list_ollama_models())
            local_status = "Ollama ready · local models available"
        except providers.ProviderError as error:
            local_status = str(error)

        settings = storage.load_settings() or {}
        for item in settings.get("external_models", []):
            try:
                self.models.append(providers.ModelConfig(**item))
            except (TypeError, KeyError) as error:
                self.add_bubble(
                    "assistant",
                    f"Skipped an invalid saved model configuration: {error}",
                )

        self.model_box.blockSignals(True)
        self.model_box.clear()

        for model in self.models:
            self.model_box.addItem(model.label, model.id)

        if selected_id:
            selected_index = self.model_box.findData(selected_id)
            if selected_index >= 0:
                self.model_box.setCurrentIndex(selected_index)

        self.model_box.blockSignals(False)

        if any(model.provider != "ollama" for model in self.models):
            self.connection.setText(
                f"{local_status}\nCloud API models configured"
            )
        else:
            self.connection.setText(local_status)

        self.model_changed()

    def current_model(self) -> providers.ModelConfig | None:
        index = self.model_box.currentIndex()
        if 0 <= index < len(self.models):
            return self.models[index]
        return None

    def model_changed(self) -> None:
        model = self.current_model()
        self.status.setText(model.label if model else "No model selected")

    def manage_models(self) -> None:
        dialog = ModelManager(self)
        dialog.changed.connect(self.refresh_models)
        dialog.exec()

    def new_conversation(self) -> None:
        if self.thread is not None or self.waiting_for_actions:
            QMessageBox.information(
                self,
                "Conversation busy",
                "Wait for the current response and approved actions to finish.",
            )
            return

        self.messages.clear()
        self.pending.clear()
        self.pending_results.clear()

        while self.transcript_layout.count():
            item = self.transcript_layout.takeAt(0)
            widget = item.widget()
            if widget is not None:
                widget.deleteLater()

        self.add_bubble(
            "assistant", "New conversation started. How can I help?"
        )

    def add_bubble(self, role: str, text: str) -> None:
        if not text:
            return

        box = QFrame()
        box.setObjectName(
            "userBubble" if role == "user" else "assistantBubble"
        )

        line = QVBoxLayout(box)
        who = QLabel("YOU" if role == "user" else "VJ-AI")
        who.setObjectName("role")

        body = QLabel(text)
        body.setTextFormat(Qt.TextFormat.PlainText)
        body.setWordWrap(True)
        body.setTextInteractionFlags(
            Qt.TextInteractionFlag.TextSelectableByMouse
        )

        line.addWidget(who)
        line.addWidget(body)
        self.transcript_layout.addWidget(box)

        self.scroll_to_bottom()

    def scroll_to_bottom(self) -> None:
        QApplication.processEvents()
        bar = self.scroll.verticalScrollBar()
        bar.setValue(bar.maximum())

    def set_busy(self, busy: bool) -> None:
        self.send_button.setEnabled(not busy)
        self.prompt.setEnabled(not busy)
        self.model_box.setEnabled(not busy)
        self.new_button.setEnabled(not busy)

    def send(self) -> None:
        if self.thread is not None or self.waiting_for_actions:
            return

        text = self.prompt.toPlainText().strip()
        if not text:
            return

        model = self.current_model()
        if model is None:
            QMessageBox.warning(
                self,
                "No model selected",
                "Select a model or add an API model in Model Manager.",
            )
            return

        self.prompt.clear()
        self.add_bubble("user", text)
        self.messages.append({"role": "user", "content": text})
        self.ask_model(model)

    def ask_model(self, model: providers.ModelConfig | None = None) -> None:
        if self.thread is not None:
            return

        selected_model = model or self.active_model or self.current_model()
        if selected_model is None:
            self.add_bubble("assistant", "No model is selected.")
            return

        self.active_model = selected_model

        try:
            api_key = (
                storage.get_api_key(selected_model.credential_id)
                if selected_model.credential_id
                else None
            )
        except Exception as error:
            self.add_bubble(
                "assistant", f"Could not retrieve the saved API key: {error}"
            )
            return

        self.status.setText(f"Thinking · {selected_model.label}")
        self.set_busy(True)

        thread = QThread(self)
        worker = ChatWorker(
            selected_model,
            list(self.messages),
            api_key,
        )
        worker.moveToThread(thread)

        thread.started.connect(worker.run)
        worker.finished.connect(self.model_finished)
        worker.failed.connect(self.model_failed)

        worker.finished.connect(thread.quit)
        worker.failed.connect(thread.quit)
        worker.finished.connect(worker.deleteLater)
        worker.failed.connect(worker.deleteLater)

        thread.finished.connect(self.thread_finished)
        thread.finished.connect(thread.deleteLater)

        self.thread = thread
        self.worker = worker
        thread.start()

    def thread_finished(self) -> None:
        self.thread = None
        self.worker = None
        if not self.waiting_for_actions:
            self.set_busy(False)

    def model_finished(
        self,
        text: str,
        calls: list[providers.ToolCall],
        assistant_message: dict,
    ) -> None:
        self.messages.append(assistant_message)
        self.add_bubble("assistant", text)

        valid_calls = []
        for call in calls:
            if call.name not in ALLOWED_ACTIONS:
                self.add_bubble(
                    "assistant",
                    f"Blocked unsupported tool call: {call.name}",
                )
            else:
                valid_calls.append(call)

        self.pending = valid_calls
        self.pending_results = []

        if valid_calls:
            self.waiting_for_actions = True
            self.set_busy(True)

            for call in valid_calls:
                card = ActionCard(call)
                card.decided.connect(self.action_decided)
                self.transcript_layout.addWidget(card)

            self.scroll_to_bottom()
        else:
            self.waiting_for_actions = False
            self.set_busy(False)
            self.status.setText("Ready")

            if not text and not calls:
                self.add_bubble(
                    "assistant",
                    "The provider returned an empty response. Please try again.",
                )

    def model_failed(self, error: str) -> None:
        self.status.setText("Model error")
        self.add_bubble("assistant", f"Model error: {error}")
        self.waiting_for_actions = False
        self.set_busy(False)

    def action_decided(
        self,
        call: providers.ToolCall,
        result: str,
    ) -> None:
        self.pending_results.append((call, result))

        if len(self.pending_results) != len(self.pending):
            return

        model = self.active_model
        if model is None:
            self.add_bubble(
                "assistant",
                "Could not continue: the original model is unavailable.",
            )
            self.waiting_for_actions = False
            self.set_busy(False)
            return

        for completed_call, output in self.pending_results:
            self.messages.append(
                providers.tool_result_message(
                    model,
                    completed_call,
                    output,
                )
            )

        self.pending.clear()
        self.pending_results.clear()
        self.waiting_for_actions = False

        # Continue with the same model that requested the tools, even if
        # the model selector is changed later in a future UI revision.
        self.ask_model(model)


def main() -> None:
    app = QApplication(sys.argv)
    app.setApplicationName("VJ-AI Agent")
    logo_path = get_logo_path()
    if logo_path is not None:
        app.setWindowIcon(QIcon(str(logo_path)))

    app.setStyleSheet(
        """
        QWidget {
            background: #000000;
            color: #f2f7ff;
            font-family: 'Segoe UI';
            font-size: 14px;
        }
        #sidebar {
            background: #05070c;
            border-right: 1px solid #00A3FE;
            padding: 16px;
        }
        #brand {
            font-size: 18px;
            font-weight: 700;
            color: #00A3FE;
            padding: 0;
        }
        #brandLogo {
            background: #000000;
            border: 1px solid #00A3FE;
            border-radius: 8px;
        }
        #title {
            font-size: 24px;
            font-weight: 700;
            color: #f2f7ff;
        }
        #hint {
            color: #a2b3cc;
            font-size: 12px;
        }
        #safety {
            background: #0a0e17;
            border: 1px solid #FC1D95;
            border-radius: 10px;
            padding: 13px;
            color: #d6e4f7;
        }
        QPushButton {
            background: #101724;
            border: 1px solid rgba(0, 163, 254, 0.35);
            border-radius: 8px;
            padding: 9px 12px;
        }
        QPushButton:hover {
            background: #141e30;
            border-color: #00A3FE;
        }
        QPushButton:disabled {
            background: #0c1018;
            border-color: #1c2638;
            color: #6c7c96;
        }
        #send, #approve {
            background: #00A3FE;
            border: 0;
            color: #ffffff;
            font-weight: 600;
        }
        #send:hover, #approve:hover {
            background: #33b5ff;
        }
        QComboBox, QTextEdit, QLineEdit, QListWidget {
            background: #04060a;
            border: 1px solid rgba(0, 163, 254, 0.35);
            border-radius: 8px;
            padding: 8px;
            selection-background-color: #FC1D95;
        }
        QComboBox:focus, QTextEdit:focus, QLineEdit:focus {
            border: 1px solid #00A3FE;
        }
        #assistantBubble, #userBubble, #actionCard {
            border-radius: 12px;
            padding: 10px;
            margin: 4px 0;
        }
        #assistantBubble {
            background: #070a11;
            border: 1px solid rgba(0, 163, 254, 0.28);
        }
        #userBubble {
            background: #180612;
            border: 1px solid #FC1D95;
        }
        #actionCard {
            background: #06101c;
            border: 1px solid #00A3FE;
        }
        #role {
            color: #00A3FE;
            font-size: 10px;
            font-weight: 700;
        }
        #toolArgs {
            color: #FC1D95;
            font-family: Consolas;
        }
        """
    )

    window = MainWindow()
    window.show()
    raise SystemExit(app.exec())


if __name__ == "__main__":
    main()
