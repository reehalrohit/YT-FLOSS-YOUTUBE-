#!/usr/bin/env python3
"""
Safely trim compile-time static archives, headers, libtool metadata, docs/man pages,
and Python C-API test modules from nested lib/*/libpython.zip.so and lib/*/libffmpeg.zip.so
inside an unsigned Android APK prior to zipalign + apksigner signing.

Preserves:
- Every runtime shared library (.so / .so.*)
- Symlink entries (ZIP_STORED) and POSIX file permissions (external_attr)
- Outer APK compression methods (keeping resources.arsc uncompressed for Android 11+)
"""
import io
import os
import sys
import zipfile


def is_safe_dev_junk(filename: str) -> bool:
    low = filename.lower()
    # Never remove any shared library (.so or .so.X.Y.Z)
    base = os.path.basename(low)
    if base.endswith(".so") or ".so." in base:
        # Only Python's internal C-API test modules (_test*.so) are safe to drop
        if "/lib-dynload/_test" in low and base.endswith(".so"):
            return True
        return False
    return (
        low.endswith((".a", ".h", ".hpp", ".pc", ".cmake", ".la"))
        or "/include/" in low
        or "/share/doc/" in low
        or "/share/man/" in low
    )


def recompress_nested_zip(raw_bytes: bytes, label: str) -> tuple[bytes, int]:
    skipped = 0
    buf = io.BytesIO()
    with zipfile.ZipFile(io.BytesIO(raw_bytes), "r") as zin:
        kept_so_before = sum(
            1 for i in zin.infolist()
            if (i.filename.lower().endswith(".so") or ".so." in os.path.basename(i.filename.lower()))
            and "/lib-dynload/_test" not in i.filename.lower()
        )
        with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as zout:
            for info in zin.infolist():
                if is_safe_dev_junk(info.filename):
                    skipped += 1
                    continue
                ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
                ni.external_attr = info.external_attr
                ni.create_system = info.create_system
                is_symlink = ((info.external_attr >> 16) & 0o170000) == 0o120000
                data = zin.read(info.filename)
                if is_symlink or info.compress_type == zipfile.ZIP_STORED and len(data) == 0:
                    ni.compress_type = zipfile.ZIP_STORED
                    zout.writestr(ni, data)
                else:
                    ni.compress_type = zipfile.ZIP_DEFLATED
                    zout.writestr(ni, data, compresslevel=9)

    out_bytes = buf.getvalue()
    # Sanity check: ensure zero runtime .so files were lost and output is valid zip
    with zipfile.ZipFile(io.BytesIO(out_bytes), "r") as zchk:
        bad = zchk.testzip()
        if bad is not None:
            raise RuntimeError(f"Corrupt entry {bad} after trimming {label}")
        kept_so_after = sum(
            1 for i in zchk.infolist()
            if (i.filename.lower().endswith(".so") or ".so." in os.path.basename(i.filename.lower()))
            and "/lib-dynload/_test" not in i.filename.lower()
        )
        if kept_so_after != kept_so_before:
            raise RuntimeError(f"Runtime .so count mismatch in {label}: {kept_so_before} -> {kept_so_after}")

    # Only replace if strictly smaller
    if len(out_bytes) >= len(raw_bytes):
        print(f"  [skip] {label}: already optimal ({len(raw_bytes)/1048576:.2f} MB)")
        return raw_bytes, 0

    saved_mb = (len(raw_bytes) - len(out_bytes)) / 1048576
    print(f"  [trim] {label}: {len(raw_bytes)/1048576:.2f} MB -> {len(out_bytes)/1048576:.2f} MB (saved {saved_mb:.2f} MB, dropped {skipped} dev/test entries)")
    return out_bytes, skipped


def trim_apk(src_apk: str, dst_apk: str) -> None:
    src_size = os.path.getsize(src_apk)
    with zipfile.ZipFile(src_apk, "r") as zin, zipfile.ZipFile(dst_apk, "w") as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            compress_type = info.compress_type

            if info.filename.startswith("lib/") and (
                info.filename.endswith("/libpython.zip.so")
                or info.filename.endswith("/libffmpeg.zip.so")
            ):
                data, _ = recompress_nested_zip(data, info.filename)

            ni = zipfile.ZipInfo(info.filename, date_time=info.date_time)
            ni.external_attr = info.external_attr
            ni.create_system = info.create_system
            ni.compress_type = compress_type
            # Ensure resources.arsc always remains uncompressed for Android 11+
            if info.filename == "resources.arsc":
                ni.compress_type = zipfile.ZIP_STORED

            if ni.compress_type == zipfile.ZIP_DEFLATED:
                zout.writestr(ni, data, compresslevel=9)
            else:
                zout.writestr(ni, data)

    dst_size = os.path.getsize(dst_apk)
    print(
        f"APK {os.path.basename(src_apk)}: {src_size/1048576:.2f} MB -> "
        f"{dst_size/1048576:.2f} MB (saved {(src_size - dst_size)/1048576:.2f} MB)"
    )


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("Usage: trim_apk_archives.py <input-unsigned.apk> <output-trimmed.apk>")
    trim_apk(sys.argv[1], sys.argv[2])
