@echo off
REM Builds dist\iptv-scraper.exe (needs Python 3.8+ on PATH)
python -m pip install -r requirements.txt pyinstaller || exit /b 1
python -m PyInstaller --onefile --name iptv-scraper --console iptv_scraper\__main__.py || exit /b 1
echo.
echo Built dist\iptv-scraper.exe
