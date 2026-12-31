"""Mede o vídeo da Ponte: python3 testes/video.py <endereço> <porta> <chave> [teto] [freio em kB/s, para simular rede ruim]"""
import json, socket, sys, time
h, p, k = sys.argv[1:4]; teto = int(sys.argv[4]) if len(sys.argv) > 4 else 3; freio = int(sys.argv[5]) if len(sys.argv) > 5 else 0
s = socket.socket(); freio and s.setsockopt(socket.SOL_SOCKET, socket.SO_RCVBUF, 1 << 15); s.connect((h, int(p))); s.settimeout(10); c = json.dumps({"teto": teto}).encode(); t0 = time.time()
s.sendall(f"POST /video HTTP/1.1\r\nHost: x\r\nX-Controle: 1\r\nX-Chave: {k}\r\nContent-Length: {len(c)}\r\n\r\n".encode() + c); f = s.makefile("rb"); print(f.readline().decode().strip())
n = 0
while (l := f.readline().strip()): n = int(l.split(b":")[1]) if l.lower().startswith(b"content-length") else n
print(f.read(n)); q = b = 0; ini = time.time(); vao = 0; ant = None
def conta():
    d = time.time() - ini; print(f"   {q} quadros em {d:.1f} s = {q/max(d,.1):.0f} por segundo, {b*8/1e6/max(d,.1):.1f} Mb/s, maior intervalo {vao*1000:.0f} ms", flush=True)
while time.time() - t0 < 25:
    c = f.read(5)
    if len(c) < 5: print("fechou"); break
    d = f.read(int.from_bytes(c[1:], "big")); agora = time.time()
    if freio: time.sleep((len(d) + 5) / freio / 1000)
    if c[0] == 0: q and conta(); print(f"{agora-t0:.1f} s:", d.decode()); q = b = 0; ini = agora; vao = 0; ant = None
    elif c[0] == 1: q += 1; b += len(d); vao = max(vao, agora - ant) if ant else 0; ant = agora
conta()
