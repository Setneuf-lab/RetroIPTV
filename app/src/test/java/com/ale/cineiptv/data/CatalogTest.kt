package com.ale.cineiptv.data

import com.ale.cineiptv.util.SearchQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CatalogTest {

    private fun ch(name: String, group: String, type: ContentType = ContentType.MOVIE, show: String? = null) =
        Channel(name, "http://x/$name", group, "http://logo/$name", "UA", null, type, 7, show)

    private val list = listOf(
        ch("Zulú", "ES | Acción"), ch("Águila roja", "ES | Drama"), ch("Dune 2", "EN | Action"),
        ch("[ES] Dune", "Varios"), ch("Los hijos de Dune", "ES | Drama"),
    )
    private fun names(l: List<Channel>) = l.map { it.name }

    @Test fun ordenYFiltro() {
        val c = Catalog.channels(list)
        assertEquals(names(list), names(c.select("", null, "number", emptyMap()) { true }))
        assertEquals("Águila roja", c.select("", null, "name", emptyMap()) { true }.first().name)
        assertEquals("Zulú", c.select("", null, "name", emptyMap()) { true }.last().name)
        assertEquals(listOf("Zulú", "Águila roja", "[ES] Dune", "Los hijos de Dune"), names(c.select("ES", null, "number", emptyMap()) { true }))
        assertEquals(listOf("Águila roja", "Los hijos de Dune"), names(c.select("", null, "number", emptyMap()) { it.group == "ES | Drama" }))
        assertEquals(listOf("ES | Acción", "ES | Drama", "Varios"), c.groups("ES"))
        assertEquals("ES", c.languages.first().first)
    }

    @Test fun busqueda() {
        val c = Catalog.channels(list)
        assertEquals(listOf("Dune 2", "[ES] Dune", "Los hijos de Dune"), names(c.select("", SearchQuery.of("dune"), "number", emptyMap()) { true }))
        // El grupo cuenta solo si se pide
        assertEquals(2, c.select("", SearchQuery.of("drama"), "number", emptyMap()) { true }.size)
        assertEquals(0, c.select("", SearchQuery.of("drama"), "number", emptyMap(), searchGroups = false) { true }.size)
    }

    @Test fun copiaGuardada() {
        val f = File.createTempFile("lista", ".bin")
        // Más grande que el búfer de lectura, con textos largos y repetidos
        val big = List(20_000) { i -> ch("Título ñ $i" + "x".repeat(i % 40), "Grupo ${i % 90}", ContentType.SERIES, "Serie ${i / 20}") } +
            ch("y".repeat(700_000), "Grupo 1")
        ListFiles.writeChannels(f, big, sig = 5, liveOnly = true)
        val back = ListFiles.readChannels(f, sig = 5)!!
        assertEquals(true, back.liveOnly)
        assertEquals(big.size, back.channels.size)
        big.zip(back.channels).forEach { (a, b) ->
            assertEquals(listOf(a.name, a.url, a.group, a.logo, a.userAgent, a.referrer, a.type, a.number, a.showName),
                listOf(b.name, b.url, b.group, b.logo, b.userAgent, b.referrer, b.type, b.number, b.showName))
        }
        assertNull("de otra cuenta", ListFiles.readChannels(f, sig = 6))
        f.writeBytes(f.readBytes().copyOf(50_000))
        assertNull("a medias", ListFiles.readChannels(f, sig = 5))
        val shows = listOf(SeriesShow("A", "G", null, emptyList(), "12"), SeriesShow("B", "G", "http://l", emptyList(), null))
        ListFiles.writeShows(f, shows, 1)
        assertEquals(shows.map { listOf(it.name, it.group, it.logo, it.seriesId) },
            ListFiles.readShows(f, 1)!!.map { listOf(it.name, it.group, it.logo, it.seriesId) })
        f.delete()
    }
}
