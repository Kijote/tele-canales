@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package ar.telecanales

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Fondo = Color(0xFF0B0F17)
private val PanelColor = Color(0xFF141B28)
private val FilaColor = Color(0xFF1A2233)
private val Seleccion = Color(0xFF254E86)
private val Texto = Color(0xFFE6ECF5)
private val Tenue = Color(0xFF9AACC6)
private val Acento = Color(0xFF8CB8F0)
private val Vivo = Color(0xFFF08A8A)
private val Forma = RoundedCornerShape(6.dp)

/** Mantiene la fila enfocada lejos de los bordes, para que el encabezado fijo no la tape. */
private val FocoCentrado = object : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
        offset - (containerSize - size) * 0.4f
}

@Composable
fun Interfaz(n: Navegacion) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Acento, background = Fondo, surface = PanelColor)) {
        Box(Modifier.fillMaxSize().background(Fondo)) {
            // En la TV se deja margen por los bordes que algunas pantallas recortan.
            val margen = when {
                n.inmersivo -> Modifier
                n.esTv -> Modifier.padding(horizontal = 40.dp, vertical = 20.dp)
                // Sin contar el teclado: al abrirse no tiene que parecer que se giró el teléfono.
                else -> Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            }
            BoxWithConstraints(Modifier.fillMaxSize().then(margen)) {
                val ancho = maxWidth > maxHeight
                SideEffect { n.ancho = ancho }
                Contenido(n, ancho, maxWidth, maxHeight)
            }
            PantallaApagada(n)
        }
    }
}

@Composable
private fun PantallaApagada(n: Navegacion) {
    val sonando = n.repro.canal?.radio != null && n.repro.estado == Estado.EN_VIVO && !n.repro.audioPausado
    LaunchedEffect(sonando, n.apagada, n.teclas, n.repro.canal) {
        if (!sonando) n.apagada = false
        if (n.esTv && sonando && !n.apagada) {
            delay(20_000)
            n.apagada = true
        }
    }
    if (!n.apagada) return
    Box(
        Modifier.fillMaxSize().background(Color.Black).focusProperties { canFocus = false }
            .semantics { contentDescription = "Pantalla apagada, tocá para encender" }
            .clickable(remember { MutableInteractionSource() }, indication = null) { n.apagada = false }
    )
    BackHandler { n.apagada = false }
}

/** El video va siempre en el mismo lugar del árbol: al cambiar de modo solo se mueve, no se corta. */
@Composable
private fun Contenido(n: Navegacion, ancho: Boolean, w: Dp, h: Dp) {
    val menuW = (w * 0.17f).coerceIn(112.dp, 190.dp)
    val guiaW = (w * 0.30f).coerceIn(200.dp, 360.dp)
    // Mientras se escribe en el teléfono, el video se achica para que se vean los resultados.
    val escribiendo = !ancho && WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val videoX: Dp
    val videoY: Dp
    val videoW: Dp
    val videoH: Dp
    when {
        n.inmersivo -> { videoX = 0.dp; videoY = 0.dp; videoW = w; videoH = h }
        ancho -> {
            videoX = menuW + guiaW + 24.dp
            videoY = BARRA + 4.dp
            videoW = w - videoX - 8.dp
            videoH = minOf(videoW * 9 / 16, h - videoY - 120.dp)
        }
        else -> {
            videoW = if (escribiendo) w * 0.45f else w
            videoX = (w - videoW) / 2
            videoY = BARRA
            videoH = videoW * 9 / 16
        }
    }

    Foco(n)
    if (!n.inmersivo) {
        if (ancho) GuiaAncha(n, menuW, guiaW, videoX, videoY + videoH) else GuiaMovil(n, videoY + videoH, escribiendo)
    }

    Box(Modifier.offset(videoX, videoY).size(videoW, videoH).background(Color.Black)) {
        AndroidView(factory = { n.repro.vista }, modifier = Modifier.fillMaxSize())
        EstadoVideo(n)
        val tocable = n.repro.canal != null && n.repro.canal?.radio == null && (n.inmersivo || !n.repro.esWeb) && n.repro.estado != Estado.SIN_SENAL &&
            (!n.repro.pausado || n.repro.esWeb)
        if (tocable) {
            Box(
                Modifier.fillMaxSize()
                    .focusProperties { canFocus = false }
                    .clickable(remember { MutableInteractionSource() }, indication = null) {
                        when {
                            !n.inmersivo -> n.entrarInmersivo()
                            n.controlesVisibles -> n.controlesVisibles = false
                            else -> n.interaccion()
                        }
                    }
            )
        }
    }

    if (n.inmersivo) Inmersivo(n)
    PanelAudio(n, ancho || n.inmersivo, h)
    if (!ancho && !n.inmersivo) MenuMovil(n)

    // Atrás: cierra lo que esté encima; desde la guía sale de la app.
    BackHandler(enabled = n.inmersivo && !n.apagada) { n.abrirGuia() }
    BackHandler(enabled = n.menuMovil) { n.menuMovil = false }
    BackHandler(enabled = n.panelAudio) { n.cerrarAudio() }
}

private val BARRA = 48.dp

// ---------- Foco ----------

private class Focos {
    val menu = Seccion.entries.associateWith { FocusRequester() }
    val filas = mutableMapOf<String, FocusRequester>()
    val accion = FocusRequester()
    val ajuste = FocusRequester()
}

private val focos = Focos()

@Composable
private fun Foco(n: Navegacion) {
    LaunchedEffect(n.catalogo != null) {
        if (n.catalogo != null && !n.inmersivo) n.pedirFoco(Zona.GUIA)
    }
    LaunchedEffect(n.pedidoFoco) {
        if (n.pedidoFoco == 0 || n.inmersivo) return@LaunchedEffect
        // Un cuadro para que la columna pedida ya esté dibujada.
        withFrameNanos { }
        val destino = when (n.zonaPedida) {
            Zona.MENU -> focos.menu.getValue(n.seccion)
            Zona.ACCIONES -> focos.accion
            Zona.GUIA -> {
                val fila = n.filas.firstOrNull { it.clave == n.ultimoFoco[n.seccion] } ?: n.filas.firstOrNull()
                when {
                    n.seccion == Seccion.CONFIGURACION -> focos.ajuste
                    fila == null -> focos.menu.getValue(n.seccion)
                    else -> {
                        mostrar(n, fila)
                        withFrameNanos { }
                        focos.filas[fila.clave]
                    }
                }
            }
        }
        runCatching { destino?.requestFocus() }
    }
}

/** Desplaza la lista solo si la fila no está a la vista. */
private suspend fun mostrar(n: Navegacion, fila: Fila) {
    val lista = n.listas.getValue(n.seccion)
    if (lista.layoutInfo.visibleItemsInfo.any { it.key == fila.clave }) return
    lista.scrollToItem((posicion(n, fila) - 2).coerceAtLeast(0))
}

/** Índice en la lista contando los encabezados de provincia. */
private fun posicion(n: Navegacion, fila: Fila): Int {
    val i = n.filas.indexOf(fila)
    if (!n.agrupada) return i
    return i + n.filas.take(i + 1).distinctBy { it.canal.provincia }.size
}

// ---------- Piezas ----------

@Composable
private fun Boton(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    elegido: Boolean = false,
    fondo: Color = FilaColor,
    detalle: String? = null,
    antes: (@Composable () -> Unit)? = null,
) {
    var enfocado by remember { mutableStateOf(false) }
    Row(
        modifier
            .onFocusChanged { enfocado = it.isFocused }
            .clip(Forma)
            .background(if (elegido) Seleccion else fondo)
            .border(2.dp, if (enfocado) Color.White else Color.Transparent, Forma)
            .semantics { selected = elegido }
            .clickable(onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        antes?.invoke()
        Column {
            Text(texto, color = Texto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detalle != null) {
                Text(detalle, color = Tenue, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Encabezado(texto: String, fondo: Color) {
    Text(
        texto.uppercase(),
        color = Acento,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().background(fondo).padding(horizontal = 4.dp, vertical = 6.dp).semantics { heading() },
    )
}

@Composable
private fun Logo() = Image(painterResource(R.drawable.logo), stringResource(R.string.app_name), Modifier.height(34.dp))

@Composable
private fun Reloj(tamano: Int = 16) {
    val ctx = LocalContext.current
    val hora by produceState("") {
        while (true) {
            value = DateFormat.getTimeFormat(ctx).format(Date())
            delay(5000)
        }
    }
    Text(hora, color = Texto, fontSize = tamano.sp)
}

/** Imagen del catálogo o, si no hay, la inicial. */
@Composable
private fun Miniatura(c: Canal) {
    val ancho = if (c.esCamara) 56.dp else 32.dp
    val imagen by produceState(c.imagen?.let(Imagenes::enMemoria), c.imagen) {
        if (value == null) value = c.imagen?.let { Imagenes.cargar(it) }
    }
    Box(Modifier.size(ancho, 32.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF263A55)), Alignment.Center) {
        val i = imagen
        if (i != null) {
            Image(i, null, Modifier.fillMaxSize(), contentScale = if (c.esCamara) ContentScale.Crop else ContentScale.Fit)
        } else {
            Text(c.nombre.take(1), color = Acento, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

// ---------- Guía ----------

@Composable
private fun ListaGuia(n: Navegacion, modifier: Modifier, fondo: Color) {
    val filas = n.filas
    if (n.catalogo == null || filas.isEmpty()) {
        val mensaje = when {
            n.catalogo == null -> n.errorCatalogo?.let { "No se pudo cargar el catálogo: $it" } ?: "Cargando canales…"
            n.busqueda.isNotBlank() -> "Sin resultados para “${n.busqueda.trim()}”."
            n.seccion == Seccion.FAVORITOS -> "Todavía no hay favoritos. Agregalos con ☆ mientras mirás un canal o una cámara."
            n.seccion == Seccion.RECIENTES -> "Acá aparece lo último que miraste."
            else -> "No hay nada en esta sección."
        }
        Text(mensaje, modifier.padding(8.dp), color = Tenue, fontSize = 14.sp)
        return
    }
    val estado: LazyListState = n.listas.getValue(n.seccion)
    CompositionLocalProvider(LocalBringIntoViewSpec provides FocoCentrado) {
        LazyColumn(
            state = estado,
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = modifier.retenerVertical(),
        ) {
            if (n.agrupada) {
                filas.groupBy { it.canal.provincia }.forEach { (provincia, suyas) ->
                    stickyHeader(key = "p:$provincia") { Encabezado(provincia, fondo) }
                    items(suyas, key = { it.clave }) { FilaCanal(n, it) }
                }
            } else {
                items(filas, key = { it.clave }) { FilaCanal(n, it) }
            }
        }
    }
}

/** Arriba y abajo recorren la columna sin saltar a otra al llegar al final. */
private fun Modifier.retenerVertical() = focusProperties {
    onExit = {
        if (requestedFocusDirection == FocusDirection.Up || requestedFocusDirection == FocusDirection.Down) cancelFocusChange()
    }
}.focusGroup()

@Composable
private fun FilaCanal(n: Navegacion, f: Fila) {
    val foco = remember(f.clave) { focos.filas.getOrPut(f.clave) { FocusRequester() } }
    val actual = n.suena(f)
    val estado = when {
        !actual -> null
        n.repro.estado == Estado.CARGANDO -> "Conectando…"
        f.canal.radio != null && n.repro.audioPausado -> "En pausa"
        f.canal.radio != null && !n.repro.radioSonando && n.repro.estado == Estado.EN_VIVO -> "Conectando…"
        n.repro.estado == Estado.EN_ESPERA -> "En espera"
        n.repro.estado == Estado.SIN_SENAL -> if (n.repro.soloEnYoutube) "Solo en YouTube" else "Sin señal"
        else -> "● En vivo"
    }
    val audio = f.audio?.let { a -> n.catalogo?.let { "♪ " + Audio.desde(a, it).nombre } }
    val lugar = f.canal.descripcion ?: f.canal.ciudad
    Boton(
        texto = f.canal.nombre,
        detalle = listOfNotNull(estado, audio, lugar.takeIf { it.isNotBlank() && it != f.canal.nombre }).joinToString(" · ").ifBlank { null },
        elegido = actual,
        onClick = { n.confirmar(f) },
        antes = { Miniatura(f.canal) },
        modifier = Modifier.fillMaxWidth().focusRequester(foco).onFocusChanged {
            if (it.isFocused) {
                n.zona = Zona.GUIA
                n.ultimoFoco[n.seccion] = f.clave
            }
        },
    )
}

@Composable
private fun Configuracion(n: Navegacion, modifier: Modifier) {
    val c = n.catalogo
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Encabezado("Catálogo", Color.Transparent)
        if (c != null) {
            Text(
                "${c.canales.count { !it.esCamara }} canales, ${c.canales.count { it.esCamara }} cámaras y ${c.radios.size} radios\n" +
                    "Versión del ${c.actualizado} (${c.origen})",
                color = Texto, fontSize = 14.sp,
            )
        }
        val aviso = when {
            n.descargando -> "Actualizando…"
            n.errorCatalogo != null -> "No se pudo actualizar: se usa la última lista disponible."
            else -> null
        }
        if (aviso != null) Text(aviso, color = Tenue, fontSize = 13.sp)
        val enGuia = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) n.zona = Zona.GUIA }
        Boton("Actualizar ahora", n.acciones.actualizar, enGuia.focusRequester(focos.ajuste))
        Boton("Borrar recientes", { n.memoria.borrarRecientes() }, enGuia, detalle = "${n.memoria.recientes.size} guardados")
        Text("tele-canales ${BuildConfig.VERSION_NAME}", color = Tenue, fontSize = 12.sp)
    }
}

/** TV y teléfono apaisado: menú, guía y reproductor. */
@Composable
private fun GuiaAncha(n: Navegacion, menuW: Dp, guiaW: Dp, videoX: Dp, bajoVideo: Dp) {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(BARRA).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo()
            Spacer(Modifier.weight(1f))
            Reloj()
        }
        Column(
            Modifier.padding(top = BARRA + 4.dp, bottom = if (n.esTv) 32.dp else 4.dp).width(menuW).fillMaxHeight()
                .clip(Forma).background(PanelColor).verticalScroll(rememberScrollState()).retenerVertical().padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Encabezado("Menú", Color.Transparent)
            Seccion.entries.forEach { s ->
                Boton(
                    s.titulo,
                    onClick = { n.irASeccion(s); n.pedirFoco(Zona.GUIA) },
                    elegido = n.seccion == s,
                    fondo = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().focusRequester(focos.menu.getValue(s)).onFocusChanged {
                        if (it.isFocused) {
                            n.zona = Zona.MENU
                            n.menuEnfocado = s
                        }
                    },
                )
            }
        }
        val guia = Modifier.offset(x = menuW + 10.dp).padding(top = BARRA + 4.dp, bottom = if (n.esTv) 32.dp else 4.dp)
            .width(guiaW).fillMaxHeight()
        if (n.seccion == Seccion.CONFIGURACION) Configuracion(n, guia) else ListaGuia(n, guia, Fondo)

        Column(Modifier.padding(start = videoX, top = bajoVideo + 8.dp, end = 8.dp)) {
            FichaActual(n)
        }
        if (n.esTv) {
            Text(
                "← Menú     ↑ ↓ Canales     OK Seleccionar     → Reproductor",
                color = Tenue, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 4.dp),
            )
        }
    }
}

/** Título y acciones de lo que se está viendo. */
@Composable
private fun FichaActual(n: Navegacion) {
    val c = n.repro.canal
    if (c == null) {
        Text("Elegí un canal o una cámara", color = Tenue, fontSize = 15.sp)
        return
    }
    Text(c.nombre, color = Texto, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
        listOf(c.ciudad, c.provincia).filter { it.isNotBlank() }.distinct().joinToString(", ").ifBlank { "Solo radio" } +
            if (c.esCamara) " · ♪ " + n.repro.audio.nombre else "",
        color = Tenue, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // Si acá no anda se ofrece YouTube: la app nunca salta sola a otra.
        val enlace = n.repro.enlaceYoutube.takeIf { n.repro.estado == Estado.SIN_SENAL }
        val botones = buildList<Triple<String, String, () -> Unit>> {
            if (enlace != null) add(Triple("Abrir en YouTube", "Abrir en YouTube") { n.acciones.abrirYoutube(enlace) })
            if (c.radio == null) {
                add(Triple("⛶", "Pantalla completa", n::entrarInmersivo))
            } else {
                add(Triple("Apagar pantalla", "Apagar pantalla", n::entrarInmersivo))
                add(Triple(if (n.repro.audioPausado) "▶" else "❚❚", if (n.repro.audioPausado) "Seguir" else "Pausar") { n.repro.alternarPausaRadio() })
            }
            add(Triple(if (n.esFavorito) "★" else "☆", if (n.esFavorito) "Quitar de favoritos" else "Agregar a favoritos") { n.alternarFavorito() })
            if (c.esCamara) add(Triple("♪", "Cambiar audio", n::abrirAudio))
            add(Triple("Vol", "Volumen", n.acciones.volumen))
        }
        botones.forEachIndexed { i, (simbolo, nombre, accion) ->
            Boton(
                simbolo, accion,
                Modifier.then(if (i == 0) Modifier.focusRequester(focos.accion) else Modifier)
                    .semantics { contentDescription = nombre }
                    .onFocusChanged {
                        if (it.isFocused) {
                            n.zona = Zona.ACCIONES
                            n.accionEnfocada = i
                        }
                    },
            )
        }
    }
}

/** Teléfono vertical: reproductor arriba y guía debajo. */
@Composable
private fun GuiaMovil(n: Navegacion, bajoVideo: Dp, escribiendo: Boolean) {
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(BARRA), verticalAlignment = Alignment.CenterVertically) {
            Boton("☰", { n.menuMovil = true }, Modifier.semantics { contentDescription = "Abrir menú" }, fondo = Color.Transparent)
            Logo()
        }
        Column(Modifier.imePadding().padding(top = bajoVideo + 10.dp, start = 12.dp, end = 12.dp).fillMaxSize()) {
            if (!escribiendo) {
                FichaActual(n)
                Spacer(Modifier.height(10.dp))
            }
            if (n.seccion == Seccion.CONFIGURACION) {
                Configuracion(n, Modifier.fillMaxSize())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(n.seccion.titulo, color = Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Buscador(n, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                ListaGuia(n, Modifier.fillMaxSize(), Fondo)
            }
        }
    }
}

@Composable
private fun Buscador(n: Navegacion, modifier: Modifier) {
    BasicTextField(
        value = n.busqueda,
        onValueChange = { n.busqueda = it },
        singleLine = true,
        textStyle = TextStyle(color = Texto, fontSize = 15.sp),
        cursorBrush = SolidColor(Acento),
        modifier = modifier.semantics { contentDescription = "Buscar" },
        decorationBox = { campo ->
            Row(
                Modifier.clip(Forma).background(PanelColor).height(44.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (n.busqueda.isEmpty()) Text("Buscar", color = Tenue, fontSize = 15.sp)
                    campo()
                }
                if (n.busqueda.isNotEmpty()) {
                    Boton("✕", { n.busqueda = "" }, Modifier.semantics { contentDescription = "Borrar búsqueda" }, fondo = Color.Transparent)
                }
            }
        },
    )
}

@Composable
private fun Velo(alTocar: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color(0x99000000)).focusProperties { canFocus = false }
        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = alTocar)
)

@Composable
private fun MenuMovil(n: Navegacion) {
    val alcance = rememberCoroutineScope()
    AnimatedVisibility(n.menuMovil, enter = fadeIn(), exit = fadeOut()) { Velo { n.menuMovil = false } }
    AnimatedVisibility(n.menuMovil, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
        Column(
            Modifier.width(280.dp).fillMaxHeight().background(PanelColor).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo()
                Spacer(Modifier.weight(1f))
                Boton("✕", { n.menuMovil = false }, Modifier.semantics { contentDescription = "Cerrar menú" }, fondo = Color.Transparent)
            }
            Encabezado("Explorar", Color.Transparent)
            (Seccion.entries - Seccion.CONFIGURACION).forEach { s ->
                Boton(s.titulo, { n.irASeccion(s) }, Modifier.fillMaxWidth(), elegido = n.seccion == s, fondo = Color.Transparent)
            }
            Encabezado("Provincias", Color.Transparent)
            val seccion = if (n.seccion == Seccion.CAMARAS) Seccion.CAMARAS else Seccion.VIVO
            val provincias = remember(n.catalogo, seccion) {
                n.catalogo?.canales.orEmpty().filter { it.esCamara == (seccion == Seccion.CAMARAS) }.map { it.provincia }.distinct().sorted()
            }
            provincias.forEach { p ->
                Boton(p, {
                    n.irASeccion(seccion)
                    alcance.launch {
                        withFrameNanos { }
                        n.filas.firstOrNull { it.canal.provincia == p }
                            ?.let { n.listas.getValue(seccion).scrollToItem(posicion(n, it) - 1) }
                    }
                }, Modifier.fillMaxWidth(), fondo = Color.Transparent)
            }
            Spacer(Modifier.height(8.dp))
            Boton("Configuración", { n.irASeccion(Seccion.CONFIGURACION) }, Modifier.fillMaxWidth(), elegido = n.seccion == Seccion.CONFIGURACION, fondo = Color.Transparent)
        }
    }
}

// ---------- Reproductor ----------

@Composable
private fun EstadoVideo(n: Navegacion) {
    val r = n.repro
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        when (r.estado) {
            Estado.NADA -> Text("Sin reproducción", color = Tenue, fontSize = 14.sp)
            Estado.CARGANDO -> Text("Conectando…", color = Texto, fontSize = 14.sp, modifier = Modifier.background(Color(0x99000000), Forma).padding(8.dp))
            Estado.SIN_SENAL -> Text(if (r.soloEnYoutube) "Este canal solo se puede ver en YouTube" else "Sin señal disponible ahora", color = Texto, fontSize = 15.sp)
            Estado.EN_ESPERA -> Unit // Lo que pasa lo explica el propio reproductor de YouTube.
            Estado.EN_VIVO -> if (r.canal?.radio != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("♪ " + r.canal?.nombre.orEmpty(), color = Texto, fontSize = 20.sp)
                    Text(if (r.audioPausado) "En pausa" else if (r.radioSonando) "Sonando" else "Conectando…", color = Tenue, fontSize = 13.sp)
                }
            } else if (r.pausado && !r.esWeb) {
                Boton("▶ Seguir", { r.seguir() })
            } else if (!n.inmersivo) {
                Text(
                    "● EN VIVO", color = Vivo, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Color(0x99000000), Forma).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun Inmersivo(n: Navegacion) {
    val c = n.repro.canal ?: return
    LaunchedEffect(n.ultimaInteraccion, n.controlesVisibles, n.panelAudio) {
        if (n.controlesVisibles) {
            delay(5000)
            n.controlesVisibles = false
        }
    }
    AnimatedVisibility(n.controlesVisibles && !n.panelAudio, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 20.dp)) {
            val caja = Modifier.background(Color(0xB30B0F17), Forma).padding(horizontal = 12.dp, vertical = 8.dp)
            Column(Modifier.align(Alignment.TopStart).then(caja)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("●", color = if (n.repro.estado == Estado.EN_VIVO) Vivo else Tenue, fontSize = 18.sp)
                    Text(c.nombre, color = Texto, fontSize = 18.sp)
                }
                Text(listOf(c.ciudad, c.provincia, "Argentina").filter { it.isNotBlank() }.distinct().joinToString(", "), color = Tenue, fontSize = 13.sp)
            }
            Column(Modifier.align(Alignment.TopEnd).then(caja), horizontalAlignment = Alignment.End) {
                Reloj(22)
                Text(DateFormat.getMediumDateFormat(LocalContext.current).format(Date()), color = Tenue, fontSize = 13.sp)
            }
            if (c.esCamara) {
                Column(Modifier.align(Alignment.BottomStart).then(caja)) {
                    Text(n.repro.audio.nombre, color = Texto, fontSize = 15.sp)
                    Text(if (n.repro.audioPausado) "En pausa" else "Ambientación sonora", color = Tenue, fontSize = 12.sp)
                }
            }
            if (!n.esTv) {
                Row(
                    Modifier.align(Alignment.BottomEnd).focusProperties { canFocus = false },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Boton(if (n.esFavorito) "★" else "☆", { n.alternarFavorito(); n.interaccion() }, Modifier.semantics { contentDescription = "Favorito" })
                    if (c.esCamara) Boton("♪ Audio", n::abrirAudio)
                    Boton("Guía", n::abrirGuia)
                }
            }
        }
    }
}

@Composable
private fun BotonVolumen(n: Navegacion, paso: Int, simbolo: String, nombre: String) = Boton(
    simbolo,
    { n.ajustarVolumenRadio(paso) },
    Modifier.semantics { contentDescription = nombre }
        .onFocusChanged { if (it.isFocused) n.ajusteEnfocado = paso else if (n.ajusteEnfocado == paso) n.ajusteEnfocado = 0 },
)

/** Ambientación sonora de las cámaras: lateral derecho en TV, inferior en el teléfono vertical. */
@Composable
private fun PanelAudio(n: Navegacion, lateral: Boolean, alto: Dp) {
    val visible = n.panelAudio && n.repro.canal?.esCamara == true
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) { Velo(n::cerrarAudio) }
    Box(Modifier.fillMaxSize(), if (lateral) Alignment.CenterEnd else Alignment.BottomCenter) {
        AnimatedVisibility(
            visible,
            enter = if (lateral) slideInHorizontally { it } else slideInVertically { it },
            exit = if (lateral) slideOutHorizontally { it } else slideOutVertically { it },
        ) {
            val opciones = remember(n.catalogo) {
                listOf(Audio.Silencio, Audio.Original) + n.catalogo?.radios.orEmpty().map { Audio.DeRadio(it) }
            }
            val elegida = opciones.indexOfFirst { it.clave == n.repro.audio.clave }.coerceAtLeast(0)
            val foco = remember { FocusRequester() }
            val lista = remember { LazyListState(if (elegida < 5) 0 else elegida - 2) }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { foco.requestFocus() }
            }
            Column(
                (if (lateral) Modifier.width(300.dp).fillMaxHeight() else Modifier.fillMaxWidth().height(alto * 0.6f))
                    .background(PanelColor).retenerVertical().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ambientación sonora", color = Texto, fontSize = 17.sp, modifier = Modifier.weight(1f))
                    if (!n.esTv) Boton("✕", n::cerrarAudio, Modifier.semantics { contentDescription = "Cerrar" }, fondo = Color.Transparent)
                }
                if (n.repro.audio is Audio.DeRadio) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val nivel = n.memoria.volumenRadio
                        Text("Volumen de la radio", color = Tenue, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        BotonVolumen(n, -1, "−", "Bajar la radio")
                        Text(if (nivel > 0) "+$nivel" else "$nivel", color = Texto, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
                        BotonVolumen(n, 1, "+", "Subir la radio")
                    }
                }
                CompositionLocalProvider(LocalBringIntoViewSpec provides FocoCentrado) {
                    LazyColumn(state = lista, verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                        items(opciones.size, key = { opciones[it].clave }) { i ->
                            val o = opciones[i]
                            val esta = i == elegida
                            val pausable = esta && o is Audio.DeRadio
                            Boton(
                                o.nombre,
                                onClick = { if (pausable) n.repro.alternarPausaRadio() else n.elegirAudio(o) },
                                elegido = esta,
                                detalle = if (!pausable) null else if (n.repro.audioPausado) "En pausa · tocá para seguir" else if (n.repro.radioSonando) "Sonando · tocá para pausar" else "Conectando…",
                                modifier = Modifier.fillMaxWidth().then(if (esta) Modifier.focusRequester(foco) else Modifier),
                            )
                        }
                    }
                }
            }
        }
    }
}
