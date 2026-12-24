package io.github.ale634.mapacentral

import io.github.ale634.mapacentral.lugares.Categorias
import io.github.ale634.mapacentral.lugares.Lugar
import io.github.ale634.mapacentral.lugares.horario
import io.github.ale634.mapacentral.lugares.leerBusqueda
import io.github.ale634.mapacentral.lugares.leerDetalles
import io.github.ale634.mapacentral.mapa.encuadre
import io.github.ale634.mapacentral.rutas.Dibujo
import io.github.ale634.mapacentral.rutas.Punto
import io.github.ale634.mapacentral.rutas.indicacion
import io.github.ale634.mapacentral.rutas.leerRutas
import io.github.ale634.mapacentral.rutas.metros
import io.github.ale634.mapacentral.rutas.textoDistancia
import io.github.ale634.mapacentral.rutas.textoDuracion
import io.github.ale634.mapacentral.rutas.tramosLentos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RutasTest {
    private val categorias = Categorias(File("src/main/assets/categorias.json").readText())

    /** 1000 m al este, vuelta de 200 m al norte, y 1000 m de regreso al oeste. */
    private fun ruta(extra: String = "") = leerRutas(
        """{"code":"Ok","routes":[{"distance":2200,"duration":300$extra,
            "geometry":{"coordinates":[[-57.6,-25.3],[-57.595,-25.3],[-57.59006,-25.3],[-57.59006,-25.29819],[-57.6,-25.29819]]},
            "legs":[{"summary":"Avenida A","annotation":{"congestion":["low","heavy","heavy","unknown"]},"steps":[
              {"distance":1000,"name":"Avenida A","maneuver":{"type":"depart","location":[-57.6,-25.3]}},
              {"distance":200,"name":"","maneuver":{"type":"turn","modifier":"left","location":[-57.59006,-25.3]}},
              {"distance":1000,"name":"Calle B","maneuver":{"type":"turn","modifier":"left","location":[-57.59006,-25.29819]}},
              {"distance":0,"name":"","maneuver":{"type":"arrive","location":[-57.6,-25.29819]}}]}]}]}"""
    ).single()

    @Test fun leeLaRuta() {
        val r = ruta(""","duration_typical":240""")
        assertEquals(2200.0, r.total, 15.0)
        assertEquals(60.0, r.demora!!, 0.0)
        assertEquals("Avenida A", r.por)
        assertEquals(listOf("Salí por Avenida A", "Doblá a la izquierda", "Doblá a la izquierda por Calle B", "Llegás a tu destino"), r.pasos.map { it.texto })
        assertEquals(Dibujo.LLEGADA, r.pasos.last().dibujo)
        assertEquals(1000.0, r.pasos[1].desde, 10.0)
        val t = r.tramos.single()
        assertEquals("heavy 1 3", "${t.trafico} ${t.de} ${t.hasta}")
        assertNull(ruta().demora)
        assertTrue(leerRutas("""{"code":"NoRoute"}""").isEmpty())
    }

    @Test fun siguePorLaRuta() {
        val r = ruta()
        val a = r.ubicar(Punto(-57.595, -25.29995))
        assertEquals(503.0, a.metros, 5.0)
        assertEquals(5.5, a.desvio, 1.0)
        assertEquals(1, r.proximo(a.metros))
        assertEquals(2, r.proximo(1100.0))
        assertEquals(3, r.proximo(1500.0))
        assertEquals(3, r.proximo(r.total))
        assertEquals(90.0, r.rumbo(0), 1.0)
        assertEquals(0.0, r.rumbo(2), 1.0)
    }

    @Test fun noSaltaALaOtraMano() {
        // A mitad de camino entre la ida y la vuelta, apenas más cerca de la vuelta
        val r = ruta()
        val p = Punto(-57.5975, -25.29905)
        assertTrue(r.ubicar(p).metros > 1200)
        assertTrue(r.ubicar(p, desde = 240.0, tolerancia = 120.0).metros < 300)
    }

    @Test fun frases() {
        assertEquals("En la rotonda, tomá la 2ª salida por Ruta 1", indicacion("rotary", "right", "Ruta 1", 2))
        assertEquals("Seguí derecho por Eusebio Ayala", indicacion("new name", "straight", "Eusebio Ayala", 1))
        assertEquals("Hacé un giro en U", indicacion("continue", "uturn", "", 1))
        assertEquals("Salí hacia tu destino", indicacion("depart", "", "", 1))
        assertEquals("40 m", textoDistancia(42.0))
        assertEquals("1,0 km", textoDistancia(996.0))
        assertEquals("1 min", textoDuracion(5.0))
        assertEquals("1 h 5 min", textoDuracion(3900.0))
        assertTrue(tramosLentos(listOf("low", "unknown")).isEmpty())
    }

    @Test fun encuadraLaRutaEntera() {
        val r = ruta()
        val (c, z) = encuadre(r.puntos, 360.0, 400.0)
        assertEquals(-57.59503, c.lon, 1e-4)
        assertEquals(-25.2991, c.lat, 1e-4)
        // A ese acercamiento el ancho de la ruta ocupa los 360 dp
        val mpp = 40075016.7 * Math.cos(Math.toRadians(c.lat)) / (512 * Math.pow(2.0, z))
        assertEquals(360.0, metros(r.puntos[0], r.puntos[2]) / mpp, 2.0)
    }

    @Test fun lugares() {
        assertEquals("farmacia", categorias.grupo("chemist", "shop"))
        assertEquals("compras", categorias.grupo("algo_raro", "shop"))
        assertEquals("otros", categorias.grupo("algo_raro", "x"))
        assertEquals("Farmacia", categorias.tipo("pharmacy", ""))
        assertEquals("Algo raro", categorias.tipo("algo_raro", ""))
        assertEquals("""["has","name"]""", categorias.filtro(null))
        assertTrue(categorias.filtro("cafe").endsWith(""","cafe"]]"""))
        val l = Lugar("Café \"X\"", "cafe", "cafe", "cafe", -25.3, -57.6, "Centro", "node(1)")
        assertEquals(l, Lugar.deJson(l.aJson()))
        assertEquals("Café \"X\"|-25.30000|-57.60000", l.id)
    }

    @Test fun busquedaYDetalles() {
        val b = leerBusqueda(
            """[{"name":"","display_name":"Palma, Centro, Asunción, Capital, Paraguay","type":"hotel","category":"tourism","lat":"-25.28","lon":"-57.63","osm_type":"way","osm_id":77}]""", categorias
        ).single()
        assertEquals("Palma", b.nombre)
        assertEquals("hotel", b.grupo)
        assertEquals("Centro, Asunción, Capital", b.direccion)
        assertEquals("way(77)", b.osm)
        val d = leerDetalles("""{"elements":[{"tags":{"opening_hours":"Mo-Fr 08:00-18:00; Su off","phone":"+595 21 123;456","website":"https://www.x.com.py/"}}]}""")
        assertEquals(listOf("lun a vie 08:00 a 18:00\ndom cerrado", "+595 21 123;456", "x.com.py"), d.map { it.valor })
        assertEquals("tel:+59521123", d[1].enlace)
        assertTrue(leerDetalles("""{"elements":[]}""").isEmpty())
        assertEquals("Abierto las 24 horas", horario("24/7"))
    }
}
