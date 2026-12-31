"""Menu dos dois computadores e folha de login com o teclado aberto."""
from tela import *
P = "br.kr.controle"
sh("logcat", "-c"); sh("am", "force-stop", P); sh("am", "start", "-W", "-n", f"{P}/.MainActivity"); time.sleep(2)
toca("Linux"); time.sleep(1.5); toca("Atalhos"); time.sleep(.8); foto("m1-pc"); sh("input", "keyevent", "4"); time.sleep(.5)
toca("Mac"); time.sleep(1); toca("Entrar"); time.sleep(.7); x, y = [i for i in itens() if i[2].endswith("EditText")][2][3]; sh("input", "tap", str(x), str(y)); time.sleep(1); foto("m2-login"); sh("input", "keyevent", "4"); sh("input", "keyevent", "4"); time.sleep(.5)
entrar(5931); time.sleep(3); toca("Atalhos"); time.sleep(.8); foto("m3-mac"); sh("input", "keyevent", "4"); time.sleep(.4); toca("Escrever"); time.sleep(1); foto("m4-escrever")
print("falhas:", sh("logcat", "-d", "-b", "crash")[:700] or "nenhuma")
