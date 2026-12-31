"""Servidor VNC de teste: faz o login como o macOS (5931) ou o wayvnc (5932) e repassa para um Xvnc local.
Usuário teste, senha segredo. Anota os eventos recebidos em /tmp/controle-eventos.log."""
import hashlib, os, socket, ssl, struct, subprocess, threading, time
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
U, S = "teste", "segredo"; LOG = open("/tmp/controle-eventos.log", "w", buffering=1)
P = int("FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7EDEE386BFB5A899FA5AE9F24117C4B1FE649286651ECE65381FFFFFFFFFFFFFFFF", 16)
def le(s, n):
    b = b""
    while len(b) < n:
        x = s.recv(n - len(b))
        if not x: raise EOFError
        b += x
    return b
def login_mac(s):
    s.sendall(bytes([4, 30, 33, 36, 35])); assert le(s, 1) == b"\x1e"
    x = int.from_bytes(os.urandom(64), "big")
    s.sendall(struct.pack(">HH", 2, 128) + P.to_bytes(128, "big") + pow(2, x, P).to_bytes(128, "big"))
    c = le(s, 128); y = int.from_bytes(le(s, 128), "big")
    d = Cipher(algorithms.AES(hashlib.md5(pow(y, x, P).to_bytes(128, "big")).digest()), modes.ECB()).decryptor().update(c)
    return s, d[:64].split(b"\0")[0].decode(), d[64:].split(b"\0")[0].decode()
def login_pc(s):
    s.sendall(bytes([3, 19, 129, 5])); assert le(s, 1) == b"\x13"
    s.sendall(b"\0\2"); assert le(s, 2) == b"\0\2"; s.sendall(b"\0\1" + struct.pack(">I", 262)); assert le(s, 4) == struct.pack(">I", 262); s.sendall(b"\1")
    c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain("/tmp/controle-cert.pem", "/tmp/controle-chave.pem")
    s = c.wrap_socket(s, server_side=True); a, b = struct.unpack(">II", le(s, 8)); return s, le(s, a).decode(), le(s, b).decode()
def cliente(s, login):
    try:
        s.sendall(b"RFB 003.008\n"); le(s, 12); s, u, p = login(s); ok = (u, p) == (U, S)
        LOG.write(f"login {login.__name__} {'ok' if ok else 'recusado'}\n"); s.sendall(struct.pack(">I", 0 if ok else 1))
        if not ok: s.sendall(struct.pack(">I", 3) + b"nao"); s.close(); return
        x = socket.create_connection(("127.0.0.1", 5930)); le(x, 12); x.sendall(b"RFB 003.008\n"); le(x, le(x, 1)[0]); x.sendall(b"\1"); le(x, 4)
        def volta():
            try:
                while (b := x.recv(65536)): s.sendall(b)
            except OSError: pass
            s.close()
        threading.Thread(target=volta, daemon=True).start()
        x.sendall(le(s, 1))
        while True:
            t = le(s, 1)
            if t == b"\0": m = le(s, 19)
            elif t == b"\2": c = le(s, 3); m = c + le(s, 4 * struct.unpack(">H", c[1:])[0])
            elif t == b"\3": m = le(s, 9)
            elif t == b"\4":
                m = le(s, 7); k = struct.unpack(">I", m[3:])[0]; LOG.write(f"tecla {'v' if m[0] else '^'} {chr(k) if 32 < k < 256 else hex(k)}\n")
            elif t == b"\5": m = le(s, 5); LOG.write("mouse b=%d %d,%d\n" % struct.unpack(">BHH", m))
            elif t == b"\6": c = le(s, 7); m = c + le(s, struct.unpack(">I", c[3:])[0])
            else: raise ValueError(t)
            x.sendall(t + m)
    except (EOFError, OSError, AssertionError, ValueError) as e: LOG.write(f"fim {type(e).__name__}\n")
def porta(n, login):
    l = socket.create_server(("127.0.0.1", n))
    while True: threading.Thread(target=cliente, args=(l.accept()[0], login), daemon=True).start()
subprocess.run("openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj /CN=teste -keyout /tmp/controle-chave.pem -out /tmp/controle-cert.pem", shell=True, check=True, stderr=subprocess.DEVNULL)
xv = subprocess.Popen(["Xvnc", ":31", "-rfbport", "5930", "-localhost", "-SecurityTypes", "None", "-geometry", "1920x1080", "-depth", "24"], stderr=subprocess.DEVNULL); time.sleep(1)
video = subprocess.Popen(["mpv", "--no-config", "--vo=x11", "--no-audio", "--fs", "--really-quiet", "--loop", "av://lavfi:testsrc2=s=1920x1080:r=15"], env={**os.environ, "DISPLAY": ":31", "WAYLAND_DISPLAY": ""})
threading.Thread(target=porta, args=(5931, login_mac), daemon=True).start()
try: porta(5932, login_pc)
finally: video.kill(); xv.kill()
