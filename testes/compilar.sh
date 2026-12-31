#!/bin/bash
# Roda no PC. Uso: testes/compilar.sh [Release|Debug] [publico]
# publico: sem os dados de pessoal.properties. É a única que vai para o GitHub.
set -eo pipefail; cd "$(dirname "$0")/.."
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=$HOME/Android/Sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties
nice -n 10 ./gradlew -q "assemble${1:-Release}" ${2:+-Ppublico} 2>&1 | { grep -v '^w: ' || true; }
A=app/build/outputs/apk/release/app-release.apk
if [ "$2" = publico ]; then python3 testes/confere.py "$A" pessoal.properties && cp "$A" Controle-publico.apk; elif [ "${1:-Release}" = Release ]; then cp "$A" Controle.apk; fi
ls -l ./*.apk
