package ar.telecanales

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Mantiene viva la app mientras suena con el teléfono bloqueado y muestra los controles en la
 * pantalla de bloqueo. Los reproductores son de [Reproductor], que lo inicia y lo detiene.
 */
class ServicioAudio : MediaSessionService() {
    // Una por servicio: la sesión no se puede volver a enganchar si Android lo recrea.
    private var sesion: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        activo = this
        val suena = sonando ?: return stopSelf()
        sesion = MediaSession.Builder(this, suena)
            .setSessionActivity(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            )
            .build()
            .also(::addSession)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    override fun onDestroy() {
        if (activo === this) activo = null
        sesion?.release()
        sesion = null
        super.onDestroy()
    }

    companion object {
        private var activo: ServicioAudio? = null

        /** Lo que se escucha. El servicio corre en el mismo proceso que la actividad. */
        var sonando: Player? = null
            set(valor) {
                field = valor
                if (valor != null) activo?.sesion?.let { if (it.player !== valor) it.player = valor }
            }
    }
}
