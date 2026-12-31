"""Turns Gradle errors from a build log into GitHub annotations so they can be read through the API."""
import re, sys
lines = open(sys.argv[1], errors="replace").read().splitlines()
keep = []
for i, l in enumerate(lines):
    if re.match(r"^e: ", l) or "What went wrong" in l or re.search(r"\bERROR\b|error:|FAILURE:|Could not|Unresolved|> Task .* FAILED", l):
        keep.append(l.strip())
        if "What went wrong" in l:
            keep.extend(x.strip() for x in lines[i + 1:i + 12])
seen, out = set(), []
for k in keep:
    k = re.sub(r"file:///home/runner/work/[^/]+/[^/]+/", "", k)
    if k and k not in seen:
        seen.add(k); out.append(k)
chunks, cur = [], ""
for k in out[:400]:
    if len(cur) + len(k) > 3500:
        chunks.append(cur); cur = ""
    cur += k + " ⏎ "
if cur: chunks.append(cur)
for c in chunks[:10]:
    print("::error::" + c.replace("%", "%25"))
if not chunks:
    print("::error::no error lines found; last lines: " + " ⏎ ".join(lines[-30:]).replace("%", "%25"))
