package io.github.ale634.mapacentral

import android.Manifest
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
import io.github.ale634.mapacentral.radio.Radio
import io.github.ale634.mapacentral.rutas.Guia
import io.github.ale634.mapacentral.ui.Pantalla
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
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

        setContent { Pantalla(mapa, ambiente, radio, explorador, guia, alSeguir = ::seguir) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { ambiente.seguir() }
                launch { radio.actualizarLista() }
                launch { permiso.collectLatest { si -> if (si) ubicaciones().collect { guia.alUbicar(it); mapa.ubicar(it) } } }
            }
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
        permiso.value = tienePermisoUbicacion()      // por si lo cambió en Ajustes
    }
    override fun onResume() { super.onResume(); mapa.vista.onResume() }
    override fun onPause() { mapa.vista.onPause(); super.onPause() }
    override fun onStop() { mapa.vista.onStop(); radio.desconectar(); super.onStop() }
    override fun onDestroy() { mapa.vista.onDestroy(); super.onDestroy() }
    @Deprecated("Android lo sigue llamando en versiones viejas")
    override fun onLowMemory() { super.onLowMemory(); mapa.vista.onLowMemory() }
}
