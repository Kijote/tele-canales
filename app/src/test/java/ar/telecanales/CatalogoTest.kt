package ar.telecanales

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogoTest {
    private val bueno = """{"id":"a","nombre":"A","provincia":"X","fuentes":[{"tipo":"hls","url":"http://a"}]}"""

    @Test
    fun `el catalogo publicado esta completo y sin ids repetidos`() {
        val texto = File("../catalogo/canales.json").readText()
        val c = Catalogo.parse(texto)
        val json = org.json.JSONObject(texto)
        assertEquals(json.getJSONArray("canales").length(), c.canales.size)
        assertEquals(json.getJSONArray("radios").length(), c.radios.size)
        assertTrue(c.canales.any { it.esCamara })
        assertTrue(c.actualizado.isNotBlank())
    }

    @Test
    fun `saltea entradas rotas y conserva el resto`() {
        val c = Catalogo.parse(
            """{"version":2,"canales":[{"nombre":"sin fuentes","provincia":"X"},$bueno,7],"radios":[{"nombre":"sin url"}]}"""
        )
        assertEquals(listOf("a"), c.canales.map { it.id })
        assertTrue(c.radios.isEmpty())
    }

    @Test
    fun `lee la ganancia de la radio y si falta usa la tipica`() {
        val c = Catalogo.parse(
            """{"version":2,"canales":[$bueno],"radios":[{"nombre":"R","url":"u","ganancia":-5},{"nombre":"S","url":"u"}]}"""
        )
        assertEquals(listOf(-5f, Radio.GANANCIA_TIPICA), c.radios.map { it.ganancia })
    }

    @Test
    fun `sin id lo deriva del nombre`() {
        val c = Catalogo.parse("""{"version":2,"canales":[${bueno.replace("\"id\":\"a\",", "").replace("\"A\"", "\"Estación Ñandú 9\"")}]}""")
        assertEquals("estacion-nandu-9", c.canales.single().id)
    }

    @Test
    fun `rechaza un catalogo vacio o que no es json`() {
        assertThrows(Exception::class.java) { Catalogo.parse("""{"version":2,"canales":[]}""") }
        assertThrows(Exception::class.java) { Catalogo.parse("<html>404</html>") }
        assertThrows(Exception::class.java) { Catalogo.parse("""{"version":1,"canales":[$bueno]}""") }
    }
}
