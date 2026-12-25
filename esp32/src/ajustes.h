// Lo que más se suele cambiar. Los pines son los del cableado de ale.
#pragma once
#include <cstdint>

namespace ajustes {
// Imagen (ST7789 por SPI)
constexpr int IMG_CS = 17, IMG_RESET = 4, IMG_DC = 16, IMG_MOSI = 23, IMG_SCK = 18, IMG_LUZ = 32;
// Táctil (XPT2046, con su propio SPI)
constexpr int TAC_CLK = 25, TAC_CS = 33, TAC_DIN = 26, TAC_DO = 35;
constexpr int BOTON = 0;                    // botón BOOT de la placa

// Velocidad de la imagen. Con cables largos o flojos puede verse con puntitos: bajala a 20 MHz.
constexpr uint32_t IMG_HZ = 40000000;
constexpr uint32_t TAC_HZ = 1000000;

// Luz de fondo, de 0 a 255
constexpr uint8_t LUZ_DIA = 255, LUZ_NOCHE = 110, LUZ_ESPERA = 40;
constexpr int NOCHE_DESDE = 18 * 60 + 30, NOCHE_HASTA = 6 * 60;     // minutos del día
constexpr uint32_t ESPERA_MS = 60000;       // sin celular durante este tiempo: baja la luz

// Bluetooth. Tienen que ser iguales a los de la app (pantalla/Protocolo.kt)
constexpr const char *NOMBRE = "MapaCentral";
constexpr const char *SERVICIO = "6d617061-6365-4e74-8261-6c0065733200";
constexpr const char *ESTADO = "6d617061-6365-4e74-8261-6c0065733201";    // la app escribe acá
constexpr const char *ORDEN = "6d617061-6365-4e74-8261-6c0065733202";     // la placa avisa los toques
}
