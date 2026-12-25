"""Hace de placa en el Bluetooth simulado del emulador de Android, para probar la app sin el ESP32.
   pip install 'bumble[android]' && python3 placa_simulada.py android-netsim carpeta
Anota en carpeta/recibido.txt lo que manda la app. Cada letra que se agregue a carpeta/ordenes.txt es un toque;
«x» corta la conexión, como al apagar la placa."""
import asyncio
import os
import sys
import time

from bumble.core import UUID, AdvertisingData
from bumble.device import Device
from bumble.gatt import Characteristic, CharacteristicValue, Service
from bumble.hci import Address, OwnAddressType
from bumble.transport import open_transport

SERVICIO = '6d617061-6365-4e74-8261-6c0065733200'
ESTADO, ORDEN = SERVICIO[:-1] + '1', SERVICIO[:-1] + '2'


async def simular(d, carpeta):
    recibido = open(os.path.join(carpeta, 'recibido.txt'), 'a', buffering=1)
    ordenes = os.path.join(carpeta, 'ordenes.txt')
    open(ordenes, 'a').close()

    def anotar(t):
        recibido.write(f'{time.time():.1f} {t}\n')

    def escribir(_, m):
        anotar(m[:1].decode() + ' ' + (m[1:].hex() if m[:1] == b'O' else m[1:].decode().replace('\x1f', ' | ')))

    orden = Characteristic(ORDEN, Characteristic.Properties.NOTIFY, Characteristic.READABLE, b'')
    estado = Characteristic(ESTADO, Characteristic.Properties.WRITE | Characteristic.Properties.WRITE_WITHOUT_RESPONSE,
                            Characteristic.WRITEABLE, CharacteristicValue(write=escribir))
    d.add_service(Service(SERVICIO, [estado, orden]))
    conexion = None

    def conectado(c):
        nonlocal conexion
        conexion = c
        anotar('+ conectado')
        c.on('disconnection', lambda motivo: anotar(f'- desconectado {motivo}'))

    d.on('connection', conectado)
    await d.power_on()
    await d.start_advertising(
        own_address_type=OwnAddressType.PUBLIC, auto_restart=True,
        advertising_data=bytes(AdvertisingData([(AdvertisingData.FLAGS, bytes([6])),
                                                (AdvertisingData.COMPLETE_LIST_OF_128_BIT_SERVICE_CLASS_UUIDS, UUID(SERVICIO).to_bytes())])),
        scan_response_data=bytes(AdvertisingData([(AdvertisingData.COMPLETE_LOCAL_NAME, b'MapaCentral')])))
    anotar('* encendida')
    vistas = 0
    while True:
        await asyncio.sleep(.2)
        nuevas = open(ordenes).read().split()
        for o in nuevas[vistas:]:
            anotar('> ' + o)
            if o == 'x' and conexion:
                await conexion.disconnect()
            elif conexion:
                await d.notify_subscribers(orden, o.encode())
        vistas = len(nuevas)


async def principal():
    async with await open_transport(sys.argv[1]) as t:
        d = Device.with_hci('MapaCentral', Address('F0:F1:F2:F3:F4:F5'), t.source, t.sink)
        await simular(d, sys.argv[2])


if __name__ == '__main__':
    asyncio.run(principal())
