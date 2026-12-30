#!/usr/bin/env bash
set -euo pipefail
echo "=== BUILD MOD: SMP FORGE HARDCORE v1.2.0 (Fabric 1.20.1) ==="
command -v javac >/dev/null || { echo "[LOI] Can cai Java JDK 17!"; exit 1; }
command -v gradle >/dev/null || { echo "[LOI] Can cai Gradle 8.8 hoac dung GitHub Actions (.github/workflows/build.yml)!"; exit 1; }
gradle build --no-daemon
echo "[THANH CONG] File .jar nam trong build/libs/"
ls -lh build/libs/*.jar
