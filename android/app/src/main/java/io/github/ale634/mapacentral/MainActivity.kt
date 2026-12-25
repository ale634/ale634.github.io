package io.github.ale634.mapacentral

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.ale634.mapacentral.lugares.Categorias
import io.github.ale634.mapacentral.lugares.Explorador
import io.github.ale634.mapacentral.mapa.Ambiente
import io.github.ale634.mapacentral.mapa.Colores
import io.github.ale634.mapacentral.mapa.Mapa
import io.github.ale634.mapacentral.mapa.tienePermisoUbicacion
import io.github.ale634.mapacentral.mapa.ubicaciones
import io.github.ale634.mapacentral.pantalla.PantallaAux
import io.github.ale634.mapacentral.radio.Radio
import io.github.ale634.mapacentral.rutas.Guia
import io.github.ale634.mapacentral.ui.Pantalla
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var mapa: Mapa
    private lateinit var ambiente: Ambiente
    private lateinit var radio: Radio
    private lateinit var explorador: Explorador
    private lateinit var guia: Guia
    private val permiso = MutableStateFlow(false)

    private val pedirPermisos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        permiso.value = tienePermisoUbicacion()
        val pidioUbicacion = Manifest.permission.ACCESS_FINE_LOCATION in r
        if (pidioUbicacion && !permiso.value) {
            radio.aviso = "Sin permiso de ubicación no puedo mostrarte en el mapa. Podés darlo en Ajustes › Apps › Mapa Central."
        }
    }

    /** Si la app está en pantalla. */
    private val aLaVista = MutableStateFlow(false)

    private val pedirBluetooth = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { prenderSiSePuede() }
    private val encenderBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { PantallaAux.prender(this) }

    private fun prenderPantalla() {
        if (PantallaAux.tienePermisos(this)) prenderSiSePuede() else pedirBluetooth.launch(PantallaAux.permisos)
    }
    private fun prenderSiSePuede() {
        val apagado = getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == false
        if (PantallaAux.tienePermisos(this) && apagado) encenderBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        else PantallaAux.prender(this)      // sin permiso, el panel lo explica
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val oscura = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(oscura, oscura)

        val colores = Colores(assets.open("colores.json").bufferedReader().use { it.readText() })
        ambiente = Ambiente(colores)
        val categorias = Categorias(assets.open("categorias.json").bufferedReader().use { it.readText() })
        mapa = Mapa(this, colores, categorias)
        mapa.vista.onCreate(null)
        radio = Radio(applicationContext)
        explorador = Explorador(this, mapa, categorias, lifecycleScope)
        guia = Guia(this, mapa, lifecycleScope) { radio.aviso = it }

        setContent { Pantalla(mapa, ambiente, radio, explorador, guia, alSeguir = ::seguir, alPrenderPantalla = ::prenderPantalla) }
        PantallaAux.guia = guia
        PantallaAux.mapa = mapa

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { ambiente.seguir() }
                launch { radio.actualizarLista() }
            }
        }
        // La ubicación se lee con la app a la vista, y también tapada mientras la pantalla auxiliar esté conectada
        lifecycleScope.launch {
            combine(permiso, aLaVista, PantallaAux.conectada) { si, vista, aux -> si && (vista || aux) }.distinctUntilChanged()
                .collectLatest { si -> if (si) ubicaciones().collect { guia.alUbicar(it); mapa.ubicar(it, aLaVista.value) } }
        }
        permiso.value = tienePermisoUbicacion()
        if (savedInstanceState == null) {
            val faltan = buildList {
                if (!permiso.value) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)   // controles de la radio
            }
            if (faltan.isNotEmpty()) pedirPermisos.launch(faltan.toTypedArray())
        }
    }

    private fun seguir() {
        if (!permiso.value) {
            pedirPermisos.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            return
        }
        mapa.seguir()?.let { radio.aviso = it }
    }

    override fun onStart() {
        super.onStart()
        mapa.vista.onStart()
        radio.conectar()
        aLaVista.value = true
        PantallaAux.appALaVista = true
        PantallaAux.arrancar(this)
        permiso.value = tienePermisoUbicacion()      // por si lo cambió en Ajustes
    }
    override fun onResume() { super.onResume(); mapa.vista.onResume() }
    override fun onPause() { mapa.vista.onPause(); super.onPause() }
    override fun onStop() { aLaVista.value = false; PantallaAux.appALaVista = false; mapa.vista.onStop(); radio.desconectar(); super.onStop() }
    override fun onDestroy() { if (PantallaAux.guia === guia) { PantallaAux.guia = null; PantallaAux.mapa = null }; mapa.vista.onDestroy(); super.onDestroy() }
    @Deprecated("Android lo sigue llamando en versiones viejas")
    override fun onLowMemory() { super.onLowMemory(); mapa.vista.onLowMemory() }
}
