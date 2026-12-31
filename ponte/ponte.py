#!/usr/bin/env python3
"""Ponte do Controle: roda no Mac e no CachyOS e atende só o celular, pelo Tailscale.
Rolagem fina, janelas abertas, sessões de agentes, terminais (tmux), situação da máquina, volume, brilho, energia,
área de transferência, arquivos vindos do celular e pausa do Tailscale em chamadas do Discord.
Uso: ponte.py            serve
     ponte.py parear     libera um novo pareamento por 24 h
     ponte.py celular redmi-13c   diz qual aparelho do Tailscale pode entrar
     ponte.py pausa 60   desliga o Tailscale por 60 min (0 religa)"""
import base64, tempfile, shlex, select, queue, ctypes, ctypes.util, glob, hmac, json, os, re, secrets, shutil, socket, struct, subprocess, sys, threading, time
from urllib.parse import unquote
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
MAC = sys.platform == "darwin"; CASA = os.path.expanduser("~"); PORTA = 8788
PASTA = os.path.join(CASA, ".local/share/controle-ponte"); CONF = os.path.join(PASTA, "ponte.json"); trava = threading.RLock()
TS = "/Applications/Tailscale.app/Contents/MacOS/Tailscale" if MAC else "/usr/bin/tailscale"
# Só para testes/ponte: atende em 127.0.0.1, sem conferir o aparelho, sem tocar no Tailscale e com configuração à parte.
TESTE = os.environ.get("CONTROLE_PONTE_TESTE")
if TESTE: PASTA = TESTE; CONF = os.path.join(PASTA, "ponte.json")

# O programa do Tailscale no Mac só responde como comando, fora do terminal, com esta variável.
os.environ["TAILSCALE_BE_CLI"] = "1"
def roda(*a, t=8, **k): return subprocess.run(a, capture_output=True, text=True, timeout=t, stdin=subprocess.DEVNULL, **k)
def conf(**muda):
    with trava:
        try: d = json.load(open(CONF))
        except (OSError, ValueError): d = {}
        if muda:
            d.update(muda); os.makedirs(PASTA, 0o700, exist_ok=True); f = os.open(CONF + ".n", os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
            with os.fdopen(f, "w") as x: json.dump(d, x)
            os.replace(CONF + ".n", CONF)
        return d
def meu_ip():
    r = roda(TS, "ip", "-4").stdout.split(); return r[0] if r and re.fullmatch(r"100(\.\d+){3}", r[0]) else None

# ---- rolagem em pontos da tela, como a de um touchpad
class Rolagem:
    """Mac: evento contínuo do CoreGraphics. CachyOS: ponteiro virtual do Wayland com origem "dedo",
    porque o Hyprland junta em degraus a rolagem fina que vem de uma rodinha (emulate_discrete_scroll)."""
    def __init__(s): s.x = s.y = 0.0; s.w = None; s.cg = None
    def abre(s):
        with trava:
            if not MAC: return bool(s.w) or s.wayland()
            c = ctypes.CDLL("/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices")
            c.CGPreflightPostEventAccess.restype = ctypes.c_bool
            if not c.CGPreflightPostEventAccess(): return False
            c.CGEventCreateScrollWheelEvent2.restype = ctypes.c_void_p; c.CGEventCreateScrollWheelEvent2.argtypes = [ctypes.c_void_p, ctypes.c_uint32, ctypes.c_uint32, ctypes.c_int32, ctypes.c_int32, ctypes.c_int32]
            c.CGEventPost.argtypes = [ctypes.c_uint32, ctypes.c_void_p]; c.CFRelease.argtypes = [ctypes.c_void_p]; s.cg = c; return True
    def wayland(s):
        for f in sorted(glob.glob(f"/run/user/{os.getuid()}/wayland-*[0-9]")):
            w = socket.socket(socket.AF_UNIX); w.settimeout(2)
            try:
                w.connect(f); w.sendall(struct.pack("=IIIIII", 1, 12 << 16 | 1, 2, 1, 12 << 16, 3)); b = b""; nome = 0
                while True:
                    while len(b) < 8 or len(b) < struct.unpack_from("=I", b, 4)[0] >> 16:
                        x = w.recv(65536)
                        if not x: raise OSError("fechou")
                        b += x
                    o, t = struct.unpack_from("=II", b); c = b[8:t >> 16]; b = b[t >> 16:]
                    if o == 2 and t & 65535 == 0:
                        n, k = struct.unpack_from("=II", c)
                        if c[8:8 + k - 1] == b"zwlr_virtual_pointer_manager_v1": nome = n
                    elif o == 3: break
                if not nome: raise OSError("sem ponteiro virtual")
                i = b"zwlr_virtual_pointer_manager_v1\0"; c = struct.pack("=II", nome, len(i)) + i + b"\0" * (-len(i) % 4) + struct.pack("=II", 1, 4)
                w.sendall(struct.pack("=II", 2, len(c) + 8 << 16) + c + struct.pack("=IIII", 4, 16 << 16, 0, 5)); w.setblocking(False); s.w = w; return True
            except (OSError, struct.error): w.close()
        return False
    def pede(s, *ms):
        b = b"".join(struct.pack("=II" + "Iii"[:len(a)], 5, 8 + 4 * len(a) << 16 | op, *a) for op, *a in ms)
        try:
            try:
                while s.w.recv(4096): pass
                raise OSError("fechou")
            except BlockingIOError: pass
            s.w.sendall(b)
        except OSError: s.w.close(); s.w = None
    def rola(s, dx, dy):
        """Positivo desce a página e vai para a direita."""
        with trava:
            if s.cg:
                s.x += dx; s.y += dy; x = int(s.x); y = int(s.y); s.x -= x; s.y -= y
                if x or y:
                    e = s.cg.CGEventCreateScrollWheelEvent2(None, 0, 2, -y, -x, 0)
                    if e: s.cg.CGEventPost(0, e); s.cg.CFRelease(e)
            elif s.w or s.wayland():
                t = int(time.monotonic() * 1000) & 0xffffffff; ms = [(5, 1)]
                if dy: ms.append((3, t, 0, int(dy * 256)))
                if dx: ms.append((3, t, 1, int(dx * 256)))
                s.pede(*ms, (4,))
    def para(s):
        with trava:
            if s.w: t = int(time.monotonic() * 1000) & 0xffffffff; s.pede((5, 1), (6, t, 0), (6, t, 1), (4,))
ROLA = Rolagem()

# ---- janelas
def hypr(*a):
    e = dict(os.environ); i = sorted(glob.glob(f"/run/user/{os.getuid()}/hypr/*/"), key=os.path.getmtime)
    if i: e["HYPRLAND_INSTANCE_SIGNATURE"] = os.path.basename(i[-1][:-1])
    return roda("hyprctl", *a, env=e).stdout
JXA = """ObjC.import("AppKit"); ObjC.import("CoreGraphics"); var f=$.NSScreen.mainScreen.frame.size, r={};
ObjC.deepUnwrap(ObjC.castRefToObject($.CGWindowListCopyWindowInfo(17,0))).forEach(w=>{var b=w.kCGWindowBounds,p=w.kCGWindowOwnerPID; if(w.kCGWindowLayer==0&&!r[p]&&b.Width>200&&b.Height>150)r[p]=[b.X/f.width,b.Y/f.height,b.Width/f.width,b.Height/f.height]});
JSON.stringify(ObjC.unwrap($.NSWorkspace.sharedWorkspace.runningApplications).filter(a=>a.activationPolicy==0).map(a=>({id:ObjC.unwrap(a.bundleIdentifier)||"",app:ObjC.unwrap(a.localizedName),titulo:"",ativo:a.active,area:r[a.processIdentifier]||null})))"""
def janelas():
    """area: posição da janela em frações da tela, para o celular aproximar nela."""
    try:
        if MAC: return [j for j in json.loads(roda("osascript", "-l", "JavaScript", "-e", JXA).stdout) if j["id"]]
        ms = {m["id"]: (m["x"], m["y"], m["width"] / m["scale"], m["height"] / m["scale"]) for m in json.loads(hypr("monitors", "-j"))}
        def area(c):
            m = ms.get(c["monitor"]); return m and [(c["at"][0] - m[0]) / m[2], (c["at"][1] - m[1]) / m[3], c["size"][0] / m[2], c["size"][1] / m[3]]
        return [{"id": c["address"], "app": c["class"], "titulo": c["title"], "ativo": c["focusHistoryID"] == 0, "area": area(c)} for c in sorted(json.loads(hypr("clients", "-j")), key=lambda c: c["focusHistoryID"]) if c["mapped"] and c["class"]]
    except (ValueError, KeyError, subprocess.SubprocessError): return []
def focar(i):
    if i not in [j["id"] for j in janelas()]: raise ValueError("Essa janela já fechou")
    if MAC: return roda("open", "-b", i).returncode == 0
    r = hypr("dispatch", "focuswindow", "address:" + i)
    if "ok" not in r: r = hypr("dispatch", f'hl.dsp.focus({{ window = "address:{i}" }})')
    return "ok" in r

# ---- situação: bateria, uso, som, brilho e música
def grafico():
    """Variáveis da sessão gráfica: a Ponte começa junto com o usuário, às vezes antes dela."""
    e = dict(os.environ)
    if not MAC:
        w = sorted(glob.glob(f"/run/user/{os.getuid()}/wayland-*[0-9]")); e.setdefault("XDG_RUNTIME_DIR", f"/run/user/{os.getuid()}"); e.setdefault("DISPLAY", ":0")
        if w: e["WAYLAND_DISPLAY"] = os.path.basename(w[0])
    return e
def le(f, padrao=""):
    try: return open(f).read().strip()
    except OSError: return padrao
giro = {}
def uso():
    if MAC:
        try: return min(100, round(sum(float(x.replace(",", ".")) for x in roda("ps", "-A", "-o", "%cpu=").stdout.split()) / os.cpu_count()))
        except ValueError: return None
    v = list(map(int, le("/proc/stat").splitlines()[0].split()[1:9])); n = (sum(v), v[3] + v[4]); a = giro.get("cpu"); giro["cpu"] = n
    if not a or n[0] - a[0] < 20: time.sleep(.25); a = n; v = list(map(int, le("/proc/stat").splitlines()[0].split()[1:9])); n = (sum(v), v[3] + v[4]); giro["cpu"] = n
    return round(100 * (1 - (n[1] - a[1]) / max(1, n[0] - a[0])))
def memoria():
    if MAC:
        v = roda("vm_stat").stdout; p = int(re.search(r"page size of (\d+)", v).group(1)); q = lambda k: int(re.search(k + r":\s+(\d+)", v).group(1)) * p
        return round(100 * (q("Anonymous pages") + q("Pages wired down") + q("Pages occupied by compressor")) / int(roda("sysctl", "-n", "hw.memsize").stdout))
    m = dict(l.split(":") for l in le("/proc/meminfo").splitlines()); q = lambda k: int(m[k].split()[0]); return round(100 * (1 - q("MemAvailable") / q("MemTotal")))
def bateria():
    if MAC:
        r = roda("pmset", "-g", "batt").stdout; m = re.search(r"(\d+)%; ([^;]+)", r); return {"bateria": int(m.group(1)), "carregando": "AC Power" in r} if m else {}
    for b in glob.glob("/sys/class/power_supply/BAT*"): return {"bateria": int(le(b + "/capacity", "0")), "carregando": le(b + "/status") != "Discharging"}
    return {}
def som():
    if MAC:
        v = roda("osascript", "-e", "output volume of (get volume settings) & output muted of (get volume settings)").stdout.strip().split(", "); return {"volume": int(v[0]), "mudo": v[1] == "true"} if v[0].isdigit() else {}
    m = re.search(r"([\d.]+)(.*)", roda("wpctl", "get-volume", "@DEFAULT_AUDIO_SINK@").stdout); return {"volume": round(float(m.group(1)) * 100), "mudo": "MUTED" in m.group(2)} if m else {}
def tela_mac():
    d = ctypes.CDLL("/System/Library/PrivateFrameworks/DisplayServices.framework/DisplayServices"); d.DisplayServicesSetBrightness.argtypes = [ctypes.c_uint32, ctypes.c_float]
    return d, ctypes.CDLL("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics").CGMainDisplayID()
def brilho():
    if MAC:
        d, t = tela_mac(); f = ctypes.c_float(); return {"brilho": round(f.value * 100)} if d.DisplayServicesGetBrightness(t, ctypes.byref(f)) == 0 else {}
    for b in glob.glob("/sys/class/backlight/*"): return {"brilho": round(100 * int(le(b + "/brightness", "0")) / int(le(b + "/max_brightness", "1")))}
    return {}
def musica():
    if MAC or not shutil.which("playerctl"): return {}
    r = roda("playerctl", "-p", "spotify,%any", "metadata", "--format", "{{status}}\t{{title}}\t{{artist}}").stdout.strip("\n").split("\t")
    return {"musica": r[1], "artista": r[2], "tocando": r[0] == "Playing"} if len(r) == 3 and r[1] else {}
def painel():
    r = {}
    for k, f in (("cpu", uso), ("memoria", memoria), ("", bateria), ("", som), ("", brilho), ("", musica), ("", rede)):
        try: v = f(); r.update({k: v} if k else v)
        except Exception as e: print("painel:", f.__name__, type(e).__name__, flush=True)
    if not MAC and (c := sorted(glob.glob("/sys/class/hwmon/hwmon*/name"), key=lambda n: le(n) != "coretemp")) and le(c[0]) == "coretemp": r["graus"] = int(le(os.path.dirname(c[0]) + "/temp1_input", "0")) // 1000
    r["macs"] = placas(); return r
def ajusta(d):
    if "volume" in d:
        v = max(0, min(100, int(d["volume"])))
        if MAC: roda("osascript", "-e", f"set volume output volume {v} without output muted")
        else: roda("wpctl", "set-volume", "@DEFAULT_AUDIO_SINK@", f"{v}%"); roda("wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", "0")
    if "mudo" in d:
        if MAC: roda("osascript", "-e", "set volume output muted " + ("true" if d["mudo"] else "false"))
        else: roda("wpctl", "set-mute", "@DEFAULT_AUDIO_SINK@", "1" if d["mudo"] else "0")
    if "brilho" in d:
        v = max(3, min(100, int(d["brilho"])))
        if MAC: t = tela_mac(); t[0].DisplayServicesSetBrightness(t[1], v / 100)
        else: roda("brightnessctl", "set", f"{v}%")
    return {"ok": True}
MIDIA = 'ObjC.import("AppKit"); ObjC.import("CoreGraphics"); [0xa00,0xb00].forEach(f=>$.CGEventPost(0,$.NSEvent.otherEventWithTypeLocationModifierFlagsTimestampWindowNumberContextSubtypeData1Data2(14,{x:0,y:0},f,0,0,$(),8,(%d<<16)|f,-1).CGEvent))'
def toca(a):
    if a not in ("tocar", "proxima", "anterior"): raise ValueError("Ação desconhecida")
    if MAC: r = roda("osascript", "-l", "JavaScript", "-e", MIDIA % {"tocar": 16, "proxima": 17, "anterior": 18}[a])
    else: r = roda("playerctl", "-p", "spotify,%any", {"tocar": "play-pause", "proxima": "next", "anterior": "previous"}[a])
    return {"ok": r.returncode == 0}

# ---- energia: suspender, bloquear e acordar a outra máquina pela rede de casa
def placas():
    """Endereços físicos das placas de rede: é por eles que a outra máquina acorda esta."""
    if MAC: return re.findall(r"ether ([0-9a-f:]{17})", roda("ifconfig", "en0").stdout)
    return [le(d + "/address") for d in glob.glob("/sys/class/net/*") if os.path.exists(d + "/device")]
def acordar(macs):
    ms = [bytes.fromhex(m.replace(":", "")) for m in macs[:6] if re.fullmatch(r"([0-9a-f]{2}:){5}[0-9a-f]{2}", m)]
    if not ms: raise ValueError("Ainda não sei o endereço desse computador. Conecte nele uma vez")
    foi = 0
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as x: x.connect(("192.0.2.1", 9)); eu = x.getsockname()[0]
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as x:
        x.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1); x.bind((eu, 0))
        for _ in range(6):
            for m in ms:
                # A proteção de rede local do macOS barra o 255.255.255.255 vindo de um serviço, mas não o da própria rede.
                for d in (eu.rsplit(".", 1)[0] + ".255", "255.255.255.255"):
                    try: x.sendto(b"\xff" * 6 + m * 16, (d, 9)); foi += 1
                    except OSError: pass
            time.sleep(.25)
    if not foi: raise ValueError("Este computador não conseguiu falar com a rede de casa")
    return {"ok": True}
def sistema(*a):
    """systemctl; sem permissão pela sessão, tenta sudo sem senha."""
    r = roda("systemctl", "--no-ask-password", *a)
    if r.returncode: r = roda("sudo", "-n", "systemctl", *a)
    if r.returncode: print("energia:", r.stderr.strip()[:200], flush=True)
def energia(a):
    if a == "bloquear":
        if MAC: ctypes.CDLL("/System/Library/PrivateFrameworks/login.framework/Versions/Current/login").SACLockScreenImmediate()
        else:
            for l in roda("loginctl", "list-sessions", "--no-legend").stdout.splitlines():
                if "seat0" in l.split(): roda("loginctl", "lock-session", l.split()[0])
    elif a == "apagar":
        if MAC: roda("pmset", "displaysleepnow")
        elif "ok" not in hypr("dispatch", "dpms", "off"): hypr("dispatch", 'hl.dsp.dpms({ action = "disable" })')
    elif a == "acender":
        if MAC: subprocess.Popen(["caffeinate", "-u", "-t", "3"])
        elif "ok" not in hypr("dispatch", "dpms", "on"): hypr("dispatch", 'hl.dsp.dpms({ action = "enable" })')
    # O Mac fica de fora: é ele que acorda o PC, e reiniciado ele para na tela de senha do disco.
    elif a in ("suspender", "desligar", "reiniciar") and not MAC: threading.Timer(1, sistema, ({"suspender": "suspend", "desligar": "poweroff", "reiniciar": "reboot"}[a],)).start()
    else: raise ValueError("Este computador não aceita isso")
    return {"ok": True}

# ---- área de transferência e arquivos do celular
RECEBIDOS = os.path.join(CASA, "Do celular")
def pega():
    r = subprocess.run(["pbpaste"] if MAC else ["wl-paste", "--no-newline", "--type", "text"], capture_output=True, timeout=5, stdin=subprocess.DEVNULL, env={**grafico(), "LC_CTYPE": "UTF-8"})
    return r.stdout[:1 << 20].decode("utf-8", "replace") if r.returncode == 0 else ""
def poe(dados, tipo=""):
    # O wl-copy continua vivo segurando o conteúdo: não pode herdar uma saída que alguém espera fechar.
    subprocess.run(["pbcopy"] if MAC else ["wl-copy", *(["--type", tipo] if tipo else [])], input=dados, timeout=8, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env={**grafico(), "LC_CTYPE": "UTF-8"})
def poe_imagem(f, tipo):
    if MAC: return roda("osascript", "-e", "on run a", "-e", "set the clipboard to (read (POSIX file (item 1 of a)) as " + ("«class PNGf»" if tipo == "image/png" else "JPEG picture") + ")", "-e", "end run", f).returncode == 0
    with open(f, "rb") as x: poe(x.read(), tipo)
    return True
def abrir(u):
    if not re.match(r"https?://[^\s]+$", u): raise ValueError("Isso não é um link")
    subprocess.Popen(["open" if MAC else "/usr/bin/xdg-open", u], stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, env=grafico(), start_new_session=True); return {"ok": True}
def nome_livre(n):
    n = re.sub(r"[^\w .()+-]", "_", os.path.basename(n)).strip(". ")[-120:] or "arquivo"; os.makedirs(RECEBIDOS, exist_ok=True); b, e = os.path.splitext(n); k = 1; f = os.path.join(RECEBIDOS, n)
    while os.path.exists(f): k += 1; f = os.path.join(RECEBIDOS, f"{b} ({k}){e}")
    return f

# ---- rede e processos
def wifi_mac():
    m = re.search(r"Wi-Fi\nDevice: (\w+)", roda("networksetup", "-listallhardwareports").stdout); return m.group(1) if m else "en0"
def rede():
    if MAC: return {"wifi": roda("networksetup", "-getairportpower", wifi_mac()).stdout.strip().endswith("On")}
    r = {"wifi": roda("nmcli", "-t", "radio", "wifi").stdout.strip() == "enabled"}
    for l in roda("nmcli", "-t", "-f", "TYPE,NAME", "con", "show", "--active").stdout.splitlines():
        if l.startswith("802-11-wireless:"): r["rede"] = l.split(":", 1)[1].replace("\\:", ":")
    b = re.search(r"Powered: (\w+)", roda("bluetoothctl", "show", t=3).stdout)
    if b: r["bluetooth"] = b.group(1) == "yes"
    return r
def poe_wifi(liga): return (roda("networksetup", "-setairportpower", wifi_mac(), "on" if liga else "off") if MAC else roda("nmcli", "radio", "wifi", "on" if liga else "off")).returncode == 0
def muda_rede(d):
    """Desligar o Wi-Fi corta o celular: a resposta sai antes e, se pedido, ele volta sozinho."""
    if "wifi" in d:
        if d["wifi"]: return {"ok": poe_wifi(True)}
        threading.Timer(1.5, poe_wifi, (False,)).start(); v = max(0, min(120, int(d.get("volta", 5))))
        if v: threading.Timer(1.5 + v * 60, poe_wifi, (True,)).start()
        return {"ok": True}
    if "bluetooth" in d and not MAC:
        if d["bluetooth"]: roda("rfkill", "unblock", "bluetooth")
        r = roda("bluetoothctl", "power", "on" if d["bluetooth"] else "off", t=6)
        if "succeeded" not in r.stdout: raise ValueError("O Bluetooth não respondeu")
        return {"ok": True}
    raise ValueError("Este computador não aceita isso")
# Encerrar um destes derruba a sessão ou a própria conexão com o celular.
INTOCAVEIS = re.compile(r"(?i)^(systemd|\(sd-pam\)|dbus|hyprland|hyprlock|start-hyprland|uwsm|xwayland|xdg-|wayvnc|sshd|ssh-agent|tailscale|pipewire|wireplumber|qs$|quickshell|sddm|login|bash|zsh|fish|sh$|gvfs|at-spi|polkit|gnome-keyring|NetworkManager|launchd|WindowServer|loginwindow|Finder|Dock|SystemUIServer|ControlCenter|tela$|wf-recorder)")
def meus():
    r = []; daqui = {os.getpid(), os.getppid()}
    for l in roda("ps", "-axo", "pid=,uid=,pcpu=,rss=,comm=").stdout.splitlines():
        p = l.split(None, 4)
        if len(p) < 5 or int(p[1]) != os.getuid() or int(p[0]) in daqui: continue
        c = p[4]
        if MAC:
            if c.startswith(("/System/", "/usr/libexec/", "/usr/sbin/")): continue
            m = re.search(r"/([^/]+)\.app/", c); c = m.group(1) if m else os.path.basename(c)
        if not INTOCAVEIS.search(c): r.append((c, int(p[0]), float(p[2].replace(",", ".")), int(p[3]) * 1024))
    return r
def processos():
    g = {}
    for n, _, c, m in meus(): x = g.setdefault(n, {"nome": n, "n": 0, "cpu": 0, "mem": 0}); x["n"] += 1; x["cpu"] += c; x["mem"] += m
    v = sorted(g.values(), key=lambda x: -x["mem"])[:25]
    for x in v: x["cpu"] = round(x["cpu"] / os.cpu_count())
    return v
def encerrar(nome, forca=False):
    ps = [p for n, p, _, _ in meus() if n == nome]
    if not ps: raise ValueError("Esse programa já fechou")
    for p in ps:
        try: os.kill(p, 9 if forca else 15)
        except ProcessLookupError: pass
    for _ in range(15):
        time.sleep(.2); r = [p for n, p, _, _ in meus() if n == nome and p in ps]
        if not r: break
    return {"restam": len(r)}

# ---- arquivos do computador para o celular
def conhecida(k, *outras):
    d = "" if MAC else roda("xdg-user-dir", k).stdout.strip()
    return next((p for p in (d, *(os.path.join(CASA, o) for o in outras)) if p and p != CASA and os.path.isdir(p)), "")
def pastas(): return [(n, p) for n, p in (("Downloads", conhecida("DOWNLOAD", "Downloads")), ("Imagens", conhecida("PICTURES", "Pictures", "Imagens")), ("Mesa", conhecida("DESKTOP", "Desktop")), ("Documentos", conhecida("DOCUMENTS", "Documents")), ("Do celular", RECEBIDOS if os.path.isdir(RECEBIDOS) else "")) if p]
def visivel(f):
    """Só dentro da pasta do usuário e nunca em pasta ou arquivo oculto: é lá que ficam chaves e senhas."""
    r = os.path.realpath(f); d = os.path.relpath(r, os.path.realpath(CASA)).split(os.sep)
    if d[0] == ".." or (d != ["."] and any(x.startswith(".") for x in d)) or (MAC and d[0] == "Library"): raise ValueError("Essa pasta fica de fora")
    return r
def ficha(e): s = e.stat(); return {"nome": e.name, "f": e.path, "pasta": e.is_dir(), "n": s.st_size, "t": int(s.st_mtime)}
def olha(p, fundo=0):
    for e in os.scandir(p):
        if e.name.startswith(".") or e.name.endswith((".part", ".crdownload", ".download", ".tmp")): continue
        try:
            visivel(e.path)
            if e.is_file(): yield ficha(e)
            elif fundo and not e.is_symlink() and not e.name.endswith("library"): yield from olha(e.path, fundo - 1)
        except (OSError, ValueError): continue
def recentes():
    v = []; fora = []
    for n, p in pastas():
        try: v += olha(p, 1 if n == "Imagens" else 0)
        except PermissionError: fora.append(n)
    return {"itens": sorted(v, key=lambda x: -x["t"])[:40], "pastas": [{"nome": n, "f": p} for n, p in pastas()] + [{"nome": "Tudo", "f": CASA}], "aviso": f"O Mac não deixa a Ponte ver: {', '.join(fora)}. Libere em Privacidade, Acesso Total ao Disco." if fora else ""}
def pasta(p):
    p = visivel(p); v = []
    try:
        for e in os.scandir(p):
            try: visivel(e.path); v.append(ficha(e))
            except (OSError, ValueError): continue
    except PermissionError: raise ValueError("O sistema não deixa a Ponte ver essa pasta")
    return {"itens": sorted(v, key=lambda x: (not x["pasta"], -x["t"]))[:300], "f": p, "acima": os.path.dirname(p) if p != os.path.realpath(CASA) else ""}
def mini(f):
    f = visivel(f); d = os.path.join(tempfile.mkdtemp(prefix="mini"), "m.jpg")
    try:
        if MAC: roda("sips", "-s", "format", "jpeg", "-Z", "160", f, "--out", d)
        else: roda("ffmpeg", "-v", "error", "-i", f, "-frames:v", "1", "-vf", "scale=160:160:force_original_aspect_ratio=increase,crop=160:160", d)
        with open(d, "rb") as x: return {"jpg": base64.b64encode(x.read()).decode()}
    except OSError: return {"jpg": ""}
    finally: shutil.rmtree(os.path.dirname(d), True)
def tira_print():
    p = os.path.join(conhecida("PICTURES", "Pictures", "Imagens") or CASA, "Screenshots"); os.makedirs(p, exist_ok=True); f = os.path.join(p, time.strftime("Print %Y-%m-%d %H.%M.%S.png"))
    if MAC: roda("screencapture", "-x", f)
    else: roda("grim", f, env=grafico())
    if not os.path.exists(f): raise ValueError("Não consegui tirar o print. No Mac, falta liberar a Gravação de Tela" if MAC else "Não consegui tirar o print")
    with os.scandir(p) as d: return next(ficha(e) for e in d if e.path == f)

# ---- celular aberto para os agentes deste computador, só enquanto a chave estiver ligada no aplicativo
SOQ = os.path.join(TESTE or PASTA, "celular.sock"); fone = {}; vez_fone = threading.Lock()
def atende(s):
    """O celular liga para cá e fica na linha; nenhuma porta se abre nele."""
    s.diz({"ok": True}); s.close_connection = True; s.connection.settimeout(200); eu = object(); fone.clear(); fone.update(s=s, eu=eu)
    try:
        while fone.get("eu") is eu: time.sleep(20); fone.get("eu") is eu and pergunta({"op": "vivo"})
    except (OSError, ValueError): pass
    finally:
        if fone.get("eu") is eu: fone.clear()
def pergunta(d):
    with vez_fone:
        s = fone.get("s")
        if not s: raise ValueError("O celular não está aberto para agentes. Ligue em Controle, Ajustes, Agentes no celular")
        try:
            s.wfile.write(json.dumps(d).encode() + b"\n"); l = s.rfile.readline(4 << 20)
            if not l: raise ConnectionResetError
            r = json.loads(l)
            if d["op"] == "baixar" and "n" in r:
                f = nome_livre(r["nome"]); falta = r["n"]
                with open(f, "xb") as x:
                    while falta:
                        b = s.rfile.read(min(falta, 1 << 18))
                        if not b: raise ConnectionResetError
                        x.write(b); falta -= len(b)
                r = {"arquivo": f}
            return r
        except (OSError, ValueError): fone.clear(); raise ValueError("O celular saiu da linha")
def balcao():
    if os.path.exists(SOQ): os.remove(SOQ)
    with socket.socket(socket.AF_UNIX) as x:
        x.bind(SOQ); os.chmod(SOQ, 0o600); x.listen(4)
        while True:
            c, _ = x.accept()
            def um(c=c):
                with c:
                    try: r = pergunta(json.loads(c.makefile().readline()))
                    except Exception as e: r = {"erro": str(e)}
                    try: c.sendall(json.dumps(r).encode() + b"\n")
                    except OSError: pass
            threading.Thread(target=um, daemon=True).start()
AJUDA = """celular: mexe nos arquivos do celular do dono, enquanto ele deixar (Controle, Ajustes, Agentes no celular).
  celular espaco             espaço livre e as pastas que mais ocupam
  celular maiores [30]       os maiores arquivos
  celular pasta [caminho]    o que há numa pasta (a raiz é o armazenamento do celular)
  celular baixar <arquivo>   copia para a pasta "Do celular" deste computador
  celular apagar <arq> ...   pede para apagar; só acontece se o dono confirmar na tela do celular"""
def cli(a):
    op = a[0] if a else "ajuda"
    if op not in ("espaco", "maiores", "pasta", "baixar", "apagar") or (op in ("baixar", "apagar") and len(a) < 2): print(AJUDA); return 0 if op in ("ajuda", "-h", "--help") else 2
    d = {"op": op, "n": int(a[1]) if op == "maiores" and len(a) > 1 else 30, "arquivos": a[1:] if op != "maiores" else []}
    try:
        with socket.socket(socket.AF_UNIX) as x: x.settimeout(240); x.connect(SOQ); x.sendall(json.dumps(d).encode() + b"\n"); r = json.loads(x.makefile().readline())
    except (OSError, ValueError): r = {"erro": "A Ponte não está rodando neste computador"}
    t = lambda n: next(f"{n / 1024 ** i:.1f} {u}".replace(".", ",") for i, u in ((3, "GB"), (2, "MB"), (1, "KB"), (0, "B")) if n >= 1024 ** i or not i)
    if "erro" in r: print(r["erro"], file=sys.stderr); return 1
    if "livre" in r: print(f"Livre: {t(r['livre'])} de {t(r['total'])}")
    for i in r.get("itens", []): print(f"{t(i['n']):>10}  {i['f']}{'/' if i.get('pasta') else ''}")
    for k in ("arquivo", "diz"):
        if k in r: print(r[k])
    return 0

# ---- sessões de agentes
def linhas(f, max_=3 << 20):
    with open(f, "rb") as x:
        x.seek(0, 2); n = x.tell(); x.seek(max(0, n - max_)); b = x.read()
    if n > max_: b = b[b.find(b"\n") + 1:]
    for l in b.split(b"\n"):
        try: d = json.loads(l)
        except ValueError: continue
        if isinstance(d, dict): yield d
def texto(c):
    if isinstance(c, str): return c
    return "\n".join(p.get("text", "") for p in c or [] if isinstance(p, dict) and p.get("type") in ("text", "input_text", "output_text"))
def fala(d):
    if d.get("type") in ("user", "assistant") and not d.get("isMeta") and not d.get("isSidechain"): q, t = d["type"], texto((d.get("message") or {}).get("content"))
    elif d.get("type") == "response_item" and (d.get("payload") or {}).get("type") == "message" and d["payload"].get("role") in ("user", "assistant"): q, t = d["payload"]["role"], texto(d["payload"].get("content"))
    else: return None
    t = t.strip(); return None if not t or t[0] == "<" or t.startswith("# AGENTS.md") else {"quem": "eu" if q == "user" else "agente", "texto": t[:6000]}
cache = {}
def resumo(f, tipo):
    m = os.path.getmtime(f); c = cache.get(f)
    if c and c[0] == m: return c[1]
    nome = pasta = eu = ""; meu = False
    if tipo == "codex":
        with open(f, errors="ignore") as x:
            try: pasta = (json.loads(x.readline()).get("payload") or {}).get("cwd", "")
            except ValueError: pass
    for d in linhas(f, 1 << 20):
        pasta = d.get("cwd") or pasta
        if d.get("type") == "custom-title": nome = d.get("customTitle") or nome; meu = True
        elif d.get("type") == "ai-title" and not meu: nome = d.get("aiTitle") or nome
        elif not nome and not eu: x = fala(d); eu = x["texto"][:70] if x and x["quem"] == "eu" else ""
    r = {"nome": nome or eu, "pasta": pasta}; cache[f] = (m, r); return r
def arquivos():
    r = [("claude", f, os.path.basename(f)[:-6], "") for f in glob.glob(CASA + "/.claude/projects/*/*.jsonl")]
    for h in glob.glob(CASA + "/.codex*"):
        r += [("codex", f, m.group(1), h) for f in glob.glob(h + "/sessions/*/*/*/rollout-*.jsonl") if (m := re.search(r"([0-9a-f]{8}-[0-9a-f-]{27})\.jsonl$", f))]
    v = {}
    for a in r:
        try: q = os.path.getmtime(a[1])
        except OSError: continue
        if a[2] not in v or v[a[2]][0] < q: v[a[2]] = (q, a)
    return [a for _, a in sorted(v.values(), key=lambda x: -x[0])]
def vivas():
    r = {}
    for f in glob.glob(CASA + "/.claude/sessions/*.json"):
        try: d = json.load(open(f)); os.kill(d["pid"], 0); r[d["sessionId"]] = d
        except (OSError, ValueError, KeyError): pass
    return r
def sessoes(n=14):
    v = vivas(); nomes = {}; ts = {t["id"] for t in terminais()}; r = []
    for h in glob.glob(CASA + "/.codex*/session_index.jsonl"):
        for d in linhas(h): nomes[d.get("id")] = d.get("thread_name")
    for tipo, f, i, h in arquivos()[:n]:
        s = resumo(f, tipo); a = v.get(i, {}); q = os.path.getmtime(f)
        r.append({"id": i, "tipo": tipo, "nome": a.get("name") or nomes.get(i) or s["nome"] or os.path.basename(s["pasta"]) or "Sem nome", "pasta": s["pasta"].replace(CASA, "~"), "estado": a.get("status") or ("mexendo" if time.time() - q < 20 else ""), "aberta": i in v, "ha": int(time.time() - q), "terminal": f"{tipo}-{i[:8]}" if f"{tipo}-{i[:8]}" in ts else ""})
    return r
def acha(i):
    for a in arquivos():
        if a[2] == i: return a
    raise ValueError("Sessão não encontrada")
def conversa(i):
    r = [x for x in map(fala, linhas(acha(i)[1])) if x]; return r[-24:]

# ---- terminais
TMUX = shutil.which("tmux") or shutil.which("tmux", path="/opt/homebrew/bin:/usr/bin")
def tmux(*a):
    if not TMUX: raise ValueError("Falta o tmux neste computador")
    return roda(TMUX, *a)
def terminais():
    if not TMUX: return []
    r = roda(TMUX, "ls", "-F", "#{session_name}\t#{pane_current_command}\t#{pane_current_path}"); return [dict(zip(("id", "roda", "pasta"), l.split("\t"))) for l in r.stdout.splitlines()] if r.returncode == 0 else []
def existe(t):
    if t not in [x["id"] for x in terminais()]: raise ValueError("Esse terminal já fechou")
    return "=" + t + ":"
CAMINHOS = ":".join([*([os.path.join(TESTE, "bin")] if TESTE else []), os.path.join(CASA, ".local/bin"), os.path.join(CASA, ".npm-global/bin"), "/opt/homebrew/bin", "/usr/local/bin", os.environ.get("PATH", "/usr/bin:/bin")])
def programa(n): return shutil.which(n, path=CAMINHOS)
def agentes():
    """Os que dá para chamar aqui. O Gemini vai pelo comando dele ou pelo do Antigravity."""
    return [n for n, c in (("claude", ("claude",)), ("codex", ("codex",)), ("gemini", ("gemini", "agy"))) if any(map(programa, c))]
def base(): return next((p for p in (os.path.join(CASA, x) for x in ("Documentos/Github", "Documents/github")) if os.path.isdir(p)), CASA)
def casa_codex():
    c = [h for h in (os.path.join(CASA, x) for x in (".codex", ".codex-1", ".codex-2", ".codex-3")) if os.path.exists(os.path.join(h, "auth.json"))]; return ["-e", "CODEX_HOME=" + c[0]] if c else []
def abre_tmux(nome, pasta, amb, cmd):
    r = tmux("new-session", "-d", "-s", nome, "-x", "64", "-y", "44", "-c", pasta, "-e", "PATH=" + CAMINHOS, *amb, *cmd)
    if r.returncode: raise ValueError(r.stderr.strip() or "Não abriu")
    return nome
def rodar(tipo, pedido, pasta=""):
    """Abre o agente num terminal já com o pedido. O texto vai como argumento, nunca por um interpretador de comandos."""
    pedido = re.sub(r"\s*\n\s*", " ", pedido).strip().lstrip("-").strip()
    if not pedido: raise ValueError("Escreva o pedido")
    if tipo not in agentes(): raise ValueError("Esse agente não está instalado aqui")
    cmd = [programa(tipo), pedido] if tipo != "gemini" else [programa("gemini") or programa("agy"), "-i", pedido]
    return abre_tmux(f"{tipo}-{secrets.token_hex(2)}", pasta if pasta and os.path.isdir(pasta) else base(), casa_codex() if tipo == "codex" else [], cmd)
def controle_remoto(tipo):
    """Liga o controle remoto oficial do agente, se ainda não estiver ligado, e mostra o terminal dele."""
    if tipo not in ("claude", "codex") or not programa(tipo): raise ValueError("Esse agente não está instalado aqui")
    nome = tipo + "-remoto"
    if nome in [t["id"] for t in terminais()]: return {"id": nome, "ja": True}
    if tipo == "claude":
        if roda("pgrep", "-u", str(os.getuid()), "-f", r"claude(\.exe)? remote-control").returncode == 0: return {"id": "", "ja": True}
        return {"id": abre_tmux(nome, base(), [], [programa("claude"), "remote-control"]), "ja": False}
    c = shlex.quote(programa("codex"))
    return {"id": abre_tmux(nome, base(), casa_codex(), ["sh", "-c", f"{c} remote-control start && {c} remote-control pair; exec ${{SHELL:-sh}}"]), "ja": False}
def novo(tipo, sessao=""):
    cmd = {"claude": ["claude"], "codex": ["codex"], "antigravity": ["agy"], "terminal": []}[tipo]; pasta = CASA; nome = f"{tipo}-{secrets.token_hex(2)}"; amb = []
    if sessao:
        a = acha(sessao); tipo = a[0]; nome = f"{tipo}-{sessao[:8]}"
        if nome in [t["id"] for t in terminais()]: return nome
        if sessao in vivas(): raise ValueError("Essa sessão já está aberta no computador. Vá até a janela dela")
        p = resumo(a[1], tipo)["pasta"]; pasta = p if os.path.isdir(p) else CASA; cmd = ["claude", "--resume", sessao] if tipo == "claude" else ["codex", "resume", sessao]
        if a[3]: amb = ["-e", "CODEX_HOME=" + a[3]]
    r = tmux("new-session", "-d", "-s", nome, "-x", "64", "-y", "44", "-c", pasta, *amb, *cmd)
    if r.returncode: raise ValueError(r.stderr.strip() or "Não abriu")
    return nome
TECLAS = {"Enter", "Escape", "C-c", "Up", "Down", "Left", "Right", "Tab", "BTab", "BSpace", "PageUp", "PageDown"}

# ---- chamada do Discord: o Tailscale sai da frente e volta sozinho
def chamada():
    if not MAC:
        r = roda("pactl", "list", "source-outputs", env={**os.environ, "LC_ALL": "C"}).stdout
        return bool(re.search(r'application\.(process\.binary|name) = "[^"]*(vesktop|discord)', r, re.I))
    ca = ctypes.CDLL("/System/Library/Frameworks/CoreAudio.framework/CoreAudio"); cf = ctypes.CDLL("/System/Library/Frameworks/CoreFoundation.framework/CoreFoundation")
    U = ctypes.c_uint32; cod = lambda s: int.from_bytes(s, "big"); cf.CFStringGetCString.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_long, U]; cf.CFRelease.argtypes = [ctypes.c_void_p]
    def le(o, sel, tipo):
        e = (U * 3)(cod(sel), cod(b"glob"), 0); v = tipo(); t = U(ctypes.sizeof(v)); return (v, t.value) if ca.AudioObjectGetPropertyData(U(o), e, U(0), None, ctypes.byref(t), ctypes.byref(v)) == 0 else (None, 0)
    ps, n = le(1, b"prs#", U * 512)
    for o in list(ps or [])[:n // 4]:
        if not getattr(le(o, b"piri", U)[0], "value", 0): continue
        s = le(o, b"pbid", ctypes.c_void_p)[0]
        if s and s.value:
            b = ctypes.create_string_buffer(256); cf.CFStringGetCString(s, b, 256, 0x08000100); cf.CFRelease(s)
            if b.value.lower().startswith(b"com.hnc.discord"): return True
    return False
def remoto():
    """Alguém está controlando este computador pelo Tailscale agora? Aí a pausa cortaria a pessoa."""
    r = roda("netstat", "-an", "-p", "tcp").stdout if MAC else roda("ss", "-Htn", "state", "established").stdout
    return any(re.search(r"\b100\.\d+\.\d+\.\d+[.:](5900|8788|22)\s+100\.", l) for l in r.splitlines() if not MAC or "ESTABLISHED" in l)
def tail(liga): return roda(TS, "up" if liga else "down", t=25).returncode == 0
def pausar(ate): conf(pausado=ate); return tail(False)
def voltar():
    if tail(True): conf(pausado=0)
def vigia():
    livre = 0
    while True:
        try:
            c = conf(); p = c.get("pausado", 0); fala_ = c.get("discord", True) and chamada()
            if p == -1:                                   # pausado por chamada
                livre = 0 if fala_ else livre + 1
                if livre >= 3: voltar(); livre = 0
            elif p and time.time() > p: voltar()          # pausado na mão, por tempo
            elif not p and fala_ and not remoto(): pausar(-1)
        except Exception as e: print("vigia:", type(e).__name__, e, flush=True)
        time.sleep(5)

# ---- atendimento
quem = {}
def celular(ip, porta):
    c = quem.get(ip)
    if not c or time.time() - c[0] > 300:
        try: n = json.loads(roda(TS, "whois", "--json", f"{ip}:{porta}").stdout)["Node"]["ComputedName"]
        except (ValueError, KeyError): n = ""
        c = quem[ip] = (time.time(), n)
    n = conf().get("celular"); return bool(n) and c[1] == n
# ---- tela em vídeo: H.264 feito pelo chip gráfico, com resolução que acompanha a rede
# altura, quadros por segundo, bits por segundo
NIVEIS = [(432, 24, 700_000), (540, 30, 1_400_000), (720, 30, 2_500_000), (720, 60, 4_500_000), (1080, 30, 6_500_000)]
video_vez = threading.Lock(); video_atual = [None]
def codificador(n):
    alto, fps, taxa = NIVEIS[n]
    if MAC: c = [os.path.join(os.path.dirname(os.path.abspath(__file__)), "tela"), str(alto), str(fps), str(taxa)]
    else:
        placa = next(iter(sorted(glob.glob("/dev/dri/renderD*"))), "")
        # Sem -D: só há quadro quando algo muda na tela, e tela parada não gasta nada.
        c = ["wf-recorder", "-y", *(["-r", str(fps)] if fps < 60 else []), "-m", "h264", "-f", "/dev/stdout", "-c", "h264_vaapi", "-d", placa, "-F", f"scale_vaapi=w=-2:h={alto}:format=nv12",
             *(x for o in ("bf=0", "async_depth=1", "g=600", "rc_mode=QVBR", "global_quality=24", f"b={taxa}", f"maxrate={taxa}", f"bufsize={taxa}") for x in ("-p", o))]
    if not (os.path.exists(c[0]) or shutil.which(c[0])): raise ValueError("Falta o programa que transmite a tela")
    return subprocess.Popen(c, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE if MAC else subprocess.DEVNULL, env=grafico())
def encerra(p):
    if p.poll() is None:
        p.terminate()
        try: p.wait(1)
        except subprocess.TimeoutExpired: p.kill(); p.wait()
def quadros(p):
    """Um quadro por vez: o codificador escreve cada um de uma vez, e a pausa depois dele marca o fim."""
    f = p.stdout.fileno()
    while True:
        b = os.read(f, 1 << 20)
        if not b: return
        while select.select([f], [], [], .0015)[0]:
            x = os.read(f, 1 << 20)
            if not x: break
            b += x
        yield b
def transmite(s, pedido):
    """Cada mensagem: tipo (0 começo de um vídeo, 1 quadro, 2 vivo), tamanho em 4 bytes e o conteúdo."""
    teto = max(0, min(len(NIVEIS) - 1, int(pedido.get("teto", 3)))); n = min(teto, 2 if teto > 2 else teto); espera = 8; subiu = 0
    with video_vez:
        if video_atual[0]: encerra(video_atual[0])
        p = video_atual[0] = codificador(n)
    if not select.select([p.stdout], [], [], 6)[0] or p.poll() is not None:
        encerra(p); raise ValueError((p.stderr.read().decode("utf-8", "replace").strip() if MAC else "") or "A tela não respondeu")
    c = s.connection; c.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 1 << 16); c.settimeout(8)
    s.diz({"video": True}); s.close_connection = True
    manda = lambda tipo, b=b"": c.sendall(bytes([tipo]) + len(b).to_bytes(4, "big") + b)
    try:
        while True:
            fila = queue.Queue(); vivo = p
            def enche(q=fila, x=p):
                try:
                    for b in quadros(x): q.put((time.monotonic(), b))
                except (OSError, ValueError): pass
                q.put(None)
            threading.Thread(target=enche, daemon=True).start()
            manda(0, json.dumps({"alto": NIVEIS[n][0], "fps": NIVEIS[n][1]}).encode()); calmo = batida = time.monotonic(); troca = None
            while troca is None:
                # O celular muda o limite no meio ("t 4") ou fecha a conexão.
                if select.select([c], [], [], 0)[0]:
                    x = c.recv(64)
                    if not x: return
                    if (m := re.findall(rb"t (\d)", x)): teto = min(len(NIVEIS) - 1, int(m[-1]))
                    if n > teto or (n < teto and time.monotonic() - calmo > 1.5): troca = teto; continue
                try: q = fila.get(timeout=.5)
                except queue.Empty:
                    if time.monotonic() - batida > 3: manda(2); batida = time.monotonic()
                    continue
                if q is None:
                    if video_atual[0] is not vivo: return            # outro pedido assumiu
                    raise ConnectionResetError
                manda(1, q[1]); agora = time.monotonic(); atraso = agora - q[0]
                if atraso > .06: calmo = agora
                if atraso > .3 and n > 0:
                    # Desceu logo depois de subir: demora mais a tentar de novo.
                    if subiu and agora - subiu < 10: espera = min(120, espera * 2)
                    troca = n - 1
                elif n < teto and agora - calmo > espera: troca = n + 1; subiu = agora
            n = troca
            with video_vez:
                if video_atual[0] is not vivo: return
                encerra(vivo); p = video_atual[0] = codificador(n)
    finally:
        with video_vez:
            if video_atual[0] is p: video_atual[0] = None
        encerra(p)

class Pedido(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"; timeout = 90
    def log_message(s, *a): pass
    def diz(s, d, c=200):
        b = json.dumps(d).encode(); s.send_response(c); s.send_header("Content-Type", "application/json"); s.send_header("Content-Length", str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_POST(s):
        try:
            n = int(s.headers.get("Content-Length") or 0); envio = s.path == "/arquivo"; d = {} if envio else json.loads(s.rfile.read(min(n, 1 << 21)) or b"{}")
            if envio: s.close_connection = True      # recusado antes de ler tudo, não dá para reaproveitar a conexão
            # Página aberta no navegador do celular não consegue mandar este cabeçalho.
            if s.headers.get("X-Controle") != "1" or not (TESTE or celular(*s.client_address)): return s.diz({"erro": "Só o celular do dono"}, 403)
            c = conf(); k = c.get("chave", "")
            if s.path == "/parear":
                if time.time() > c.get("parear", 0): return s.diz({"erro": "Pareamento fechado. Rode no computador: ponte.py parear"}, 403)
                conf(chave=(k := secrets.token_urlsafe(32)), parear=0); return s.diz({"chave": k})
            if not k or not hmac.compare_digest(k, s.headers.get("X-Chave", "")): return s.diz({"erro": "Sem pareamento"}, 401)
            if s.path == "/fio": return s.fio()
            if s.path == "/video": return transmite(s, d)
            if s.path == "/celular": return atende(s)
            if s.path == "/baixa": return s.baixa(d["f"])
            s.diz(s.recebe(n) if envio else s.faz(s.path, d))
        except (ValueError, KeyError) as e: s.diz({"erro": str(e)}, 400)
        except (BrokenPipeError, ConnectionResetError, TimeoutError): s.close_connection = True
        except Exception as e: print("erro:", type(e).__name__, e, flush=True); s.diz({"erro": "Falhou no computador"}, 500)
    def recebe(s, n):
        if not 0 < n <= 500 << 20: raise ValueError("Arquivo vazio ou maior que 500 MB")
        f = nome_livre(unquote(s.headers.get("X-Nome", ""))); tipo = s.headers.get("X-Tipo", ""); falta = n
        try:
            with open(f, "xb") as x:
                while falta:
                    b = s.rfile.read(min(falta, 1 << 18))
                    if not b: raise ConnectionResetError
                    x.write(b); falta -= len(b)
        except BaseException: os.path.exists(f) and os.remove(f); raise
        return {"arquivo": f, "copiou": tipo in ("image/png", "image/jpeg") and n < 40 << 20 and poe_imagem(f, tipo)}
    def baixa(s, f):
        f = visivel(f)
        try: x = open(f, "rb")
        except OSError: raise ValueError("Não consegui abrir esse arquivo")
        with x:
            n = os.fstat(x.fileno()).st_size; s.send_response(200); s.send_header("Content-Length", str(n)); s.end_headers()
            while n and (b := x.read(min(n, 1 << 18))): s.wfile.write(b); n -= len(b)
        if n: s.close_connection = True
    def fio(s):
        ok = ROLA.abre(); s.diz({"rola": ok}); s.close_connection = True
        while ok:
            l = s.rfile.readline(64).split()
            if not l: return
            if l[0] == b"p": ROLA.para()
            elif l[0] == b"r" and len(l) == 3: ROLA.rola(max(-4000, min(4000, float(l[1]))), max(-4000, min(4000, float(l[2]))))
    def faz(s, r, d):
        if r == "/estado": return {"janelas": janelas(), "sessoes": sessoes(), "terminais": terminais(), "tmux": bool(TMUX), "discord": conf().get("discord", True)}
        if r == "/painel": return painel()
        if r == "/ajusta": return ajusta(d)
        if r == "/musica": return toca(d["acao"])
        if r == "/energia": return energia(d["acao"])
        if r == "/rede": return muda_rede(d)
        if r == "/processos": return {"itens": processos()}
        if r == "/encerrar": return encerrar(d["nome"], bool(d.get("forca")))
        if r == "/recentes": return recentes()
        if r == "/pasta": return pasta(d["f"])
        if r == "/mini": return mini(d["f"])
        if r == "/print": return tira_print()
        if r == "/acordar": return acordar(d["macs"])
        if r == "/pega": return {"texto": pega()}
        if r == "/poe": poe(d["texto"].encode()); return {"ok": True}
        if r == "/abrir": return abrir(d["link"])
        if r == "/focar": return {"ok": focar(d["id"])}
        if r == "/conversa": return {"falas": conversa(d["id"])}
        if r == "/rodar": return {"id": rodar(d["tipo"], d["pedido"], d.get("pasta", ""))}
        if r == "/remoto": return controle_remoto(d["tipo"])
        if r == "/agentes": return {"agentes": agentes(), "pastas": list(dict.fromkeys(x["pasta"] for x in sessoes() if x.get("pasta") and os.path.isdir(x["pasta"])))[:6], "base": base()}
        if r == "/novo": return {"id": novo(d["tipo"], d.get("sessao", ""))}
        if r == "/discord": conf(discord=bool(d["liga"])); return {"ok": True}
        if r in ("/ler", "/escrever", "/fechar"):
            a = existe(d["id"])
            if r == "/ler": return {"texto": tmux("capture-pane", "-p", "-J", "-S", "-150", "-t", a).stdout.rstrip()}
            if r == "/fechar": return {"ok": tmux("kill-session", "-t", a[:-1]).returncode == 0}
            if d.get("texto"): tmux("send-keys", "-t", a, "-l", "--", re.sub(r"\s*\n\s*", " ", d["texto"])); time.sleep(.15)
            if d.get("tecla") in TECLAS: tmux("send-keys", "-t", a, d["tecla"])
            return {"ok": True}
        raise ValueError("Pedido desconhecido")
def serve():
    if not conf().get("chave") and "parear" not in conf(): conf(parear=time.time() + 86400)
    threading.Thread(target=balcao, daemon=True).start()
    if not TESTE: threading.Thread(target=vigia, daemon=True).start()
    while True:
        try:
            ip = "127.0.0.1" if TESTE else meu_ip()
            if ip: ThreadingHTTPServer.daemon_threads = True; ThreadingHTTPServer((ip, PORTA), Pedido).serve_forever()
        except (OSError, subprocess.SubprocessError) as e: print("espera:", e, flush=True)
        time.sleep(5)
if __name__ == "__main__":
    a = sys.argv[1:]
    if not a: serve()
    elif a[0] == "celular": conf(celular=a[1], parear=time.time() + 86400); print("Só", a[1], "entra. Pareamento liberado por 24 h.")
    elif a[0] == "cel": sys.exit(cli(a[1:]))
    elif a[0] == "parear": conf(parear=time.time() + 86400); print("Pareamento liberado por 24 h: abra o Controle no celular.")
    elif a[0] == "pausa":
        m = int(a[1]) if len(a) > 1 else 60
        if m: pausar(time.time() + m * 60); print(f"Tailscale desligado por {m} min. Para religar antes: pausa 0")
        else: voltar(); print("Tailscale ligado")
    elif a[0] == "painel": print(json.dumps(painel(), ensure_ascii=False))
    elif a[0] == "acordar": print(acordar(a[1:]))
    elif a[0] == "teste": print("rolagem", ROLA.abre(), "| janelas", len(janelas()), "| sessões", [(x["tipo"], bool(x["nome"]), x["aberta"]) for x in sessoes()], "| falas", len(conversa(sessoes()[0]["id"])), "| terminais", len(terminais()), "| chamada", chamada(), "| remoto", remoto())
