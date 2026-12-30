package ar.telecanales

import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var app: Navegacion
    private var descarga: Job? = null
    private var ultimaDescarga = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val esTv = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        app = Navegacion(
            esTv = esTv,
            repro = Reproductor(this, lifecycleScope, sigueBloqueado = !esTv),
            memoria = Memoria(this),
            acciones = Acciones(
                actualizar = ::descargarCatalogo,
                volumen = {
                    getSystemService(AudioManager::class.java)
                        .adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
                },
                abrirYoutube = ::abrirYoutube,
            ),
        )
        setContent {
            LaunchedEffect(app.inmersivo, app.apagada) { pantallaCompleta(app.inmersivo, app.apagada) }
            LaunchedEffect(app.repro.aviso) {
                app.repro.aviso?.let {
                    Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                    app.repro.aviso = null
                }
            }
            // Mientras se mira algo la pantalla no se apaga sola; con el botón se puede bloquear igual.
            // Con solo radio, el teléfono puede bloquearse (sigue sonando); la TV no, porque se cerraría la app.
            val mirando = app.repro.estado == Estado.EN_VIVO &&
                if (app.repro.canal?.radio != null) esTv else app.repro.esWeb || !app.repro.pausado
            LaunchedEffect(mirando) {
                if (mirando) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            Interfaz(app)
        }
        lifecycleScope.launch {
            // Se revisa seguido en vez de esperar 12 h de una: la espera no avanza con el aparato dormido,
            // y así también se reintenta pronto si no había internet.
            while (true) {
                delay(REVISION_MS)
                if (vencido(CADA_MS)) descargarCatalogo()
            }
        }
    }

    /** Sin descarga exitosa desde que se inició la app, o hace más de [ms] (cuenta el tiempo dormido). */
    private fun vencido(ms: Long) =
        ultimaDescarga == 0L || SystemClock.elapsedRealtime() - ultimaDescarga > ms

    /** Muestra enseguida lo que hay guardado y lo reemplaza cuando llega el catálogo remoto. */
    private fun descargarCatalogo() {
        if (descarga?.isActive == true) return
        descarga = lifecycleScope.launch {
            app.descargando = true
            app.errorCatalogo = null
            if (app.catalogo == null) {
                runCatching { Catalogo.local(this@MainActivity) }.onSuccess(app::recibirCatalogo)
            }
            runCatching { Catalogo.remoto(this@MainActivity) }
                .onSuccess {
                    app.recibirCatalogo(it)
                    ultimaDescarga = SystemClock.elapsedRealtime()
                }
                .onFailure { app.errorCatalogo = it.message ?: it.javaClass.simpleName }
            app.descargando = false
        }
    }

    private fun abrirYoutube(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No hay una app para abrir YouTube", Toast.LENGTH_LONG).show()
        }
    }

    private fun pantallaCompleta(si: Boolean, apagada: Boolean) {
        // Una app no puede cortarle la energía al panel: negro y brillo mínimo es lo más cerca que se llega.
        window.attributes = window.attributes.apply {
            screenBrightness = if (apagada) 0f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (si || apagada) hide(WindowInsetsCompat.Type.systemBars()) else show(WindowInsetsCompat.Type.systemBars())
        }
        if (!app.esTv) {
            requestedOrientation =
                if (si) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean = app.tecla(event) || super.dispatchKeyEvent(event)

    override fun onStart() {
        super.onStart()
        app.repro.retomar()
        // Al iniciar siempre se descarga; al volver, si pasó un rato.
        if (vencido(AL_VOLVER_MS)) descargarCatalogo()
    }

    override fun onStop() {
        super.onStop()
        val bloqueado = !getSystemService(PowerManager::class.java).isInteractive ||
            getSystemService(KeyguardManager::class.java).isKeyguardLocked
        app.repro.detener(bloqueado)
    }

    override fun onDestroy() {
        app.repro.liberar()
        super.onDestroy()
    }

    private companion object {
        /** Con la app abierta, el catálogo se vuelve a descargar cada 12 horas. */
        const val CADA_MS = 12 * 60 * 60_000L
        const val REVISION_MS = 10 * 60_000L
        const val AL_VOLVER_MS = 15 * 60_000L
    }
}
