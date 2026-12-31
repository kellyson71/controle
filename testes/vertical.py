"""Percorre a interface em pé e deitada, com o PC falso (5932) e o Mac falso (5931).
Uso: vertical.py 1 (entrada e botões) ou vertical.py 2 (tela, menus e giro; continua de onde a 1 parou)."""
import sys
from functools import partial
from tela import *
print = partial(print, flush=True)
PARTE = sys.argv[1] if len(sys.argv) > 1 else "12"
P = "br.kr.controle"
def novos(n): return [e for e in eventos()[n:]]
if "1" in PARTE:
    sh("pm", "clear", P); sh("logcat", "-c"); sh("settings", "put", "system", "accelerometer_rotation", "0"); sh("settings", "put", "system", "user_rotation", "0")
    sh("am", "start", "-W", "-n", f"{P}/.MainActivity"); time.sleep(1.5); toca("Linux"); time.sleep(.5); entrar(5932); time.sleep(3.5); foto("v1-pad")
    n = len(eventos()); x, y = acha("Rodinha do mouse"); sh("input", "swipe", str(x), str(y), str(x), str(y + 200), "400"); time.sleep(.6); print("roda p/ baixo:", novos(n)[:4], len(novos(n)))
    n = len(eventos()); x, y = acha("Rodinha do mouse"); sh("input", "swipe", "300", str(y), "300", str(y), "700"); time.sleep(.3); print("toque longo = direito (4):", novos(n))
    n = len(eventos()); x, y = acha("Setas"); sh("input", "tap", str(x), str(y + 34)); sh("input", "tap", str(x - 70), str(y)); time.sleep(.3); print("setas baixo, esquerda:", novos(n))
    n = len(eventos()); toca("Esc"); toca("Enter"); print("esc, enter:", novos(n))
    n = len(eventos()); sh("input", "keyevent", "24"); time.sleep(.3); foto("v2-volume"); print("volume:", novos(n))
if "2" in PARTE:
    toca("Tela"); time.sleep(2); foto("v3-tela"); foto("v3-tela"); toca("Ampliar"); time.sleep(1.2); foto("v4-lupa")
    n = len(eventos()); sh("input", "tap", "200", "700"); time.sleep(.3); print("tocar na imagem clica ali:", novos(n)); n = len(eventos()); sh("input", "swipe", "500", "900", "200", "700", "300"); time.sleep(.4); foto("v4b-passeio"); print("arrastar ampliado não mexe no mouse:", novos(n)); toca("Ampliar"); time.sleep(.6)
    toca("Situação do computador"); time.sleep(1.2); foto("v5b-pc"); sh("input", "keyevent", "4"); time.sleep(.4)
    toca("Atalhos"); time.sleep(.9); foto("v5-menu"); sh("input", "keyevent", "4"); time.sleep(.4)
    sh("settings", "put", "system", "user_rotation", "1"); time.sleep(2); foto("v6-deitado"); sh("settings", "put", "system", "user_rotation", "0"); time.sleep(1.5)
    toca("Teclado"); time.sleep(1); foto("v7-teclado"); sh("input", "keyevent", "4"); time.sleep(.6); foto("v8-volta")
    toca("Ajustes"); time.sleep(.9); foto("v9-ajustes"); sh("input", "keyevent", "4"); time.sleep(.5); toca("Mac"); time.sleep(1.2); foto("v10-mac")
print("falhas:", sh("logcat", "-d", "-b", "crash")[:900] or "nenhuma")
