// Dibuja las pantallas en la compu con el mismo código de la placa y las guarda como imágenes.
// Uso: herramientas/simular.sh
#include "../src/dibujo.h"
#include <cstdio>
#include <initializer_list>

static LGFX_Sprite franja;

template <class F> static void foto(const char *nombre, F que) {
    char ruta[128];
    snprintf(ruta, sizeof ruta, "capturas/%s.ppm", nombre);
    FILE *f = fopen(ruta, "wb");
    fprintf(f, "P6 %d %d 255\n", ANCHO, ALTO);
    for (int y = 0; y < ALTO; y += FRANJA) {
        que(franja, y);
        for (int j = 0; j < FRANJA; j++) for (int i = 0; i < ANCHO; i++) {
            auto c = franja.readPixelRGB(i, j);
            fputc(c.r, f); fputc(c.g, f); fputc(c.b, f);
        }
    }
    fclose(f);
}

static int fallas = 0;
static void revisar(const char *que, bool ok) { printf("%s %s\n", ok ? "bien " : "FALLA", que); fallas += !ok; }

static bool m(Tablero &t, char tipo, std::initializer_list<const char *> campos) {
    std::string s(1, tipo);
    bool primero = true;
    for (auto c : campos) { if (!primero) s += '\x1f'; s += c; primero = false; }
    return t.leer((const uint8_t *)s.data(), s.size());
}

int main() {
    franja.setColorDepth(16);
    franja.createSprite(ANCHO, FRANJA);
    revisar("letras", prepararLetras());
    Tablero t;
    auto ver = [&](const char *n, float seg) { foto(n, [&](LGFX_Sprite &s, int y) { dibujar(s, y, t, seg); }); };
    ver("1-espera", 1.3f);

    t.conectado = true;
    revisar("hora", m(t, 'H', {"16:32"}) && t.minutos() == 16 * 60 + 32);
    revisar("radio", m(t, 'R', {"2", "95.1 FM", "Rock & Pop"}));
    revisar("canción", m(t, 'C', {"Soda Stereo - De Música Ligera"}));
    revisar("velocidad", m(t, 'V', {"42", "Villa Morra"}) && t.velocidad == 42);
    const uint8_t o[4] = {'O', 200, 130, 90};
    revisar("ondas", t.leer(o, 4));
    for (int i = 0; i < 20; i++) t.suavizar(.05f);
    ver("2-radio", 2.1f);
    m(t, 'R', {"2", "", "Radio Ñandutí de Asunción, la primera del Paraguay"}); m(t, 'C', {""});
    t.apretado = Zona::SIGUIENTE;
    ver("3-radio-larga", 5.f);
    t.apretado = Zona::NADA;
    m(t, 'R', {"1", "1020 AM", "Ñandutí"});
    ver("4-sintonizando", 3.f);
    t.vista = Vista::CAMINO;
    ver("5-velocidad", 1.f);
    t.vista = Vista::RADIO;

    revisar("giro", m(t, 'G', {"1", "F", "90", "350 m", "Doblá a la derecha por Avenida Mariscal López", "12 min", "4,3 km", "17:05"}));
    revisar("al navegar muestra el camino", t.vista == Vista::CAMINO);
    ver("6-derecha", 1.f);
    int n = 7;
    struct { const char *d, *a, *dist, *txt; } casos[] = {
        {"F", "0", "1,2 km", "Seguí derecho por Avenida España"}, {"F", "-40", "80 m", "En la bifurcación, mantenete a la izquierda por Autopista Ñu Guasu y seguí hasta el acceso"},
        {"F", "-135", "12,5 km", "Doblá bien cerrado a la izquierda"}, {"F", "180", "60 m", "Hacé un giro en U por Eusebio Ayala"},
        {"R", "90", "200 m", "En la rotonda, tomá la 1ª salida por Aviadores del Chaco"}, {"L", "0", "40 m", "Llegás a tu destino"},
    };
    for (auto &c : casos) {
        m(t, 'G', {"1", c.d, c.a, c.dist, c.txt, "1 h 12 min", "38,4 km", "17:05"});
        char nombre[32]; snprintf(nombre, sizeof nombre, "%02d-giro", n++);
        ver(nombre, 1.f);
    }
    m(t, 'G', {"2", "F", "0", "", "", "12 min", "4,3 km", "17:05"});
    ver("13-recalculando", 1.f);
    revisar("botones tapados al navegar", zonaEn(t, 160, 210) == Zona::CAMBIAR);
    m(t, 'G', {"0", "", "", "", "", "", "", ""});
    revisar("al terminar vuelve la radio", t.vista == Vista::RADIO);
    revisar("zonas", zonaEn(t, 30, 210) == Zona::ANTERIOR && zonaEn(t, 160, 210) == Zona::ALTERNAR && zonaEn(t, 300, 210) == Zona::SIGUIENTE && zonaEn(t, 200, 10) == Zona::VISTA_CAMINO);
    // Mensajes rotos: no se aceptan ni rompen nada
    const uint8_t malo[] = {'G', '1', 0x1F, 'F'}, corto[] = {'O', 1};
    revisar("mensajes rotos", !t.leer(malo, 4) && !t.leer(corto, 2) && !t.leer(malo, 0) && !m(t, 'Z', {"x"}));
    t.desconectar();
    revisar("al desconectar se borra todo", !t.conectado && t.emisora.empty() && t.velocidad == -1);

    foto("14-colores", [](LGFX_Sprite &s, int y) { dibujarColores(s, y, 0, 4); });
    foto("15-mensaje", [](LGFX_Sprite &s, int y) { dibujarMensaje(s, y, "AJUSTAR EL TÁCTIL", "Tocá las flechas de las", "cuatro esquinas"); });
    printf("%d fallas\n", fallas);
    return fallas;
}
