import sys, time
from tela import *
P = sys.argv[1] if len(sys.argv) > 1 else "br.kr.controle.teste"
sh("pm", "clear", P); sh("logcat", "-c"); sh("am", "start", "-W", "-n", f"{P}/br.kr.controle.MainActivity"); time.sleep(2); foto("1-inicio")

entrar(5931); time.sleep(4); foto("2-mac"); print("textos", [i[0] for i in itens() if i[0]][:4])
n = len(eventos()); x, y = 360, 700
sh("input", "swipe", "200", "700", "400", "800", "300"); sh("input", "tap", "360", "700"); time.sleep(.5); toca("Menu"); time.sleep(.9); foto("7-menu-mac"); toca("Claude"); time.sleep(2); toca("Teclado"); time.sleep(1); foto("3-teclado"); sh("input", "text", "oi"); time.sleep(.5)
print("MAC", eventos()[:n][-3:], eventos()[n:][-16:]); sh("input", "keyevent", "4")
toca("Linux"); time.sleep(1); entrar(5932); time.sleep(4); n = len(eventos()); toca("Menu"); time.sleep(.9); foto("8-menu-pc"); toca("Claude Code"); time.sleep(2.5); print("PC", eventos()[n:]); toca("Tela"); time.sleep(3); foto("4-tela")
toca("Ajustes"); time.sleep(.9); foto("5-ajustes"); sh("input", "keyevent", "4"); time.sleep(.4); toca("Escrever"); time.sleep(.8); foto("6-texto")
print("\n".join(l for l in sh("logcat", "-d", "-b", "crash").splitlines()[:15])); print([i[0] for i in itens() if i[0]][:4])
