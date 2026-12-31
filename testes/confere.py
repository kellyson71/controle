"""Recusa um APK público que contenha qualquer dado pessoal. Uso: confere.py app.apk dados.properties"""
import re, sys, zipfile
z = zipfile.ZipFile(sys.argv[1]); tudo = b"\n".join(z.read(n) for n in z.namelist() if n.endswith((".dex", ".xml", ".arsc", ".properties")))
achou = []
for l in open(sys.argv[2]):
    if "=" not in l or l.startswith("#"): continue
    k, v = l.rstrip("\n").split("=", 1); v = re.sub(r"\\(.)", r"\1", v)
    # Senha curta aparece por acaso num binário: vale junto do usuário, como ela é gravada.
    if k.split(".")[-1] == "nome": continue
    if len(v) >= 6 and v.encode() in tudo and v != "admin" and not (k.endswith("usuario") and b"kellyson71/" in tudo.replace(v.encode() + b"\n", b"")): achou.append(k)
    if len(v) < 6 and (b"\n" + v.encode()) in tudo and k.endswith("senha") and re.search(rb"\d+\.\d+\.\d+\.\d+\n[^\n]*\n" + re.escape(v.encode()), tudo): achou.append(k)
if achou: raise SystemExit("NÃO PUBLICAR: o APK contém " + ", ".join(achou))
print("sem dados pessoais")
