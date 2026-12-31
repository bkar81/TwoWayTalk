"""Test only: runs the official AI4Bharat IndicTrans2 distilled CTranslate2 checkpoints (MIT) on lines.tsv.
Usage: python ct2_probe.py <IndicTrans2 repo dir> <models dir>"""
import glob, json, os, shutil, sys, time
repo, models = sys.argv[1], sys.argv[2]
sys.path.insert(0, repo)
import ctranslate2
from inference.engine import Model

CODES = {"ta": "tam_Taml", "hi": "hin_Deva", "te": "tel_Telu", "kn": "kan_Knda", "en": "eng_Latn"}
here = os.path.dirname(os.path.abspath(__file__))
cases = [l.rstrip("\n").split("\t") for l in open(os.path.join(here, "lines.tsv"), encoding="utf-8") if l.strip()]

def du(p):
    return round(sum(os.path.getsize(f) for f in glob.glob(p + "/**", recursive=True) if os.path.isfile(f)) / 1048576)

def find(kind, prefer):
    """A folder with model.bin for this direction, with vocab/ next to it."""
    hits = [os.path.dirname(f) for f in glob.glob(f"{models}/{kind}*/**/model.bin", recursive=True)]
    hits.sort(key=lambda d: (prefer not in d, d))
    if not hits:
        return None
    d = hits[0]
    if not os.path.isdir(os.path.join(d, "vocab")):
        v = glob.glob(f"{models}/{kind}*/**/vocab", recursive=True)
        if v:
            shutil.copytree(v[0], os.path.join(d, "vocab"))
    return d

info, engines = {}, {}
for kind in ("indic-en", "en-indic", "indic-indic"):
    d = find(kind, "int8")
    if d:
        info[kind] = {"dir": d.replace(models + "/", ""), "size_mb": du(d)}
        engines[kind] = Model(d, device="cpu", model_type="ctranslate2")
print("MODELS", json.dumps(info), flush=True)

def tr(kind, text, src, tgt, threads):
    m = engines[kind]
    m.translator = ctranslate2.Translator(m.ckpt_dir, device="cpu", intra_threads=threads, compute_type="int8")
    t0 = time.time()
    out = m.batch_translate([text], CODES[src], CODES[tgt])[0]
    return out, int((time.time() - t0) * 1000)

results = []
for src, tgt, text in cases:
    row = {"src": src, "tgt": tgt, "text": text}
    for threads in (4, 2):
        if tgt == "en":
            out, ms = tr("indic-en", text, src, tgt, threads); route = "direct"
        elif "indic-indic" in engines:
            out, ms = tr("indic-indic", text, src, tgt, threads); route = "direct"
        else:
            mid, ms1 = tr("indic-en", text, src, "en", threads)
            out, ms2 = tr("en-indic", mid, "en", tgt, threads); ms = ms1 + ms2; route = "via English: " + mid
        row[f"out_t{threads}"], row[f"ms_t{threads}"], row["route"] = out, ms, route
    results.append(row)
    print("ROW", json.dumps(row, ensure_ascii=False), flush=True)
