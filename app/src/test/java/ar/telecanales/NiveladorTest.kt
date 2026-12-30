package ar.telecanales

import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NiveladorTest {
    private val hz = 44100

    /** Un tono de 1 kHz estéreo de x dBFS mide x LUFS. */
    private fun tono(db: Double, segundos: Int) = ShortArray(hz * segundos * 2) { i ->
        (sin(2 * PI * 1000 * (i / 2) / hz) * 10.0.pow(db / 20) * 32767).toInt().toShort()
    }

    private fun Nivelador.pasar(x: ShortArray, ajuste: Float = 0f): ShortArray {
        val salida = ShortBuffer.allocate(x.size)
        x.toList().chunked(4096).forEach { procesar(ShortBuffer.wrap(it.toShortArray()), salida, ajuste) }
        return salida.array()
    }

    /** Pico del último segundo, en dBFS. */
    private fun ShortArray.nivelFinal() = 20 * log10(takeLast(hz * 2).maxOf { abs(it.toInt()) } / 32767.0)

    @Test
    fun `radios fuertes y flojas terminan al mismo volumen`() {
        for (db in listOf(-6.0, -12.0, -23.0, -30.0, -37.0)) {
            assertEquals("entrada $db", -23.0, Nivelador(hz, 2, 0f).pasar(tono(db, 25)).nivelFinal(), 0.7)
        }
    }

    @Test
    fun `sigue los cambios dentro de la misma radio`() {
        val salida = Nivelador(hz, 2, 0f).pasar(tono(-23.0, 5) + tono(-10.0, 12))
        assertEquals(-23.0, salida.nivelFinal(), 0.7)
    }

    @Test
    fun `con la ganancia del catalogo arranca ya nivelada`() {
        assertEquals(-23.0, Nivelador(hz, 2, -14f).pasar(tono(-9.0, 1)).nivelFinal(), 0.7)
    }

    @Test
    fun `no sube los silencios ni satura`() {
        val n = Nivelador(hz, 2, 0f)
        n.pasar(tono(-23.0, 5))
        assertTrue(n.pasar(tono(-60.0, 20)).nivelFinal() < -58)
        val fuerte = Nivelador(hz, 2, 15f).pasar(tono(-1.0, 1), 15f)
        assertTrue(fuerte.maxOf { abs(it.toInt()) } <= 32767)
        assertTrue("no invierte la señal", fuerte.toList().zip(tono(-1.0, 1).toList()).all { (s, e) -> s * e >= 0 })
    }
}
