package ar.telecanales

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Una forma de ver un canal. Se prueban en orden hasta que una anda.
 *
 * - tipo "hls" + url: stream .m3u8 directo.
 * - tipo "hls" + pagina + patron: baja la página y toma el grupo 1 del patrón (regex) como .m3u8;
 *   si no lo encuentra, usa url (si hay).
 * - tipo "youtube" + canal: reproductor oficial de YouTube dentro de la app (vivo del canal);
 *   si YouTube no lo deja insertar o no hay vivo, abre url en la app de YouTube.
 */
data class Fuente(
    val tipo: String,
    val url: String? = null,
    val pagina: String? = null,
    val patron: String? = null,
    val canal: String? = null,
)

data class Radio(val nombre: String, val url: String)

data class Canal(
    val nombre: String,
    val provincia: String,
    val ciudad: String,
    val fuentes: List<Fuente>,
    val radios: List<Radio> = emptyList(),
)

/** Resultado de cargar el catálogo y de dónde salió (para mostrarlo en pantalla). */
data class Carga(val canales: List<Canal>, val origen: String)

object Catalogo {
    private const val ARCHIVO = "canales.json"

    const val USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

    /** Primero el remoto (GitHub); si falla, la última copia bajada; si no hay, el que viene en la APK. */
    suspend fun cargar(ctx: Context): Carga = withContext(Dispatchers.IO) {
        val cache = File(ctx.filesDir, ARCHIVO)
        val remota = BuildConfig.CANALES_URL
        if (remota.isNotBlank()) {
            runCatching { get(remota).let { txt -> parse(txt).also { cache.writeText(txt) } } }
                .getOrNull()
                ?.let { return@withContext Carga(it, "GitHub") }
        }
        if (cache.exists()) {
            runCatching { parse(cache.readText()) }.getOrNull()
                ?.let { return@withContext Carga(it, "copia guardada") }
        }
        val incluido = ctx.assets.open(ARCHIVO).bufferedReader().use { it.readText() }
        Carga(parse(incluido), "incluido en la app")
    }

    fun parse(json: String): List<Canal> {
        val arr = JSONObject(json).getJSONArray("canales")
        return (0 until arr.length()).map { i ->
            val c = arr.getJSONObject(i)
            val fs = c.getJSONArray("fuentes")
            Canal(
                radios = c.optJSONArray("radios")?.let { radios ->
                    (0 until radios.length()).map { index ->
                        val radio = radios.getJSONObject(index)
                        Radio(radio.getString("nombre"), radio.getString("url"))
                    }
                }.orEmpty(),
                nombre = c.getString("nombre"),
                provincia = c.getString("provincia"),
                ciudad = c.optString("ciudad"),
                fuentes = (0 until fs.length()).map { j ->
                    val f = fs.getJSONObject(j)
                    Fuente(
                        tipo = f.getString("tipo"),
                        url = f.optString("url").ifBlank { null },
                        pagina = f.optString("pagina").ifBlank { null },
                        patron = f.optString("patron").ifBlank { null },
                        canal = f.optString("canal").ifBlank { null },
                    )
                },
            )
        }
    }

    /** Devuelve el .m3u8 a reproducir para una fuente hls, o null si no se pudo obtener. */
    suspend fun resolverHls(f: Fuente): String? = withContext(Dispatchers.IO) {
        if (f.pagina != null && f.patron != null) {
            val encontrado = runCatching {
                Regex(f.patron).find(get(f.pagina))?.groupValues?.getOrNull(1)
            }.getOrNull()
            if (!encontrado.isNullOrBlank()) return@withContext encontrado.replace("\\/", "/")
        }
        f.url
    }

    /**
     * ID del video que el canal está transmitiendo en vivo ahora, o null si no hay vivo.
     * Lo saca de la página /live del canal (la misma que abre la app de YouTube).
     */
    suspend fun videoEnVivo(canal: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val html = get("https://www.youtube.com/channel/$canal/live")
            if (!html.contains("\"isLive\":true")) return@runCatching null
            Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""")
                .find(html)?.groupValues?.get(1)
        }.getOrNull()
    }

    private fun get(url: String): String {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 8000
        con.readTimeout = 8000
        con.setRequestProperty("User-Agent", USER_AGENT)
        con.setRequestProperty("Accept-Language", "es-AR,es;q=0.9")
        try {
            if (con.responseCode !in 200..299) error("HTTP ${con.responseCode} en $url")
            return con.inputStream.bufferedReader().use { it.readText() }
        } finally {
            con.disconnect()
        }
    }
}
