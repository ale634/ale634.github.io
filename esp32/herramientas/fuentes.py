"""Pasa las letras de la app a imágenes para el ESP32 (formato VLW, con bordes suaves).
   pip install freetype-py && python3 herramientas/fuentes.py      (desde la carpeta esp32/)"""
import struct
import freetype

ORIGEN = '../android/app/src/main/res/font/'
# Castellano, portugués, guaraní y lo demás de Europa occidental. La app reemplaza el resto (Protocolo.kt).
TODO = [chr(c) for c in range(0x21, 0x7F)] + [chr(c) for c in range(0xA1, 0x100) if c != 0xAD] + list('ĨĩŨũẼẽỸỹ…')
FUENTES = [
    ('CHICA', 'barlow_condensed', 20, TODO),
    ('MEDIA', 'barlow_semibold', 22, TODO),
    ('TITULO', 'anton', 30, TODO),
    ('NUMERO', 'anton', 22, list('0123456789:.,AFMkmh-')),
    ('GRANDE', 'anton', 56, list('0123456789,.km-')),
    ('ENORME', 'anton', 92, list('0123456789-')),
]


def vlw(archivo, px, letras):
    f = freetype.Face(ORIGEN + archivo + '.ttf')
    f.set_pixel_sizes(0, px)
    tabla, imagenes, faltan = [], [], []
    for c in sorted(set(letras)):
        if not f.get_char_index(c):
            faltan.append(c)
            continue
        f.load_char(c, freetype.FT_LOAD_RENDER)
        g, b = f.glyph, f.glyph.bitmap
        datos = b''.join(bytes(b.buffer[y * b.pitch:y * b.pitch + b.width]) for y in range(b.rows))
        tabla.append(struct.pack('>7i', ord(c), b.rows, b.width, round(g.advance.x / 64), g.bitmap_top, g.bitmap_left, 0))
        imagenes.append(datos)
    if faltan:
        print(archivo, 'no tiene:', ''.join(faltan))
    f.load_char('d' if 'd' in letras else '0', freetype.FT_LOAD_RENDER)
    sube = f.glyph.bitmap_top
    baja = max([0] + [struct.unpack('>7i', t)[1] - struct.unpack('>7i', t)[4] for t in tabla])
    return struct.pack('>6i', len(tabla), 11, px, 0, sube, baja) + b''.join(tabla) + b''.join(imagenes)


with open('src/letras.h', 'w') as s:
    s.write('// Generado por herramientas/fuentes.py: no editar a mano.\n// Anton y Barlow, licencia SIL Open Font.\n#pragma once\n#include <cstdint>\n')
    for nombre, archivo, px, letras in FUENTES:
        d = vlw(archivo, px, letras)
        print(nombre, px, 'px:', len(d), 'bytes')
        s.write(f'static const uint8_t LETRA_{nombre}[] = {{\n')
        for i in range(0, len(d), 32):
            s.write(','.join(map(str, d[i:i + 32])) + ',\n')
        s.write('};\n')
