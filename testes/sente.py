"""Tecla segurada (forma e vizinhas) e vibração por gesto. Roda depois de vertical.py, com o emulador já conectado."""
from tela import *
P = "br.kr.controle"
sh("am", "force-stop", P); print(re.findall(r"TotalTime: \d+", sh("am", "start", "-W", "-n", f"{P}/.MainActivity"))); time.sleep(1.5); toca("Linux"); time.sleep(2)
x, y = acha("Tab"); seg = subprocess.Popen(A + ["shell", "input", "swipe", str(x), str(y), str(x), str(y), "1500"]); time.sleep(.9); foto("s1-tab"); seg.wait()
sh("input", "keyevent", "25"); time.sleep(.3)
print("últimas vibrações:", re.findall(r"primitive=(\w+)", sh("dumpsys", "vibrator_manager"))[-6:])
print("falhas:", sh("logcat", "-d", "-b", "crash")[-600:] or "nenhuma")
