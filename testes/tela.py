"""Ajuda a testar no emulador: toca pelo texto e guarda capturas. Só usa emulator-5554."""
import os, re, subprocess, time
A = [os.path.expanduser("~/Android/Sdk/platform-tools/adb"), "-s", "emulator-5554"]
def sh(*a): return subprocess.run(A + ["shell", *a], stdin=subprocess.DEVNULL, capture_output=True, text=True, timeout=30).stdout
def itens():
    sh("uiautomator", "dump", "/sdcard/u.xml"); x = sh("cat", "/sdcard/u.xml"); r = []
    for n in re.findall(r"<node [^>]*>", x):
        g = lambda k: re.search(rf'\b{k}="([^"]*)"', n).group(1)
        a = list(map(int, re.findall(r"\d+", g("bounds")))); r.append((g("text"), g("content-desc"), g("class"), ((a[0] + a[2]) // 2, (a[1] + a[3]) // 2), g("hint") if 'hint="' in n else ""))
    return r
def acha(t):
    for i in itens():
        if t.lower() in (i[0].lower(), i[1].lower(), i[4].lower()): return i[3]
    raise SystemExit(f"não achei {t!r}: {[i[0] or i[1] for i in itens() if i[0] or i[1]]}")
def toca(t): x, y = acha(t); sh("input", "tap", str(x), str(y)); time.sleep(.5)
def foto(n): open(f"/tmp/controle-{n}.png", "wb").write(subprocess.run(A + ["exec-out", "screencap", "-p"], capture_output=True).stdout)
def entrar(porta, senha="segredo"):
    toca("Entrar")
    for _ in range(8):
        time.sleep(.6)
        if len([i for i in itens() if i[2].endswith("EditText")]) >= 4: break
    for k, v in enumerate(("Linux" if porta == 5932 else "Mac", f"10.0.2.2:{porta}", "teste", senha)):
        # O teclado empurra o painel: a posição é lida de novo a cada campo.
        x, y = [i for i in itens() if i[2].endswith("EditText")][k][3]
        sh("input", "tap", str(x), str(y)); time.sleep(.6); sh("input", "keycombination", "113", "29"); sh("input", "text", v)
    toca("Conectar")
def eventos(): return open("/tmp/controle-eventos.log").read().splitlines()
