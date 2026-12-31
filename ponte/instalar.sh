#!/bin/bash
# Instala a ponte nesta máquina (Mac ou CachyOS), só para este usuário. Rode de novo para atualizar.
# Na primeira vez, diga o nome do celular no Tailscale: ./instalar.sh redmi-13c
set -e; cd "$(dirname "$0")"; D=~/.local/share/controle-ponte; mkdir -p "$D" ~/.local/bin; chmod 700 "$D"; install -m 755 ponte.py "$D/ponte.py"
if [ -n "$1" ]; then python3 "$D/ponte.py" celular "$1"; fi
printf '#!/bin/sh\nexec /usr/bin/python3 "$HOME/.local/share/controle-ponte/ponte.py" pausa "$@"\n' > ~/.local/bin/ts-pausa; chmod 755 ~/.local/bin/ts-pausa
printf '#!/bin/sh\nexec /usr/bin/python3 "$HOME/.local/share/controle-ponte/ponte.py" cel "$@"\n' > ~/.local/bin/celular; chmod 755 ~/.local/bin/celular
if [ "$(uname)" = Darwin ]; then
  # Só recompila se mudou: um programa novo perde a permissão de gravar a tela.
  if ! cmp -s tela.swift "$D/tela.swift" || [ ! -x "$D/tela" ]; then swiftc -O tela.swift -o "$D/tela" && cp tela.swift "$D/tela.swift"; fi
  P=~/Library/LaunchAgents/br.kr.controleponte.plist
  cat > "$P" <<X
<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict><key>Label</key><string>br.kr.controleponte</string>
<key>ProgramArguments</key><array><string>/usr/bin/python3</string><string>$D/ponte.py</string></array>
<key>EnvironmentVariables</key><dict><key>PATH</key><string>$HOME/.local/bin:/opt/homebrew/bin:/usr/bin:/bin:/usr/sbin:/sbin</string></dict>
<key>RunAtLoad</key><true/><key>KeepAlive</key><true/><key>StandardOutPath</key><string>$D/ponte.log</string><key>StandardErrorPath</key><string>$D/ponte.log</string></dict></plist>
X
  launchctl bootout gui/$UID/br.kr.controleponte 2>/dev/null || true; sleep 1; launchctl bootstrap gui/$UID "$P"
else
  cat > ~/.config/systemd/user/controle-ponte.service <<X
[Unit]
Description=Ponte do Controle
After=graphical-session.target
[Service]
ExecStart=/usr/bin/python3 %h/.local/share/controle-ponte/ponte.py
Restart=always
RestartSec=5
KillMode=process
[Install]
WantedBy=default.target
X
  systemctl --user daemon-reload; systemctl --user enable controle-ponte >/dev/null 2>&1; systemctl --user restart controle-ponte
fi
