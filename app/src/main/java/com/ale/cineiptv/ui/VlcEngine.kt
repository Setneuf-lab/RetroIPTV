package com.ale.cineiptv.ui

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Segundo motor de reproducción: VLC (libVLC), el mismo que llevan IPTV Smarters o IBO.
 * Es más tolerante con emisiones defectuosas, formatos antiguos o cortes del servidor.
 * La app lo usa sola cuando el motor principal no puede con un canal.
 */
class VlcEngine(context: Context, private val layout: VLCVideoLayout) {

    interface Listener {
        fun onVlcPlaying()
        fun onVlcBuffering(percent: Float)
        fun onVlcError()
        fun onVlcEnded()
    }

    private val libVlc = LibVLC(
        context.applicationContext,
        arrayListOf(
            "--http-reconnect",            // si el servidor corta, vuelve a conectar
            "--no-stats",
            "--audio-time-stretch",        // sin chasquidos al recuperar tras un corte
            "--avcodec-skiploopfilter=1",  // menos carga en aparatos modestos (Fire Stick)
        )
    )
    private val player = MediaPlayer(libVlc)
    private var attached = false
    private var pendingSeek = -1L
    private var seekedAt = 0L
    var listener: Listener? = null

    init {
        player.setEventListener { e ->
            when (e.type) {
                MediaPlayer.Event.Playing -> listener?.onVlcPlaying()
                MediaPlayer.Event.Buffering -> listener?.onVlcBuffering(e.buffering)
                // Ya ha llegado al punto pedido: vuelve a valer su reloj
                MediaPlayer.Event.TimeChanged ->
                    if (pendingSeek >= 0 && kotlin.math.abs(e.timeChanged - pendingSeek) < 8_000) pendingSeek = -1L
                MediaPlayer.Event.EncounteredError -> listener?.onVlcError()
                MediaPlayer.Event.EndReached -> listener?.onVlcEnded()
                else -> Unit
            }
        }
    }

    /**
     * Reproduce [url]. En directo se guarda un colchón mayor (como el motor principal),
     * en películas se empieza en [startMs].
     */
    fun play(url: String, userAgent: String, referrer: String?, isLive: Boolean, startMs: Long, audioLang: String = "") {
        if (!attached) {
            player.attachViews(layout, null, false, false)
            attached = true
        }
        pendingSeek = -1L
        val media = Media(libVlc, Uri.parse(url))
        media.setHWDecoderEnabled(true, false)
        media.addOption(":network-caching=" + if (isLive) LIVE_CACHE_MS else VOD_CACHE_MS)
        media.addOption(":http-user-agent=$userAgent")
        referrer?.let { media.addOption(":http-referrer=$it") }
        if (audioLang.isNotEmpty()) media.addOption(":audio-language=$audioLang")
        if (!isLive && startMs > 0) media.addOption(":start-time=" + startMs / 1000.0)
        player.media = media
        media.release()
        player.play()
    }

    val isPlaying: Boolean get() = player.isPlaying
    /** Tras un salto, VLC tarda en decir la posición nueva: mientras tanto vale la pedida. */
    val positionMs: Long get() =
        if (pendingSeek >= 0 && SystemClock.elapsedRealtime() - seekedAt < PENDING_SEEK_MS) pendingSeek
        else player.time.coerceAtLeast(0)
    val isSeekable: Boolean get() = player.isSeekable
    val durationMs: Long get() = player.length.coerceAtLeast(0)

    /** Pistas de audio (id, nombre). Se excluye "Desactivar" (id -1). */
    fun audioTracks(): List<Pair<Int, String>> =
        player.audioTracks?.filter { it.id >= 0 }?.map { it.id to it.name.orEmpty() }.orEmpty()

    val audioTrack: Int get() = player.audioTrack
    fun setAudioTrack(id: Int) { player.setAudioTrack(id) }
    fun setMuted(muted: Boolean) { player.setVolume(if (muted) 0 else 100) }

    /** [fast]: a la imagen completa más cercana, sin buscar el punto exacto. */
    fun seekTo(ms: Long, fast: Boolean = false) {
        pendingSeek = ms.coerceAtLeast(0)
        seekedAt = SystemClock.elapsedRealtime()
        player.setTime(pendingSeek, fast)
    }
    fun togglePause() { if (player.isPlaying) player.pause() else player.play() }
    fun stop() { player.stop() }

    /**
     * Libera VLC. Las vistas se sueltan aquí (hilo principal), pero parar y liberar se hace en segundo
     * plano: con la red mal, stop() puede tardar decenas de segundos esperando al servidor y la app
     * se quedaba congelada ("no responde") al salir del canal.
     */
    fun release() {
        listener = null
        player.setEventListener(null)
        if (attached) player.detachViews()
        attached = false
        Thread({
            runCatching { player.stop() }
            runCatching { player.release() }
            runCatching { libVlc.release() }
        }, "vlc-release").start()
    }

    private companion object {
        const val LIVE_CACHE_MS = 4000
        const val VOD_CACHE_MS = 1500
        const val PENDING_SEEK_MS = 4_000L
    }
}
