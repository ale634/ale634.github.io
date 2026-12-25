# Mis páginas

Sitio personal publicado en **https://ale634.github.io**. Lo publica GitHub Pages: cada cambio que se sube a la rama `main` aparece en el sitio en uno o dos minutos. Como el navegador guarda copia de los archivos, a veces hay que recargar o esperar hasta 10 minutos para ver el cambio.

No hay que compilar ni instalar nada. Son archivos HTML, CSS y JavaScript comunes.

## Cómo está organizado

```
index.html            Inicio: muestra una tarjeta por cada página de paginas.js
paginas.js            Lista de páginas del sitio (título, descripción, carpeta, ícono)
compartido/
  tema.css            Colores, letras, botones y filas que usan todas las páginas
  pagina.css          Diseño base para páginas simples (inicio, plantilla)
plantilla/            Página en blanco lista para copiar
mapa/                 Mapa Central (estilo GTA)
  index.html          Solo la estructura de la pantalla
  css/mapa.css        Estilos propios del mapa
  js/                 El código, separado por tarea (ver abajo)
android/              App para Android (APK), aparte de la web (ver abajo)
esp32/                Programa de la pantalla auxiliar para el auto (ver abajo)
```

### Las partes del mapa (`mapa/js/`)

| Archivo | Qué hace |
|---|---|
| `config.js` | **Ajustes**: vista inicial, área, zona horaria, clima, buscador, rutas y servicios usados |
| `categorias.js` | **Categorías** de lugares (nombre, color, ícono) y nombres en español de cada tipo de lugar |
| `paletas.js` | **Colores del mapa** para amanecer, día, atardecer y noche, y cómo los cambia el clima |
| `estilo.js` | Capas del mapa: qué se dibuja (calles, agua, edificios, nombres) y en qué orden |
| `iconos.js` | Dibujo de los íconos redondos estilo juego |
| `ambiente.js` | Hora y clima: reloj de arriba, clima real, lluvia, relámpagos y panel "Ambiente" |
| `lugares.js` | Ficha de cada lugar, horarios y contacto, "Mis lugares" y lista de lugares en pantalla |
| `filtros.js` | Barra de categorías de abajo |
| `busqueda.js` | Buscador |
| `rutas.js` | Ruta GPS, indicaciones, navegación y "mantener apretado para marcar un punto" |
| `trafico.js` | Tráfico en vivo de Mapbox o TomTom: capa de calles por velocidad, panel "Tráfico" y la ruta que esquiva atascos (la usa `rutas.js`) |
| `radio.js` | Radio por internet: emisoras de Radio Browser, favoritas, estática al cambiar, barra mínima y controles en la pantalla de bloqueo |
| `vista-radio.js` | Vista de radio a pantalla completa: emisora actual, ondas animadas, dial de emisoras y minimapa (el mismo mapa achicado abajo a la izquierda). Se abre con el botón de radio o con `mapa/?vista=radio` |
| `radio.js` (canción) | Si hay un intermediario configurado, pregunta cada 20 s qué está sonando. La frecuencia AM/FM se adivina por el nombre o se carga en `config.js` → `radio.frecuencias` |
| `controles.js` | Botones laterales (ubicación, 3D, brújula) y nombre de la zona |
| `carga.js` | Pantalla de carga, progreso y diagnóstico si el mapa no carga |
| `hoja.js` | Panel que sube desde abajo |
| `util.js` | Herramientas chicas que usan todos (formatos, avisos, guardado) |
| `estado.js` | Datos compartidos (el mapa y si ya cargó) |
| `main.js` | Arranque: crea el mapa y prende cada parte |

## Cambios comunes

| Quiero… | Dónde |
|---|---|
| Cambiar dónde arranca el mapa o el área que cubre | `mapa/js/config.js` → `vista` y `limites` |
| Agregar o quitar una categoría, o cambiar su color | `mapa/js/categorias.js` → `CATEGORIAS` |
| Traducir un tipo de lugar que sale en inglés | `mapa/js/categorias.js` → `TIPOS` |
| Cambiar los colores del mapa de noche, de día… | `mapa/js/paletas.js` → `PALETAS` |
| Cambiar cuánto oscurece la lluvia o la tormenta | `mapa/js/paletas.js` → `CLIMAS` |
| Cambiar los colores de botones y paneles de todo el sitio | `compartido/tema.css` → `:root` |
| Cambiar cada cuánto se busca un camino más rápido navegando | `mapa/js/config.js` → `ruta.revisarMin` y `ruta.ahorroMin` |
| Cambiar los colores del tráfico o si se pintan las calles libres | `mapa/js/config.js` → `trafico` |
| Cambiar el país de las emisoras, la estática o el volumen de la radio | `mapa/js/config.js` → `radio` |
| Cambiar el acercamiento, la inclinación o el giro del minimapa | `mapa/js/config.js` → `radio.minimapa` |
| Cambiar un servicio (clima, rutas, buscador) | `mapa/js/config.js` → `servicios` |
| Agregar una función nueva al mapa | Un archivo nuevo en `mapa/js/` con una función `iniciarAlgo()` que se llama desde `main.js` |

## Agregar una página nueva

1. Copiá la carpeta `plantilla/` con el nombre nuevo (por ejemplo `calculadora/`).
2. Cambiá el título y el contenido de su `index.html`.
3. Agregá una línea en `paginas.js` para que aparezca en el inicio.

## Lo que guarda cada celular

El mapa guarda en el navegador de cada celular los lugares guardados, la categoría elegida, el modo de ambiente y el modo de ruta. Usa las claves `cpy.favs`, `cpy.cat`, `cpy.mode` y `cpy.rmode`. El tráfico usa `cpy.trafico` (mostrar u ocultar). La radio usa `cpy.radio.favs` (emisoras favoritas), `cpy.radio.last` (última emisora) y `cpy.radio.cache` (lista de emisoras, se renueva cada 12 horas). Si se les cambia el nombre, se pierde lo guardado.

## Nombre de la canción (Cloudflare)

Chrome no deja leer desde una página el título que viaja dentro de la transmisión de una radio. Por eso hay un intermediario chico en `cloudflare/radio-info.js`, publicado como Cloudflare Worker (plan gratis). Para publicarlo: Cloudflare → Workers & Pages → Create → Hello World → Deploy → Edit code → pegar el archivo → Deploy. Su dirección (`https://….workers.dev`) está en `config.js` → `intermediario`.

El mismo intermediario guarda las claves de tráfico como secretos (Worker → Settings → Variables and Secrets → Secret `MAPBOX_TOKEN` y/o `TOMTOM_KEY`). Si están las dos, el mapa usa Mapbox, que sí cubre Paraguay. El intermediario tiene un tope diario de pedidos a Mapbox (`TOPE`) para no pasarse del plan gratis. Así el tráfico anda en todos los dispositivos sin pegar la clave, y la clave nunca queda en este repositorio. Solo acepta pedidos desde `ale634.github.io` (lista `PERMITIDOS`).

## App Android (`android/`)

App nativa en Kotlin, de uso personal. No abre la web: tiene su propio mapa (MapLibre Native) y su propia radio (Media3), que sigue sonando con la app en segundo plano o la pantalla bloqueada.

| Dónde | Qué hace |
|---|---|
| `…/mapacentral/Ajustes.kt` | **Ajustes**: vista inicial, área, clima, buscador, navegación, país y servidores de la radio |
| `…/mapacentral/mapa/` | Mapa, colores según hora y clima, ubicación |
| `…/mapacentral/lugares/` | Fichas, Mis lugares, categorías y buscador |
| `…/mapacentral/rutas/` | Cálculo de rutas con tráfico, indicaciones y navegación |
| `…/mapacentral/radio/` | Emisoras, favoritas, el servicio que las hace sonar, la estática y la medida del sonido que mueve las ondas |
| `…/mapacentral/pantalla/` | Conexión Bluetooth con la pantalla auxiliar: qué se manda (`Protocolo.kt`), la conexión (`Enlace.kt`) y el servicio que la mantiene con el celular bloqueado |
| `…/mapacentral/ui/` | Pantallas: mapa (`Pantalla.kt`), buscador y paneles (`Explorar.kt`), ruta y navegación (`Navegar.kt`), vista de radio (`VistaRadio.kt`) y lista de emisoras (`RadioUi.kt`) |
| `app/src/main/assets/` | Estilo, colores e íconos copiados de la web |

- Si cambiás `estilo.js`, `paletas.js`, `categorias.js` o `iconos.js` de la web, pasalos a la app con `node android/herramientas/exportar.cjs`.
- Al subir cambios en `android/`, GitHub Actions (`.github/workflows/android.yml`) arma la APK y la prueba en un Android simulado (`android/herramientas/probar.py`).
- La APK sale **sin firmar**. La clave para firmarla no está acá porque el repositorio es público. Todas las versiones tienen que firmarse con la misma clave; si no, Android no deja actualizar y hay que desinstalar.
- En cada versión nueva sumá 1 a `versionCode` en `android/app/build.gradle.kts`.

## Pantalla auxiliar (`esp32/`)

Pantallita táctil con un ESP32 DevKit (WROOM-32) y una TFT de 2,8″ ST7789 con táctil XPT2046. Se conecta por Bluetooth a la app Android y muestra la emisora, la canción, el próximo giro y la velocidad. El mapa, el internet y el sonido siguen en el celular.

| Pantalla | ESP32 | Pantalla | ESP32 |
|---|---|---|---|
| VCC | 3V3 | LED | D32 |
| GND | GND | T_CLK | D25 |
| CS | D17 | T_CS | D33 |
| RESET | D4 | T_DIN | D26 |
| DC | D16 | T_DO | D35 |
| SDI (MOSI) | D23 | SDO (MISO) | sin conectar |
| SCK | D18 | T_IRQ | sin conectar |

| Dónde | Qué hace |
|---|---|
| `src/ajustes.h` | **Ajustes**: pines, velocidad de la imagen, luz de día y de noche |
| `src/dibujo.cpp` | Cómo se ve cada vista y dónde están los botones |
| `src/tablero.h` | Los datos que muestra y cómo se leen los mensajes de la app |
| `src/main.cpp` | Pantalla, táctil, Bluetooth y preparación de la primera vez |
| `src/letras.h` | Letras generadas con `herramientas/fuentes.py` |

- Botón BOOT de la placa: un toque da vuelta la imagen; 3 segundos apretado repite la prueba de colores y el ajuste del táctil.
- Compilar: `pio run` con [PlatformIO](https://platformio.org), dentro de `esp32/`. Para grabar por USB: `pio run -t upload`.
- Ver las pantallas en la compu, sin la placa: `herramientas/simular.sh`.
- Armar el instalador de una sola página, que graba la placa desde Chrome o Edge: `herramientas/instalador.py`.
- Si cambian los mensajes, hay que cambiarlos en los dos lados: `esp32/src/tablero.h` y `Protocolo.kt` de la app. `herramientas/placa_simulada.py` hace de placa para probar la app en el emulador.

## Importante

Este repositorio es público: no subas contraseñas, claves de servicios ni datos personales o del trabajo.

## Servicios que usa el mapa (gratuitos)

- Mapa: [OpenFreeMap](https://openfreemap.org) con datos de [OpenStreetMap](https://www.openstreetmap.org)
- Clima: [Open-Meteo](https://open-meteo.com)
- Horarios y contacto: Overpass API (OpenStreetMap)
- Buscador: Nominatim (OpenStreetMap)
- Rutas: OSRM de FOSSGIS (routing.openstreetmap.de)
- Tráfico y rutas con tráfico: [Mapbox](https://www.mapbox.com) (cubre Paraguay) o [TomTom](https://developer.tomtom.com) (clave guardada como secreto en el intermediario de Cloudflare). Hoy TomTom no tiene tráfico en vivo de Paraguay
- Radio: [Radio Browser](https://www.radio-browser.info) (directorio abierto de radios por internet)
- Motor del mapa: [MapLibre GL JS](https://maplibre.org) 4.7.1
