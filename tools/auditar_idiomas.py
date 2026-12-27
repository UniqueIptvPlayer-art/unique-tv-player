#!/usr/bin/env python3
"""Lista los textos en español escritos directamente en la interfaz (Text("…"), label = "…", etc.)
que NO pasan por tr()/trf() y por tanto no se traducen al cambiar de idioma.
Uso:  python3 tools/auditar_idiomas.py            (resumen por fichero)
      python3 tools/auditar_idiomas.py -v         (con cada texto)"""
import re, sys, glob, os
ROOT = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'java', 'com', 'jyan', 'nebulatv', 'ui')
VERBOSE = '-v' in sys.argv
PAT = re.compile(r'(?:Text\(\s*|label\s*=\s*|title\s*=\s*|subtitle\s*=\s*|notify\()\s*"((?:[^"\\\n]|\\.)*)"')
ES = re.compile(r'[A-Za-zÁÉÍÓÚáéíóúñÑ]{3,}')
total = 0
for path in sorted(glob.glob(ROOT + '/**/*.kt', recursive=True)):
    src = open(path, encoding='utf-8').read()
    hits = [m.group(1) for m in PAT.finditer(src) if ES.search(m.group(1)) and '$' not in m.group(1)]
    if not hits:
        continue
    total += len(hits)
    print(f"{len(hits):4d}  {os.path.relpath(path, ROOT)}")
    if VERBOSE:
        for h in dict.fromkeys(hits):
            print("        ", h)
print(f"Total: {total} textos literales sin tr()")
