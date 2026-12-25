package io.github.ale634.mapacentral.pantalla

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.ale634.mapacentral.Ajustes
import io.github.ale634.mapacentral.MainActivity
import io.github.ale634.mapacentral.mapa.tienePermisoUbicacion
import io.github.ale634.mapacentral.radio.Estado
import io.github.ale634.mapacentral.radio.Niveles
import io.github.ale634.mapacentral.radio.Radio
import io.github.ale634.mapacentral.radio.nombreSolo
import io.github.ale634.mapacentral.rutas.Dibujo
import io.github.ale634.mapacentral.rutas.textoDistancia
import io.github.ale634.mapacentral.rutas.textoDuracion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

/**
 * Mantiene conectada la pantalla auxiliar aunque el celular esté bloqueado o con otra app adelante:
 * le manda la radio, el viaje y la velocidad, y hace lo que se toca en ella.
 */
class PantallaServicio : Service() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var enlace: Enlace
    private lateinit var radio: Radio
    private lateinit var despierto: PowerManager.WakeLock
    private val mandado = HashMap<Byte, ByteArray>()
    private var sinPantallaDesde = 0L
    private var iniciado = false

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        radio = Radio(applicationContext)
        enlace = Enlace(this, ::cambio, ::pedido)
        despierto = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mapacentral:pantalla")
        registerReceiver(bluetooth, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        try {
            avisar()
        } catch (e: SecurityException) {        // sacaron el permiso desde Ajustes
            PantallaAux.cambiar(EstadoPantalla.SIN_PERMISO)
            stopSelf()
            return START_NOT_STICKY
        }
        sinPantallaDesde = SystemClock.elapsedRealtime()
        if (!iniciado) {
            iniciado = true
            radio.conectar()
            if (i?.action == BUSCAR) enlace.olvidar() else enlace.arrancar()
            alcance.launch { while (true) { actualizar(); delay(CADA_MS) } }
        } else if (i?.action == BUSCAR) enlace.olvidar()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        alcance.cancel()
        unregisterReceiver(bluetooth)
        enlace.parar()
        radio.desconectar()
        if (despierto.isHeld) despierto.release()
        if (PantallaAux.estado != EstadoPantalla.SIN_PERMISO) PantallaAux.cambiar(EstadoPantalla.APAGADA)
        super.onDestroy()
    }

    private val bluetooth = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0)) {
                BluetoothAdapter.STATE_ON -> if (iniciado) enlace.arrancar()
                BluetoothAdapter.STATE_TURNING_OFF -> { enlace.parar(); cambio(EstadoPantalla.BLUETOOTH_APAGADO) }
            }
        }
    }

    private fun cambio(e: EstadoPantalla) {
        if (PantallaAux.estado == EstadoPantalla.CONECTADA && e != EstadoPantalla.CONECTADA) sinPantallaDesde = SystemClock.elapsedRealtime()
        PantallaAux.cambiar(e)
        mandado.clear()
        // Con la pantalla conectada el celular no se duerme del todo, para que el viaje siga con la pantalla apagada
        if (e == EstadoPantalla.CONECTADA) { if (!despierto.isHeld) despierto.acquire(TOPE_DESPIERTO_MS) } else if (despierto.isHeld) despierto.release()
        avisar()
    }

    private fun pedido(c: Char) {
        Log.i("PantallaAux", "tocaron: $c")
        when (c) {
            'a' -> radio.anterior()
            's' -> radio.siguiente()
            'p' -> {
                if (radio.estado == Estado.PARADA) radio.releer()
                if (radio.actual == null) (radio.favoritas.firstNotNullOfOrNull { id -> radio.lista.find { it.id == id } } ?: radio.lista.firstOrNull())?.let(radio::elegir)
                else radio.alternar()
            }
        }
    }

    /* ---------- Lo que se manda ---------- */
    private var vueltas = 0

    private fun actualizar() {
        if (!enlace.lista) {
            // Sin pantalla y con la app cerrada no tiene sentido seguir: al abrir la app vuelve a arrancar
            if (!PantallaAux.appALaVista && SystemClock.elapsedRealtime() - sinPantallaDesde > ESPERA_MAX_MS) stopSelf()
            return
        }
        if (++vueltas % REPETIR_CADA == 0) mandado.clear()      // por si la placa perdió algún mensaje
        val ahora = ZonedDateTime.now(ZoneId.of(Ajustes.ZONA_HORARIA))
        fun hora(t: ZonedDateTime) = "%02d:%02d".format(t.hour, t.minute)

        mandar(Protocolo.hora(hora(ahora)))
        val e = radio.actual
        mandar(Protocolo.radio(radio.estado.ordinal, e?.frecuencia.orEmpty(), e?.nombreSolo().orEmpty()))
        mandar(Protocolo.cancion(radio.cancion))
        val mapa = PantallaAux.mapa
        // El barrio sale del mapa, que con la app tapada no se actualiza
        mandar(Protocolo.velocidad(mapa?.velocidadReciente() ?: -1, if (PantallaAux.appALaVista) mapa?.zona.orEmpty() else ""))

        val g = PantallaAux.guia
        val r = g?.ruta
        val p = r?.pasos?.getOrNull(g.proximo)
        mandar(
            if (g == null || p == null || !g.navegando) Protocolo.sinViaje()
            else Protocolo.viaje(
                if (g.recalculando) 2 else if (g.esperando) 3 else 1,
                when (p.dibujo) { Dibujo.FLECHA -> 'F'; Dibujo.ROTONDA -> 'R'; Dibujo.LLEGADA -> 'L' }, p.angulo.roundToInt(),
                textoDistancia(g.faltaPaso), p.texto, textoDuracion(g.faltaSegundos), textoDistancia(g.falta), hora(ahora.plusSeconds(g.faltaSegundos.toLong())),
            )
        )
        if (radio.estado == Estado.SONANDO) enlace.mandarSiSePuede(Protocolo.ondas(Niveles.ahora()))
    }

    /** Solo lo que cambió desde la última vez. */
    private fun mandar(m: ByteArray) {
        if (mandado[m[0]]?.contentEquals(m) == true) return
        mandado[m[0]] = m
        enlace.mandar(m)
    }

    /* ---------- Aviso fijo que pide Android ---------- */
    private fun avisar() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANAL, "Pantalla auxiliar", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Pantalla auxiliar")
            .setContentText(PantallaAux.estado.takeIf { it != EstadoPantalla.APAGADA }?.texto ?: "Conectando…")
            .setContentIntent(abrir).setOngoing(true).setSilent(true).build()
        var tipos = 0
        if (Build.VERSION.SDK_INT >= 29) {
            tipos = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            // Con este tipo la ubicación sigue llegando con el celular bloqueado. Solo se puede tomar con la app a la vista.
            if (tienePermisoUbicacion() && (PantallaAux.appALaVista || conUbicacion)) {
                tipos = tipos or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                conUbicacion = true
            }
        }
        if (enPrimerPlano && tipos == tiposPuestos) nm.notify(AVISO, n)
        else { ServiceCompat.startForeground(this, AVISO, n, tipos); enPrimerPlano = true; tiposPuestos = tipos }
    }
    private var conUbicacion = false
    private var enPrimerPlano = false
    private var tiposPuestos = 0

    companion object {
        const val BUSCAR = "buscar"
        private const val CANAL = "pantalla"
        private const val AVISO = 40
        private const val CADA_MS = 100L
        private const val REPETIR_CADA = 100                    // vueltas: cada 10 segundos
        private const val ESPERA_MAX_MS = 10 * 60_000L
        private const val TOPE_DESPIERTO_MS = 12 * 3600_000L
    }
}
