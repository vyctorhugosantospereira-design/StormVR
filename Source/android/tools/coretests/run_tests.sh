#!/usr/bin/env bash
# Testes da logica pura do app (pasta app/src/main/java/com/stormvr/app/core), sem Android SDK: so precisa do Java 17.
set -euo pipefail
cd "$(dirname "$0")"
out=$(mktemp -d)
javac -d "$out" ../../app/src/main/java/com/stormvr/app/core/*.java ./*.java
java -cp "$out" AllTests
