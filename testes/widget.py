"""Põe o widget na tela inicial do emulador-5554 e toca nos botões que não mexem no computador de verdade.
Precisa da Ponte de teste (CONTROLE_PONTE_TESTE). Nunca confirma suspender, nem bloqueia ou toca música. O print é apagado por quem roda."""
import os, re, subprocess, sys, time
A = [os.path.expanduser("~/Android/Sdk/platform-tools/adb"), "-s", "emulator-5554"]
def adb(*a): return subprocess.run(A + list(a), stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=40).stdout
def sh(*a): return adb("shell", *a)
def itens():
    sh("uiautomator", "dump", "/sdcard/u.xml"); r = []
    for n in re.findall(r"<node [^>]*>", sh("cat", "/sdcard/u.xml")):
        g = lambda k: (re.search(rf'\b{k}="([^"]*)"', n) or [0, ""])[1]; a = list(map(int, re.findall(r"\d+", g("bounds")))); r.append((g("text"), g("content-desc"), ((a[0] + a[2]) // 2, (a[1] + a[3]) // 2)))
    return r
def nomes(): return [i[0] or i[1] for i in itens() if i[0] or i[1]]
def acha(t): return next((i[2] for i in itens() if t in (i[0], i[1]) or i[0].startswith(t + "\n")), None)
def toca(t, ms=0):
    p = acha(t)
    if not p: raise SystemExit(f"não achei {t!r}: {nomes()}")
    x, y = map(str, p); sh("input", "swipe", x, y, x, y, str(ms)) if ms else sh("input", "tap", x, y)
def foto(n): open(f"/tmp/w-{n}.png", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm", "size"))[-1])
P = sys.argv[1]
if P == "1":
    sh("input", "keyevent", "3"); time.sleep(1); sh("input", "swipe", str(W // 2), str(H * 45 // 100), str(W // 2), str(H * 45 // 100), "1200"); time.sleep(1); foto("menu"); print(nomes()); toca("Widgets"); time.sleep(2.5)
    b = next((i for i in itens() if "earch" in i[0] or "esquis" in i[0]), None)
    if b: sh("input", "tap", *map(str, b[2])); time.sleep(1); sh("input", "text", "Controle"); time.sleep(2)
    foto("lista"); print(nomes())
else:
    def recado(): return [n for n in nomes() if n][:14]
    foto("1"); print("inicial:", recado()); toca("Atualizar"); time.sleep(13); foto("2"); print("atualizado:", recado())
    toca("Suspender o CachyOS"); time.sleep(1.5); foto("3"); print("certeza:", recado()); time.sleep(7); print("venceu:", recado())
    toca("Print para o celular"); time.sleep(12); foto("4"); print("print:", recado()); print(sh("ls", "-la", "/sdcard/Download"))
    toca("Escolher Mac"); time.sleep(13); foto("5"); print("mac:", recado())
print("falhas:", sh("logcat", "-d", "-b", "crash")[:700] or "nenhuma", "|", sh("logcat", "-d", "-s", "AppWidgetHostView:W")[-400:])
