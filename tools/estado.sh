#!/usr/bin/env bash
# Consulta rápida (no bloquea) del estado de la compilación desacoplada.
cd "$(dirname "$0")/.." || exit 1
OUT=entrega
if [ ! -f "$OUT/ESTADO.txt" ]; then echo "Aún no se ha lanzado la compilación (no existe entrega/ESTADO.txt)."; exit 0; fi
cat "$OUT/ESTADO.txt"
if [ -f "$OUT/build.pid" ]; then
  if kill -0 "$(cat "$OUT/build.pid")" 2>/dev/null; then echo "Proceso: ACTIVO (pid $(cat "$OUT/build.pid"))"; else echo "Proceso: no activo"; fi
fi
echo "──── últimas líneas del registro ────"
tail -n "${1:-25}" "$OUT/build.log" 2>/dev/null
[ -f "$OUT/ENTREGA.txt" ] && { echo "──── ENTREGA ────"; cat "$OUT/ENTREGA.txt"; }
exit 0
