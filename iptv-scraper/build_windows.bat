@echo off
REM Builds dist\iptv-scraper.exe (needs Python 3.8+ on PATH)
python -m pip install -r requirements.txt pyinstaller || exit /b 1
python -m iptv_scraper.buildassets build_assets || exit /b 1
python -m PyInstaller --onefile --name iptv-scraper --console --icon build_assets\icon.ico --version-file build_assets\version_info.txt launcher.py || exit /b 1
echo.
echo Built dist\iptv-scraper.exe
