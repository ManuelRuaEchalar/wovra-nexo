package com.dendra.app.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dendra.app.ui.Permisos
import com.dendra.app.ui.theme.AmbarTexto
import com.dendra.app.ui.theme.Tipo

private class Falta(val titulo: String, val efecto: String, val resolver: () -> Unit)

/**
 * Lo que hoy impediría encontrar este celular, con un toque para resolverlo.
 * No muestra nada si todo está en orden.
 *
 * @param refresco cambia al volver a la app: los permisos se consultan de nuevo.
 */
@Composable
fun FaltaParaRastrear(refresco: Int, bluetoothEncendido: Boolean) {
    val context = LocalContext.current
    val faltas = refresco.let {
        listOfNotNull(
            Falta("Ubicación apagada", "No se registra dónde está") { Permisos.abrirUbicacion(context) }
                .takeIf { !Permisos.ubicacionEncendida(context) },
            Falta("Ubicación solo con la app abierta", "Elige \"Permitir todo el tiempo\"") { Permisos.abrirAjustesApp(context) }
                .takeIf { !Permisos.ubicacionSiempre(context) },
            Falta("Permiso de Bluetooth", "Nadie podrá encontrarlo de cerca") { Permisos.abrirAjustesApp(context) }
                .takeIf { !Permisos.tiene(context, Permisos.BLUETOOTH) },
            Falta("Bluetooth apagado", "Nadie podrá encontrarlo de cerca") { Permisos.encenderBluetooth(context) }
                .takeIf { !bluetoothEncendido && Permisos.tiene(context, Permisos.BLUETOOTH) },
            Falta("Ahorro de batería", "El sistema puede cerrar el Escudo") { Permisos.pedirSinAhorro(context) }
                .takeIf { !Permisos.sinAhorroBateria(context) },
            Falta("Autoinicio de Xiaomi", "No vuelve solo al reiniciar") { Permisos.abrirAutoinicio(context) }
                .takeIf { Permisos.esXiaomi && Permisos.autoinicio(context) == false },
            Falta("Pantallas sobre el bloqueo", "Permisos de Xiaomi: pantalla de bloqueo y segundo plano") { Permisos.abrirPermisosMiui(context) }
                .takeIf { Permisos.esXiaomi && Permisos.pantallasMiui(context) == false }
        )
    }
    if (faltas.isEmpty()) return
    Column {
        Etiqueta("Para que se pueda encontrar", Modifier.padding(start = 4.dp, bottom = 8.dp), color = AmbarTexto)
        Tarjeta(relleno = 16.dp) {
            faltas.forEachIndexed { i, falta ->
                FilaItem(falta.titulo, falta.efecto, onClick = falta.resolver) {
                    Text("Resolver", style = Tipo.Fila.copy(fontWeight = FontWeight(600)), color = AmbarTexto)
                }
                if (i < faltas.lastIndex) Separador()
            }
        }
    }
}
