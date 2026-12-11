#!/usr/bin/env bash
# Testes da logica pura do app (pasta app/src/main/java/com/stormvr/app/core), sem Android SDK: so precisa do Java 17 e de um g++.
set -euo pipefail
cd "$(dirname "$0")"
out=$(mktemp -d)
javac -d "$out" ../../app/src/main/java/com/stormvr/app/core/*.java ./*.java
g++ -std=c++17 -o "$out/info_dump" info_dump.cpp && "$out/info_dump" "$out/info.bin"
STORM_INFO_BIN="$out/info.bin" java -cp "$out" AllTests
# a lente do celular (Java) tem que ser identica a do driver (C++ lens.h)
g++ -std=c++17 -O1 -o "$out/lens_dump" lens_dump.cpp
java -cp "$out" AllTests dumpLens > "$out/java.csv"
"$out/lens_dump" > "$out/cpp.csv"
if diff -q "$out/java.csv" "$out/cpp.csv" >/dev/null; then echo "lente Java == lente C++ ($(wc -l < "$out/cpp.csv") pontos)"; else echo "FALHOU: lente Java diferente da C++"; diff "$out/java.csv" "$out/cpp.csv" | head; exit 1; fi
# o shader de reprojecao + lente (texto copiado do VrRenderer.kt) rodando num WebGL de verdade == referencia Java
if command -v node >/dev/null && node -e "require('playwright')" 2>/dev/null; then
  java -cp "$out" AllTests dumpShader > "$out/shader.json"
  node shader_test.js "$out/shader.json"
else
  echo "(pulei o teste do shader: precisa de node + playwright)"
fi
