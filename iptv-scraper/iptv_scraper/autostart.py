"""Start with Windows (per-user, no administrator rights needed)."""
import sys

RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"
NAME = "IPTVScraper"


def supported():
    return sys.platform == "win32" and getattr(sys, "frozen", False)


def command():
    return f'"{sys.executable}" --background'


def is_enabled():
    if sys.platform != "win32":
        return False
    import winreg
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY) as k:
            return winreg.QueryValueEx(k, NAME)[0] == command()
    except OSError:
        return False


def set_enabled(on):
    if not supported():
        raise OSError("Start with Windows only works for the installed .exe on Windows.")
    import winreg
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY, 0, winreg.KEY_SET_VALUE) as k:
        if on:
            winreg.SetValueEx(k, NAME, 0, winreg.REG_SZ, command())
        else:
            try:
                winreg.DeleteValue(k, NAME)
            except FileNotFoundError:
                pass


def hide_console():
    """Hide the console window (used for background starts)."""
    if sys.platform != "win32":
        return
    import ctypes
    hwnd = ctypes.windll.kernel32.GetConsoleWindow()
    if hwnd:
        ctypes.windll.user32.ShowWindow(hwnd, 0)
