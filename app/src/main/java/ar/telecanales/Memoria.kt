package ar.telecanales

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/** Un canal, o una cámara con su audio (ver [Audio.clave]). */
data class Combo(val canal: String, val audio: String? = null)

/**
 * Favoritos y recientes. Viven solo en el dispositivo y guardan ids, no links: si el catálogo cambia
 * una dirección, siguen andando. Los que ya no están en el catálogo no se borran, solo no se muestran.
 */
class Memoria(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("memoria", Context.MODE_PRIVATE)

    var favoritos by mutableStateOf(leer("favoritos"))
        private set
    var recientes by mutableStateOf(leer("recientes"))
        private set

    /** Lo que se estaba viendo, para retomarlo al volver a abrir la app. */
    var ultimo: Combo? = leer("ultimo").firstOrNull()
        private set
    var inmersivo: Boolean = prefs.getBoolean("inmersivo", false)
        set(valor) {
            field = valor
            prefs.edit { putBoolean("inmersivo", valor) }
        }

    /** Ajuste del volumen de las radios, en pasos de [Reproductor.DB_POR_PASO]. */
    var volumenRadio by mutableStateOf(prefs.getInt("volumenRadio", 0))
        private set

    fun ajustarVolumenRadio(pasos: Int) {
        volumenRadio = (volumenRadio + pasos).coerceIn(-5, 5)
        prefs.edit { putInt("volumenRadio", volumenRadio) }
    }

    /** Audio elegido por última vez en una cámara: vale para la próxima que se abra. */
    var ambientacion: String? = prefs.getString("ambientacion", null)
        private set

    fun alternarFavorito(c: Combo) {
        favoritos = if (c in favoritos) favoritos - c else favoritos + c
        guardar("favoritos", favoritos)
    }

    /** Queda primero en recientes; de cada canal se recuerda solo la última combinación. */
    fun anotar(c: Combo) {
        ultimo = c
        guardar("ultimo", listOf(c))
        if (c.audio != null) {
            ambientacion = c.audio
            prefs.edit { putString("ambientacion", c.audio) }
        }
        recientes = (listOf(c) + recientes.filter { it.canal != c.canal }).take(MAX_RECIENTES)
        guardar("recientes", recientes)
    }

    fun borrarRecientes() {
        recientes = emptyList()
        guardar("recientes", recientes)
    }

    private fun leer(clave: String): List<Combo> = runCatching {
        val a = JSONArray(prefs.getString(clave, "[]"))
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Combo(o.getString("canal"), o.optString("audio").ifBlank { null })
        }
    }.getOrDefault(emptyList())

    private fun guardar(clave: String, combos: List<Combo>) {
        val a = JSONArray()
        combos.forEach { a.put(JSONObject().put("canal", it.canal).put("audio", it.audio)) }
        prefs.edit { putString(clave, a.toString()) }
    }

    private companion object {
        const val MAX_RECIENTES = 30
    }
}
