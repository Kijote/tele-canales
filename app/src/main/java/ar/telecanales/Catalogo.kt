package ar.telecanales

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Una forma de ver un canal. Se prueban en orden hasta que una anda.
 *
 * - tipo "hls" + url: stream .m3u8 directo.
 * - tipo "hls" + pagina + patron: baja la página y toma el grupo 1 del patrón (regex) como .m3u8;
 *   si no lo encuentra, usa url (si hay).
 * - tipo "youtube" + canal: reproductor oficial de YouTube dentro de la app (vivo del canal).
 *   Si no se puede, se ofrece abrir url (o el vivo del canal) en YouTube.
 */
data class Fuente(
    val tipo: String,
    val url: String? = null,
    val pagina: String? = null,
    val patron: String? = null,
    val canal: String? = null,
)

/**
 * [ganancia]: decibeles con los que arranca (negativa baja, positiva sube). Después el [Nivelador] la
 * ajusta solo; ponerla bien evita que los primeros segundos suenen fuertes o flojos. Es -23 menos la
 * sonoridad medida: `ffmpeg -t 60 -i URL -af ebur128 -f null -`.
 */
data class Radio(val id: String, val nombre: String, val url: String, val ganancia: Float = GANANCIA_TIPICA) {
    companion object {
        /** Para las que no la indican: lo que suele sobrarle a una radio. */
        const val GANANCIA_TIPICA = -11f
    }
}

data class Canal(
    /** Identifica al canal en favoritos y recientes: no cambiarlo aunque cambien el nombre o los links. */
    val id: String,
    val nombre: String,
    val provincia: String,
    val ciudad: String,
    val fuentes: List<Fuente>,
    val esCamara: Boolean = false,
    val descripcion: String? = null,
    val imagen: String? = null,
    /** En la sección Solo radio: se escucha esto y no hay video. */
    val radio: Radio? = null,
)

data class Catalogo(
    val canales: List<Canal>,
    val radios: List<Radio>,
    val actualizado: String,
    val origen: String = "",
) {
    /** Las radios como canales sin video, para que compartan guía, favoritos y recientes. */
    val soloRadio = radios.map { Canal("radio:" + it.id, it.nombre, "", "", emptyList(), radio = it) }

    fun canal(id: String) = canales.firstOrNull { it.id == id } ?: soloRadio.firstOrNull { it.id == id }
    fun radio(id: String?) = radios.firstOrNull { it.id == id }

    companion object {
        private const val ARCHIVO = "canales.json"

        /** Desde la 2 hay ids, tipo "camara" y una lista única de radios. */
        private const val VERSION = 2

        const val USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

        /** Lo disponible sin red: la última copia bajada o, si la APK trae uno más nuevo, el incluido. */
        suspend fun local(ctx: Context): Catalogo = withContext(Dispatchers.IO) {
            val incluido = parse(ctx.assets.open(ARCHIVO).bufferedReader().use { it.readText() })
                .copy(origen = "incluido en la app")
            val copia = runCatching {
                parse(String(archivo(ctx).readFully())).copy(origen = "copia guardada")
            }.getOrNull()
            if (copia != null && copia.actualizado >= incluido.actualizado) copia else incluido
        }

        /** Baja el catálogo remoto y lo guarda. Falla (sin tocar la copia) si no hay red o no sirve. */
        suspend fun remoto(ctx: Context): Catalogo = withContext(Dispatchers.IO) {
            check(BuildConfig.CANALES_URL.isNotBlank()) { "Sin dirección de catálogo" }
            val texto = get(BuildConfig.CANALES_URL)
            val catalogo = parse(texto).copy(origen = "descargado")
            // Que no se pueda guardar no impide usarlo ahora.
            runCatching {
                val a = archivo(ctx)
                val salida = a.startWrite()
                try {
                    salida.write(texto.toByteArray())
                    a.finishWrite(salida)
                } catch (e: Exception) {
                    a.failWrite(salida)
                    throw e
                }
            }
            catalogo
        }

        private fun archivo(ctx: Context) = AtomicFile(File(ctx.filesDir, ARCHIVO))

        /**
         * Una entrada mal cargada se saltea en vez de dejar a la app sin catálogo;
         * si no queda ningún canal, falla.
         */
        fun parse(json: String): Catalogo {
            val raiz = JSONObject(json)
            check(raiz.optInt("version") >= VERSION) { "Catálogo con formato viejo" }
            val canales = raiz.getJSONArray("canales").leer(::canal).distinctBy { it.id }
            check(canales.isNotEmpty()) { "El catálogo no tiene canales" }
            return Catalogo(
                canales = canales,
                radios = raiz.optJSONArray("radios").leer(::radio).distinctBy { it.id },
                actualizado = raiz.optString("actualizado"),
            )
        }

        private fun canal(c: JSONObject): Canal {
            val nombre = c.getString("nombre")
            val fuentes = c.getJSONArray("fuentes").leer(::fuente)
            check(fuentes.isNotEmpty()) { "$nombre no tiene fuentes" }
            return Canal(
                id = c.texto("id") ?: slug(nombre),
                nombre = nombre,
                provincia = c.getString("provincia"),
                ciudad = c.optString("ciudad"),
                fuentes = fuentes,
                esCamara = c.optString("tipo") == "camara",
                descripcion = c.texto("descripcion"),
                imagen = c.texto("imagen"),
            )
        }

        private fun radio(r: JSONObject): Radio {
            val nombre = r.getString("nombre")
            return Radio(
                r.texto("id") ?: slug(nombre),
                nombre,
                r.getString("url"),
                r.optDouble("ganancia", Radio.GANANCIA_TIPICA.toDouble()).toFloat(),
            )
        }

        private fun fuente(f: JSONObject) = Fuente(
            tipo = f.getString("tipo"),
            url = f.texto("url"),
            pagina = f.texto("pagina"),
            patron = f.texto("patron"),
            canal = f.texto("canal"),
        )

        private fun JSONObject.texto(clave: String) = optString(clave).ifBlank { null }

        private fun <T> JSONArray?.leer(uno: (JSONObject) -> T): List<T> =
            if (this == null) emptyList()
            else (0 until length()).mapNotNull { i -> runCatching { uno(getJSONObject(i)) }.getOrNull() }

        /** Sin acentos ni mayúsculas, para buscar. */
        fun normalizar(s: String) =
            Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

        private fun slug(s: String) = normalizar(s).replace(Regex("[^a-z0-9]+"), "-").trim('-')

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

        fun get(url: String): String = String(bajar(url))

        fun bajar(url: String): ByteArray {
            val con = URL(url).openConnection() as HttpURLConnection
            con.connectTimeout = 8000
            con.readTimeout = 8000
            con.setRequestProperty("User-Agent", USER_AGENT)
            con.setRequestProperty("Accept-Language", "es-AR,es;q=0.9")
            try {
                if (con.responseCode !in 200..299) error("HTTP ${con.responseCode} en $url")
                return con.inputStream.use { it.readBytes() }
            } finally {
                con.disconnect()
            }
        }
    }
}
