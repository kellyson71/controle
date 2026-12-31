"""Rolagem fina, Abertos, terminal e conversa, com a ponte em modo de teste (127.0.0.1:8788) e o PC falso (5932)."""
import sys, threading, json, os
from tela import *
P = "br.kr.controle"
sh("pm", "clear", P); sh("logcat", "-c"); sh("settings", "put", "system", "user_rotation", "0")
sh("am", "start", "-W", "-n", f"{P}/.MainActivity"); time.sleep(1.5); toca("Linux"); time.sleep(.5); entrar(5932); time.sleep(4)
R = "/tmp/controle-rolagem.log"; n = len(open(R).read().splitlines()); e = len(eventos())
x, y = acha("Rodinha do mouse"); sh("input", "swipe", str(x), str(y), str(x), str(y + 200), "250"); time.sleep(2.5)
l = open(R).read().splitlines()[n:]; print("rolagem fina:", len(l), l[:3], "...", l[-4:]); print("cliques de rodinha (tem de ser 0):", len([z for z in eventos()[e:] if "b=8" in z or "b=16" in z]))
toca("Abertos"); time.sleep(3); foto("a1-abertos"); print("abertos:", len(itens()))
toca("Terminal") if False else None
b = [i for i in itens() if i[0] == "Terminal" and i[2].endswith("Button")]
x, y = b[-1][3]; sh("input", "tap", str(x), str(y)); time.sleep(3); foto("a2-terminal")
c = [i for i in itens() if i[2].endswith("EditText")][0][3]; sh("input", "tap", *map(str, c)); time.sleep(1); sh("input", "text", "echo%sponte-ok"); sh("input", "keyevent", "4"); time.sleep(.6); toca("Enviar"); time.sleep(2.5); foto("a3-eco"); print("eco:", any("ponte-ok" in i[0] for i in itens()))
toca("Encerrar"); toca("Encerrar mesmo?"); time.sleep(1.5)
print("falhas:", sh("logcat", "-d", "-b", "crash")[:1500] or "nenhuma")
