"""Test only: makes sample recordings with free Indic voices so they can be heard before any app change.
Piper Tamil Rasa (CC BY 4.0) and, with a Hugging Face token, AI4Bharat VITS Rasa (CC BY 4.0)."""
import json, os, subprocess, sys, time, wave
here = os.path.dirname(os.path.abspath(__file__))
out = sys.argv[1]
os.makedirs(out, exist_ok=True)
lines = [l.rstrip("\n").split("\t") for l in open(os.path.join(here, "voice-lines.tsv"), encoding="utf-8") if l.strip()]
token = os.environ.get("HF_TOKEN") or None
report = []

def secs(path):
    with wave.open(path) as w:
        return w.getnframes() / w.getframerate()

def note(msg):
    print("VOICE " + msg, flush=True)
    report.append(msg)

# 1. Piper Tamil Rasa, male and female (community voices on AI4Bharat Rasa data)
from huggingface_hub import hf_hub_download
for who in ("male", "female"):
    repo = f"tinisoft/piper-ta_IN-rasa_{who}-medium"
    try:
        onnx = hf_hub_download(repo, f"ta_IN-rasa_{who}-medium.onnx", token=token)
        hf_hub_download(repo, f"ta_IN-rasa_{who}-medium.onnx.json", token=token)
        size = round(os.path.getsize(onnx) / 1048576)
        n = 0
        for lang, text in lines:
            if lang != "ta":
                continue
            n += 1
            wav = f"{out}/piper-tamil-{who}-{n}.wav"
            t0 = time.time()
            subprocess.run(["piper", "--model", onnx, "--output_file", wav], input=text.encode(), check=True,
                           stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env={**os.environ, "OMP_NUM_THREADS": "2"})
            took = time.time() - t0
            note(f"piper-tamil-{who}-{n} OK {size}MB audio={secs(wav):.1f}s made_in={took:.1f}s text={text}")
    except Exception as e:
        note(f"piper-tamil-{who} FAIL {type(e).__name__}: {str(e)[:300]}")

# 2. AI4Bharat VITS Rasa 13 (needs the free Hugging Face token, the model page asks you to accept its terms)
if not token:
    note("vits-rasa SKIPPED: no HF_TOKEN secret yet")
else:
    try:
        import torch, soundfile as sf
        from transformers import AutoModel, AutoTokenizer
        torch.set_num_threads(2)
        repo = "ai4bharat/vits_rasa_13"
        model = AutoModel.from_pretrained(repo, trust_remote_code=True, token=token).eval()
        tok = AutoTokenizer.from_pretrained(repo, trust_remote_code=True, token=token)
        cfg = model.config.to_dict()
        params = sum(p.numel() for p in model.parameters())
        note(f"vits-rasa loaded params={params/1e6:.1f}M config_keys={sorted(k for k in cfg if 'speaker' in k or 'emotion' in k or 'style' in k)}")
        spk = cfg.get("speaker_id_map") or cfg.get("id2speaker") or cfg.get("speaker2id") or {}
        emo = cfg.get("emotion_id_map") or cfg.get("id2emotion") or cfg.get("emotion2id") or cfg.get("style_id_map") or {}
        note(f"vits-rasa speakers={json.dumps(spk)[:600]} styles={json.dumps(emo)[:400]}")
        def ids(mapping, want):
            items = mapping.items()
            res = []
            for k, v in items:
                name, idx = (k, v) if isinstance(v, int) else (v, int(k))
                if any(w in str(name).upper() for w in want):
                    res.append((str(name), idx))
            return res
        styles = ids(emo, ["CONV"]) or ids(emo, ["ALEXA"]) or [("style0", 0)]
        style = styles[0]
        for lang, tag in (("ta", ["TAM"]), ("te", ["TEL"]), ("kn", ["KAN"])):
            for name, sid in ids(spk, tag):
                n = 0
                for l2, text in lines:
                    if l2 != lang:
                        continue
                    n += 1
                    wav = f"{out}/vits-rasa-{name.lower()}-{n}.wav"
                    t0 = time.time()
                    inputs = tok(text=text, return_tensors="pt")
                    with torch.no_grad():
                        o = model(inputs["input_ids"], speaker_id=sid, emotion_id=style[1])
                    took = time.time() - t0
                    sf.write(wav, o.waveform.squeeze().cpu().numpy(), model.config.sampling_rate)
                    note(f"vits-rasa-{name.lower()}-{n} OK style={style[0]} audio={secs(wav):.1f}s made_in={took:.1f}s text={text}")
    except Exception as e:
        import traceback; traceback.print_exc()
        note(f"vits-rasa FAIL {type(e).__name__}: {str(e)[:400]}")

json.dump(report, open(f"{out}/report.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
