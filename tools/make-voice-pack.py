"""Converts a Piper voice (.onnx + .onnx.json) into a sherpa-onnx voice pack folder, the same way the
sherpa-onnx project prepares its own Piper packs (metadata, tokens.txt, espeak-ng-data).
Usage: make-voice-pack.py <onnx> <onnx.json> <espeak-ng-data dir> <out dir> <readme text file>"""
import json, shutil, sys, os
import onnx
src, cfg_path, espeak, out, readme = sys.argv[1:6]
cfg = json.load(open(cfg_path, encoding="utf-8"))
os.makedirs(out, exist_ok=True)
shutil.copy(src, os.path.join(out, os.path.basename(src)))
shutil.copy(cfg_path, os.path.join(out, os.path.basename(cfg_path)))
shutil.copytree(espeak, os.path.join(out, "espeak-ng-data"), dirs_exist_ok=True)
with open(os.path.join(out, "tokens.txt"), "w", encoding="utf-8") as f:
    for s, i in cfg["phoneme_id_map"].items():
        if s == "\n" or len(s) > 1:
            continue
        f.write(f"{s} {i[0] if isinstance(i, list) else i}\n")
rate = cfg["audio"]["sample_rate"]
voice = cfg.get("lang_code") or cfg["espeak"]["voice"]
meta = {"model_type": "vits", "comment": "piper", "language": "Tamil", "voice": voice, "version": 1,
        "has_espeak": 1, "has_g2pw": 0, "n_speakers": cfg["num_speakers"], "sample_rate": 22050 if rate == 22500 else rate}
m = onnx.load(os.path.join(out, os.path.basename(src)))
while len(m.metadata_props):
    m.metadata_props.pop()
for k, v in meta.items():
    p = m.metadata_props.add(); p.key = k; p.value = str(v)
onnx.save(m, os.path.join(out, os.path.basename(src)))
shutil.copy(readme, os.path.join(out, "MODEL_CARD"))
print("pack", out, meta)
