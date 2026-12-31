"""Painel, processos, arquivos e agentes. Uso: painel.py 1 (painel e rede), 2 (arquivos), 3 (agentes). Roda depois de vertical.py 1.
O Wi-Fi vai só até a confirmação: a Ponte de teste age no computador de verdade."""
import json, subprocess, sys, threading
from functools import partial
from tela import *
print = partial(print, flush=True); P = "br.kr.controle"; PARTE = sys.argv[1]
def volta(): sh("input", "keyevent", "4"); time.sleep(.6)
def textos(): return [i[0] or i[1] for i in itens()]
if PARTE == "1":
    foto("p0-topo"); toca("Painel do computador"); time.sleep(.25); foto("p1-entrando"); time.sleep(1.6); foto("p1-painel")
    x, y = [i for i in itens() if i[0].startswith("Wi-Fi") or i[1].startswith("Wi-Fi")][0][3]; sh("input", "tap", str(x), str(y)); time.sleep(1.2); foto("p2-wifi"); print("wifi pede certeza:", "Manter ligado" in textos()); toca("Manter ligado"); time.sleep(.8)
    print("wifi segue ligado:", subprocess.run(["nmcli", "-t", "radio", "wifi"], capture_output=True, text=True).stdout.strip())
    toca("Painel do computador"); time.sleep(1.5); toca("Processos"); time.sleep(2); foto("p3-processos"); volta()
if PARTE == "2":
    toca("Atalhos"); time.sleep(1); foto("p4-atalhos"); toca("Baixar arquivo"); time.sleep(3); foto("p5-arquivos")
    ts = itens(); alvo = [i for i in ts if i[1].startswith("ct-baixar")]; print("na lista:", len(alvo)); x, y = alvo[0][3]; sh("input", "tap", str(x), str(y)); time.sleep(2); foto("p6-baixou"); print("baixou:", "Baixado. Toque para abrir" in textos()); print(sh("md5sum", "/sdcard/Download/ct-baixar.bin").split()[:1]); volta()
if PARTE == "3":
    sh("appops", "set", P, "MANAGE_EXTERNAL_STORAGE", "allow"); sh("pm", "grant", P, "android.permission.POST_NOTIFICATIONS"); sh("sh", "-c", "'head -c 3000000 /dev/zero > /sdcard/Download/ct-lixo.bin; head -c 1000 /dev/zero > /sdcard/Download/ct-fica.bin'")
    def cel(*a): r = subprocess.run(["python3", "../ponte/ponte.py", "cel", *a], capture_output=True, text=True, env={**os.environ, "CONTROLE_PONTE_TESTE": "/tmp/ct-ponte"}); return (r.stdout + r.stderr).strip()
    print("desligado:", cel("espaco")); toca("Ajustes"); time.sleep(1.2); foto("p7-ajustes")
    for _ in range(3):
        v = [i for i in itens() if i[0].startswith("Agentes no celular")]
        if v: break
        sh("input", "swipe", "360", "1300", "360", "500", "300"); time.sleep(.8)
    sh("input", "tap", *map(str, v[0][3])); time.sleep(1.2); foto("p8-agentes"); toca("Ligar por 1 hora"); time.sleep(2.5)
    print("espaco:", cel("espaco").splitlines()[:3]); print("maiores:", cel("maiores", "2").splitlines()); print("baixar:", cel("baixar", "Download/ct-fica.bin")); print("fora:", cel("pasta", "/data/data")); print("escapa:", cel("baixar", "../../../data/system/x"))
    for sim in (False, True):
        r = []; t = threading.Thread(target=lambda: r.append(cel("apagar", "Download/ct-lixo.bin"))); t.start(); time.sleep(1.5); sh("cmd", "statusbar", "expand-notifications"); time.sleep(1.2); foto("p9-aviso")
        x = [i for i in itens() if i[0].startswith("Apagar 1")]; sh("input", "tap", *map(str, x[0][3])); time.sleep(1.8); foto("p10-pergunta"); toca("Apagar de vez" if sim else "Não apagar"); t.join(20); print("sim" if sim else "não", r, "| existe:", bool(sh("ls", "/sdcard/Download/ct-lixo.bin").strip()))
    sh("cmd", "statusbar", "collapse"); time.sleep(.5); sh("am", "start", "-n", f"{P}/.MainActivity"); time.sleep(1); toca("Sair de tudo"); time.sleep(1.5); print("depois de sair:", cel("espaco")); sh("rm", "-f", "/sdcard/Download/ct-fica.bin")
print("falhas:", sh("logcat", "-d", "-b", "crash")[:900] or "nenhuma")
