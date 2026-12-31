#!/bin/bash
# Roda no Mac: copia o código para o PC e compila lá.
set -e; cd "$(dirname "$0")/.."
rsync -a --exclude build --exclude .gradle --exclude local.properties --exclude '*.apk' ./ cachyos:Documentos/Github/Pessoal/Apps/controle/
ssh cachyos "bash ~/Documentos/Github/Pessoal/Apps/controle/testes/compilar.sh $1 $2"
