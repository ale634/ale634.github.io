"""Prueba la APK en un Android conectado por adb: abre, elige una emisora y revisa que
siga sonando en segundo plano y con la pantalla bloqueada. Guarda capturas.
   python3 probar.py carpeta_capturas mapa app.apk
   python3 probar.py carpeta_capturas rutas|radio|pantalla|fondo|horizontal
La etapa «pantalla» necesita esp32/herramientas/placa_simulada.py andando con la misma carpeta."""
import json
import re
import subprocess
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

SALIDA, ETAPA = sys.argv[1:3]
APP = 'io.github.ale634.mapacentral'
fallas = []


def adb(*a, binario=False):
    try:
        r = subprocess.run(['adb', *a], capture_output=True, timeout=90)
    except subprocess.TimeoutExpired:
        print('adb no respondió a tiempo:', a, flush=True)
        return b'' if binario else ''
    return r.stdout if binario else r.stdout.decode(errors='replace') + r.stderr.decode(errors='replace')


def sh(c):
    return adb('shell', c)


def captura(nombre):
    with open(f'{SALIDA}/{nombre}.png', 'wb') as f:
        f.write(adb('exec-out', 'screencap', '-p', binario=True))


def nodos():
    for _ in range(3):
        sh('rm -f /sdcard/v.xml; timeout 15 uiautomator dump /sdcard/v.xml')
        t = adb('exec-out', 'cat', '/sdcard/v.xml')
        try:
            return list(ET.fromstring(t[t.index('<?xml'):]).iter('node'))
        except (ValueError, ET.ParseError):
            time.sleep(2)
    return []


def buscar(texto):
    for n in nodos():
        if re.search(texto, n.get('content-desc') or '') or re.search(texto, n.get('text') or ''):
            return [int(x) for x in re.findall(r'\d+', n.get('bounds'))]


def tocar(texto):
    b = buscar(texto)
    if not b:
        revisar(f'encontrar «{texto}»', False)
        return False
    sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}')
    time.sleep(2)
    return True


def sesion():
    """Estado de la radio según Android: (número de estado, texto que muestra)."""
    t = sh('dumpsys media_session')
    i = t.find('package=' + APP)
    if i < 0:
        return 0, ''
    t = t[i:i + 3000]
    e = re.search(r'state=(?:\w+\()?(\d+)', t)
    d = re.search(r'description=(.*)', t)
    return int(e.group(1)) if e else 0, d.group(1).strip() if d else ''


def esperar_sonando(seg=30):
    for _ in range(seg // 2):
        if sesion()[0] == 3:
            return True
        time.sleep(2)
    return False


def revisar(que, bien, extra=''):
    print(('BIEN  ' if bien else 'FALLA ') + que, extra, flush=True)
    if not bien:
        fallas.append(que)


def mapa():
    sh('settings put global window_animation_scale 0')
    sh('settings put system screen_off_timeout 1800000')
    print(adb('install', '-g', sys.argv[3]))
    adb('emu', 'geo', 'fix', '-57.6359', '-25.2822')
    print(sh(f'am start -W -n {APP}/.MainActivity'))
    cargo = False
    limite = time.time() + 100
    while not cargo and time.time() < limite:
        captura('0-inicio')
        vistos = [(n.get('text') or '') + (n.get('content-desc') or '') for n in nodos()]
        print('En pantalla:', [v for v in vistos if v], flush=True)
        cargo = any('Seguir mi' in v for v in vistos) and not any(re.search('Cargando el mapa|No pude cargar', v) for v in vistos)
        time.sleep(3)
    revisar('el mapa carga', cargo)
    time.sleep(8)
    captura('1-mapa')

    tocar('Seguir mi ubicación')
    adb('emu', 'geo', 'fix', '-57.6359', '-25.2822')
    time.sleep(12)
    captura('2-ubicacion')


def pedir(url):
    r = urllib.request.Request(url, headers={'User-Agent': 'MapaCentral-prueba/0.3'})
    return json.load(urllib.request.urlopen(r, timeout=30))


def ir_a(lon, lat, nudos=16):
    adb('emu', 'geo', 'fix', f'{lon:.6f}', f'{lat:.6f}', '100', '9', str(nudos))


def textos():
    return ' | '.join(t for n in nodos() for t in (n.get('text'), n.get('content-desc')) if t)


def rutas():
    casa = (-57.6359, -25.2822)
    ir_a(*casa, 0)
    tocar('Buscar un lugar')
    for _ in range(3):                  # el teclado simulado a veces se come una letra
        for i, palabra in enumerate(('Shopping', 'del', 'Sol')):     # en Android 14 el «%s» de input corta el texto
            if i:
                sh('input keyevent KEYCODE_SPACE')
            sh(f'input text {palabra}')
        time.sleep(4)
        if buscar('^Shopping del Sol$'):
            break
        print('Se escribió mal, otra vez', flush=True)
        tocar('Borrar la búsqueda')
        tocar('Buscar un lugar')
    captura('2-buscador-a')
    sh('input keyevent 66')
    time.sleep(8)
    captura('2-buscador-b')
    revisar('el buscador encuentra en toda la zona', bool(buscar('En toda la zona')))
    caja = '-57.9,-25.0,-57.0,-25.95'
    d = pedir('https://nominatim.openstreetmap.org/search?format=jsonv2&limit=10&countrycodes=py&accept-language=es&bounded=1&viewbox='
              + caja + '&q=' + urllib.parse.quote('Shopping del Sol'))[0]
    destino = (float(d['lon']), float(d['lat']))
    b = buscar('En toda la zona')
    sh(f'input tap {(b[0] + b[2]) // 2} {b[3] + 90}')
    time.sleep(9)
    captura('2-ficha')
    tocar('^Guardar$')
    revisar('se guarda el lugar', bool(buscar('Quitar de guardados')))
    ir_a(*casa, 0)
    tocar('^Cómo llegar$')
    time.sleep(8)
    captura('2-ruta')
    revisar('calcula la ruta desde tu ubicación', bool(buscar('Desde tu ubicación')))
    revisar('la ruta trae dato de tráfico', bool(buscar('Tráfico en vivo')))
    tocar('^Bici$')
    time.sleep(6)
    revisar('calcula en bici', bool(buscar('^Iniciar$')) and not buscar('Tráfico en vivo:'))
    tocar('^Auto$')
    time.sleep(6)
    tocar('^Iniciar$')
    time.sleep(3)
    captura('2-navegar-a')

    camino = pedir('https://radio-info.alej-armin.workers.dev/mapbox/ruta?modo=auto&c=%.6f,%.6f;%.6f,%.6f' % (*casa, *destino))
    puntos = camino['routes'][0]['geometry']['coordinates']
    antes = textos()
    for p in puntos[1:40]:
        ir_a(*p)
        time.sleep(1)
    captura('2-navegar-b')
    ahora = textos()
    print('Al salir:', antes[:300], '\nEn camino:', ahora[:300], flush=True)
    avanza = 'llegás' in ahora and ahora != antes and 'Buscando tu' not in ahora
    revisar('la navegación avanza', avanza)
    if not avanza:                      # ¿el GPS simulado dejó de mandar, o la app dejó de escuchar?
        print('\n'.join(x for x in sh('dumpsys location').splitlines() if re.search(r'last location|mapacentral|Location\[|gps provider', x))[:5000], flush=True)
    tocar('Tocá para elegir|En pausa')
    time.sleep(5)
    captura('2-navegar-radio')
    tocar('^Mapa$')
    # Desvío: a unos 400 m del camino
    visto = False
    x, y = puntos[40]
    for i in range(6):
        ir_a(x + .003 + i * .0001, y + .003)
        time.sleep(1)
        visto = visto or 'Recalculando' in textos()
    print('Se vio el cartel de recalcular:', visto)
    time.sleep(8)
    captura('2-navegar-desvio')
    ahora = textos()
    revisar('recalcula al desviarse', 'llegás' in ahora and 'Recalculando' not in ahora, ahora[:200])
    for p in puntos[-3:]:
        ir_a(*p)
        time.sleep(2)
    captura('2-llegada')
    for _ in range(3):
        ir_a(*destino)
        time.sleep(1)
    time.sleep(2)
    revisar('avisa la llegada y termina', not buscar('^Terminar$'))


def tecla(nombre):
    """Botón de medios, como los del Bluetooth. Con la pantalla apagada adb no lo entrega: se la prende (sin desbloquear)."""
    sh('input keyevent KEYCODE_WAKEUP')
    time.sleep(1)
    sh(f'input keyevent KEYCODE_MEDIA_{nombre}')


def buscar_viva():
    """Desde el simulador algunas radios de Paraguay no responden: pasa a la siguiente hasta que suene una."""
    for _ in range(6):
        if esperar_sonando(16):
            return True
        print('No sonó:', sesion(), flush=True)
        tecla('NEXT')
    return False


def radio():
    tocar('Tocá para elegir')
    time.sleep(5)
    captura('3-vista-radio')
    tocar(r'^Todas$')
    time.sleep(4)
    tocar(r'^Todas \(')
    captura('4-lista')
    filas = [n.get('text') for n in nodos() if n.get('text')]
    total = next((int(m.group(1)) for f in filas if (m := re.match(r'Todas \((\d+)\)', f))), 0)
    revisar('llega la lista de emisoras', total > 0, f'({total})')
    b = buscar('Agregar a favoritas')
    if b:
        sh(f'input tap {b[0] - 350} {(b[1] + b[3]) // 2}')
    revisar('suena una emisora', buscar_viva(), sesion())
    sh('input keyevent KEYCODE_BACK')
    time.sleep(3)
    captura('5-sonando-a')
    time.sleep(1)
    captura('5-sonando-b')
    tocar(r'^Mapa$')
    time.sleep(4)
    captura('5-vuelta-al-mapa')
    tocar('♪|En vivo')


def recibido(tipo='', desde=0.0):
    """Lo que le llegó a la placa simulada, sin la hora: solo de ese tipo y desde ese momento."""
    l = [x.split(' ', 1) for x in open(f'{SALIDA}/recibido.txt').read().splitlines()]
    return [t for h, t in l if float(h) >= desde and t.startswith(tipo)]


def esperar_recibido(patron, desde, seg=20):
    for _ in range(seg * 2):
        if any(re.search(patron, t) for t in recibido(desde=desde)):
            return True
        time.sleep(.5)
    return False


def toque(letra):
    with open(f'{SALIDA}/ordenes.txt', 'a') as f:
        f.write(letra + '\n')
    return time.time()


def pantalla():
    sh(f'am force-stop {APP}')          # empieza de cero, aunque la etapa anterior haya quedado a medias
    ir_a(-57.6359, -25.2822)
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(12)
    t = time.time()
    tocar('^Pantalla auxiliar$')
    captura('6-aux-apagada')
    tocar('^Prender$')
    if buscar('Permitir|Allow|Turn on|Activar'):
        captura('6-aux-permiso')
        tocar('Permitir|Allow|Turn on|Activar')
    revisar('la app encuentra la pantalla y se conecta', esperar_recibido(r'^\+', t, 60))
    revisar('le llega la hora', esperar_recibido(r'^H \d\d:\d\d$', t))
    revisar('le llega la emisora', esperar_recibido(r'^R \d \|.*\| .+', t), recibido('R', t)[-1:])
    time.sleep(2)
    captura('6-aux-conectada')
    revisar('la app dice que está conectada', bool(buscar('^Conectada$')))

    # La app recién se abrió: la radio está parada y el reproductor, vacío
    sh('input keyevent KEYCODE_HOME')
    time.sleep(3)
    for letra, nombre in (('s', 'siguiente'), ('a', 'anterior')):
        antes = recibido('R')[-1].split(' | ')[-1]
        t = toque(letra)
        revisar(f'el toque en «{nombre}» cambia de emisora con la app tapada',
                esperar_recibido(rf'^R [12] \|.*\| (?!{re.escape(antes)}$)', t), (antes, recibido('R', t)[-1:]))
    if buscar_viva():
        revisar('le llegan las ondas', esperar_recibido('^O ', time.time()), recibido('O')[-3:])
    sh('input keyevent KEYCODE_SLEEP')
    time.sleep(5)
    t = time.time()
    for i in range(6):
        ir_a(-57.6359 + i * .0003, -25.2822, 24)
        time.sleep(1.5)
    revisar('la velocidad sigue llegando con el celular bloqueado', esperar_recibido(r'^V 4\d', t, 5), recibido('V', t))
    buscar_viva()
    t = toque('p')
    revisar('el toque en pausa la para', esperar_recibido(r'^R 0', t), recibido('R', t))
    t = toque('p')
    revisar('otro toque la vuelve a prender', esperar_recibido(r'^R [12]', t), recibido('R', t))
    t = toque('x')
    revisar('si la placa se apaga, vuelve a conectarse sola', esperar_recibido(r'^\+', t, 60) and esperar_recibido('^R', t), recibido(desde=t)[:6])
    sh('input keyevent KEYCODE_WAKEUP')
    sh('wm dismiss-keyguard')
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(3)

    # Un viaje, con la app a la vista y después tapada
    t = time.time()
    tocar('^Cerrar$')
    ir_a(-57.6359, -25.2822, 0)
    tocar('^Mis lugares$')
    if tocar('^Shopping') and tocar('^Cómo llegar$'):
        time.sleep(8)
        tocar('^Iniciar$')
        ir_a(-57.6359, -25.2822)
        revisar('le llega el próximo giro', esperar_recibido(r'^G 1 \| [FRL] \|', t), recibido('G', t)[-1:])
        sh('input keyevent KEYCODE_HOME')
        time.sleep(3)
        antes = recibido('G')[-1]
        for i in range(8):
            ir_a(-57.6359 + i * .0002, -25.2822 - i * .0002)
            time.sleep(1.5)
        revisar('el viaje avanza con la app tapada', recibido('G')[-1] != antes, (antes, recibido('G')[-1]))
        sh(f'am start -W -n {APP}/.MainActivity')
        time.sleep(3)
        captura('6-aux-viaje')
        tocar('^Terminar$')
        revisar('al terminar se lo avisa', esperar_recibido(r'^G 0', t))
    tocar('♪|En vivo|En pausa|Sintonizando')
    buscar_viva()                       # la etapa que sigue espera la radio sonando


def fondo():
    sh('input keyevent KEYCODE_HOME')
    time.sleep(15)
    revisar('sigue con la app en segundo plano', sesion()[0] == 3, sesion())
    sh('input keyevent KEYCODE_SLEEP')
    time.sleep(30)
    revisar('sigue con la pantalla bloqueada', sesion()[0] == 3, sesion())
    antes = sesion()[1]
    tecla('NEXT')
    time.sleep(3)
    revisar('el botón siguiente cambia de emisora', sesion()[1] not in ('', antes), sesion())
    buscar_viva()
    tecla('PAUSE')
    time.sleep(3)
    revisar('el botón de pausa la para', sesion()[0] != 3, sesion())
    captura('6-bloqueada-en-pausa')
    tecla('PLAY')
    revisar('el botón de reproducir la retoma', esperar_sonando(), sesion())
    captura('6-bloqueada')

    # Con la app cerrada, como al subir al auto
    tecla('PAUSE')
    time.sleep(3)
    sh('wm dismiss-keyguard')
    sh('input keyevent KEYCODE_HOME')
    time.sleep(12)
    sh(f'am kill {APP}')
    time.sleep(3)
    print('Proceso tras cerrarla:', sh(f'pidof {APP}').strip() or 'cerrado')
    tecla('PLAY')
    revisar('con la app cerrada, el botón de reproducir la retoma', esperar_sonando(), sesion())


def horizontal():
    # Una pantalla de auto típica: 1024x600 en proporción
    sh('wm size 1024x600')
    sh('wm density 160')
    sh(f'am force-stop {APP}')      # el mapa toma la densidad al abrir
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(12)
    captura('7-auto')
    if tocar('♪|En vivo|En pausa|Sintonizando|Tocá para elegir'):
        time.sleep(5)
        captura('8-auto-radio')
        tocar('^Mapa$')
    tocar('^Mis lugares$')
    if tocar('^Shopping'):
        ir_a(-57.6359, -25.2822, 0)
        tocar('^Cómo llegar$')
        time.sleep(8)
        captura('8-auto-ruta')
        tocar('^Iniciar$')
        ir_a(-57.6354, -25.2826)
        time.sleep(5)
        captura('8-auto-navegar')
    sh('wm size 2400x1080')
    sh('wm density 420')
    sh(f'am force-stop {APP}')
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(12)
    captura('9-celular-acostado')
    tocar('^Mis lugares$')
    if tocar('^Shopping'):
        tocar('^Cómo llegar$')
        time.sleep(8)
        captura('9-celular-acostado-ruta')


{'mapa': mapa, 'rutas': rutas, 'radio': radio, 'pantalla': pantalla, 'fondo': fondo, 'horizontal': horizontal}[ETAPA]()
registro = adb('logcat', '-d')
open(f'{SALIDA}/logcat.txt', 'w').write(registro)
revisar('sin cierres inesperados', 'FATAL EXCEPTION' not in registro and f'Fatal signal' not in registro)
print('\nFallas:', fallas or 'ninguna')
sys.exit(bool(fallas))
