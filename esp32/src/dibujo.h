// Dibuja el tablero. No depende de la placa: el simulador de herramientas/ usa el mismo código.
#pragma once
#include "tablero.h"

#define LGFX_USE_V1
#include <LovyanGFX.hpp>

constexpr int ANCHO = 320, ALTO = 240, FRANJA = 48;

/** Llamar una vez. Devuelve false si no hay memoria para las letras. */
bool prepararLetras();

/** Dibuja en [s] la parte de la pantalla que empieza en la fila [desde]. [t] son segundos. */
void dibujar(LGFX_Sprite &s, int desde, const Tablero &e, float t);

/** Prueba de colores: fondo negro y tres cuadros, rojo, verde y azul. */
void dibujarColores(LGFX_Sprite &s, int desde, int cual, int total);
void dibujarMensaje(LGFX_Sprite &s, int desde, const char *titulo, const char *linea1, const char *linea2);

/** Qué hay en ese punto. */
Zona zonaEn(const Tablero &e, int x, int y);
