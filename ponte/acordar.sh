#!/bin/sh
# Só Linux, como root: deixa o Wi-Fi e o cabo acordarem o computador suspenso ("pacote mágico"). Desfazer: ./acordar.sh desfazer
# Vale a cada partida e antes de cada suspensão, porque o driver esquece o ajuste ao reconectar.
S=/etc/systemd/system/controle-acordar.service; B=/usr/local/bin/controle-acordar; N=/etc/NetworkManager/conf.d/controle-acordar.conf
if [ "$1" = desfazer ]; then systemctl disable --now controle-acordar.service; rm -f $S $B $N; systemctl daemon-reload; nmcli general reload 2>/dev/null; exit; fi
cat > $B <<'X'
#!/bin/sh
for p in /sys/class/ieee80211/*; do [ -e "$p" ] || continue; iw phy "${p##*/}" wowlan enable magic-packet; [ -w "$p/device/power/wakeup" ] && echo enabled > "$p/device/power/wakeup"; done
for n in /sys/class/net/e*; do [ -e "$n/device" ] || continue; ethtool -s "${n##*/}" wol g 2>/dev/null; echo enabled > "$n/device/power/wakeup" 2>/dev/null; done
exit 0
X
chmod 755 $B
# Sem isto o NetworkManager desliga o Wi-Fi ao suspender, e o pacote não tem por onde chegar. 8 = pacote mágico.
if command -v nmcli >/dev/null; then
  mkdir -p "${N%/*}"; printf '[connection-controle-acordar]\nmatch-device=type:wifi\nwifi.wake-on-wlan=8\n' > $N; nmcli general reload
  # Reconecta para valer já: a rede cai por uns segundos.
  nmcli -t -f UUID,TYPE con show --active | sed -n 's/:802-11-wireless$//p' | while read -r u; do nmcli con up "$u" >/dev/null; done
fi
cat > $S <<'X'
[Unit]
Description=Deixa a rede acordar este computador (Controle)
Before=sleep.target
After=network.target
[Service]
Type=oneshot
ExecStart=/usr/local/bin/controle-acordar
[Install]
WantedBy=multi-user.target sleep.target
X
systemctl daemon-reload && systemctl enable controle-acordar.service && systemctl restart controle-acordar.service && iw list >/dev/null && echo "pronto: $(for p in /sys/class/ieee80211/*; do iw phy "${p##*/}" wowlan show; done | tr '\n' ' ')"
