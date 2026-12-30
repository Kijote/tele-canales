package ar.telecanales

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan
import kotlin.math.tanh

/**
 * Lleva el audio a un volumen parejo mientras suena. Una ganancia fija no alcanza: la misma radio
 * cambia hasta 13 dB entre lo hablado y la música.
 *
 * Mide la sonoridad como la norma BS.1770 (LUFS), promediada en unos segundos, y corrige de a poco para
 * que no se note. No sube los silencios, y lo que se pasa del máximo se redondea en vez de saturar.
 */
class Nivelador(private val frecuencia: Int, private val canales: Int, gananciaInicial: Float) {
    private val filtros = Array(canales) { listOf(realce(frecuencia), pasaAltos(frecuencia)) }
    private val porBloque = frecuencia / 20
    private var enBloque = 0
    private var energiaBloque = 0.0

    /** Arranca suponiendo la sonoridad que indica el catálogo. */
    private var energia = aEnergia(OBJETIVO - gananciaInicial)
    private var ganancia = gananciaInicial.coerceIn(MINIMA, MAXIMA)

    fun procesar(entrada: ShortBuffer, salida: ShortBuffer, ajusteDb: Float) {
        var factor = factor(ajusteDb)
        while (entrada.remaining() >= canales) {
            for (c in 0 until canales) {
                val x = entrada.get() / 32768.0
                val k = filtros[c][1].pasar(filtros[c][0].pasar(x))
                energiaBloque += k * k
                salida.put((limitar(x * factor) * 32767).toInt().toShort())
            }
            if (++enBloque == porBloque) {
                terminarBloque()
                factor = factor(ajusteDb)
            }
        }
    }

    private fun factor(ajusteDb: Float) = 10.0.pow((ganancia + ajusteDb) / 20.0)

    private fun terminarBloque() {
        val e = energiaBloque / porBloque
        energiaBloque = 0.0
        enBloque = 0
        val db = aLufs(e)
        // Pausas y silencios no cuentan: si no, entre frase y frase subiría el ruido de fondo.
        if (db < SILENCIO || db < aLufs(energia) - 25) return
        val segundos = porBloque.toDouble() / frecuencia
        energia += (e - energia) * (1 - exp(-segundos / PROMEDIO_S))
        val deseada = (OBJETIVO - aLufs(energia)).toFloat().coerceIn(MINIMA, MAXIMA)
        val paso = segundos.toFloat()
        ganancia += (deseada - ganancia).coerceIn(-BAJA_POR_S * paso, SUBE_POR_S * paso)
    }

    private fun limitar(x: Double): Double {
        val a = abs(x)
        if (a <= CODO) return x
        val y = CODO + (1 - CODO) * tanh((a - CODO) / (1 - CODO))
        return if (x < 0) -y else y
    }

    private class Filtro(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun pasar(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }
    }

    companion object {
        /** Lo que suena un canal de TV típico, y la norma europea de emisión. */
        const val OBJETIVO = -23f
        private const val MINIMA = -24f
        private const val MAXIMA = 15f
        private const val SILENCIO = -55.0
        private const val PROMEDIO_S = 3.0
        private const val BAJA_POR_S = 5f
        private const val SUBE_POR_S = 2f
        private const val CODO = 0.8

        private fun aLufs(e: Double) = -0.691 + 10 * log10(e + 1e-12)
        private fun aEnergia(lufs: Float) = 10.0.pow((lufs + 0.691) / 10)

        // Los dos filtros de la ponderación K, calculados para cualquier frecuencia de muestreo.
        private fun realce(hz: Int): Filtro {
            val k = tan(PI * 1681.974450955533 / hz)
            val q = 0.7071752369554196
            val vh = 10.0.pow(3.999843853973347 / 20)
            val vb = vh.pow(0.4996667741545416)
            val a0 = 1 + k / q + k * k
            return Filtro(
                (vh + vb * k / q + k * k) / a0, 2 * (k * k - vh) / a0, (vh - vb * k / q + k * k) / a0,
                2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0,
            )
        }

        private fun pasaAltos(hz: Int): Filtro {
            val k = tan(PI * 38.13547087602444 / hz)
            val q = 0.5003270373238773
            val a0 = 1 + k / q + k * k
            return Filtro(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }
    }
}

/** Conecta el [Nivelador] con ExoPlayer. */
@OptIn(UnstableApi::class)
class ProcesadorNivel : BaseAudioProcessor() {
    /** Ajuste de la persona, en dB sobre el volumen parejo. */
    @Volatile
    var ajusteDb = 0f

    /** Ganancia con la que arranca la próxima radio. */
    @Volatile
    var gananciaInicial = 0f
    private var nivelador: Nivelador? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        nivelador = Nivelador(inputAudioFormat.sampleRate, inputAudioFormat.channelCount, gananciaInicial)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val n = nivelador ?: return
        val bytes = inputBuffer.remaining()
        val salida = replaceOutputBuffer(bytes)
        n.procesar(
            inputBuffer.order(ByteOrder.nativeOrder()).asShortBuffer(),
            salida.asShortBuffer(),
            ajusteDb,
        )
        inputBuffer.position(inputBuffer.limit())
        salida.position(bytes)
        salida.flip()
    }

    override fun onReset() {
        nivelador = null
    }
}
