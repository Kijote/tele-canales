package ar.telecanales

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Logos y miniaturas del catálogo, achicados y guardados en memoria mientras la app está abierta. */
object Imagenes {
    private const val LADO = 200
    private val memoria = LruCache<String, ImageBitmap>(80)

    fun enMemoria(url: String): ImageBitmap? = memoria.get(url)

    suspend fun cargar(url: String): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val datos = Catalogo.bajar(url)
            val medida = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(datos, 0, datos.size, medida)
            val opciones = BitmapFactory.Options().apply {
                inSampleSize = maxOf(1, minOf(medida.outWidth, medida.outHeight) / LADO)
            }
            BitmapFactory.decodeByteArray(datos, 0, datos.size, opciones)?.asImageBitmap()
        }.getOrNull()?.also { memoria.put(url, it) }
    }
}
