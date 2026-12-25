package io.github.ale634.mapacentral.radio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.ale634.mapacentral.Ajustes
import kotlin.random.Random

/** Ruido de radio mal sintonizada mientras se cambia de emisora, como en la web. */
class Estatica {
    private val reloj = Handler(Looper.getMainLooper())
    private var pista: AudioTrack? = null
    private var desde = 0L

    fun prender() {
        reloj.removeCallbacksAndMessages(null)
        if (Ajustes.ESTATICA_MS <= 0) return
        desde = SystemClock.elapsedRealtime()
        try {
            val p = pista ?: crear().also { pista = it }
            p.setVolume(Ajustes.ESTATICA_VOLUMEN)
            if (p.playState != AudioTrack.PLAYSTATE_PLAYING) p.play()
        } catch (e: IllegalStateException) { soltar() }      // sin estática, la radio anda igual
        reloj.postDelayed(::cortar, 12_000)
    }

    /** La emisora ya suena: la estática termina apenas cumplió su duración mínima. */
    fun apagar() {
        if (pista?.playState != AudioTrack.PLAYSTATE_PLAYING) return
        reloj.removeCallbacksAndMessages(null)
        val falta = Ajustes.ESTATICA_MS - (SystemClock.elapsedRealtime() - desde)
        val pasos = 6
        for (i in 1..pasos) reloj.postDelayed({
            pista?.setVolume(Ajustes.ESTATICA_VOLUMEN * (pasos - i) / pasos)
            if (i == pasos) cortar()
        }, falta.coerceAtLeast(0) + i * 40L)
    }

    fun cortar() {
        reloj.removeCallbacksAndMessages(null)
        try { pista?.pause() } catch (e: IllegalStateException) { soltar() }
    }

    fun soltar() {
        reloj.removeCallbacksAndMessages(null)
        pista?.release()
        pista = null
    }

    private fun crear(): AudioTrack {
        val hz = 22050
        val s = ShortArray(hz * 2)
        var a = 0f
        var b = 0f
        for (i in s.indices) {
            val x = (Random.nextFloat() * 2 - 1) * if (Random.nextFloat() < .002f) 1f else .55f
            a += (x - a) * .6f          // saca lo más agudo
            b += (a - b) * .15f         // y lo grave: queda el siseo del medio
            s[i] = ((a - b) * 24000).toInt().coerceIn(-32767, 32767).toShort()
        }
        val p = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2).build()
        p.write(s, 0, s.size)
        p.setLoopPoints(0, s.size, -1)
        return p
    }
}
