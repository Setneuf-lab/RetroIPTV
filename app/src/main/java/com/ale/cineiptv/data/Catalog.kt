package com.ale.cineiptv.data

import com.ale.cineiptv.util.ChannelName
import com.ale.cineiptv.util.LangFilter
import com.ale.cineiptv.util.LangMatcher
import com.ale.cineiptv.util.Search
import com.ale.cineiptv.util.SearchQuery
import java.util.BitSet
import java.util.concurrent.ConcurrentHashMap
import java.util.stream.IntStream

/**
 * Lo que cuesta calcular de una lista grande (títulos para buscar y ordenar, idiomas, grupos),
 * hecho una sola vez. Antes se repetía al abrir cada sección y con cada letra del buscador.
 */
class Catalog<T>(
    val list: List<T>,
    private val nameOf: (T) -> String,
    private val groupOf: (T) -> String,
) {
    /** Títulos sin acentos ni signos, en el mismo orden que [list]. */
    val titles: Array<String> by lazy {
        val out = arrayOfNulls<String>(list.size)
        parallel(list.size) { out[it] = Search.normalize(nameOf(list[it])) }
        @Suppress("UNCHECKED_CAST")
        out as Array<String>
    }

    /** Idiomas presentes, con su número de grupos (mayor primero). */
    val languages: List<Pair<String, Int>> by lazy {
        val counts = HashMap<String, Int>()
        // "Varios idiomas" no es una opción del selector: se ve con cualquier idioma
        fun count(code: String) { if (code != LangFilter.MULTI) counts[code] = (counts[code] ?: 0) + 1 }
        // Grupo → códigos ya contados; null = el propio grupo indica el idioma
        val seen = HashMap<String, HashSet<String>?>()
        for (item in list) {
            val group = groupOf(item)
            if (!seen.containsKey(group)) {
                val code = LangFilter.detect(group)
                if (code != null) count(code)
                seen[group] = if (code != null) null else HashSet()
            }
            val codes = seen[group] ?: continue
            val code = LangFilter.detect(nameOf(item)) ?: continue
            if (codes.add(code)) count(code)
        }
        counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    private var allowedLang: String? = null
    private var allowedSet: BitSet? = null

    /** Posiciones que se ven con el idioma [lang]; null = todas. */
    @Synchronized
    fun allowed(lang: String): BitSet? {
        if (lang.isEmpty()) return null
        if (allowedLang != lang) {
            val m = LangMatcher(lang)
            val set = BitSet(list.size)
            list.forEachIndexed { i, it -> if (m.ok(groupOf(it), nameOf(it))) set.set(i) }
            allowedSet = set
            allowedLang = lang
        }
        return allowedSet
    }

    /** Grupos con algo que ver en ese idioma, en el orden de la lista. */
    fun groups(lang: String): List<String> {
        val ok = allowed(lang)
        val set = LinkedHashSet<String>()
        list.forEachIndexed { i, it -> if (ok == null || ok.get(i)) set.add(groupOf(it)) }
        return set.toList()
    }

    /**
     * Elementos que cumplen [keep], el idioma y la búsqueda, ya ordenados. Con búsqueda, lo que más
     * se parece va primero; a igual parecido, el orden elegido.
     * [sort]: "number" = el de la lista, "name" = A-Z, "group" = por grupos según [groupOrder].
     */
    fun select(
        lang: String,
        query: SearchQuery?,
        sort: String,
        groupOrder: Map<String, Int>,
        searchGroups: Boolean = true,
        keep: (T) -> Boolean,
    ): List<T> {
        val ok = allowed(lang)
        val scores = if (query == null) null else IntArray(list.size).also { out ->
            val t = titles
            parallel(list.size) { i ->
                if (ok == null || ok.get(i)) out[i] = query.scoreNormalized(t[i], if (searchGroups) groupOf(list[i]) else null)
            }
        }
        val idx = ArrayList<Int>()
        for (i in list.indices) {
            if (scores != null && scores[i] == 0) continue
            if (ok != null && !ok.get(i)) continue
            if (keep(list[i])) idx.add(i)
        }
        when (sort) {
            "name" -> { val t = titles; idx.sortWith { a, b -> t[a].compareTo(t[b]) } }
            "group" -> idx.sortBy { groupOrder[groupOf(list[it])] ?: Int.MAX_VALUE }
        }
        if (scores != null) idx.sortByDescending { scores[it] } // conserva el orden anterior a igual parecido
        return idx.map { list[it] }
    }

    companion object {
        /** Reparte el trabajo entre los núcleos (solo compensa con listas grandes). */
        private inline fun parallel(n: Int, crossinline work: (Int) -> Unit) {
            if (n < 2_000) { for (i in 0 until n) work(i) } else IntStream.range(0, n).parallel().forEach { work(it) }
        }

        fun channels(list: List<Channel>) = Catalog(list, { it.name }, { it.group })
        fun shows(list: List<SeriesShow>) = Catalog(list, { it.name }, { it.group })
    }
}

/** Catálogos de las listas grandes que están en memoria. Se rehacen solos si la lista cambia. */
object Catalogs {
    private val channels = HashMap<String, Catalog<Channel>>()
    private val shows = HashMap<String, Catalog<SeriesShow>>()

    fun ofChannels(slot: String, list: List<Channel>): Catalog<Channel> = synchronized(channels) {
        channels[slot]?.takeIf { it.list === list } ?: Catalog.channels(list).also { channels[slot] = it }
    }

    fun ofShows(slot: String, list: List<SeriesShow>): Catalog<SeriesShow> = synchronized(shows) {
        shows[slot]?.takeIf { it.list === list } ?: Catalog.shows(list).also { shows[slot] = it }
    }

    /** Nombre de un canal separado en nombre y calidad, y la clave con la que se juntan las calidades. */
    class Parts(val name: String, val quality: String, val base: String)

    private val parts = ConcurrentHashMap<Channel, Parts>()
    private val SPACES = Regex("\\s+")

    fun partsOf(c: Channel): Parts = parts.getOrPut(c) {
        val (n, q) = ChannelName.split(c.name)
        Parts(n, q.orEmpty(), n.uppercase().replace(SPACES, " ").trim())
    }

    /** Se ha cambiado de lista: se suelta la memoria de la anterior. */
    fun clear() {
        synchronized(channels) { channels.clear() }
        synchronized(shows) { shows.clear() }
        parts.clear()
    }
}
