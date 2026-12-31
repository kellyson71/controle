#!/bin/bash
# Compila a versão pública no PC, confere e publica a release. Uso: ./publicar.sh 1.2.0 "O que mudou"
set -e; cd "$(dirname "$0")"; V=$1; [[ $V =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] && [ -n "$2" ] || { echo "Uso: ./publicar.sh 1.2.0 \"O que mudou\""; exit 1; }
echo "$V" > versao.txt; testes/enviar.sh Release publico
D=$(mktemp -d); scp -q cachyos:Documentos/Github/Pessoal/Apps/controle/Controle-publico.apk "$D/Controle.apk"
git add -A; git diff --cached --quiet || git commit -qm "Versão $V: $2"
git push -q origin main; gh release create "v$V" "$D/Controle.apk" --repo kellyson71/controle --target main --title "Controle $V" --notes "$2"; rm -r "$D"
