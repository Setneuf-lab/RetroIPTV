package com.ale.cineiptv.data

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Lectura y escritura rápidas de las copias guardadas (listas, buscador, categorías).
 * Los textos que se repiten (grupos, series…) se guardan una sola vez y se leen sin repetir trabajo.
 */
internal class BinWriter(out: OutputStream) : Closeable {
    private val o = DataOutputStream(BufferedOutputStream(out, 256 * 1024))
    private val pool = HashMap<String, Int>()

    fun int(v: Int) = o.writeInt(v)
    fun byte(v: Int) = o.writeByte(v)

    fun str(s: String?) {
        if (s == null) { o.writeInt(-1); return }
        val b = s.toByteArray(Charsets.UTF_8)
        o.writeInt(b.size)
        o.write(b)
    }

    /** Texto que se repite mucho: la primera vez entero, después solo su número. */
    fun pooled(s: String?) {
        if (s == null) { o.writeInt(-1); return }
        val known = pool[s]
        if (known != null) { o.writeInt(known); return }
        o.writeInt(pool.size)
        pool[s] = pool.size
        str(s)
    }

    override fun close() = o.close()
}

internal class BinReader(private val input: InputStream) : Closeable {
    private var buf = ByteArray(256 * 1024)
    private var pos = 0
    private var lim = 0
    private val pool = ArrayList<String>()

    /** Deja al menos [n] bytes seguidos en el búfer. */
    private fun need(n: Int) {
        if (lim - pos >= n) return
        if (n > buf.size) buf = ByteArray(n).also { buf.copyInto(it, 0, pos, lim) }
        else buf.copyInto(buf, 0, pos, lim)
        lim -= pos
        pos = 0
        while (lim < n) {
            val r = input.read(buf, lim, buf.size - lim)
            if (r < 0) throw EOFException()
            lim += r
        }
    }

    fun int(): Int {
        need(4)
        val b = buf
        val p = pos
        pos = p + 4
        return (b[p].toInt() and 0xFF shl 24) or (b[p + 1].toInt() and 0xFF shl 16) or
            (b[p + 2].toInt() and 0xFF shl 8) or (b[p + 3].toInt() and 0xFF)
    }

    fun byte(): Int { need(1); return buf[pos++].toInt() }

    fun str(): String? {
        val len = int()
        if (len < 0) return null
        if (len > MAX_TEXT) throw EOFException("dañado")
        need(len)
        val s = String(buf, pos, len, Charsets.UTF_8)
        pos += len
        return s
    }

    fun pooled(): String? {
        val i = int()
        if (i < 0) return null
        if (i < pool.size) return pool[i]
        val s = str() ?: throw EOFException("dañado")
        pool.add(s)
        return s
    }

    override fun close() = input.close()

    private companion object { const val MAX_TEXT = 4 * 1024 * 1024 }
}

/**
 * Copias guardadas de canales y series. Se escriben en un archivo aparte y se cambian de golpe:
 * si la tele se apaga a mitad, la copia anterior sigue valiendo.
 * [sig] identifica la cuenta: una copia de otra cuenta se ignora.
 */
internal object ListFiles {
    private const val CHANNELS = 0x52545634 // "RTV4"
    private const val SHOWS = 0x52545654    // "RTVT"

    class Saved(val channels: List<Channel>, val liveOnly: Boolean)

    private inline fun write(file: File, block: (BinWriter) -> Unit) {
        val tmp = File(file.path + ".tmp")
        try {
            file.parentFile?.mkdirs()
            BinWriter(FileOutputStream(tmp)).use(block)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (t: Throwable) {
            tmp.delete() // no es imprescindible: la próxima vez se volverá a hacer
        }
    }

    private inline fun <T> read(file: File, block: (BinReader) -> T?): T? = try {
        if (!file.exists()) null else BinReader(FileInputStream(file)).use { block(it) }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    fun writeChannels(file: File, list: List<Channel>, sig: Int = 0, liveOnly: Boolean = false) = write(file) { o ->
        o.int(CHANNELS); o.int(sig); o.byte(if (liveOnly) 1 else 0); o.int(list.size)
        for (c in list) {
            o.str(c.name); o.str(c.url); o.str(c.logo)
            o.pooled(c.group); o.pooled(c.userAgent); o.pooled(c.referrer); o.pooled(c.showName)
            o.byte(c.type.ordinal); o.int(c.number)
        }
    }

    fun readChannels(file: File, sig: Int = 0): Saved? = read(file) { i ->
        if (i.int() != CHANNELS || i.int() != sig) return@read null
        val liveOnly = i.byte() == 1
        val n = i.int()
        if (n < 0 || n > 5_000_000) return@read null
        val types = ContentType.values()
        val list = ArrayList<Channel>(n)
        repeat(n) {
            val name = i.str()!!
            val url = i.str()!!
            val logo = i.str()
            val group = i.pooled()!!
            val ua = i.pooled()
            val ref = i.pooled()
            val show = i.pooled()
            val type = types[i.byte().coerceIn(0, types.lastIndex)]
            list.add(Channel(name, url, group, logo, ua, ref, type, i.int(), show))
        }
        Saved(list, liveOnly)
    }

    fun writeShows(file: File, list: List<SeriesShow>, sig: Int) = write(file) { o ->
        o.int(SHOWS); o.int(sig); o.int(list.size)
        for (s in list) { o.str(s.name); o.pooled(s.group); o.str(s.logo); o.str(s.seriesId) }
    }

    fun readShows(file: File, sig: Int): List<SeriesShow>? = read(file) { i ->
        if (i.int() != SHOWS || i.int() != sig) return@read null
        val n = i.int()
        if (n < 0 || n > 2_000_000) return@read null
        val list = ArrayList<SeriesShow>(n)
        repeat(n) {
            val name = i.str()!!
            val group = i.pooled()!!
            val logo = i.str()
            list.add(SeriesShow(name, group, logo, emptyList(), i.str()))
        }
        list
    }
}
