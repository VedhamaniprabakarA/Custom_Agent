$ErrorActionPreference = 'Stop'
python -m PyInstaller --noconfirm --clean --windowed --onefile --name 'VJ-AI-Agent' --add-data 'logo\logo.png;logo' --collect-all PySide6 --distpath release app.py
Write-Host "Built: $PWD\release\VJ-AI-Agent.exe"
