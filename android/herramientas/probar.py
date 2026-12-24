"""Prueba la APK en un Android conectado por adb: abre, elige una emisora y revisa que
siga sonando en segundo plano y con la pantalla bloqueada. Guarda capturas.
   python3 probar.py carpeta_capturas mapa app.apk
   python3 probar.py carpeta_capturas radio|fondo|horizontal"""
import re
import subprocess
import sys
import time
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
    sh(f'am start -W -n {APP}/.MainActivity')
    time.sleep(12)
    captura('7-auto')
    if tocar('♪|En vivo|En pausa|Sintonizando|Tocá para elegir'):
        time.sleep(5)
        captura('8-auto-radio')
    sh('wm size 2400x1080')
    sh('wm density 420')
    time.sleep(8)
    captura('9-celular-acostado')


{'mapa': mapa, 'radio': radio, 'fondo': fondo, 'horizontal': horizontal}[ETAPA]()
registro = adb('logcat', '-d')
open(f'{SALIDA}/logcat.txt', 'w').write(registro)
revisar('sin cierres inesperados', 'FATAL EXCEPTION' not in registro and f'Fatal signal' not in registro)
print('\nFallas:', fallas or 'ninguna')
sys.exit(bool(fallas))
