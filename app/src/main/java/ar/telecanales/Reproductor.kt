package ar.telecanales

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Qué se escucha. Los canales usan siempre [Original]; las cámaras permiten elegir. */
sealed interface Audio {
    data object Original : Audio
    data object Silencio : Audio
    data class DeRadio(val radio: Radio) : Audio

    /** Cómo se guarda en favoritos y recientes. */
    val clave: String
        get() = when (this) {
            Original -> "original"
            Silencio -> "silencio"
            is DeRadio -> "radio:" + radio.id
        }

    val nombre: String
        get() = when (this) {
            Original -> "Audio original"
            Silencio -> "Silencio"
            is DeRadio -> radio.nombre
        }

    companion object {
        fun desde(clave: String?, catalogo: Catalogo): Audio = when {
            clave == "original" -> Original
            clave != null && clave.startsWith("radio:") ->
                catalogo.radio(clave.removePrefix("radio:"))?.let(::DeRadio) ?: Silencio
            else -> Silencio
        }
    }
}

/** [EN_ESPERA]: YouTube cargó pero todavía no transmite (por ejemplo, un vivo programado). */
enum class Estado { NADA, CARGANDO, EN_ESPERA, EN_VIVO, SIN_SENAL }

/**
 * El único reproductor de la app: [vista] no se recrea al navegar, así el video no se corta.
 * Prueba las fuentes del canal en orden; la radio de las cámaras va en un reproductor aparte.
 */
class Reproductor(
    private val ctx: Context,
    private val alcance: CoroutineScope,
    /** Si el audio puede seguir con la pantalla bloqueada (teléfono, no TV). */
    private val sigueBloqueado: Boolean,
) {
    var canal by mutableStateOf<Canal?>(null)
        private set
    var estado by mutableStateOf(Estado.NADA)
        private set

    /** Video pausado desde afuera (auriculares, notificación, otra app que toma el audio). */
    var pausado by mutableStateOf(false)
        private set
    var audio by mutableStateOf<Audio>(Audio.Original)
        private set
    var audioPausado by mutableStateOf(false)
        private set

    /** La radio ya se escucha (si no, está conectando). */
    var radioSonando by mutableStateOf(false)
        private set

    /** El dueño del canal no permite insertar su vivo: solo se puede ver en YouTube. */
    var soloEnYoutube by mutableStateOf(false)
        private set

    /** Aviso para mostrar una vez (radio caída). */
    var aviso by mutableStateOf<String?>(null)

    /** Si el video es de YouTube, los toques en modo guía van a su reproductor. */
    var esWeb by mutableStateOf(false)
        private set

    private val http = DefaultHttpDataSource.Factory()
        .setUserAgent(Catalogo.USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
    private val video = nuevoPlayer()
    private val nivel = ProcesadorNivel()
    private val radio = nuevoPlayer(nivel)

    private val playerView = PlayerView(ctx).apply {
        player = video
        useController = false
    }
    val vista = FrameLayout(ctx).apply {
        setBackgroundColor(Color.BLACK)
        // El control remoto lo maneja la interfaz: que el foco no quede atrapado en el video.
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        addView(playerView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }
    private var web: WebView? = null

    private var intento: Job? = null
    private var siguienteFuente = 0
    private var reintentos = 0
    private var vivoDesde = 0L
    private var detenido = false
    private var radioSono = false
    private var radioReintentos = 0

    /** Qué quedó sonando con la pantalla bloqueada. */
    private var enFondo: ExoPlayer? = null

    init {
        video.setAudioAttributes(ATRIBUTOS, true)
        video.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) enVivo()
                if (state == Player.STATE_ENDED) fallo()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                pausado = !playWhenReady
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) publicar()
            }

            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    video.seekToDefaultPosition()
                    video.prepare()
                } else {
                    fallo()
                }
            }
        })
        radio.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (audio is Audio.DeRadio) audioPausado = !playWhenReady
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                radioSonando = isPlaying
                if (!isPlaying) return
                radioSono = true
                radioReintentos = 0
                publicar()
            }

            override fun onPlayerError(error: PlaybackException) {
                val caida = (audio as? Audio.DeRadio)?.radio ?: return
                Log.w(TAG, "radio sin señal: ${caida.nombre}", error)
                // Si venía sonando es un corte: reintenta antes de darla por caída.
                if (radioSono && radioReintentos < 3) {
                    radioReintentos++
                    alcance.launch {
                        delay(2000L * radioReintentos)
                        if (audio == Audio.DeRadio(caida) && !audioPausado) sonarRadio(caida)
                    }
                    return
                }
                if (canal?.radio != null) {
                    estado = Estado.SIN_SENAL
                    return
                }
                aviso = "${caida.nombre}: sin señal. Podés elegir otra."
                elegirAudio(Audio.Silencio)
            }
        })
    }

    private fun nuevoPlayer(procesador: AudioProcessor? = null) = ExoPlayer.Builder(ctx)
        .setRenderersFactory(object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context)
                    .setAudioProcessors(listOfNotNull(procesador).toTypedArray())
                    .build()
        })
        .setMediaSourceFactory(DefaultMediaSourceFactory(ctx).setDataSourceFactory(http))
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setHandleAudioBecomingNoisy(true)
        .build()

    /**
     * Con algo sonando, inicia el servicio y le da lo que se escucha. Se hace mientras la app está a la
     * vista porque Android no deja iniciarlo después de bloquear.
     */
    private fun publicar() {
        if (!sigueBloqueado) return
        ServicioAudio.sonando = when {
            audio is Audio.DeRadio -> radio
            audio == Audio.Original && web == null -> video
            else -> return
        }
        if (detenido) return
        runCatching { ctx.startService(Intent(ctx, ServicioAudio::class.java)) }
            .onFailure { Log.w(TAG, "sin servicio de audio", it) }
    }

    private fun quitarServicio() {
        ctx.stopService(Intent(ctx, ServicioAudio::class.java))
    }

    private fun datos(titulo: String, detalle: String?) =
        MediaMetadata.Builder().setTitle(titulo).setArtist(detalle).build()

    fun seguir() = video.play()

    fun reproducir(nuevo: Canal, conAudio: Audio) {
        val mismoVideo = nuevo.id == canal?.id && nuevo.fuentes == canal?.fuentes
        canal = nuevo
        // Antes que el video, que arranca mudo o no según el audio. Si es el mismo, sigue sin cortarse.
        val nuevoAudio = when {
            nuevo.radio != null -> Audio.DeRadio(nuevo.radio)
            nuevo.esCamara -> conAudio
            else -> Audio.Original
        }
        val sonaba = (audio as? Audio.DeRadio)?.radio
        val radioNueva = (nuevoAudio as? Audio.DeRadio)?.radio
        val mismaRadio = sonaba != null && sonaba.id == radioNueva?.id
        if (nuevoAudio != audio && mismaRadio && sonaba?.url == radioNueva?.url) {
            audio = nuevoAudio // El catálogo cambió solo el nombre o la ganancia: no se corta.
        } else if (nuevoAudio != audio) {
            val seguirEnPausa = mismaRadio && audioPausado
            elegirAudio(nuevoAudio)
            if (seguirEnPausa) radio.pause()
        } else if (nuevo.radio != null && estado == Estado.SIN_SENAL) sonarRadio(nuevo.radio)
        if (!mismoVideo || estado == Estado.SIN_SENAL) {
            reintentos = 0
            desdeElPrincipio()
        }
    }

    /** Cambia lo que se escucha sin tocar el video. */
    fun elegirAudio(nuevo: Audio) {
        val cambio = nuevo != audio
        audio = nuevo
        val original = nuevo == Audio.Original
        video.volume = if (original) 1f else 0f
        // El foco de audio (pausar otras apps) lo pide solo el que suena.
        video.setAudioAttributes(ATRIBUTOS, original)
        web?.evaluateJavascript("silenciar(${!original})", null)
        if (nuevo is Audio.DeRadio) {
            if (cambio) radioSono = false
            if (cambio || audioPausado) sonarRadio(nuevo.radio)
        } else {
            radio.stop()
            radio.clearMediaItems()
            if (original && video.isPlaying) publicar() else quitarServicio()
        }
        audioPausado = false
    }

    fun alternarPausaRadio() {
        val r = (audio as? Audio.DeRadio)?.radio ?: return
        // Al seguir vuelve al vivo, no a donde había quedado.
        if (audioPausado) sonarRadio(r) else radio.pause()
    }

    /** Ajuste de la persona, en pasos; se suma al volumen parejo de las radios. */
    var volumenRadio = 0
        set(valor) {
            field = valor
            nivel.ajusteDb = valor * DB_POR_PASO
        }

    private fun sonarRadio(r: Radio) {
        nivel.gananciaInicial = r.ganancia
        radio.setAudioAttributes(ATRIBUTOS, true)
        radio.setMediaItem(
            MediaItem.Builder().setUri(r.url).setMediaMetadata(datos(r.nombre, canal?.takeIf { it.radio == null }?.nombre)).build()
        )
        radio.prepare()
        radio.play()
    }

    private fun desdeElPrincipio() {
        intento?.cancel()
        siguienteFuente = 0
        vivoDesde = 0
        soloEnYoutube = false
        estado = Estado.CARGANDO
        video.stop()
        video.clearMediaItems()
        quitarWeb()
        if (canal?.radio != null) estado = Estado.EN_VIVO else probarSiguiente()
    }

    private fun probarSiguiente() {
        val c = canal ?: return
        val f = c.fuentes.getOrNull(siguienteFuente++)
        if (f == null) {
            estado = Estado.SIN_SENAL
            video.stop()
            quitarWeb()
            return
        }
        intento?.cancel()
        intento = alcance.launch {
            when (f.tipo) {
                "hls" -> Catalogo.resolverHls(f)?.let { mostrarHls(it) } ?: probarSiguiente()
                "youtube" -> f.canal?.let { Catalogo.videoEnVivo(it) }?.let { mostrarYoutube(it) } ?: probarSiguiente()
                else -> probarSiguiente()
            }
        }
    }

    private fun enVivo() {
        if (vivoDesde == 0L) vivoDesde = SystemClock.elapsedRealtime()
        estado = Estado.EN_VIVO
    }

    /** Si venía andando, es un corte: reintenta desde la primera fuente. Si no, prueba la que sigue. */
    private fun fallo() {
        if (detenido) return
        val anduvo = if (vivoDesde == 0L) 0 else SystemClock.elapsedRealtime() - vivoDesde
        if (anduvo > 60_000) reintentos = 0
        if (anduvo > 0 && reintentos < 3) {
            reintentos++
            estado = Estado.CARGANDO
            intento?.cancel()
            intento = alcance.launch {
                delay(2000L * reintentos)
                desdeElPrincipio()
            }
        } else {
            vivoDesde = 0
            probarSiguiente()
        }
    }

    private fun mostrarHls(url: String) {
        quitarWeb()
        video.setMediaItem(
            MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8)
                .setMediaMetadata(datos(canal?.nombre.orEmpty(), canal?.ciudad)).build()
        )
        video.playWhenReady = true
        // Si la app se fue a segundo plano mientras se buscaba la fuente, lo prepara retomar().
        if (!detenido) video.prepare()
    }

    private fun quitarWeb() {
        web?.let { vista.removeView(it); it.destroy() }
        web = null
        esWeb = false
        playerView.visibility = View.VISIBLE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun mostrarYoutube(id: String) {
        quitarWeb()
        video.stop()
        playerView.visibility = View.GONE
        val w = WebView(ctx).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    Log.i(TAG, "consola: ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                    return true
                }
            }
        }
        w.addJavascriptInterface(Puente(w), "Puente")
        web = w
        esWeb = true
        vista.addView(w, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // El embed exige un origen (Referer) https; sin eso YouTube responde error 153.
        w.loadDataWithBaseURL("$ORIGEN/", htmlYoutube(id, audio != Audio.Original), "text/html", "utf-8", null)
        if (detenido) w.onPause()
    }

    /** Lo llama el JavaScript del reproductor de YouTube; ignora los avisos de uno ya reemplazado. */
    private inner class Puente(private val de: WebView) {
        @JavascriptInterface
        fun error(codigo: String) {
            vista.post {
                if (de !== web) return@post
                Log.w(TAG, "YouTube error $codigo en ${canal?.nombre}")
                if (codigo == "101" || codigo == "150") soloEnYoutube = true
                fallo()
            }
        }

        @JavascriptInterface
        fun listo() {
            vista.post { if (de === web && estado == Estado.CARGANDO) estado = Estado.EN_ESPERA }
        }

        @JavascriptInterface
        fun estado(codigo: Int) {
            vista.post {
                if (de !== web) return@post
                if (codigo == 1) enVivo()
                if (codigo == 0) fallo()
            }
        }
    }

    /** Dirección para ver el canal en YouTube, si la persona lo pide cuando no anda acá. */
    val enlaceYoutube: String?
        get() = canal?.fuentes?.firstOrNull { it.tipo == "youtube" }?.let { f ->
            f.url ?: f.canal?.let { "https://www.youtube.com/channel/$it/live" }
        }

    /**
     * La app dejó de verse. Con [bloqueado] sigue solo el sonido: la radio, o el audio original si no es
     * de YouTube, que no permite reproducir en segundo plano.
     */
    fun detener(bloqueado: Boolean) {
        enFondo = when {
            !bloqueado || !sigueBloqueado -> null
            audio is Audio.DeRadio && radio.playWhenReady -> radio
            audio == Audio.Original && web == null && video.playWhenReady && estado == Estado.EN_VIVO -> video
            else -> null
        }
        // Si lo que sigue es el video, también siguen sus reintentos.
        detenido = enFondo !== video
        if (enFondo === video) verVideo(false) else video.stop()
        if (enFondo !== radio) radio.stop()
        if (enFondo == null) quitarServicio()
        web?.onPause()
    }

    /** Al volver a la app retoma en el vivo, no donde había quedado. */
    fun retomar() {
        val sonaba = enFondo
        enFondo = null
        verVideo(true)
        if (sonaba === video) return
        if (!detenido) return
        detenido = false
        web?.onResume()
        if (video.mediaItemCount > 0 && web == null && estado != Estado.SIN_SENAL) {
            video.seekToDefaultPosition()
            video.prepare()
        }
        if (sonaba == null) (audio as? Audio.DeRadio)?.let { if (!audioPausado) sonarRadio(it.radio) }
    }

    /** Bloqueado no hace falta decodificar la imagen. */
    private fun verVideo(si: Boolean) {
        video.trackSelectionParameters = video.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !si).build()
    }

    fun liberar() {
        intento?.cancel()
        quitarServicio()
        ServicioAudio.sonando = null
        quitarWeb()
        video.release()
        radio.release()
    }

    companion object {
        const val DB_POR_PASO = 3f
        private const val TAG = "TeleCanales"
        private const val ORIGEN = "https://ar.telecanales"
        private val ATRIBUTOS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        /** Página con el iframe oficial del vivo y la IFrame API para enterarse de estados y errores. */
        private fun htmlYoutube(video: String, mudo: Boolean) = """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
              iframe { position: fixed; inset: 0; width: 100%; height: 100%; border: 0; }
            </style>
            </head><body>
            <iframe id="p" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
              src="https://www.youtube.com/embed/$video?autoplay=1&mute=${if (mudo) 1 else 0}&playsinline=1&rel=0&enablejsapi=1&origin=$ORIGEN"></iframe>
            <script>
              var yt = null, listo = false, mudo = $mudo;
              function silenciar(m) {
                mudo = m;
                if (listo) { if (m) yt.mute(); else yt.unMute(); }
              }
              function onYouTubeIframeAPIReady() {
                yt = new YT.Player('p', { events: {
                  onReady: function (e) { listo = true; Puente.listo(); silenciar(mudo); e.target.playVideo(); },
                  onStateChange: function (e) { Puente.estado(e.data); },
                  onError: function (e) { Puente.error(String(e.data)); }
                }});
              }
              var s = document.createElement('script');
              s.src = 'https://www.youtube.com/iframe_api';
              document.head.appendChild(s);
            </script>
            </body></html>
        """.trimIndent()
    }
}
