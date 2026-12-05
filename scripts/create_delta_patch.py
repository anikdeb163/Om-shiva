#!/usr/bin/env python3
"""
Create OMP1 binary delta patch between two Om Shiva APKs and update update-manifest.json.
Uses Python standard library only.
"""
import argparse
import gzip
import hashlib
import io
import json
import os
import struct
from collections import defaultdict

MAGIC = b"OMP1"
OP_EOF = 0
OP_COPY = 1
OP_INSERT = 2


def sha256_bytes(data: bytes) -> bytes:
    return hashlib.sha256(data).digest()


def create_patch(old_bytes: bytes, new_bytes: bytes, from_code: int, to_code: int, chunk_size: int = 4096) -> bytes:
    index = defaultdict(list)
    for pos in range(0, max(0, len(old_bytes) - chunk_size + 1), chunk_size):
        index[old_bytes[pos : pos + chunk_size]].append(pos)

    ops_buf = io.BytesIO()
    with gzip.GzipFile(fileobj=ops_buf, mode="wb", compresslevel=9) as gz:
        t_idx = 0
        lit = bytearray()
        old_len = len(old_bytes)
        new_len = len(new_bytes)

        def flush_literal() -> None:
            if lit:
                gz.write(struct.pack(">BI", OP_INSERT, len(lit)))
                gz.write(lit)
                lit.clear()

        while t_idx < new_len:
            best_off = -1
            best_len = 0
            if t_idx + chunk_size <= new_len:
                key = new_bytes[t_idx : t_idx + chunk_size]
                candidates = index.get(key)
                if candidates:
                    for b_off in candidates[:8]:
                        ext = chunk_size
                        max_ext = min(old_len - b_off, new_len - t_idx)
                        while ext + 4096 <= max_ext and old_bytes[b_off + ext : b_off + ext + 4096] == new_bytes[t_idx + ext : t_idx + ext + 4096]:
                            ext += 4096
                        while ext < max_ext and old_bytes[b_off + ext] == new_bytes[t_idx + ext]:
                            ext += 1
                        if ext > best_len:
                            best_len = ext
                            best_off = b_off

            if best_len >= chunk_size and best_off >= 0:
                flush_literal()
                gz.write(struct.pack(">BQI", OP_COPY, best_off, best_len))
                t_idx += best_len
            else:
                lit.append(new_bytes[t_idx])
                t_idx += 1

        flush_literal()
        gz.write(struct.pack(">B", OP_EOF))

    header = MAGIC + struct.pack(">II", from_code, to_code) + sha256_bytes(old_bytes) + sha256_bytes(new_bytes)
    return header + ops_buf.getvalue()


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate Om Shiva OMP1 delta APK patch")
    parser.add_argument("--old-apk", required=True)
    parser.add_argument("--new-apk", required=True)
    parser.add_argument("--from-code", type=int, required=True)
    parser.add_argument("--to-code", type=int, required=True)
    parser.add_argument("--out-patch", required=True)
    parser.add_argument("--manifest", default="")
    args = parser.parse_args()

    with open(args.old_apk, "rb") as f:
        old_bytes = f.read()
    with open(args.new_apk, "rb") as f:
        new_bytes = f.read()

    patch_bytes = create_patch(old_bytes, new_bytes, args.from_code, args.to_code)
    os.makedirs(os.path.dirname(os.path.abspath(args.out_patch)), exist_ok=True)
    with open(args.out_patch, "wb") as f:
        f.write(patch_bytes)

    ratio = (len(patch_bytes) / max(1, len(new_bytes))) * 100.0
    print(
        f"Created {args.out_patch}: {len(patch_bytes)} bytes "
        f"({ratio:.1f}% of {len(new_bytes)} bytes full APK)"
    )

    if args.manifest:
        data = {"patches": []}
        if os.path.exists(args.manifest):
            with open(args.manifest, "r", encoding="utf-8") as mf:
                data = json.load(mf)
        patches = [
            p for p in data.get("patches", [])
            if not (p.get("fromVersionCode") == args.from_code and p.get("toVersionCode") == args.to_code)
        ]
        patches.append(
            {
                "fromVersionCode": args.from_code,
                "toVersionCode": args.to_code,
                "fromSha256": hashlib.sha256(old_bytes).hexdigest(),
                "toSha256": hashlib.sha256(new_bytes).hexdigest(),
                "file": os.path.basename(args.out_patch),
                "sizeBytes": len(patch_bytes),
            }
        )
        data["patches"] = patches
        with open(args.manifest, "w", encoding="utf-8") as mf:
            json.dump(data, mf, indent=2)


if __name__ == "__main__":
    main()
