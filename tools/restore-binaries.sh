#!/bin/bash
# Restaura binarios guardados como .b64 (push por conector = solo texto UTF-8).
# Archivos grandes van partidos en .b64.partNN y se unen antes de decodificar.
set -euo pipefail
cd "$(dirname "$0")/.."
while read -r f; do
  if [ -f "$f.b64" ]; then
    base64 -d "$f.b64" > "$f"
    rm "$f.b64"
  elif ls "$f".b64.part* >/dev/null 2>&1; then
    cat "$f".b64.part* | base64 -d > "$f"
    rm "$f".b64.part*
  fi
done < tools/binaries.txt
# El push por conector pierde los bits de ejecución: restaurarlos.
chmod +x base/gradlew tools/*.sh
echo "Binarios restaurados: $(wc -l < tools/binaries.txt)"
