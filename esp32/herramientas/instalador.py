"""Arma el instalador: una sola página que graba la placa desde Chrome o Edge, sin instalar nada.
   pio run && LOVYAN=... herramientas/simular.sh && python3 herramientas/instalador.py salida.html      (desde la carpeta esp32/)"""
import base64
import glob
import io
import json
import os
import re
import sys
import tarfile
import urllib.request

ESPTOOL = 'https://registry.npmjs.org/esptool-js/-/esptool-js-0.8.0.tgz'      # Apache 2.0
ARMADO = '.pio/build/esp32/'
BOOT_APP0 = glob.glob(os.path.expanduser('~/.platformio/packages/framework-arduinoespressif32/tools/partitions/boot_app0.bin'))[0]
# Por partes y no en un solo bloque: así no se borra lo guardado en la placa (colores y táctil), que está en 0x9000
PARTES = [(0x1000, ARMADO + 'bootloader.bin'), (0x8000, ARMADO + 'partitions.bin'), (0xE000, BOOT_APP0), (0x10000, ARMADO + 'firmware.bin')]


def b64(d):
    return base64.b64encode(d).decode()


def imagen(ruta):
    from PIL import Image
    s = io.BytesIO()
    Image.open(ruta).save(s, 'PNG')
    return s.getvalue()


t = tarfile.open(fileobj=io.BytesIO(urllib.request.urlopen(ESPTOOL).read()))
esptool = t.extractfile('package/bundle.js').read()
version = re.search(r'Mapa Central ([\d.]+)', open('src/main.cpp').read()).group(1)
h = open('herramientas/instalador.html').read()
for k, v in {
    'VERSION': version, 'IMAGEN': b64(imagen('capturas/2-radio.ppm')), 'ESPTOOL': b64(esptool),
    'PARTES': json.dumps([{'lugar': a, 'datos': b64(open(f, 'rb').read())} for a, f in PARTES]),
}.items():
    h = h.replace(f'%{k}%', v)
open(sys.argv[1], 'w').write(h)
print(sys.argv[1], len(h) // 1024, 'KB, versión', version)
