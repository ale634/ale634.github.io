package io.github.ale634.mapacentral.radio

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

enum class Estado(val texto: String) { PARADA("En pausa"), CARGANDO("Sintonizando…"), SONANDO("En vivo") }

/** La radio vista desde la pantalla: le da órdenes al servicio y refleja su estado. */
class Radio(private val ctx: Context) {
    private val guardado = Guardado(ctx)

    var lista by mutableStateOf(guardado.lista()); private set
    var favoritas by mutableStateOf(guardado.favoritas); private set
    var actual by mutableStateOf(guardado.ronda().find { it.id == guardado.ultima }); private set
    var estado by mutableStateOf(Estado.PARADA); private set
    var cancion by mutableStateOf(""); private set
    var buscando by mutableStateOf(false); private set
    var sinLista by mutableStateOf(false); private set
    var caidas by mutableStateOf(setOf<String>()); private set
    var aviso by mutableStateOf<String?>(null)

    private var futuro: ListenableFuture<MediaController>? = null
    private var control: MediaController? = null
    private var pendiente: (() -> Unit)? = null

    fun conectar() {
        if (futuro != null) return
        val f = MediaController.Builder(ctx, SessionToken(ctx, ComponentName(ctx, RadioServicio::class.java))).buildAsync()
        futuro = f
        f.addListener({
            if (f.isCancelled) return@addListener
            val c = try { f.get() } catch (e: Exception) { futuro = null; return@addListener }
            control = c
            c.addListener(oyente)
            reflejar()
            pendiente?.invoke()
            pendiente = null
        }, ContextCompat.getMainExecutor(ctx))
    }

    /** Vuelve a leer lo guardado, por si cambió desde otra parte de la app. */
    fun releer() {
        favoritas = guardado.favoritas
        lista = guardado.lista()
        if ((control?.mediaItemCount ?: 0) == 0) actual = guardado.ronda().find { it.id == guardado.ultima }
    }

    fun desconectar() {
        futuro?.let { MediaController.releaseFuture(it) }
        futuro = null
        control = null
    }

    suspend fun actualizarLista() {
        if (buscando || lista.isNotEmpty() && !guardado.listaVencida()) return
        buscando = true
        sinLista = false
        try {
            lista = withContext(Dispatchers.IO) { guardado.bajarLista() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            sinLista = lista.isEmpty()
        } finally { buscando = false }
    }

    /** Suena esta emisora; anterior y siguiente recorren las favoritas, o toda la lista si no es una de ellas. */
    fun elegir(e: Emisora) {
        val favs = favoritas.mapNotNull { id -> lista.find { it.id == id } }
        val ronda = when {
            favs.size > 1 && e in favs -> favs
            e in lista -> lista
            else -> listOf(e)
        }
        guardado.guardarRonda(ronda)
        guardado.ultima = e.id
        actual = e
        caidas = caidas - e.id
        ordenar { c ->
            c.setMediaItems(ronda.map { it.aItem() }, ronda.indexOf(e), 0L)
            c.prepare()
            c.play()
        }
    }

    fun alternar() {
        val e = actual ?: return
        if (estado != Estado.PARADA) ordenar { it.pause() }
        else if ((control?.mediaItemCount ?: 0) == 0) elegir(e)
        else ordenar { it.play() }
    }

    fun siguiente() = saltar(1)
    fun anterior() = saltar(-1)

    private fun saltar(paso: Int) = ordenar { c ->
        if (c.mediaItemCount == 0) {        // recién abierta: el reproductor todavía no tiene emisoras
            vecina(paso)?.let(::elegir)
            return@ordenar
        }
        if (paso > 0) c.seekToNextMediaItem() else c.seekToPreviousMediaItem()
        if (!c.playWhenReady || c.playbackState == Player.STATE_IDLE) c.play()
    }

    private fun vecina(paso: Int): Emisora? {
        val ronda = guardado.ronda().ifEmpty { lista }
        val i = ronda.indexOfFirst { it.id == guardado.ultima }
        return if (i < 0) ronda.firstOrNull() else ronda[(i + paso).mod(ronda.size)]
    }

    fun marcarFavorita(e: Emisora) {
        favoritas = if (e.id in favoritas) favoritas - e.id else favoritas + e.id
        guardado.favoritas = favoritas
    }

    private fun ordenar(que: (MediaController) -> Unit) {
        val c = control
        if (c != null) { que(c); return }
        pendiente = { control?.let(que) }
        conectar()
    }

    private fun reflejar() {
        val c = control ?: return
        val item = c.currentMediaItem
        if (item != null && item.mediaId != actual?.id) {
            actual = guardado.ronda().find { it.id == item.mediaId } ?: lista.find { it.id == item.mediaId }
        }
        cancion = item?.cancion.orEmpty()
        estado = when {
            c.isPlaying -> Estado.SONANDO
            c.playWhenReady && c.playbackState != Player.STATE_ENDED && item != null -> Estado.CARGANDO
            else -> Estado.PARADA
        }
    }

    private val oyente = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = reflejar()
        override fun onPlayerError(error: PlaybackException) {
            val e = actual ?: return
            if (control?.playWhenReady == true) {       // el servicio está reintentando
                aviso = "Se cortó la señal de ${e.nombre}. Intentando volver…"
                return
            }
            caidas = caidas + e.id
            aviso = "${e.nombre} no responde ahora. Revisá tu conexión o probá con otra emisora."
        }
    }
}
