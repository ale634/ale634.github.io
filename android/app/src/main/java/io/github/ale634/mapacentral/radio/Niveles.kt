package io.github.ale634.mapacentral.radio

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

/** Fuerza del sonido en un instante, de 0 a 1: graves, medios y agudos. */
data class Nivel(val graves: Float, val medios: Float, val agudos: Float) {
    companion object { val SILENCIO = Nivel(0f, 0f, 0f) }
}

/**
 * Escucha el sonido real que sale de la radio y mide su fuerza, para mover las ondas.
 * Solo lo mide: no lo cambia ni lo guarda. El reproductor entrega el sonido un poco antes
 * de que suene, por eso cada medida lleva la hora en que se va a escuchar.
 */
@OptIn(UnstableApi::class)
object Niveles : TeeAudioProcessor.AudioBufferSink {
    private const val CUANTOS = 256
    private const val MUESTRAS = 1024        // por medida: unas 43 por segundo
    private val horas = LongArray(CUANTOS)
    private val datos = Array(CUANTOS) { Nivel.SILENCIO }
    private var pos = 0

    private var canales = 0
    private var frecuencia = 44100
    private var sirve = false
    private var kGrave = 0f
    private var kMedio = 0f
    private var filtroGrave = 0f
    private var filtroMedio = 0f
    private var sumaG = 0f
    private var sumaM = 0f
    private var sumaA = 0f
    private var n = 0
    private var fin = 0.0                    // hora (ms) hasta la que ya hay sonido entregado

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sirve = encoding == C.ENCODING_PCM_16BIT && channelCount > 0 && sampleRateHz > 0
        if (!sirve) return
        canales = channelCount
        frecuencia = sampleRateHz
        fun k(hz: Double) = (1 - exp(-2 * PI * hz / sampleRateHz)).toFloat()
        kGrave = k(180.0); kMedio = k(2200.0)
        filtroGrave = 0f; filtroMedio = 0f; sumaG = 0f; sumaM = 0f; sumaA = 0f; n = 0
        fin = 0.0
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!sirve) return
        val b = buffer.asReadOnlyBuffer().order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
        while (b.remaining() >= canales) {
            var x = 0f
            repeat(canales) { x += b.get() }
            x /= canales * 32768f
            filtroGrave += (x - filtroGrave) * kGrave
            filtroMedio += (x - filtroMedio) * kMedio
            val m = filtroMedio - filtroGrave
            val a = x - filtroMedio
            sumaG += filtroGrave * filtroGrave; sumaM += m * m; sumaA += a * a
            if (++n == MUESTRAS) cerrar()
        }
    }

    private fun cerrar() {
        val ahora = SystemClock.elapsedRealtime().toDouble()
        val cuando = maxOf(fin, ahora)
        fin = cuando + MUESTRAS * 1000.0 / frecuencia
        // Los agudos y medios llevan menos energía que los graves: se los sube para que se noten
        val v = Nivel(fuerza(sumaG, 3.2f), fuerza(sumaM, 4f), fuerza(sumaA, 8f))
        sumaG = 0f; sumaM = 0f; sumaA = 0f; n = 0
        synchronized(datos) {
            horas[pos] = cuando.toLong(); datos[pos] = v
            pos = (pos + 1) % CUANTOS
        }
    }
    private fun fuerza(suma: Float, ganancia: Float) = (sqrt(suma / MUESTRAS) * ganancia).coerceIn(0f, 1f)

    /** Lo que se está escuchando justo ahora. */
    fun ahora(): Nivel {
        val t = SystemClock.elapsedRealtime()
        synchronized(datos) {
            for (i in 1..CUANTOS) {
                val j = (pos - i + CUANTOS) % CUANTOS
                if (horas[j] in 1..t) return if (t - horas[j] < 250) datos[j] else Nivel.SILENCIO
            }
        }
        return Nivel.SILENCIO
    }
}
