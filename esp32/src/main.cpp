// Pantalla auxiliar de Mapa Central: muestra lo que manda la app por Bluetooth y le devuelve los toques.
#include <Arduino.h>
#include <NimBLEDevice.h>
#include <Preferences.h>
#include <freertos/message_buffer.h>
#include "ajustes.h"
#include "dibujo.h"

/* ---------- Pantalla y táctil ---------- */
class Pantalla : public lgfx::LGFX_Device {
    lgfx::Panel_ST7789 panel;
    lgfx::Bus_SPI bus;
    lgfx::Light_PWM luz;
    lgfx::Touch_XPT2046 tactil;
public:
    Pantalla() {
        using namespace ajustes;
        auto b = bus.config();
        b.spi_host = VSPI_HOST; b.spi_mode = 0; b.freq_write = IMG_HZ; b.freq_read = 16000000;
        b.spi_3wire = false; b.use_lock = true; b.dma_channel = SPI_DMA_CH_AUTO;
        b.pin_sclk = IMG_SCK; b.pin_mosi = IMG_MOSI; b.pin_miso = -1; b.pin_dc = IMG_DC;
        bus.config(b);
        panel.setBus(&bus);
        auto p = panel.config();
        p.pin_cs = IMG_CS; p.pin_rst = IMG_RESET; p.pin_busy = -1;
        p.panel_width = p.memory_width = 240; p.panel_height = p.memory_height = 320;
        p.readable = false; p.bus_shared = false;
        panel.config(p);
        auto l = luz.config();
        l.pin_bl = IMG_LUZ; l.freq = 12000; l.pwm_channel = 7; l.invert = false;
        luz.config(l);
        panel.setLight(&luz);
        auto t = tactil.config();
        t.spi_host = HSPI_HOST; t.freq = TAC_HZ; t.pin_sclk = TAC_CLK; t.pin_mosi = TAC_DIN; t.pin_miso = TAC_DO; t.pin_cs = TAC_CS;
        t.pin_int = -1; t.bus_shared = false;
        t.x_min = 300; t.x_max = 3900; t.y_min = 300; t.y_max = 3900;
        tactil.config(t);
        panel.setTouch(&tactil);
        setPanel(&panel);
    }
    /** Los paneles ST7789 vienen en cuatro variantes: con o sin colores invertidos, y rojo y azul en orden o al revés. */
    void variante(int v) {
        auto p = panel.config();
        p.invert = v & 1; p.rgb_order = v & 2;
        panel.config(p);
        setRotation(getRotation());
        invertDisplay(false);
    }
};

static Pantalla tft;
static LGFX_Sprite franja(&tft);
static Preferences guardado;
static Tablero tablero;

/** Dibuja la pantalla de a franjas y manda solo las que cambiaron: no parpadea y entra en la memoria. */
template <class F> static void mostrar(F que, bool todo = false) {
    static uint32_t huella[ALTO / FRANJA];
    for (int i = 0; i < ALTO / FRANJA; i++) {
        que(franja, i * FRANJA);
        const uint32_t *p = (const uint32_t *)franja.getBuffer();
        uint32_t h = 2166136261u;
        for (int k = ANCHO * FRANJA / 2; k--;) h = (h ^ *p++) * 16777619u;
        if (h == huella[i] && !todo) continue;
        huella[i] = h;
        franja.pushSprite(0, i * FRANJA);
    }
}

/* ---------- Preparación: colores y táctil, solo la primera vez ---------- */
static bool tocando() { lgfx::touch_point_t p; return tft.getTouchRaw(&p) > 0; }
static void esperarSoltar() { for (uint32_t t = millis(); millis() - t < 150;) { if (tocando()) t = millis(); delay(10); } }

static void preparar() {
    tft.setBrightness(ajustes::LUZ_DIA);
    esperarSoltar();
    int v = 0;
    for (bool listo = false; !listo; v = listo ? v : (v + 1) % 4) {
        tft.variante(v);
        mostrar([&](LGFX_Sprite &s, int y) { dibujarColores(s, y, v, 4); }, true);
        for (uint32_t t = millis(); millis() - t < 5000 && !listo; delay(10)) listo = millis() - t > 400 && tocando();
    }
    Serial.printf("colores: variante %d\n", v);
    esperarSoltar();
    mostrar([](LGFX_Sprite &s, int y) { dibujarMensaje(s, y, "AJUSTAR EL TÁCTIL", "Ahora tocá la punta de cada", "flecha, en las cuatro esquinas"); }, true);
    delay(3500);
    uint16_t c[8];
    tft.fillScreen(TFT_BLACK);
    tft.calibrateTouch(c, 0xFF3EA5u, 0x000000u, 24);
    guardado.putBytes("tactil", c, sizeof c);
    guardado.putInt("colores", v);
    esperarSoltar();
}

/* ---------- Bluetooth ---------- */
static MessageBufferHandle_t buzon;         // de la tarea del Bluetooth a loop()
static volatile bool enlazado = false;
static NimBLECharacteristic *orden;

struct Servidor : NimBLEServerCallbacks {
    void onConnect(NimBLEServer *, NimBLEConnInfo &) override { enlazado = true; Serial.println("celular conectado"); }
    void onDisconnect(NimBLEServer *, NimBLEConnInfo &, int motivo) override { enlazado = false; Serial.printf("celular desconectado (%d)\n", motivo); }
};
struct Entrada : NimBLECharacteristicCallbacks {
    void onWrite(NimBLECharacteristic *c, NimBLEConnInfo &) override {
        NimBLEAttValue v = c->getValue();
        if (v.size() && v.size() <= 512) xMessageBufferSend(buzon, v.data(), v.size(), 0);      // si está lleno se pierde: la app repite todo cada tanto
    }
};

static void iniciarBluetooth() {
    buzon = xMessageBufferCreate(4096);
    NimBLEDevice::init(ajustes::NOMBRE);
    NimBLEDevice::setMTU(247);
    auto *servidor = NimBLEDevice::createServer();
    servidor->setCallbacks(new Servidor);
    servidor->advertiseOnDisconnect(true);
    auto *servicio = servidor->createService(ajustes::SERVICIO);
    servicio->createCharacteristic(ajustes::ESTADO, NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR)->setCallbacks(new Entrada);
    orden = servicio->createCharacteristic(ajustes::ORDEN, NIMBLE_PROPERTY::NOTIFY);
    auto *aviso = NimBLEDevice::getAdvertising();
    aviso->addServiceUUID(ajustes::SERVICIO);
    aviso->enableScanResponse(true);
    aviso->setName(ajustes::NOMBRE);
    aviso->start();
}

static void mandar(char c) { orden->notify((const uint8_t *)&c, 1); }

/* ---------- Toques y botón ---------- */
static void tocar(Zona z) {
    tablero.apretado = z;
    switch (z) {
    case Zona::ANTERIOR: mandar('a'); break;
    case Zona::ALTERNAR: mandar('p'); break;
    case Zona::SIGUIENTE: mandar('s'); break;
    case Zona::VISTA_RADIO: tablero.vista = Vista::RADIO; break;
    case Zona::VISTA_CAMINO: tablero.vista = Vista::CAMINO; break;
    case Zona::CAMBIAR: tablero.vista = tablero.vista == Vista::RADIO ? Vista::CAMINO : Vista::RADIO; break;
    default: break;
    }
}

static void revisarToque() {
    static uint32_t ultimo = 0;
    static bool abajo = false;
    int32_t x, y;
    if (tft.getTouch(&x, &y)) {
        ultimo = millis();
        if (!abajo) { abajo = true; tocar(zonaEn(tablero, x, y)); }
    } else if (abajo && millis() - ultimo > 80) {       // el táctil resistivo titila: hace falta soltar de verdad
        abajo = false;
        tablero.apretado = Zona::NADA;
    }
}

/** Botón BOOT: un toque da vuelta la imagen, 3 segundos vuelve a preparar colores y táctil. */
static void revisarBoton() {
    static uint32_t desde = 0;
    bool abajo = digitalRead(ajustes::BOTON) == LOW;
    static bool suelto = false;                 // apretado desde el arranque no cuenta
    if (!abajo) suelto = true;
    if (!suelto) return;
    if (abajo && !desde) desde = millis();
    if (abajo && millis() - desde > 3000) { guardado.remove("tactil"); ESP.restart(); }
    if (!abajo && desde) {
        if (millis() - desde > 40) {
            int r = tft.getRotation() == 1 ? 3 : 1;
            tft.setRotation(r);
            guardado.putInt("giro", r);
            mostrar([](LGFX_Sprite &s, int y) { dibujar(s, y, tablero, 0); }, true);
        }
        desde = 0;
    }
}

static void revisarLuz() {
    static uint32_t conCelular = 0;
    static int puesta = -1;
    if (tablero.conectado) conCelular = millis();
    int m = tablero.minutos();
    static bool noche = false;
    if (m >= 0) noche = m >= ajustes::NOCHE_DESDE || m < ajustes::NOCHE_HASTA;
    int l = millis() - conCelular > ajustes::ESPERA_MS ? ajustes::LUZ_ESPERA : noche ? ajustes::LUZ_NOCHE : ajustes::LUZ_DIA;
    if (l != puesta) tft.setBrightness(puesta = l);
}

/* ---------- Arranque ---------- */
void setup() {
    Serial.begin(115200);
    Serial.println("\nPantalla auxiliar de Mapa Central 1.0");
    pinMode(ajustes::BOTON, INPUT_PULLUP);
    guardado.begin("pantalla");
    tft.init();
    tft.setRotation(guardado.getInt("giro", 1));
    franja.setColorDepth(16);
    if (!franja.createSprite(ANCHO, FRANJA) || !prepararLetras()) { Serial.println("sin memoria"); delay(5000); ESP.restart(); }

    uint16_t c[8];
    if (guardado.getBytes("tactil", c, sizeof c) != sizeof c) { preparar(); guardado.getBytes("tactil", c, sizeof c); }
    tft.setTouchCalibrate(c);
    tft.variante(guardado.getInt("colores", 0));
    tft.fillScreen(TFT_BLACK);
    iniciarBluetooth();
    Serial.printf("lista, memoria libre: %u\n", (unsigned)ESP.getFreeHeap());
}

void loop() {
    static uint32_t antes = millis();
    uint32_t inicio = millis();
    float dt = (inicio - antes) / 1000.f;
    antes = inicio;

    if (enlazado != tablero.conectado) {
        if (enlazado) tablero.conectado = true; else tablero.desconectar();
    }
    static uint8_t m[512];
    while (size_t n = xMessageBufferReceive(buzon, m, sizeof m, 0)) if (tablero.conectado) tablero.leer(m, n);
    tablero.suavizar(dt);
    revisarToque();
    revisarBoton();
    revisarLuz();
    mostrar([&](LGFX_Sprite &s, int y) { dibujar(s, y, tablero, inicio / 1000.f); });

    uint32_t tardo = millis() - inicio;
    delay(tardo < 40 ? 40 - tardo : 1);         // hasta 25 cuadros por segundo
}
