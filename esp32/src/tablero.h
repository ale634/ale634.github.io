// Lo que sabe la pantalla y cómo se lee lo que manda la app. No depende de la placa: también lo usa el simulador.
#pragma once
#include <cstdint>
#include <cstdlib>
#include <string>
#include <vector>

enum class Vista { RADIO, CAMINO };
enum class Zona { NADA, ANTERIOR, ALTERNAR, SIGUIENTE, VISTA_RADIO, VISTA_CAMINO, CAMBIAR };

struct Tablero {
    bool conectado = false;
    Vista vista = Vista::RADIO;

    // Radio: 0 en pausa, 1 sintonizando, 2 en vivo
    int radio = 0;
    std::string frecuencia, emisora, cancion;

    // Navegación: 0 apagada, 1 guiando, 2 recalculando, 3 buscando ubicación
    int guia = 0;
    char dibujo = 'F';                  // F flecha, R rotonda, L llegada
    int angulo = 0;                     // grados, 0 = derecho, positivo = derecha
    std::string distancia, indicacion, faltaTiempo, faltaDistancia, llegada;

    int velocidad = -1;                 // km/h, -1 sin dato
    std::string zona;
    std::string hora;                   // HH:MM

    float meta[3] = {0, 0, 0};          // fuerza del sonido: graves, medios, agudos
    float nivel[3] = {0, 0, 0};         // la misma, suavizada

    Zona apretado = Zona::NADA;         // botón marcado mientras se toca

    /** Minutos del día, o -1 si todavía no se sabe la hora. */
    int minutos() const {
        if (hora.size() != 5 || hora[2] != ':') return -1;
        return atoi(hora.c_str()) * 60 + atoi(hora.c_str() + 3);
    }

    /** Un mensaje: una letra que dice qué es y los datos separados por 0x1F. Devuelve false si no se entiende. */
    bool leer(const uint8_t *d, size_t n) {
        if (n < 1) return false;
        if (d[0] == 'O') {              // ondas: tres números sueltos, sin separadores
            if (n != 4) return false;
            for (int i = 0; i < 3; i++) meta[i] = d[i + 1] / 255.f;
            return true;
        }
        std::vector<std::string> c(1);
        for (size_t i = 1; i < n; i++) {
            if (d[i] == 0x1F) c.emplace_back();
            else if (d[i] >= 0x20) c.back() += (char)d[i];
        }
        switch (d[0]) {
        case 'R':
            if (c.size() != 3) return false;
            radio = atoi(c[0].c_str()); frecuencia = c[1]; emisora = c[2];
            if (radio != 2) meta[0] = meta[1] = meta[2] = 0;
            return true;
        case 'C': cancion = c[0]; return true;
        case 'G': {
            if (c.size() != 8) return false;
            int antes = guia;
            guia = atoi(c[0].c_str());
            dibujo = c[1].empty() ? 'F' : c[1][0];
            angulo = atoi(c[2].c_str());
            distancia = c[3]; indicacion = c[4]; faltaTiempo = c[5]; faltaDistancia = c[6]; llegada = c[7];
            // Al empezar un viaje se muestra el camino, y al terminar vuelve la radio
            if (!antes && guia) vista = Vista::CAMINO;
            if (antes && !guia) vista = Vista::RADIO;
            return true;
        }
        case 'V':
            if (c.size() != 2) return false;
            velocidad = c[0].empty() ? -1 : atoi(c[0].c_str()); zona = c[1];
            return true;
        case 'H': hora = c[0]; return true;
        }
        return false;
    }

    /** Se perdió el celular: no dejar datos viejos en pantalla. */
    void desconectar() { Vista v = vista; *this = Tablero(); vista = v; }

    /** Acerca las ondas a lo último que llegó: suben rápido y bajan suave. */
    void suavizar(float seg) {
        for (int i = 0; i < 3; i++) {
            float k = (meta[i] > nivel[i] ? 14.f : 5.f) * seg;
            nivel[i] += (meta[i] - nivel[i]) * (k > 1 ? 1 : k);
        }
    }
};
