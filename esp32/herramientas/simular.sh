#!/bin/sh
# Arma el simulador, prueba los mensajes y deja las pantallas en capturas/. Hace falta g++, SDL2 y LovyanGFX.
#   LOVYAN=ruta/a/LovyanGFX herramientas/simular.sh      (desde la carpeta esp32/)
set -e
L="${LOVYAN:-.pio/libdeps/esp32/LovyanGFX}/src"
mkdir -p simulador capturas
B="-O2 -DLGFX_SDL -I$L $(sdl2-config --cflags)"
if [ ! -f simulador/lovyan.a ]; then
  find "$L/lgfx/v1" "$L/lgfx/utility" "$L/lgfx/Fonts" \( -name '*.c' -o -name '*.cpp' \) ! -path '*/platforms/*' | nl | while read -r n f; do
    echo "$f simulador/$n.o"
  done | xargs -P4 -L1 sh -c 'case $0 in *.c) gcc '"$B"' -c "$0" -o "$1";; *) g++ -std=c++17 '"$B"' -c "$0" -o "$1";; esac'
  ar rc simulador/lovyan.a simulador/*.o
fi
g++ -std=c++17 -Wall $B herramientas/simular.cpp src/dibujo.cpp simulador/lovyan.a -o simulador/simular $(sdl2-config --libs) -lpthread
SDL_VIDEODRIVER=dummy simulador/simular
