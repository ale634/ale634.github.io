package io.github.ale634.mapacentral.mapa

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

fun Context.tienePermisoUbicacion() =
    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

/**
 * Posiciones del GPS y de la red. Usa el servicio propio de Android, no el de Google,
 * para que ande también en radios de auto sin Google Play. Pedir el permiso antes.
 */
@SuppressLint("MissingPermission")
fun Context.ubicaciones(): Flow<Location> = callbackFlow {
    val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
    var ultimoGps = 0L
    val oyente = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            val ahora = System.currentTimeMillis()
            if (l.provider == LocationManager.GPS_PROVIDER) ultimoGps = ahora
            else if (ahora - ultimoGps < 10_000) return      // con GPS bueno, la red solo estorba
            trySend(l)
        }
        // Vacíos a propósito: en Android 8 a 10 el sistema los llama y sin ellos la app se cierra
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
        @Deprecated("Solo para Android viejos")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }
    val exacta = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val fuentes = buildList {
        if (exacta) add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }.filter { it in lm.allProviders }
    fuentes.mapNotNull { lm.getLastKnownLocation(it) }.maxByOrNull { it.time }?.let { trySend(it) }
    fuentes.forEach { lm.requestLocationUpdates(it, 1000L, 0f, oyente, Looper.getMainLooper()) }
    awaitClose { lm.removeUpdates(oyente) }
}
