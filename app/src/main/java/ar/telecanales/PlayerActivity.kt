package ar.telecanales

import android.app.AlertDialog
import android.view.Gravity
import android.widget.Button
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.launch

/**
 * Reproduce un canal probando sus fuentes en orden:
 * - hls: ExoPlayer. Si falla, pasa a la siguiente fuente.
 * - youtube con canal: reproductor oficial de YouTube (iframe) dentro de la app.
 *   Si YouTube devuelve error (no permite insertar, sin vivo), abre la app de YouTube.
 * - youtube sin canal: abre la app de YouTube.
 */
class PlayerActivity : ComponentActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var raiz: FrameLayout
    private var web: WebView? = null
    private lateinit var fuentes: List<Fuente>
    private var siguienteFuente = 0
    private var radioPlayer: ExoPlayer? = null
    private var audioButton: Button? = null
    private var radioIndex = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val i = intent
        val tipos = i.getStringArrayListExtra(EXTRA_TIPOS).orEmpty()
        val urls = i.getStringArrayListExtra(EXTRA_URLS).orEmpty()
        val paginas = i.getStringArrayListExtra(EXTRA_PAGINAS).orEmpty()
        val patrones = i.getStringArrayListExtra(EXTRA_PATRONES).orEmpty()
        val canales = i.getStringArrayListExtra(EXTRA_CANALES).orEmpty()
        fuentes = tipos.indices.map {
            Fuente(
                tipo = tipos[it],
                url = urls[it].ifBlank { null },
                pagina = paginas[it].ifBlank { null },
                patron = patrones[it].ifBlank { null },
                canal = canales[it].ifBlank { null },
            )
        }
        title = i.getStringExtra(EXTRA_NOMBRE)

        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Catalogo.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                probarSiguiente()
            }
        })

        playerView = PlayerView(this).also {
            it.player = player
            it.keepScreenOn = true
        }
        raiz = FrameLayout(this).apply { addView(playerView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) }
        setContentView(raiz)

        val nombres = i.getStringArrayListExtra(EXTRA_RADIOS).orEmpty()
        val streams = i.getStringArrayListExtra(EXTRA_STREAMS).orEmpty()
        if (nombres.isNotEmpty() && nombres.size == streams.size) {
            configurarAudio(nombres, streams, savedInstanceState?.getInt("radioIndex", -1) ?: -1)
        }
        probarSiguiente()
    }

    private fun configurarAudio(nombres: List<String>, streams: List<String>, guardada: Int) {
        val audio = ExoPlayer.Builder(this).build()
        radioPlayer = audio
        val opciones = listOf("Sin radio") + nombres
        val boton = Button(this)
        audioButton = boton
        fun seleccionar(index: Int) {
            radioIndex = index
            boton.text = "Audio · " + opciones[index + 1]
            audio.stop()
            audio.clearMediaItems()
            if (index >= 0) {
                audio.setMediaItem(MediaItem.fromUri(streams[index]))
                audio.prepare()
                audio.play()
            }
        }
        audio.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                seleccionar(-1)
                Toast.makeText(this@PlayerActivity, "Radio sin señal. Podés elegir otra.", Toast.LENGTH_LONG).show()
            }
        })
        boton.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Audio de la cámara")
                .setSingleChoiceItems(opciones.toTypedArray(), radioIndex + 1) { dialog, posicion ->
                    seleccionar(posicion - 1)
                    dialog.dismiss()
                }.show()
        }
        raiz.addView(boton, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        seleccionar(guardada.takeIf { it in streams.indices } ?: -1)
        boton.requestFocus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("radioIndex", radioIndex)
    }

    private fun probarSiguiente() {
        if (isFinishing) return
        if (siguienteFuente >= fuentes.size) {
            Toast.makeText(this, "${title ?: "El canal"}: sin señal disponible ahora", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val f = fuentes[siguienteFuente++]
        when (f.tipo) {
            "camara-youtube" -> lifecycleScope.launch {
                val video = f.canal?.let { Catalogo.videoEnVivo(it) }
                if (video == null) probarSiguiente() else mostrarYoutube(f, video)
            }
            "youtube" -> if (f.canal == null) abrirAppYoutube(f) else lifecycleScope.launch {
                val video = Catalogo.videoEnVivo(f.canal)
                if (video != null) {
                    mostrarYoutube(f, video)
                } else {
                    Log.i(TAG, "sin vivo en YouTube: ${f.canal} ($title)")
                    probarSiguiente()
                }
            }
            "hls" -> lifecycleScope.launch {
                val url = Catalogo.resolverHls(f)
                if (url == null) {
                    probarSiguiente()
                } else {
                    mostrarExo()
                    player.volume = if (radioPlayer == null) 1f else 0f
                    player.setMediaItem(
                        MediaItem.Builder().setUri(url).setMimeType(MimeTypes.APPLICATION_M3U8).build()
                    )
                    player.prepare()
                    player.playWhenReady = true
                }
            }
            else -> probarSiguiente()
        }
    }

    private fun mostrarExo() {
        web?.let { raiz.removeView(it); it.destroy() }
        web = null
        playerView.visibility = View.VISIBLE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun mostrarYoutube(f: Fuente, video: String) {
        player.stop()
        playerView.visibility = View.GONE
        web?.let { raiz.removeView(it); it.destroy() }

        val w = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    Log.i(TAG, "consola: ${m.message()} (${m.sourceId()}:${m.lineNumber()})")
                    return true
                }
            }
            addJavascriptInterface(PuenteYoutube(f), "Puente")
            isFocusable = true
            isFocusableInTouchMode = true
        }
        web = w
        raiz.addView(w, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (f.tipo == "camara-youtube") {
            audioButton?.bringToFront()
            audioButton?.requestFocus()
        } else {
            w.requestFocus()
        }
        // El embed exige un origen (Referer) https; sin eso YouTube responde error 153.
        w.loadDataWithBaseURL("$ORIGEN/", htmlYoutube(video, f.tipo == "camara-youtube"), "text/html", "utf-8", null)
    }

    /** Lo llama el JavaScript del reproductor cuando YouTube no puede reproducir el vivo. */
    private inner class PuenteYoutube(private val f: Fuente) {
        @JavascriptInterface
        fun error(codigo: String) {
            Log.w(TAG, "YouTube error $codigo en ${f.canal} ($title)")
            runOnUiThread {
                val motivo = when (codigo) {
                    "101", "150" -> "el canal no permite verlo fuera de YouTube"
                    "100" -> "el vivo terminó"
                    else -> "YouTube devolvió error $codigo"
                }
                if (f.tipo == "camara-youtube") {
                    probarSiguiente()
                } else {
                    Toast.makeText(this@PlayerActivity, "$title: $motivo. Abriendo YouTube…", Toast.LENGTH_LONG).show()
                    abrirAppYoutube(f)
                }
            }
        }
    }

    private fun abrirAppYoutube(f: Fuente) {
        val url = f.url ?: return probarSiguiente()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            finish()
        } catch (_: ActivityNotFoundException) {
            probarSiguiente()
        }
    }

    override fun onStop() {
        super.onStop()
        radioPlayer?.pause()
        player.pause()
        web?.onPause()
    }

    override fun onStart() {
        super.onStart()
        if (::player.isInitialized && player.mediaItemCount > 0 && web == null) player.play()
        if (radioIndex >= 0) radioPlayer?.play()
        web?.onResume()
    }

    override fun onDestroy() {
        web?.destroy()
        radioPlayer?.release()
        player.release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "TeleCanales"
        private const val ORIGEN = "https://ar.telecanales"

        private const val EXTRA_RADIOS = "radios"
        private const val EXTRA_STREAMS = "streams"
        private const val EXTRA_NOMBRE = "nombre"
        private const val EXTRA_TIPOS = "tipos"
        private const val EXTRA_URLS = "urls"
        private const val EXTRA_PAGINAS = "paginas"
        private const val EXTRA_PATRONES = "patrones"
        private const val EXTRA_CANALES = "canales"

        /** Página con el iframe oficial del video en vivo y la IFrame API para enterarse de los errores. */
        private fun htmlYoutube(video: String, silenciar: Boolean) = """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <style>
              html, body { margin: 0; height: 100%; background: #000; overflow: hidden; }
              iframe { position: fixed; inset: 0; width: 100%; height: 100%; border: 0; }
            </style>
            </head><body>
            <iframe id="p" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen
              src="https://www.youtube.com/embed/$video?autoplay=1&mute=${if (silenciar) 1 else 0}&playsinline=1&rel=0&enablejsapi=1&origin=$ORIGEN"></iframe>
            <script>
              function onYouTubeIframeAPIReady() {
                new YT.Player('p', { events: {
                  onReady: function (e) { ${if (silenciar) "e.target.mute();" else ""} e.target.playVideo(); },
                  onError: function (e) { Puente.error(String(e.data)); }
                }});
              }
              var s = document.createElement('script');
              s.src = 'https://www.youtube.com/iframe_api';
              document.head.appendChild(s);
            </script>
            </body></html>
        """.trimIndent()

        fun abrir(ctx: Context, canal: Canal) {
            val f = canal.fuentes
            ctx.startActivity(
                Intent(ctx, PlayerActivity::class.java)
                    .putExtra(EXTRA_NOMBRE, canal.nombre)
                    .putStringArrayListExtra(EXTRA_RADIOS, ArrayList(canal.radios.map { it.nombre }))
                    .putStringArrayListExtra(EXTRA_STREAMS, ArrayList(canal.radios.map { it.url }))
                    .putStringArrayListExtra(EXTRA_TIPOS, ArrayList(f.map { it.tipo }))
                    .putStringArrayListExtra(EXTRA_URLS, ArrayList(f.map { it.url.orEmpty() }))
                    .putStringArrayListExtra(EXTRA_PAGINAS, ArrayList(f.map { it.pagina.orEmpty() }))
                    .putStringArrayListExtra(EXTRA_PATRONES, ArrayList(f.map { it.patron.orEmpty() }))
                    .putStringArrayListExtra(EXTRA_CANALES, ArrayList(f.map { it.canal.orEmpty() }))
            )
        }
    }
}
