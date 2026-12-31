"""Converte SVG (logos do lobe-icons/simple-icons e ícones do Lucide) em VectorDrawable. Uso: icones.py <pasta>"""
import re, sys, os
import xml.etree.ElementTree as ET
P, R = sys.argv[1], os.path.join(os.path.dirname(__file__), "../app/src/main/res/drawable")
LOGOS = {"claude": ("lobe-claude-color", None), "claude_code": ("lobe-claudecode-color", None), "codex": ("lobe-codex-color", None), "openai": ("lobe-openai", "#FFFFFF"),
         "apple": ("apple", "#FFFFFF"), "cachyos": ("cachyos", "#00CCB1"), "kitty": ("kitty", "#FFFFFF"), "iterm": ("iterm2", "#FFFFFF"), "chrome": ("chrome", "#FFFFFF"), "tailscale": ("tailscale", "#FFFFFF"), "antigravity": ("antigravity", "#FFFFFF"), "discord": ("discord", "#5865F2"), "spotify": ("spotify", "#1ED760"), "whatsapp": ("whatsapp", "#25D366")}
def grava(nome, corpo): open(f"{R}/{nome}.xml", "w").write(f'<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">\n{corpo}</vector>\n')
def sep(d): return re.sub(r"([aA])([^a-zA-Z]*)", lambda m: m[1] + arco(m[2]), d)
def arco(s):
    # O Android não entende as bandeiras do arco coladas ("012.2"): separa as sete partes.
    o = []; i = 0; k = 0
    while i < len(s):
        if s[i] in " ,\n": i += 1; continue
        if k % 7 in (3, 4): o.append(s[i]); i += 1
        else: m = re.match(r"-?(?:\d*\.\d+|\d+\.?)(?:e-?\d+)?", s[i:]); o.append(m[0]); i += len(m[0])
        k += 1
    return " ".join(o) + " "
for nome, (arq, cor) in LOGOS.items():
    c = ""
    for e in ET.parse(f"{P}/{arq}.svg").getroot():
        if not e.tag.endswith("}path"): continue
        f = e.get("fill"); par = ' android:fillType="evenOdd"' if e.get("fill-rule") == "evenodd" or arq == "lobe-openai" else ""; d = sep(e.get("d"))
        if nome == "codex" and f == "#fff": continue
        if f and f.startswith("url"): c += f'<path android:pathData="{d}"{par}><aapt:attr name="android:fillColor"><gradient android:type="linear" android:startX="12" android:startY="3" android:endX="12" android:endY="21"><item android:offset="0" android:color="#B1A7FF"/><item android:offset="0.5" android:color="#7A9DFF"/><item android:offset="1" android:color="#3941FF"/></gradient></aapt:attr></path>\n'
        else: c += f'<path android:pathData="{d}" android:fillColor="{cor or f}"{par}/>\n'
    grava("logo_" + nome, c)
for arq in sorted(os.listdir(f"{P}/luc")):
    c = ""
    for e in ET.parse(f"{P}/luc/{arq}").getroot():
        t = e.tag.split("}")[1]; g = lambda k: float(e.get(k, 0))
        if t == "path": d = sep(e.get("d"))
        elif t == "line": d = f"M{g('x1')},{g('y1')}L{g('x2')},{g('y2')}"
        elif t == "circle": x, y, r = g("cx"), g("cy"), g("r"); d = f"M{x-r},{y}a{r},{r} 0 1 0 {2*r},0a{r},{r} 0 1 0 {-2*r},0"
        elif t == "rect": x, y, w, h, r = g("x"), g("y"), g("width"), g("height"), g("rx"); d = f"M{x+r},{y}h{w-2*r}a{r},{r} 0 0 1 {r},{r}v{h-2*r}a{r},{r} 0 0 1 {-r},{r}h{-(w-2*r)}a{r},{r} 0 0 1 {-r},{-r}v{-(h-2*r)}a{r},{r} 0 0 1 {r},{-r}z"
        elif t == "polyline": n = re.findall(r"-?[\d.]+", e.get("points")); d = "M" + "L".join(f"{n[i]},{n[i+1]}" for i in range(0, len(n), 2))
        else: raise SystemExit(f"{arq}: {t}")
        c += f'<path android:pathData="{d}" android:strokeColor="#F4F1FA" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round"/>\n'
    grava("ic_" + arq[:-4].replace("-", "_"), c)
