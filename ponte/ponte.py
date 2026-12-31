#!/usr/bin/env python3
"""Ponte do Controle: roda no Mac e no CachyOS e atende só o celular, pelo Tailscale.
Rolagem fina, janelas abertas, sessões de agentes, terminais (tmux) e pausa do Tailscale em chamadas do Discord.
Uso: ponte.py            serve
     ponte.py parear     libera um novo pareamento por 24 h
     ponte.py celular redmi-13c   diz qual aparelho do Tailscale pode entrar
     ponte.py pausa 60   desliga o Tailscale por 60 min (0 religa)"""
import ctypes, ctypes.util, glob, hmac, json, os, re, secrets, shutil, socket, struct, subprocess, sys, threading, time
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
JXA = 'ObjC.import("AppKit"); JSON.stringify(ObjC.unwrap($.NSWorkspace.sharedWorkspace.runningApplications).filter(a=>a.activationPolicy==0).map(a=>({id:ObjC.unwrap(a.bundleIdentifier)||"",app:ObjC.unwrap(a.localizedName),titulo:"",ativo:a.active})))'
def janelas():
    try:
        if MAC: return [j for j in json.loads(roda("osascript", "-l", "JavaScript", "-e", JXA).stdout) if j["id"]]
        return [{"id": c["address"], "app": c["class"], "titulo": c["title"], "ativo": c["focusHistoryID"] == 0} for c in sorted(json.loads(hypr("clients", "-j")), key=lambda c: c["focusHistoryID"]) if c["mapped"] and c["class"]]
    except (ValueError, KeyError, subprocess.SubprocessError): return []
def focar(i):
    if i not in [j["id"] for j in janelas()]: raise ValueError("Essa janela já fechou")
    if MAC: return roda("open", "-b", i).returncode == 0
    r = hypr("dispatch", "focuswindow", "address:" + i)
    if "ok" not in r: r = hypr("dispatch", f'hl.dsp.focus({{ window = "address:{i}" }})')
    return "ok" in r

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
class Pedido(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"; timeout = 90
    def log_message(s, *a): pass
    def diz(s, d, c=200):
        b = json.dumps(d).encode(); s.send_response(c); s.send_header("Content-Type", "application/json"); s.send_header("Content-Length", str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_POST(s):
        try:
            n = int(s.headers.get("Content-Length") or 0); d = json.loads(s.rfile.read(min(n, 1 << 18)) or b"{}")
            # Página aberta no navegador do celular não consegue mandar este cabeçalho.
            if s.headers.get("X-Controle") != "1" or not (TESTE or celular(*s.client_address)): return s.diz({"erro": "Só o celular do dono"}, 403)
            c = conf(); k = c.get("chave", "")
            if s.path == "/parear":
                if time.time() > c.get("parear", 0): return s.diz({"erro": "Pareamento fechado. Rode no computador: ponte.py parear"}, 403)
                conf(chave=(k := secrets.token_urlsafe(32)), parear=0); return s.diz({"chave": k})
            if not k or not hmac.compare_digest(k, s.headers.get("X-Chave", "")): return s.diz({"erro": "Sem pareamento"}, 401)
            if s.path == "/fio": return s.fio()
            s.diz(s.faz(s.path, d))
        except (ValueError, KeyError) as e: s.diz({"erro": str(e)}, 400)
        except (BrokenPipeError, ConnectionResetError, TimeoutError): s.close_connection = True
        except Exception as e: print("erro:", type(e).__name__, e, flush=True); s.diz({"erro": "Falhou no computador"}, 500)
    def fio(s):
        ok = ROLA.abre(); s.diz({"rola": ok}); s.close_connection = True
        while ok:
            l = s.rfile.readline(64).split()
            if not l: return
            if l[0] == b"p": ROLA.para()
            elif l[0] == b"r" and len(l) == 3: ROLA.rola(max(-4000, min(4000, float(l[1]))), max(-4000, min(4000, float(l[2]))))
    def faz(s, r, d):
        if r == "/estado": return {"janelas": janelas(), "sessoes": sessoes(), "terminais": terminais(), "tmux": bool(TMUX), "discord": conf().get("discord", True)}
        if r == "/focar": return {"ok": focar(d["id"])}
        if r == "/conversa": return {"falas": conversa(d["id"])}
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
    elif a[0] == "parear": conf(parear=time.time() + 86400); print("Pareamento liberado por 24 h: abra o Controle no celular.")
    elif a[0] == "pausa":
        m = int(a[1]) if len(a) > 1 else 60
        if m: pausar(time.time() + m * 60); print(f"Tailscale desligado por {m} min. Para religar antes: pausa 0")
        else: voltar(); print("Tailscale ligado")
    elif a[0] == "teste": print("rolagem", ROLA.abre(), "| janelas", len(janelas()), "| sessões", [(x["tipo"], bool(x["nome"]), x["aberta"]) for x in sessoes()], "| falas", len(conversa(sessoes()[0]["id"])), "| terminais", len(terminais()), "| chamada", chamada(), "| remoto", remoto())
