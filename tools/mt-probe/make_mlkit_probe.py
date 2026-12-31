"""Test only, run in CI: writes a debug-only probe that translates lines.tsv with ML Kit on the emulator.
Nothing here is committed into the app."""
import json, os
here = os.path.dirname(os.path.abspath(__file__))
cases = [l.rstrip("\n").split("\t") for l in open(os.path.join(here, "lines.tsv"), encoding="utf-8") if l.strip()]
items = ",\n".join(f'        Triple({json.dumps(s)}, {json.dumps(t)}, {json.dumps(x, ensure_ascii=False)})' for s, t, x in cases)
src = f'''package dev.bkar81.twowaytalk

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object MtProbe {{
    private val cases = listOf(
{items}
    )
    fun run(app: TwoWayApp) {{
        CoroutineScope(Dispatchers.Main).launch {{
            cases.flatMap {{ listOf(it.first, it.second) }}.distinct().forEach {{ l ->
                app.translate.download(l).onFailure {{ Log.e("TWT_TEST", "MT_DOWNLOAD_FAIL $l ${{it.message}}") }}
            }}
            cases.forEachIndexed {{ i, c ->
                val t0 = System.currentTimeMillis()
                val r = runCatching {{ app.translate.translate(c.third, c.first, c.second) }}
                Log.i("TWT_TEST", "MT ${{i + 1}} ${{c.first}}>${{c.second}} ${{System.currentTimeMillis() - t0}}ms " + r.getOrElse {{ "FAIL " + it.message }})
            }}
            Log.i("TWT_TEST", "MT_DONE")
        }}
    }}
}}
'''
base = "app/src/main/java/dev/bkar81/twowaytalk/"
open(base + "MtProbe.kt", "w", encoding="utf-8").write(src)
p = base + "MainActivity.kt"
s = open(p, encoding="utf-8").read()
a = '            i.getStringExtra("selftest")?.let {'
assert s.count(a) == 1
s = s.replace(a, '            if (i.getBooleanExtra("mtprobe", false)) MtProbe.run(app)\n' + a)
open(p, "w", encoding="utf-8").write(s)
print("probe written")
