#include "dibujo.h"
#include "letras.h"
#include <algorithm>
#include <cmath>

// Colores de compartido/tema.css
static constexpr uint32_t FONDO = 0x140B2Eu, PANEL = 0x241743u, LINEA = 0x3A2C5Cu, BLANCO = 0xFFFFFFu, SUAVE = 0xCBC1E8u;
static constexpr uint32_t ROSA = 0xFF3EA5u, ROSA_CLARO = 0xFF8FCAu, NARANJA = 0xFF8A5Bu, CIAN = 0x22E3FFu, TINTA = 0x1A0628u, AMBAR = 0xFFB347u;

// Botones de abajo
static constexpr int BOT_Y = 180, BOT_ALTO = 56, BOT_X[3] = {8, 112, 216}, BOT_ANCHO = 96;

/* ---------- Letras ---------- */
struct Letra {
    lgfx::VLWfont f;
    lgfx::PointerWrapper p;
    bool cargar(const uint8_t *d, size_t n) { p.set(d, n); return f.loadFont(&p); }
};
static Letra CHICA, MEDIA, TITULO, NUMERO, GRANDE, ENORME;

bool prepararLetras() {
    return CHICA.cargar(LETRA_CHICA, sizeof LETRA_CHICA) && MEDIA.cargar(LETRA_MEDIA, sizeof LETRA_MEDIA) &&
           TITULO.cargar(LETRA_TITULO, sizeof LETRA_TITULO) && NUMERO.cargar(LETRA_NUMERO, sizeof LETRA_NUMERO) &&
           GRANDE.cargar(LETRA_GRANDE, sizeof LETRA_GRANDE) && ENORME.cargar(LETRA_ENORME, sizeof LETRA_ENORME);
}

static uint32_t mezclar(uint32_t a, uint32_t b, float k) {
    k = k < 0 ? 0 : k > 1 ? 1 : k;
    auto m = [&](int s) { int x = (a >> s) & 255, y = (b >> s) & 255; return (uint32_t)(x + (y - x) * k) << s; };
    return m(16) | m(8) | m(0);
}

/** Una franja de la pantalla: recibe coordenadas de la pantalla entera y dibuja solo lo que cae adentro. */
struct Lienzo {
    LGFX_Sprite &s;
    int o;
    bool toca(int y0, int y1) const { return y1 >= o && y0 < o + FRANJA; }

    int ancho(Letra &l, const std::string &t) { s.setFont(&l.f); return s.textWidth(t.c_str()); }

    /** [base] es la línea donde se apoya el texto. [donde]: -1 izquierda, 0 centro, 1 derecha. */
    void texto(Letra &l, const std::string &t, int x, int base, uint32_t color, int donde = -1) {
        if (t.empty() || !toca(base - l.f.maxAscent, base + l.f.maxDescent)) return;
        s.setFont(&l.f);
        s.setTextColor(color);
        s.setTextDatum(donde < 0 ? textdatum_t::baseline_left : donde ? textdatum_t::baseline_right : textdatum_t::baseline_center);
        s.drawString(t.c_str(), x, base - o);
    }

    /** Si no entra en el ancho, se desplaza y vuelve a empezar. */
    void corrido(Letra &l, const std::string &t, int x, int base, int w, uint32_t color, float seg) {
        if (t.empty() || !toca(base - l.f.maxAscent, base + l.f.maxDescent)) return;
        int largo = ancho(l, t);
        if (largo <= w) { texto(l, t, x, base, color); return; }
        int vuelta = largo + 48;
        float total = vuelta / 40.f + 2.f;                  // 40 píxeles por segundo, con 2 s quieto al empezar
        float r = fmodf(seg, total) - 2.f;
        int dx = r < 0 ? 0 : (int)(r * 40);
        s.setClipRect(x, 0, w, FRANJA);
        texto(l, t, x - dx, base, color);
        texto(l, t, x - dx + vuelta, base, color);
        s.clearClipRect();
    }

    void caja(int x, int y, int w, int h, int r, uint32_t c) { if (toca(y, y + h)) s.fillSmoothRoundRect(x, y - o, w, h, r, c); }
    void linea(float x0, float y0, float x1, float y1, float r, uint32_t c) {
        if (toca((int)(std::min(y0, y1) - r - 1), (int)(std::max(y0, y1) + r + 1))) s.drawWideLine(lroundf(x0), lroundf(y0) - o, lroundf(x1), lroundf(y1) - o, r, c);
    }
    void triangulo(float ax, float ay, float bx, float by, float cx, float cy, uint32_t c) {
        s.fillTriangle(lroundf(ax), lroundf(ay) - o, lroundf(bx), lroundf(by) - o, lroundf(cx), lroundf(cy) - o, c);
        linea(ax, ay, bx, by, 1, c); linea(bx, by, cx, cy, 1, c); linea(cx, cy, ax, ay, 1, c);     // bordes suaves
    }
    void rect(int x, int y, int w, int h, uint32_t c) { if (toca(y, y + h)) s.fillRect(x, y - o, w, h, c); }

    void fondo() { s.fillScreen(FONDO); }
};

/* ---------- Partes ---------- */
static void encabezado(Lienzo &l, const Tablero &e) {
    if (!l.toca(0, 38)) return;
    l.texto(NUMERO, e.hora, 10, 27, BLANCO);
    // Pestañas para cambiar de vista
    bool camino = e.vista == Vista::CAMINO;
    l.caja(84, 4, 152, 30, 15, PANEL);
    l.caja(camino ? 160 : 84, 4, 76, 30, 15, ROSA);
    l.texto(CHICA, "Radio", 122, 25, camino ? SUAVE : TINTA, 0);
    l.texto(CHICA, "Camino", 198, 25, camino ? TINTA : SUAVE, 0);
    if (!camino && e.velocidad >= 0) {
        l.texto(CHICA, "km/h", 312, 26, SUAVE, 1);
        l.texto(NUMERO, std::to_string(e.velocidad), 312 - l.ancho(CHICA, "km/h") - 5, 27, CIAN, 1);
    }
}

static void botones(Lienzo &l, const Tablero &e) {
    if (!l.toca(BOT_Y, BOT_Y + BOT_ALTO)) return;
    const Zona z[3] = {Zona::ANTERIOR, Zona::ALTERNAR, Zona::SIGUIENTE};
    const int cy = BOT_Y + BOT_ALTO / 2;
    for (int i = 0; i < 3; i++) {
        bool medio = i == 1, tocado = e.apretado == z[i];
        int cx = BOT_X[i] + BOT_ANCHO / 2;
        l.caja(BOT_X[i], BOT_Y, BOT_ANCHO, BOT_ALTO, 18, tocado ? BLANCO : medio ? ROSA : LINEA);
        if (!medio && !tocado) l.caja(BOT_X[i] + 2, BOT_Y + 2, BOT_ANCHO - 4, BOT_ALTO - 4, 16, PANEL);
        uint32_t c = medio || tocado ? TINTA : BLANCO;
        if (medio) {
            if (e.radio) l.caja(cx - 11, cy - 11, 22, 22, 3, c);
            else l.triangulo(cx - 9, cy - 13, cx - 9, cy + 13, cx + 13, cy, c);
        } else {
            int d = i ? 1 : -1;
            l.triangulo(cx - 11 * d, cy - 11, cx - 11 * d, cy + 11, cx + 6 * d, cy, c);
            l.rect(d > 0 ? cx + 8 : cx - 12, cy - 12, 5, 25, c);
        }
    }
}

static void ondas(Lienzo &l, const Tablero &e, float t, int y0, int alto) {
    if (!l.toca(y0, y0 + alto)) return;
    struct { uint32_t c; float fuerza, vel, forma; } o[4] = {
        {AMBAR, e.nivel[2] * .8f, 1.8f, .55f},
        {NARANJA, (e.nivel[0] + e.nivel[1]) * .45f, 1.3f, .8f},
        {CIAN, e.nivel[1], 1.f, 1.f},
        {ROSA, e.nivel[0] * 1.15f, .7f, 1.15f},
    };
    const float cy = y0 + alto / 2.f, medio = alto / 2.f - 2;
    for (auto &w : o) {
        float amp = (e.radio == 1 ? .3f : .05f) + w.fuerza;
        float antes = cy;
        uint32_t brillo = mezclar(FONDO, w.c, .35f);
        for (int x = 0; x < ANCHO; x += 2) {
            float u = x / (float)ANCHO, borde = sinf(3.14159f * u);
            float y = sinf(u * 9 * w.forma + t * 2.2f * w.vel) * .55f + sinf(u * 23 / w.forma - t * 3.1f * w.vel) * .3f + sinf(u * 4 + t * w.vel) * .4f;
            if (e.radio == 1) y += sinf(x * 12.9898f + floorf(t * 15) * 78.233f) * .6f;       // estática mientras sintoniza
            float py = cy + std::max(-medio, std::min(medio, y * borde * alto * .42f * amp));
            int a = (int)std::min(antes, py), b = (int)std::max(antes, py);
            l.rect(x, a - 2, 2, b - a + 5, brillo);
            l.rect(x, a - 1, 2, b - a + 3, w.c);
            antes = py;
        }
    }
}

/** Flecha de giro: sube, dobla y termina en punta hacia el ángulo pedido. */
static void giro(Lienzo &l, const Tablero &e, int cx, int cy) {
    if (!l.toca(cy - 56, cy + 56)) return;
    const uint32_t c = ROSA_CLARO;
    if (e.dibujo == 'L') {                                      // bandera a cuadros
        l.linea(cx - 30, cy - 40, cx - 30, cy + 42, 3, BLANCO);
        for (int f = 0; f < 4; f++) for (int k = 0; k < 5; k++) l.rect(cx - 26 + k * 13, cy - 40 + f * 12, 13, 12, (f + k) % 2 ? BLANCO : ROSA);
        return;
    }
    if (e.dibujo == 'R') {                                      // rotonda, con la salida hacia el ángulo
        const float a = e.angulo * 3.14159f / 180, r = 21;
        l.linea(cx, cy + 46, cx, cy + r, 5, c);
        for (int g = 0; g < 360; g += 12) {
            float p = g * 3.14159f / 180, q = (g + 12) * 3.14159f / 180;
            l.linea(cx + r * sinf(p), cy - r * cosf(p), cx + r * sinf(q), cy - r * cosf(q), 4, c);
        }
        float dx = sinf(a), dy = -cosf(a);
        l.linea(cx + dx * r, cy + dy * r, cx + dx * 36, cy + dy * 36, 5, c);
        l.triangulo(cx + dx * 52, cy + dy * 52, cx + dx * 34 - dy * 15, cy + dy * 34 + dx * 15, cx + dx * 34 + dy * 15, cy + dy * 34 - dx * 15, c);
        return;
    }
    if (abs(e.angulo) >= 170) {                                 // giro en U
        const int r = 19;
        l.linea(cx + r, cy + 42, cx + r, cy - 12, 6, c);
        for (int g = -90; g < 90; g += 15) {
            float p = g * 3.14159f / 180, q = (g + 15) * 3.14159f / 180;
            l.linea(cx + r * sinf(p), cy - 12 - r * cosf(p), cx + r * sinf(q), cy - 12 - r * cosf(q), 6, c);
        }
        l.linea(cx - r, cy - 12, cx - r, cy + 14, 6, c);
        l.triangulo(cx - r, cy + 38, cx - r - 18, cy + 12, cx - r + 18, cy + 12, c);
        return;
    }
    const float a = e.angulo * 3.14159f / 180, dx = sinf(a), dy = -cosf(a);
    // El codo se corre para que la flecha quede centrada
    const float jx = cx - dx * 14, jy = cy + (dy > .3f ? -30 : e.angulo ? 6 - dy * 6 : 0);
    l.linea(jx, cy + 44, jx, jy, 7, c);
    const float largo = e.angulo ? 26 : 20;
    l.linea(jx, jy, jx + dx * largo, jy + dy * largo, 7, c);
    const float bx = jx + dx * largo, by = jy + dy * largo;
    l.triangulo(bx + dx * 25, by + dy * 25, bx - dy * 21, by + dx * 21, bx + dy * 21, by - dx * 21, c);
}

/** Parte el texto en renglones; si ni así entra, corta con puntos. */
static void renglones(Lienzo &l, const std::string &t, int x, int base, int w, uint32_t color) {
    constexpr int MAX = 3, PASO = 23;
    if (!l.toca(base - CHICA.f.maxAscent, base + MAX * PASO)) return;
    std::string r[MAX];
    int n = 0;
    size_t i = 0;
    while (i < t.size()) {
        size_t j = std::min(t.find(' ', i), t.size());
        std::string p = t.substr(i, j - i), nuevo = r[n].empty() ? p : r[n] + " " + p;
        if (r[n].empty() || l.ancho(CHICA, nuevo) <= w) { r[n] = nuevo; i = j + 1; continue; }
        if (n < MAX - 1) { n++; continue; }
        while (!r[n].empty() && l.ancho(CHICA, r[n] + "…") > w) {
            while ((r[n].back() & 0xC0) == 0x80) r[n].pop_back();       // una letra con tilde ocupa dos bytes
            r[n].pop_back();
        }
        r[n] += "…";
        break;
    }
    l.s.setClipRect(x, 0, w, FRANJA);
    for (int k = 0; k <= n; k++) l.texto(CHICA, r[k], x, base + k * PASO, color);
    l.s.clearClipRect();
}

/* ---------- Vistas ---------- */
static void vistaRadio(Lienzo &l, const Tablero &e, float t) {
    static const char *ESTADOS[] = {"En pausa", "Sintonizando…", "En vivo"};
    int der = 312;
    if (!e.frecuencia.empty()) {
        int w = l.ancho(CHICA, e.frecuencia) + 22;
        der -= w;
        l.caja(der, 42, w, 26, 13, CIAN);
        l.texto(CHICA, e.frecuencia, der + w / 2, 61, TINTA, 0);
    }
    if (e.radio == 2) l.caja(10, 49, 11, 11, 5, fmodf(t, 1.6f) < .8f ? ROSA : 0x7A2A66u);
    l.texto(CHICA, e.emisora.empty() ? "Radio" : ESTADOS[std::max(0, std::min(2, e.radio))], e.radio == 2 ? 28 : 10, 61, e.radio == 2 ? CIAN : SUAVE);
    l.corrido(TITULO, e.emisora.empty() ? "Tocá para escuchar" : e.emisora, 10, 101, 300, BLANCO, t);
    if (!e.cancion.empty() && e.radio) l.corrido(MEDIA, e.cancion, 10, 129, 300, ROSA_CLARO, t);
    bool hay = !e.cancion.empty() && e.radio;
    ondas(l, e, t, hay ? 136 : 112, hay ? 40 : 64);
    botones(l, e);
}

static void vistaCamino(Lienzo &l, const Tablero &e) {
    if (!e.guia) {                                              // sin viaje: velocímetro
        l.texto(ENORME, e.velocidad < 0 ? "--" : std::to_string(e.velocidad), 160, 142, CIAN, 0);
        l.texto(CHICA, "km/h", 160 + (l.ancho(ENORME, e.velocidad < 0 ? "--" : std::to_string(e.velocidad)) / 2) + 8, 142, SUAVE);
        l.texto(MEDIA, e.zona, 160, 170, BLANCO, 0);
        botones(l, e);
        return;
    }
    if (e.guia == 1) {
        giro(l, e, 58, 98);
        l.texto(GRANDE, e.distancia, 118, 98, BLANCO);
        renglones(l, e.indicacion, 118, 126, 196, ROSA_CLARO);
    } else {
        l.texto(MEDIA, e.guia == 2 ? "Recalculando la ruta…" : "Buscando tu ubicación…", 160, 112, BLANCO, 0);
    }
    l.caja(8, BOT_Y, 304, BOT_ALTO, 18, PANEL);
    l.texto(MEDIA, e.faltaTiempo, 22, BOT_Y + 25, CIAN);
    l.texto(CHICA, e.faltaDistancia + (e.llegada.empty() ? "" : " · llegás " + e.llegada), 22, BOT_Y + 46, BLANCO);
    if (e.velocidad >= 0) {
        int w = l.ancho(CHICA, "km/h");
        l.texto(CHICA, "km/h", 300, BOT_Y + 39, SUAVE, 1);
        l.texto(TITULO, std::to_string(e.velocidad), 300 - w - 6, BOT_Y + 40, CIAN, 1);
    }
}

static void vistaEspera(Lienzo &l, float t) {
    const int cx = 160, cy = 78;
    for (int i = 0; i < 3; i++) {
        float k = fmodf(t * .45f + i / 3.f, 1.f), r = 14 + k * 44;
        if (l.toca(cy - (int)r - 2, cy + (int)r + 2)) l.s.fillArc(cx, cy - l.o, (int)r, (int)r + 2, 0, 360, mezclar(ROSA, 0x33123Fu, k));
    }
    l.caja(cx - 9, cy - 9, 19, 19, 9, ROSA);
    l.texto(TITULO, "MAPA CENTRAL", 160, 174, BLANCO, 0);
    l.texto(CHICA, "Buscando el celular por Bluetooth…", 160, 202, SUAVE, 0);
    l.texto(CHICA, "Abrí la app y prendé la pantalla auxiliar", 160, 226, SUAVE, 0);
}

void dibujar(LGFX_Sprite &s, int desde, const Tablero &e, float t) {
    Lienzo l{s, desde};
    l.fondo();
    if (!e.conectado) { vistaEspera(l, t); return; }
    encabezado(l, e);
    if (e.vista == Vista::RADIO) vistaRadio(l, e, t); else vistaCamino(l, e);
}

Zona zonaEn(const Tablero &e, int x, int y) {
    if (!e.conectado) return Zona::NADA;
    if (y < 40) return x < 160 ? Zona::VISTA_RADIO : Zona::VISTA_CAMINO;
    bool hayBotones = e.vista == Vista::RADIO || !e.guia;
    if (hayBotones && y >= BOT_Y - 8) return x < 108 ? Zona::ANTERIOR : x < 212 ? Zona::ALTERNAR : Zona::SIGUIENTE;
    return Zona::CAMBIAR;
}

/* ---------- Preparación ---------- */
void dibujarColores(LGFX_Sprite &s, int desde, int cual, int total) {
    Lienzo l{s, desde};
    s.fillScreen(0x000000u);
    l.texto(MEDIA, "¿El fondo es NEGRO", 160, 30, BLANCO, 0);
    l.texto(MEDIA, "y los colores coinciden?", 160, 56, BLANCO, 0);
    const uint32_t c[3] = {0xFF0000u, 0x00FF00u, 0x0000FFu};
    const char *n[3] = {"ROJO", "VERDE", "AZUL"};
    for (int i = 0; i < 3; i++) {
        l.rect(12 + i * 102, 74, 92, 70, c[i]);
        l.texto(CHICA, n[i], 58 + i * 102, 166, BLANCO, 0);
    }
    l.texto(MEDIA, "Si está bien, tocá la pantalla", 160, 200, BLANCO, 0);
    l.texto(CHICA, "Si no, esperá: cambia sola (" + std::to_string(cual + 1) + " de " + std::to_string(total) + ")", 160, 226, BLANCO, 0);
}

void dibujarMensaje(LGFX_Sprite &s, int desde, const char *titulo, const char *linea1, const char *linea2) {
    Lienzo l{s, desde};
    l.fondo();
    l.texto(TITULO, titulo, 160, 100, BLANCO, 0);
    l.texto(MEDIA, linea1, 160, 142, SUAVE, 0);
    l.texto(MEDIA, linea2, 160, 170, SUAVE, 0);
}
