"""Confere as rotas novas da Ponte sem mudar nada de verdade: guarda e devolve o que estava copiado. Uso: rotas.py <endereço> <porta> <chave>"""
import http.client, json, os, sys
h, p, k = sys.argv[1:4]
def pede(r, d=None, corpo=None, **cab):
    c = http.client.HTTPConnection(h, int(p), timeout=20); c.request("POST", r, corpo if corpo is not None else json.dumps(d or {}), {"X-Controle": "1", "X-Chave": k, **cab}); x = c.getresponse(); return x.status, json.loads(x.read())
s, r = pede("/painel"); print("painel", s, sorted(r)); v = r.get("volume"); print("volume igual", pede("/ajusta", {"volume": v}) if v is not None else "-")
antes = pede("/pega")[1]["texto"]; t = "teste ação ção 🎉\nlinha 2"; print("copiar", pede("/poe", {"texto": t})[0], "volta igual:", pede("/pega")[1]["texto"] == t)
b = os.urandom(3 << 20); s, r = pede("/arquivo", corpo=b, **{"X-Nome": "..%2F..%2Fct%20teste.bin", "X-Tipo": "application/octet-stream"}); f = r["arquivo"]; print("arquivo", s, f)
s, r2 = pede("/arquivo", corpo=b"x", **{"X-Nome": "a", "X-Chave": "errada"}); print("chave errada", s)
print("energia ruim", pede("/energia", {"acao": "formatar"}), "| link ruim", pede("/abrir", {"link": "file:///etc/passwd"}), "| pedido vazio", pede("/rodar", {"tipo": "codex", "pedido": "  "}))
if antes: pede("/poe", {"texto": antes})
print(json.dumps({"apagar": f}))
