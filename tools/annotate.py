"""Prints probe results as GitHub annotations so they can be read through the API."""
import glob, os, re, sys
start, end = int(sys.argv[1]), int(sys.argv[2])
rows = []
if os.path.exists("out/voices.tsv"):
    for line in open("out/voices.tsv"):
        p = line.rstrip("\n").split("\t")
        name = p[0]
        info = "MISSING" if len(p) < 3 else f"tar={int(p[1])//1048576}MB unpacked={int(p[2])//1048576}MB files={p[3][:150]}"
        card = ""
        f = f"cards/{name}.txt"
        if os.path.exists(f):
            t = open(f, errors="replace").read()
            lic = [l.strip() for l in t.splitlines() if re.search(r"licen|dataset|cc[- ]by|cc0|public domain|copyright|json:", l, re.I)]
            card = " | ".join(lic)[:900]
        rows.append(f"{name} :: {info} :: {card}")
extra = []
if os.path.exists("out/indic-and-kokoro.tsv"):
    extra = [l.strip() for l in open("out/indic-and-kokoro.tsv")]
rows.append("INDIC/KOKORO ASSETS: " + "; ".join(extra)[:3000])
for r in rows[start:end]:
    print("::notice::" + r.replace("%", "%25").replace("\r", "").replace("\n", " "))
