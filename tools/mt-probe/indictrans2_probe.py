"""Test only: runs AI4Bharat IndicTrans2 distilled models (MIT) on the lines in lines.tsv and times them."""
import json, os, sys, time, glob
import torch
from transformers import AutoModelForSeq2SeqLM, AutoTokenizer
try:
    from IndicTransToolkit.processor import IndicProcessor
except Exception:
    from IndicTransToolkit import IndicProcessor

CODES = {"ta": "tam_Taml", "hi": "hin_Deva", "te": "tel_Telu", "kn": "kan_Knda", "en": "eng_Latn"}
MODELS = {"indic-indic": "ai4bharat/indictrans2-indic-indic-dist-320M", "indic-en": "ai4bharat/indictrans2-indic-en-dist-200M"}
here = os.path.dirname(os.path.abspath(__file__))
cases = [l.rstrip("\n").split("\t") for l in open(os.path.join(here, "lines.tsv"), encoding="utf-8") if l.strip()]
ip = IndicProcessor(inference=True)
results, info = [], {}

def size_mb(repo):
    from huggingface_hub import snapshot_download
    d = snapshot_download(repo)
    total = sum(os.path.getsize(f) for f in glob.glob(d + "/**", recursive=True) if os.path.isfile(f))
    weights = sum(os.path.getsize(f) for f in glob.glob(d + "/*.safetensors") + glob.glob(d + "/*.bin"))
    return round(total / 1048576), round(weights / 1048576)

def run(model, tok, src, tgt, text, beams):
    batch = ip.preprocess_batch([text], src_lang=CODES[src], tgt_lang=CODES[tgt])
    inputs = tok(batch, truncation=True, padding="longest", return_tensors="pt", return_attention_mask=True)
    t0 = time.time()
    with torch.no_grad():
        try:
            gen = model.generate(**inputs, use_cache=True, min_length=0, max_length=128, num_beams=beams, num_return_sequences=1)
        except Exception:
            gen = model.generate(**inputs, use_cache=False, min_length=0, max_length=128, num_beams=beams, num_return_sequences=1)
    ms = int((time.time() - t0) * 1000)
    out = tok.batch_decode(gen.detach().cpu().tolist(), skip_special_tokens=True, clean_up_tokenization_spaces=True)
    return ip.postprocess_batch(out, lang=CODES[tgt])[0], ms

for name, repo in MODELS.items():
    want = [c for c in cases if (c[1] == "en") == (name == "indic-en")]
    total_mb, weights_mb = size_mb(repo)
    tok = AutoTokenizer.from_pretrained(repo, trust_remote_code=True)
    model = AutoModelForSeq2SeqLM.from_pretrained(repo, trust_remote_code=True, torch_dtype=torch.float32).eval()
    params = sum(p.numel() for p in model.parameters())
    qmodel = torch.quantization.quantize_dynamic(model, {torch.nn.Linear}, dtype=torch.qint8)
    torch.save(qmodel.state_dict(), "/tmp/q.pt")
    info[name] = {"repo": repo, "download_mb": total_mb, "weights_fp32_mb": weights_mb, "params_m": round(params / 1e6),
                  "int8_mb": round(os.path.getsize("/tmp/q.pt") / 1048576)}
    run(model, tok, want[0][0], want[0][1], want[0][2], 1)  # warm up
    for src, tgt, text in want:
        row = {"src": src, "tgt": tgt, "text": text}
        for threads in (4, 2):
            torch.set_num_threads(threads)
            row[f"beam5_fp32_t{threads}"], row[f"ms_beam5_fp32_t{threads}"] = run(model, tok, src, tgt, text, 5)
            row[f"greedy_int8_t{threads}"], row[f"ms_greedy_int8_t{threads}"] = run(qmodel, tok, src, tgt, text, 1)
        results.append(row)
        print(json.dumps(row, ensure_ascii=False), flush=True)
os.makedirs("mt-out", exist_ok=True)
json.dump({"info": info, "results": results}, open("mt-out/indictrans2.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
print(json.dumps(info))
