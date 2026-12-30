package ar.telecanales

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF2F80ED), background = Color(0xFF101418))) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Pantalla()
                }
            }
        }
    }
}

// La provincia del usuario va primero, después CABA, y el resto alfabético.
private val PRIMERAS = listOf("Mendoza", "CABA")

@Composable
private fun Pantalla() {
    val ctx = LocalContext.current
    var carga by remember { mutableStateOf<Carga?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { Catalogo.cargar(ctx) }
            .onSuccess { carga = it }
            .onFailure { error = it.message ?: "No se pudo cargar la lista de canales" }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val c = carga
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
            c == null -> CircularProgressIndicator()
            else -> Grilla(c)
        }
    }
}

@Composable
private fun Grilla(carga: Carga) {
    val ctx = LocalContext.current
    val porProvincia = carga.canales
        .groupBy { it.provincia }
        .toList()
        .sortedWith(compareBy({ PRIMERAS.indexOf(it.first).let { i -> if (i < 0) 99 else i } }, { it.first }))

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painterResource(R.drawable.logo),
                        contentDescription = null,
                        modifier = Modifier.height(40.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "${carga.canales.size} canales · lista ${carga.origen}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        porProvincia.forEach { (provincia, canales) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    provincia,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            items(canales) { canal ->
                Tarjeta(canal) { PlayerActivity.abrir(ctx, canal) }
            }
        }
    }
}

@Composable
private fun Tarjeta(canal: Canal, onClick: () -> Unit) {
    // En la TV el foco del control remoto tiene que verse bien: borde grueso al enfocar.
    val interaccion = remember { MutableInteractionSource() }
    val enfocada by interaccion.collectIsFocusedAsState()
    val primera = canal.fuentes.firstOrNull()?.tipo

    Card(
        onClick = onClick,
        interactionSource = interaccion,
        border = if (enfocada) BorderStroke(3.dp, Color.White) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (enfocada) Color(0xFF2A3440) else Color(0xFF1C2229),
            contentColor = Color.White,
        ),
        modifier = Modifier.fillMaxWidth().height(96.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                canal.nombre,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(canal.ciudad, style = MaterialTheme.typography.bodySmall, color = Color(0xFF9AA4AE), maxLines = 1)
            Text(
                if (primera == "youtube") "YouTube" else "Señal directa",
                style = MaterialTheme.typography.labelSmall,
                color = if (primera == "youtube") Color(0xFFFF6B6B) else Color(0xFF6FCF97),
            )
        }
    }
}
