"""PyInstaller entry point (absolute imports; the package's __main__ uses relative ones)."""
import sys
import traceback

from iptv_scraper.cli import run

if __name__ == "__main__":
    try:
        run()
    except SystemExit:
        raise
    except BaseException:
        traceback.print_exc()
        if getattr(sys, "frozen", False):
            input("\nIPTV Scraper crashed. Press Enter to close...")
        sys.exit(1)
