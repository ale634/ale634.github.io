package io.github.ale634.mapacentral

import io.github.ale634.mapacentral.pantalla.Protocolo
import io.github.ale634.mapacentral.radio.Nivel
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PantallaTest {
    private fun campos(m: ByteArray) = m.decodeToString().let { it.take(1) to it.drop(1).split('\u001F') }

    @Test fun armaLosMensajes() {
        assertEquals("R" to listOf("2", "95.1 FM", "Rock & Pop"), campos(Protocolo.radio(2, "95.1 FM", "Rock & Pop")))
        assertEquals("V" to listOf("", "Villa Morra"), campos(Protocolo.velocidad(-1, "Villa Morra")))
        assertEquals(8, campos(Protocolo.sinViaje()).second.size)
        assertEquals(8, campos(Protocolo.viaje(1, 'F', -90, "350 m", "Doblá a la izquierda", "12 min", "4,3 km", "17:05")).second.size)
        assertArrayEquals(byteArrayOf('O'.code.toByte(), 0, -1, 127.toByte().inc()), Protocolo.ondas(Nivel(0f, 2f, .5f)))
    }

    @Test fun dejaSoloLetrasQueLaPantallaTiene() {
        assertEquals("Ñandutí \"x\" - Mbya'y ỹ", Protocolo.texto("Ñandutí “x” – Mbya’y ỹ", 100))
        assertEquals("Sigur c", Protocolo.texto("Sigur \u001F č 🎵", 100))
        assertEquals("áé", Protocolo.texto("áéí", 5))             // no parte una letra al medio
    }

    @Test fun ningunMensajeSePasaDelPaquete() {
        val largo = "ñ".repeat(400)
        for (m in listOf(
            Protocolo.radio(2, largo, largo), Protocolo.cancion(largo), Protocolo.velocidad(199, largo),
            Protocolo.viaje(1, 'F', -135, largo, largo, largo, largo, largo),
        )) assertTrue("${m.size}", m.size <= Protocolo.MTU - 3)
    }
}
