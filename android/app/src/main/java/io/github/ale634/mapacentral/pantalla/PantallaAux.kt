package io.github.ale634.mapacentral.pantalla

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import io.github.ale634.mapacentral.mapa.Mapa
import io.github.ale634.mapacentral.rutas.Guia
import kotlinx.coroutines.flow.MutableStateFlow

enum class EstadoPantalla(val texto: String) {
    APAGADA("Apagada"),
    SIN_PERMISO("Falta el permiso de Bluetooth. Tocá Prender para darlo."),
    BLUETOOTH_APAGADO("El Bluetooth del celular está apagado."),
    BUSCANDO("Buscando la pantalla…"),
    NO_ENCONTRADA("No encontré la pantalla. Fijate que esté encendida y cerca, y tocá Buscar de nuevo."),
    ESPERANDO("Esperando a la pantalla. Se conecta sola cuando la enciendas."),
    CONECTADA("Conectada"),
}

/** Pantalla auxiliar (ESP32): si está prendida, cómo va la conexión y de dónde salen los datos del viaje. */
object PantallaAux {
    var estado by mutableStateOf(EstadoPantalla.APAGADA); private set
    /** Lo mismo, para usar fuera de las pantallas. */
    val conectada = MutableStateFlow(false)

    // Los pone MainActivity mientras existe
    var guia: Guia? = null
    var mapa: Mapa? = null
    var appALaVista = false

    /** Permisos que pide Android para hablar por Bluetooth. Hasta Android 11 buscar equipos exige el de ubicación. */
    val permisos = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    fun tienePermisos(ctx: Context) = permisos.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("pantalla", Context.MODE_PRIVATE)
    fun prendida(ctx: Context) = prefs(ctx).getBoolean("prendida", false)

    fun cambiar(e: EstadoPantalla) {
        estado = e
        conectada.value = e == EstadoPantalla.CONECTADA
    }

    fun prender(ctx: Context) {
        prefs(ctx).edit { putBoolean("prendida", true) }
        arrancar(ctx)
    }

    /** Se llama también cada vez que se abre la app. */
    fun arrancar(ctx: Context) {
        if (!prendida(ctx)) return
        if (!tienePermisos(ctx)) { cambiar(EstadoPantalla.SIN_PERMISO); return }
        ContextCompat.startForegroundService(ctx, Intent(ctx, PantallaServicio::class.java))
    }

    fun apagar(ctx: Context) {
        prefs(ctx).edit { putBoolean("prendida", false) }
        ctx.stopService(Intent(ctx, PantallaServicio::class.java))
        cambiar(EstadoPantalla.APAGADA)
    }

    /** Se olvida de la placa guardada y busca otra vez. */
    fun buscarDeNuevo(ctx: Context) {
        if (!tienePermisos(ctx)) { cambiar(EstadoPantalla.SIN_PERMISO); return }
        ContextCompat.startForegroundService(ctx, Intent(ctx, PantallaServicio::class.java).setAction(PantallaServicio.BUSCAR))
    }
}
