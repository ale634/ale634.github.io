package io.github.ale634.mapacentral.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ale634.mapacentral.pantalla.EstadoPantalla
import io.github.ale634.mapacentral.pantalla.PantallaAux

/** Panel para prender, apagar y buscar la pantalla auxiliar. */
@Composable
fun PanelPantalla(alCerrar: () -> Unit, alPrender: () -> Unit) {
    val ctx = LocalContext.current
    val e = PantallaAux.estado
    Encabezado("Pantalla auxiliar", alCerrar)
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Text(e.texto, color = if (e == EstadoPantalla.CONECTADA) Cian else Color.White, fontFamily = Texto, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp)
        Acciones {
            when (e) {
                EstadoPantalla.APAGADA, EstadoPantalla.SIN_PERMISO, EstadoPantalla.BLUETOOTH_APAGADO -> Accion("Prender", true, alPrender)
                else -> Accion("Apagar") { PantallaAux.apagar(ctx) }
            }
            if (e == EstadoPantalla.NO_ENCONTRADA || e == EstadoPantalla.ESPERANDO) Accion("Buscar de nuevo", e == EstadoPantalla.NO_ENCONTRADA) { PantallaAux.buscarDeNuevo(ctx) }
        }
        Nota("Muestra la emisora, la canción, el próximo giro y tu velocidad en la pantallita del ESP32. También podés cambiar de emisora desde ahí, aunque el celular esté bloqueado.")
    }
}
