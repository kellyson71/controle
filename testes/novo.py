"""Atalhos, pedidos, controle remoto, painel, compartilhar e sair. Roda depois de vertical.py 1, com a Ponte de teste pareável."""
from functools import partial
from tela import *
print = partial(print, flush=True)
P = "br.kr.controle"
def volta(): sh("input", "keyevent", "4"); time.sleep(.5)
toca("Linux"); time.sleep(2.5); foto("n0"); toca("Atalhos"); time.sleep(.9); foto("n1-atalhos"); toca("Rodar um pedido"); time.sleep(1.2); toca("Codex")
x, y = [i for i in itens() if i[2].endswith("EditText")][0][3]; sh("input", "tap", str(x), str(y)); time.sleep(.6); sh("input", "text", "lista%sos%sarquivos"); time.sleep(.3); volta(); foto("n2-pedido"); toca("Rodar"); time.sleep(2.2); foto("n3-terminal"); volta()
toca("Atalhos"); time.sleep(.8); toca("Codex remoto"); time.sleep(2.2); foto("n4-remoto"); volta()
toca("Situação do computador"); time.sleep(1.2); foto("n5-painel"); volta()
sh("am", "start", "-a", "android.intent.action.SEND", "-t", "text/plain", "--es", "android.intent.extra.TEXT", "https://example.com/", "-n", f"{P}/.Envia"); time.sleep(1.5); foto("n6-envia"); volta()
sh("am", "start", "-W", "-n", f"{P}/.MainActivity"); time.sleep(1.5); toca("Sair de tudo"); time.sleep(1); print("app na frente depois de sair:", P in sh("dumpsys", "activity", "activities").split("ResumedActivity")[1][:120])
print("falhas:", sh("logcat", "-d", "-b", "crash")[:900] or "nenhuma")
