"""Prints a text file as GitHub notice annotations (chunked) so it can be read through the API."""
import os, sys
for path in sys.argv[1:]:
    if not os.path.exists(path):
        print(f"::notice::{path}: not found"); continue
    lines = [l.strip() for l in open(path, errors="replace") if l.strip()]
    chunks, cur = [], ""
    for l in lines[:300]:
        if len(cur) + len(l) > 3500:
            chunks.append(cur); cur = ""
        cur += l[:600] + " ⏎ "
    if cur: chunks.append(cur)
    for c in chunks[:8]:
        print(f"::notice::{os.path.basename(path)}: " + c.replace("%", "%25"))
