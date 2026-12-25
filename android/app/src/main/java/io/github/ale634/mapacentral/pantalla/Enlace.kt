@file:Suppress("DEPRECATION")      // las llamadas nuevas de Bluetooth piden Android 13; estas andan en todos

package io.github.ale634.mapacentral.pantalla

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit

/**
 * Conexión Bluetooth de bajo consumo con la placa. Busca la primera vez, se acuerda de cuál es
 * y se vuelve a conectar sola cada vez que la placa se enciende. Se usa siempre desde el hilo principal.
 */
@SuppressLint("MissingPermission")      // PantallaServicio solo lo arranca con los permisos dados
class Enlace(private val ctx: Context, private val alCambiar: (EstadoPantalla) -> Unit, private val alPedir: (Char) -> Unit) {
    private val prefs = ctx.getSharedPreferences("pantalla", Context.MODE_PRIVATE)
    private val adaptador = ctx.getSystemService(BluetoothManager::class.java)?.adapter
    private val reloj = Handler(Looper.getMainLooper())

    private var andando = false
    private var gatt: BluetoothGatt? = null
    private var estado: BluetoothGattCharacteristic? = null
    private var buscando = false
    /** Mensajes por mandar, uno por tipo: si llega otro del mismo tipo, reemplaza al anterior. */
    private val cola = LinkedHashMap<Byte, ByteArray>()
    private var ocupadoDesde = 0L
    private var largoMax = 20

    val lista get() = estado != null

    fun arrancar() {
        andando = true
        soltar()
        val a = adaptador
        if (a == null || !a.isEnabled) { alCambiar(EstadoPantalla.BLUETOOTH_APAGADO); return }
        val conocida = prefs.getString("placa", null)
        if (conocida != null) conectar(a.getRemoteDevice(conocida), esperar = true) else buscar()
    }

    fun parar() {
        andando = false
        soltar()
    }

    /** Se olvida de la placa y busca de nuevo. */
    fun olvidar() {
        prefs.edit { remove("placa") }
        arrancar()
    }

    fun mandar(m: ByteArray) {
        if (!lista) return
        cola[m[0]] = m.copyOf(minOf(m.size, largoMax))
        seguir()
    }

    /** Las ondas se mandan solo si no hay nada más importante esperando. */
    fun mandarSiSePuede(m: ByteArray) { if (lista && ocupadoDesde == 0L && cola.isEmpty()) escribir(m, false) }

    /* ---------- Buscar ---------- */
    private fun buscar() {
        val b = adaptador?.bluetoothLeScanner ?: return alCambiar(EstadoPantalla.BLUETOOTH_APAGADO)
        alCambiar(EstadoPantalla.BUSCANDO)
        buscando = true
        b.startScan(
            listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(Protocolo.SERVICIO)).build()),
            ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), escaneo,
        )
        reloj.postDelayed({ if (buscando) { dejarDeBuscar(); alCambiar(EstadoPantalla.NO_ENCONTRADA) } }, BUSCAR_MS)
    }

    private fun dejarDeBuscar() {
        if (!buscando) return
        buscando = false
        runCatching { adaptador?.bluetoothLeScanner?.stopScan(escaneo) }
    }

    private val escaneo = object : ScanCallback() {
        override fun onScanResult(tipo: Int, r: ScanResult) {
            reloj.post { if (buscando) { dejarDeBuscar(); conectar(r.device, esperar = false) } }
        }
        override fun onScanFailed(error: Int) {
            Log.w(ETIQUETA, "no se pudo buscar: $error")
            reloj.post { buscando = false; alCambiar(EstadoPantalla.NO_ENCONTRADA) }
        }
    }

    /* ---------- Conectar ---------- */
    /** Con [esperar], Android queda atento sin gastar batería hasta que la placa aparezca. */
    private fun conectar(d: BluetoothDevice, esperar: Boolean) {
        alCambiar(EstadoPantalla.ESPERANDO)
        gatt = d.connectGatt(ctx, esperar, Respuestas(), BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, reloj)
        if (gatt == null) reintentar()
    }

    private fun soltar() {
        reloj.removeCallbacksAndMessages(null)
        dejarDeBuscar()
        estado = null
        cola.clear()
        ocupadoDesde = 0L
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null
    }

    private fun reintentar() {
        soltar()
        if (!andando) return
        alCambiar(EstadoPantalla.ESPERANDO)
        reloj.postDelayed({ arrancar() }, REINTENTO_MS)
    }

    private inner class Respuestas : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, nuevo: Int) {
            if (g !== gatt) return
            Log.i(ETIQUETA, "conexión: estado $nuevo, motivo $status")
            if (nuevo == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                // Si la preparación queda a medias, se empieza de nuevo
                reloj.postDelayed({ if (g === gatt && !lista) reintentar() }, PREPARAR_MS)
                if (!g.requestMtu(Protocolo.MTU)) g.discoverServices()
            } else if (nuevo == BluetoothProfile.STATE_DISCONNECTED) reintentar()
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (g !== gatt) return
            if (status == BluetoothGatt.GATT_SUCCESS) largoMax = minOf(mtu, Protocolo.MTU) - 3
            if (!lista) g.discoverServices()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (g !== gatt) return
            val s = g.getService(Protocolo.SERVICIO)
            val avisos = s?.getCharacteristic(Protocolo.ORDEN)
            val d = avisos?.getDescriptor(Protocolo.CCCD)
            if (d == null || s.getCharacteristic(Protocolo.ESTADO) == null) { Log.w(ETIQUETA, "no es la pantalla"); return }
            g.setCharacteristicNotification(avisos, true)
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(d)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (g !== gatt || status != BluetoothGatt.GATT_SUCCESS) return
            estado = g.getService(Protocolo.SERVICIO).getCharacteristic(Protocolo.ESTADO)
            prefs.edit { putString("placa", g.device.address) }
            Log.i(ETIQUETA, "lista, hasta $largoMax bytes por mensaje")
            alCambiar(EstadoPantalla.CONECTADA)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (g !== gatt) return
            ocupadoDesde = 0L
            seguir()
        }

        @Deprecated("La versión nueva llama a esta")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (g !== gatt || c.uuid != Protocolo.ORDEN) return
            c.value?.firstOrNull()?.let { alPedir(it.toInt().toChar()) }
        }
    }

    private fun seguir() {
        if (ocupadoDesde != 0L) {
            // Android a veces no avisa que terminó de mandar
            if (SystemClock.elapsedRealtime() - ocupadoDesde > TRABADO_MS) { Log.w(ETIQUETA, "trabada"); reintentar() }
            return
        }
        val m = cola.entries.firstOrNull() ?: return
        if (escribir(m.value, true)) cola.remove(m.key)
    }

    private fun escribir(m: ByteArray, confirmar: Boolean): Boolean {
        val g = gatt ?: return false
        val c = estado ?: return false
        c.value = m
        c.writeType = if (confirmar) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        return g.writeCharacteristic(c).also { if (it) ocupadoDesde = SystemClock.elapsedRealtime() }
    }

    private companion object {
        const val ETIQUETA = "PantallaAux"
        const val BUSCAR_MS = 60_000L
        const val REINTENTO_MS = 1500L
        const val PREPARAR_MS = 15_000L
        const val TRABADO_MS = 5000L
    }
}
