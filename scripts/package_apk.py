#!/usr/bin/env python3
"""Adds classes.dex and the native libraries to the aapt2-linked APK.

Native libraries are stored uncompressed (extractNativeLibs=false) so that
zipalign -P 16 can page-align them for 16 KB devices.
"""
import os
import sys
import zipfile

BASE = sys.argv[1]
DEX = sys.argv[2]
OUT = sys.argv[3]
LIBS = sys.argv[4] if len(sys.argv) > 4 else None
ABIS = ("arm64-v8a", "x86_64")


def main():
    with zipfile.ZipFile(BASE) as src, zipfile.ZipFile(OUT, "w") as dst:
        for info in src.infolist():
            dst.writestr(info, src.read(info.filename))

        dex = zipfile.ZipInfo("classes.dex", (2026, 1, 1, 0, 0, 0))
        dex.compress_type = zipfile.ZIP_DEFLATED
        dex.external_attr = 0o644 << 16
        with open(DEX, "rb") as fh:
            dst.writestr(dex, fh.read())

        if LIBS:
            for abi in ABIS:
                path = os.path.join(LIBS, abi, "libterracotta.so")
                if not os.path.exists(path):
                    print("missing native lib:", path)
                    continue
                info = zipfile.ZipInfo("lib/%s/libterracotta.so" % abi, (2026, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_STORED
                info.external_attr = 0o644 << 16
                with open(path, "rb") as fh:
                    dst.writestr(info, fh.read())

    print("packaged", OUT, os.path.getsize(OUT), "bytes")


if __name__ == "__main__":
    main()
