package ar.telecanales

import android.view.KeyEvent
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Seccion(val titulo: String) {
    VIVO("Vivo"), CAMARAS("Cámaras"), RADIO("Solo radio"), FAVORITOS("Favoritos"), RECIENTES("Recientes"), CONFIGURACION("Configuración")
}

/** Columnas por las que se mueve el foco del control remoto. */
enum class Zona { MENU, GUIA, ACCIONES }

/** Lo que la interfaz le pide a Android. */
class Acciones(
    val actualizar: () -> Unit,
    val volumen: () -> Unit,
    val abrirYoutube: (String) -> Unit,
)

/** Una fila de la guía; [audio] es null cuando se usa el último elegido para esa cámara. */
data class Fila(val canal: Canal, val audio: String? = null) {
    val clave get() = canal.id + "|" + audio.orEmpty()
}

/** Estado de navegación, común a teléfono y TV. */
class Navegacion(
    val esTv: Boolean,
    val repro: Reproductor,
    val memoria: Memoria,
    val acciones: Acciones,
) {
    init {
        repro.volumenRadio = memoria.volumenRadio
    }

    fun ajustarVolumenRadio(pasos: Int) {
        memoria.ajustarVolumenRadio(pasos)
        repro.volumenRadio = memoria.volumenRadio
    }

    /** Botón de volumen enfocado en el panel de audio (-1 bajar, 1 subir): entre ellos sí se va de costado. */
    var ajusteEnfocado = 0

    var catalogo by mutableStateOf<Catalogo?>(null)
    var descargando by mutableStateOf(false)
    var errorCatalogo by mutableStateOf<String?>(null)

    var seccion by mutableStateOf(Seccion.VIVO)
    var inmersivo by mutableStateOf(false)
        private set

    /** Solo radio con la pantalla en negro; cualquier tecla o toque la enciende. */
    var apagada by mutableStateOf(false)
    private var teclaQueEncendio = 0

    /** Cuenta las teclas, para apagar la pantalla del televisor cuando pasa un rato sin tocar el control. */
    var teclas by mutableIntStateOf(0)
        private set
    var panelAudio by mutableStateOf(false)
    var menuMovil by mutableStateOf(false)
    var busqueda by mutableStateOf("")

    /** true cuando se ven las tres columnas (TV o teléfono apaisado). Lo fija la interfaz al medir. */
    var ancho = false

    /** Momento de la última interacción en modo inmersivo: los controles se ocultan un rato después. */
    var ultimaInteraccion by mutableLongStateOf(0)
        private set
    var controlesVisibles by mutableStateOf(false)

    var zona = Zona.GUIA
    var accionEnfocada = 0

    /** Pedido de foco: la interfaz lo cumple cuando [pedidoFoco] cambia. */
    var pedidoFoco by mutableIntStateOf(0)
        private set
    var zonaPedida = Zona.GUIA
        private set
    var menuEnfocado = Seccion.VIVO

    /** Último foco y desplazamiento de cada sección. */
    val ultimoFoco = mutableMapOf<Seccion, String>()
    val listas = Seccion.entries.associateWith { LazyListState() }

    val filas: List<Fila> by derivedStateOf { filasDe(seccion) }

    private fun filasDe(s: Seccion): List<Fila> {
        val c = catalogo ?: return emptyList()
        val todas = when (s) {
            Seccion.VIVO -> c.canales.filter { !it.esCamara }.map { Fila(it) }.porProvincia()
            Seccion.CAMARAS -> c.canales.filter { it.esCamara }.map { Fila(it) }.porProvincia()
            Seccion.RADIO -> c.soloRadio.map { Fila(it) }
            Seccion.FAVORITOS -> memoria.favoritos.mapNotNull { f -> c.canal(f.canal)?.let { Fila(it, f.audio) } }
            Seccion.RECIENTES -> memoria.recientes.mapNotNull { f -> c.canal(f.canal)?.let { Fila(it, f.audio) } }
            Seccion.CONFIGURACION -> emptyList()
        }
        val q = Catalogo.normalizar(busqueda.trim())
        return if (q.isEmpty()) todas else todas.filter {
            Catalogo.normalizar("${it.canal.nombre} ${it.canal.ciudad} ${it.canal.provincia}").contains(q)
        }
    }

    // Mendoza primero, después CABA y el resto alfabético; sortedBy es estable y respeta el catálogo.
    private fun List<Fila>.porProvincia() = sortedWith(
        compareBy({ PRIMERAS.indexOf(it.canal.provincia).let { i -> if (i < 0) PRIMERAS.size else i } }, { it.canal.provincia })
    )

    /** Con encabezados fijos por provincia (en favoritos y recientes manda el orden de uso). */
    val agrupada get() = seccion == Seccion.VIVO || seccion == Seccion.CAMARAS

    fun suena(f: Fila): Boolean =
        repro.canal?.id == f.canal.id && (f.audio == null || f.audio == repro.audio.clave)

    /** Confirmar una fila: reproduce o, si ya es la actual, pasa a pantalla completa. */
    fun confirmar(f: Fila) {
        val c = catalogo ?: return
        ultimoFoco[seccion] = f.clave
        if (suena(f) && repro.estado != Estado.SIN_SENAL) {
            if (ancho) entrarInmersivo()
            return
        }
        // Pasar de una cámara a otra conserva la radio, salvo en un favorito o reciente con la suya.
        repro.reproducir(f.canal, Audio.desde(f.audio ?: repro.canal?.radio?.let { Audio.DeRadio(it).clave } ?: memoria.ambientacion, c))
        anotar()
    }

    /** Llega un catálogo: el primero retoma lo último que se veía; los demás actualizan los links en uso. */
    fun recibirCatalogo(nuevo: Catalogo) {
        val primero = catalogo == null
        catalogo = nuevo
        val ultimo = memoria.ultimo ?: return
        val canal = nuevo.canal(ultimo.canal) ?: return
        if (!primero && repro.canal?.id != canal.id) return
        val conservarPantalla = memoria.inmersivo
        repro.reproducir(canal, Audio.desde(ultimo.audio, nuevo))
        if (primero) {
            abrirGuia()
            if (conservarPantalla) entrarInmersivo()
        }
    }

    fun elegirAudio(a: Audio) {
        repro.elegirAudio(a)
        anotar()
    }

    private fun anotar() = comboActual()?.let(memoria::anotar)

    /** Lo que suena ahora, como se guarda: en las cámaras incluye el audio. */
    fun comboActual(): Combo? = repro.canal?.let { Combo(it.id, if (it.esCamara) repro.audio.clave else null) }

    val esFavorito get() = comboActual() in memoria.favoritos
    fun alternarFavorito() = comboActual()?.let(memoria::alternarFavorito)

    fun irASeccion(s: Seccion) {
        seccion = s
        menuEnfocado = s
        busqueda = ""
        menuMovil = false
    }

    fun pedirFoco(z: Zona) {
        zonaPedida = z
        pedidoFoco++
    }

    fun entrarInmersivo() {
        if (repro.canal == null) return
        if (repro.canal?.radio != null) {
            apagada = true
            return
        }
        panelAudio = false
        inmersivo = true
        memoria.inmersivo = true
        interaccion()
    }

    /** Vuelve a la guía con el foco en lo que se está viendo. */
    fun abrirGuia() {
        inmersivo = false
        memoria.inmersivo = false
        panelAudio = false
        repro.canal?.let { actual ->
            if (filas.none(::suena)) irASeccion(
                when {
                    actual.radio != null -> Seccion.RADIO
                    actual.esCamara -> Seccion.CAMARAS
                    else -> Seccion.VIVO
                }
            )
            filas.firstOrNull(::suena)?.let { ultimoFoco[seccion] = it.clave }
        }
        pedirFoco(Zona.GUIA)
    }

    fun abrirAudio() {
        if (repro.canal?.esCamara == true) panelAudio = true
    }

    fun cerrarAudio() {
        panelAudio = false
        if (inmersivo) interaccion() else pedirFoco(Zona.ACCIONES)
    }

    fun interaccion() {
        controlesVisibles = true
        ultimaInteraccion++
    }

    /** Atajos del control remoto. Devuelve true si la tecla ya quedó resuelta. */
    fun tecla(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            teclas++
            if (apagada) {
                apagada = false
                // La tecla que enciende no hace nada más, salvo las de volumen.
                teclaQueEncendio = if (e.keyCode in VOLUMEN) 0 else e.keyCode
            }
        }
        if (teclaQueEncendio != 0 && e.keyCode == teclaQueEncendio) {
            if (e.action == KeyEvent.ACTION_UP) teclaQueEncendio = 0
            return true
        }
        val direccion = e.keyCode in FLECHAS
        val ok = e.keyCode in OK
        if (!direccion && !ok) return false
        val baja = e.action == KeyEvent.ACTION_DOWN

        if (panelAudio) {
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) return ajusteEnfocado != -1
            if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (ajusteEnfocado == 1) return false
                if (baja) cerrarAudio()
                return true
            }
            return false
        }
        if (inmersivo) {
            if (baja && e.repeatCount == 0) when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> if (ancho) abrirGuia()
                KeyEvent.KEYCODE_DPAD_RIGHT -> if (repro.canal?.esCamara == true) abrirAudio() else interaccion()
                else -> interaccion()
            }
            return true
        }
        if (!ancho || ok) return false
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> when (zona) {
                Zona.MENU -> Unit
                Zona.GUIA -> if (baja) pedirFoco(Zona.MENU)
                Zona.ACCIONES -> if (accionEnfocada > 0) return false else if (baja) pedirFoco(Zona.GUIA)
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> when (zona) {
                Zona.MENU -> if (baja) {
                    if (menuEnfocado != seccion) irASeccion(menuEnfocado)
                    pedirFoco(Zona.GUIA)
                }
                Zona.GUIA -> if (baja && repro.canal != null) pedirFoco(Zona.ACCIONES)
                Zona.ACCIONES -> return false
            }
            else -> return false
        }
        return true
    }

    private companion object {
        val PRIMERAS = listOf("Mendoza", "CABA")
        val FLECHAS = KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT
        val VOLUMEN = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)
        val OK = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)
    }
}
