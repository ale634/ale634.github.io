package io.github.ale634.mapacentral

import io.github.ale634.mapacentral.mapa.Colores
import io.github.ale634.mapacentral.mapa.Sol
import io.github.ale634.mapacentral.radio.Emisora
import io.github.ale634.mapacentral.radio.cancionUtil
import io.github.ale634.mapacentral.radio.frecuencia
import io.github.ale634.mapacentral.radio.leerRadioBrowser
import io.github.ale634.mapacentral.radio.nombreSolo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CuentasTest {
    private val colores = Colores(File("src/main/assets/colores.json").readText())
    private val sol = Sol(300.0, 1120.0)

    @Test fun frecuenciaPorNombre() {
        assertEquals("1080 AM", frecuencia("Radio Monumental 1080 AM"))
        assertEquals("95.5 FM", frecuencia("Rock & Pop 95,5"))
        assertEquals("100.1 FM", frecuencia("FM 100.1 Canal"))
        assertEquals("", frecuencia("100% Reggaeton Radio"))
        assertEquals("", frecuencia("Radio 2000"))
        assertEquals("", frecuencia("Radio Ñandutí"))
    }

    @Test fun nombreSinFrecuencia() {
        fun solo(n: String) = Emisora("", n, "", "", "", frecuencia(n), false).nombreSolo()
        assertEquals("Radio ABC Cardinal", solo("Radio ABC Cardinal 730 AM"))
        assertEquals("Rock & Pop", solo("Rock & Pop 95,5"))
        assertEquals("100.1 FM", solo("100.1 FM"))
        assertEquals("Radio Ñandutí", solo("Radio Ñandutí"))
    }

    @Test fun listaAceptaHttpYHlsYSacaRepetidas() {
        val l = leerRadioBrowser(
            """[{"stationuuid":"a","name":" Ñandutí ","url":"http://x/1","url_resolved":"","favicon":null,"state":"Asunción","tags":"noticias,am,x","hls":0},
                {"stationuuid":"b","name":"nanduti","url":"https://x/2","hls":0},
                {"stationuuid":"c","name":"Otra","url":"https://x/3.m3u8","hls":1},
                {"stationuuid":"d","name":"Rara","url":"rtsp://x","hls":0}]"""
        )
        assertEquals(listOf("a", "c"), l.map { it.id })
        assertEquals("Asunción · noticias, am", l[0].info)
        assertEquals("", l[0].logo)
        assertTrue(l[1].hls)
    }

    @Test fun cancionSinDatoUtil() {
        assertNull(cancionUtil(" - ", "X"))
        assertNull(cancionUtil(null, "X"))
        assertNull(cancionUtil("Radio Ñandutí", "Radio Nanduti"))
        assertEquals("A - B", cancionUtil(" A - B ", "X"))
    }

    @Test fun coloresSegunLaHora() {
        assertEquals("#f3e7d3", colores.paleta(720.0, sol, "clear")["land"])
        assertEquals("#170d35", colores.paleta(60.0, sol, "clear")["land"])
        assertEquals("#170d35", colores.paleta(1400.0, sol, "clear")["land"])
        assertEquals("#ead6e3", colores.paleta(300.0, sol, "clear")["land"])
    }

    @Test fun laLluviaCambiaElFondoPeroNoLasLetras() {
        val seco = colores.paleta(720.0, sol, "clear")
        val lluvia = colores.paleta(720.0, sol, "rain")
        assertTrue(seco["land"] != lluvia["land"])
        assertEquals(seco["label"], lluvia["label"])
        assertEquals(.22, lluvia["glowOp"] as Double, 1e-9)
    }
}
