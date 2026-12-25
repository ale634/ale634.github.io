package io.github.ale634.mapacentral.radio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.MainActivity

private const val NOMBRE = "nombre"
private const val INFO = "info"
private const val FRECUENCIA = "frecuencia"
private const val CANCION = "cancion"

val MediaItem.cancion: String get() = mediaMetadata.extras?.getString(CANCION).orEmpty()

/** Emisora → lo que entiende el reproductor. La dirección va también en requestMetadata para que llegue al servicio. */
fun Emisora.aItem(): MediaItem {
    val uri = Uri.parse(url)
    val datos = Bundle().apply {
        putString(NOMBRE, nombre); putString(INFO, info); putString(FRECUENCIA, frecuencia)
    }
    return MediaItem.Builder()
        .setMediaId(id).setUri(uri)
        .setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else null)
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(nombre)
                .setArtist(frecuencia.ifEmpty { info.ifEmpty { "Radio en vivo" } })
                .setStation(nombre)
                .setArtworkUri(logo.takeIf { it.isNotEmpty() }?.let(Uri::parse))
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .setIsPlayable(true).setIsBrowsable(false)
                .setExtras(datos).build()
        ).build()
}

/** Pone (o saca, con null) la canción en lo que muestran la notificación y el Bluetooth. */
private fun MediaItem.conCancion(t: String?): MediaItem {
    val x = Bundle(mediaMetadata.extras ?: Bundle.EMPTY)
    val nombre = x.getString(NOMBRE).orEmpty()
    val frec = x.getString(FRECUENCIA).orEmpty()
    if (t == null) x.remove(CANCION) else x.putString(CANCION, t)
    val abajo = if (t != null) "$nombre $frec".trim()
        else frec.ifEmpty { x.getString(INFO).orEmpty().ifEmpty { "Radio en vivo" } }
    return buildUpon().setMediaMetadata(
        mediaMetadata.buildUpon().setTitle(t ?: nombre).setArtist(abajo).setExtras(x).build()
    ).build()
}

/** Radio como servicio de Android: sigue sonando con la app en segundo plano o la pantalla bloqueada. */
@OptIn(UnstableApi::class)
class RadioServicio : MediaSessionService() {
    private lateinit var exo: ExoPlayer
    private lateinit var guardado: Guardado
    private var sesion: MediaSession? = null
    private val reloj = Handler(Looper.getMainLooper())
    private val estatica = Estatica()
    private var sono = false          // la emisora actual llegó a sonar
    private var intentos = 0
    private var idActual = ""

    override fun onCreate() {
        super.onCreate()
        guardado = Guardado(this)
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Ajustes.AGENTE)
            .setAllowCrossProtocolRedirects(true)
        // Salida de sonido común, más una copia para medir la fuerza (ver Niveles.kt)
        val salida = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(Niveles)))
                    .build()
        }
        exo = ExoPlayer.Builder(this, salida)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, http)))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                /* handleAudioFocus = */ true,      // baja o corta con llamadas y con la voz del GPS
            )
            .setHandleAudioBecomingNoisy(true)      // para si se desconecta el Bluetooth o el auricular
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)   // "anterior" siempre cambia de emisora
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.addListener(Oyente())
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        sesion = MediaSession.Builder(this, EnVivo(exo)).setSessionActivity(abrir).setCallback(Permisos()).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = sesion

    override fun onDestroy() {
        reloj.removeCallbacksAndMessages(null)
        estatica.soltar()
        sesion?.release()
        exo.release()
        sesion = null
        super.onDestroy()
    }

    /** En vivo no existe la pausa: parar corta la transmisión, y al volver se escucha lo de ese momento. */
    private inner class EnVivo(p: Player) : ForwardingPlayer(p) {
        override fun pause() { super.pause(); cortar() }
        override fun play() { retomar(); super.play() }
        override fun setPlayWhenReady(si: Boolean) {
            if (si) retomar()
            super.setPlayWhenReady(si)
            if (!si) cortar()
        }
        // Si la emisora actual está caída, pasar a otra también la hace sonar
        private fun cambiar(paso: () -> Unit) {
            val caida = playerError != null
            paso()
            if (caida) play()
        }
        override fun seekToNext() = cambiar { super.seekToNext() }
        override fun seekToNextMediaItem() = cambiar { super.seekToNextMediaItem() }
        override fun seekToPrevious() = cambiar { super.seekToPrevious() }
        override fun seekToPreviousMediaItem() = cambiar { super.seekToPreviousMediaItem() }
        private fun cortar() { reloj.removeCallbacksAndMessages(null); super.stop() }
        private fun retomar() {
            if (playbackState == Player.STATE_IDLE && mediaItemCount > 0) {
                intentos = 0
                super.seekToDefaultPosition()
                super.prepare()
            }
        }
    }

    private inner class Oyente : Player.Listener {
        override fun onMediaItemTransition(item: MediaItem?, motivo: Int) {
            if (item == null || item.mediaId == idActual) return
            idActual = item.mediaId
            guardado.ultima = idActual
            sono = false
            intentos = 0
            reloj.removeCallbacksAndMessages(null)
            // La canción de la emisora anterior ya no vale
            for (i in 0 until exo.mediaItemCount) {
                val x = exo.getMediaItemAt(i)
                if (x.cancion.isNotEmpty()) exo.replaceMediaItem(i, x.conCancion(null))
            }
            // Si la anterior había fallado, el reproductor quedó detenido
            if (exo.playbackState == Player.STATE_IDLE && exo.playWhenReady) exo.prepare()
            sintonizar()
        }

        override fun onIsPlayingChanged(suena: Boolean) {
            if (suena) { sono = true; intentos = 0; estatica.apagar() }
        }

        override fun onPlaybackStateChanged(estado: Int) = sintonizar()

        /** Estática solo mientras se busca una emisora nueva, no en los cortes de señal. */
        private fun sintonizar() {
            if (!sono && exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING) estatica.prender()
        }

        override fun onPlayWhenReadyChanged(si: Boolean, motivo: Int) {
            // Auricular o Bluetooth desconectado: también se corta la transmisión
            if (si) sintonizar() else {
                estatica.cortar()
                reloj.removeCallbacksAndMessages(null)
                if (exo.playerError == null) exo.stop()      // con error ya está detenido, y stop() borraría el motivo
            }
        }

        override fun onMetadata(metadata: Metadata) {
            for (i in 0 until metadata.length()) {
                val icy = metadata.get(i) as? IcyInfo ?: continue
                val item = exo.currentMediaItem ?: return
                val t = cancionUtil(icy.title, item.mediaMetadata.station?.toString().orEmpty())
                if (item.cancion != t.orEmpty()) exo.replaceMediaItem(exo.currentMediaItemIndex, item.conCancion(t))
            }
        }

        // Señal cortada en el camino: vuelve a intentar, cada vez más espaciado
        override fun onPlayerError(error: PlaybackException) {
            if (!sono || !exo.playWhenReady || intentos >= Ajustes.REINTENTOS) {
                estatica.cortar()
                exo.playWhenReady = false                    // se da por caída; la pantalla avisa
                return
            }
            val espera = 2000L shl intentos
            intentos++
            reloj.postDelayed({ exo.seekToDefaultPosition(); exo.prepare() }, espera)
        }
    }

    private inner class Permisos : MediaSession.Callback {
        // Las emisoras llegan de la app sin su dirección: se rearma desde requestMetadata
        override fun onAddMediaItems(
            s: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val hls = guardado.ronda().filter { it.hls }.map { it.id }.toSet()
            return Futures.immediateFuture(items.map {
                it.buildUpon().setUri(it.requestMetadata.mediaUri)
                    .setMimeType(if (it.mediaId in hls) MimeTypes.APPLICATION_M3U8 else null).build()
            }.toMutableList())
        }

        // Botón de reproducir con la app cerrada
        override fun onPlaybackResumption(
            s: MediaSession, c: MediaSession.ControllerInfo, isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val ronda = guardado.ronda()
            if (ronda.isEmpty()) return Futures.immediateFailedFuture(UnsupportedOperationException("sin emisora guardada"))
            val i = ronda.indexOfFirst { it.id == guardado.ultima }.coerceAtLeast(0)
            return Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(ronda.map { it.aItem() }, i, C.TIME_UNSET)
            )
        }
    }
}
