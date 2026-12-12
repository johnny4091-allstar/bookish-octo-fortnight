"""Writes the icon and Windows version resource used when building the exe.

Usage: python -m iptv_scraper.buildassets build_assets
"""
import os
import sys

from . import __version__, icon

VERSION_FILE = """VSVersionInfo(
  ffi=FixedFileInfo(filevers=({a}, {b}, {c}, 0), prodvers=({a}, {b}, {c}, 0), mask=0x3f, flags=0x0,
                    OS=0x40004, fileType=0x1, subtype=0x0, date=(0, 0)),
  kids=[
    StringFileInfo([StringTable('040904B0', [
      StringStruct('FileDescription', 'IPTV Scraper'),
      StringStruct('FileVersion', '{v}'),
      StringStruct('InternalName', 'iptv-scraper'),
      StringStruct('OriginalFilename', 'iptv-scraper.exe'),
      StringStruct('ProductName', 'IPTV Scraper'),
      StringStruct('ProductVersion', '{v}')])]),
    VarFileInfo([VarStruct('Translation', [1033, 1200])])
  ])
"""


def main(out):
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "icon.ico"), "wb") as f:
        f.write(icon.ico())
    a, b, c = (int(x) for x in __version__.split("."))
    with open(os.path.join(out, "version_info.txt"), "w", encoding="utf-8") as f:
        f.write(VERSION_FILE.format(a=a, b=b, c=c, v=__version__))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "build_assets")
