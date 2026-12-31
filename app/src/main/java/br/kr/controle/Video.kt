package br.kr.controle

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import org.json.JSONObject
import java.io.DataInputStream
import java.io.IOException
import java.net.Socket

/** Tela do computador em H.264, decodificada pelo chip do celular direto na superfície. Quem escolhe a resolução é a Ponte, pela folga da rede. */
class Video(private val maq: Maquina, private val alvo: Surface, private val teto: Int, private val avisa: (Boolean, String) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var vivo = true
    @Volatile private var soquete: Socket? = null
    @Volatile private var pedido = teto
    /** Último formato e quadros por segundo, para mostrar no painel. */
    @Volatile var resumo = ""; private set
    private fun diz(ok: Boolean, s: String = "") = ui.post { if (vivo) avisa(ok, s) }

    fun liga() = Thread({
        var falhas = 0
        while (vivo) {
            val comeco = System.nanoTime()
            try { toca() } catch (e: Exception) {
                if (!vivo) break
                if (System.nanoTime() - comeco > 10_000_000_000) falhas = 0
                if (++falhas >= 3 || e is Recusa) { diz(false, e.message ?: "Sem vídeo"); break }
            }
            try { Thread.sleep(300L * falhas) } catch (_: InterruptedException) {}
        }
    }, "video").start()
    fun para() { vivo = false; try { soquete?.close() } catch (_: Exception) {} }
    /** Ampliado, o texto precisa de mais pontos: sobe o limite sem reabrir. */
    fun limite(n: Int) { if (n == pedido) return; pedido = n; Thread { try { soquete?.getOutputStream()?.write("t $n\n".toByteArray()) } catch (_: Exception) {} }.start() }

    private fun toca() {
        val s = maq.ponte.fluxo("/video", JSONObject().put("teto", pedido)); soquete = s
        if (!vivo) { s.close(); return }
        s.soTimeout = 12000; val e = DataInputStream(s.getInputStream().buffered(1 shl 16)); var c: Decodifica? = null
        try {
            while (vivo) {
                val tipo = e.readUnsignedByte(); val n = e.readInt(); if (n < 0 || n > 8 shl 20) throw IOException("Vídeo estranho")
                val b = ByteArray(n); e.readFully(b)
                when (tipo) { 0 -> { c?.fecha(); val j = JSONObject(b.decodeToString()); c = Decodifica(j.getInt("alto"), j.getInt("fps")) }; 1 -> c?.poe(b) }
            }
        } finally { c?.fecha(); try { s.close() } catch (_: Exception) {} }
    }

    private inner class Decodifica(alto: Int, private val fps: Int) {
        private val m = MediaCodec.createDecoderByType("video/avc"); @Volatile private var anda = true; private var visto = false; private val alto = alto
        init {
            val f = MediaFormat.createVideoFormat("video/avc", alto * 16 / 9 and 1.inv(), alto).apply { setInteger(MediaFormat.KEY_PRIORITY, 0); setInteger(MediaFormat.KEY_OPERATING_RATE, 120); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 shl 20)
                if (Build.VERSION.SDK_INT >= 30 && m.codecInfo.getCapabilitiesForType("video/avc").isFeatureSupported("low-latency")) setInteger(MediaFormat.KEY_LOW_LATENCY, 1) }
            try { m.configure(f, alvo, null, 0); m.start() } catch (e: Exception) { m.release(); throw IOException("O celular não abriu o vídeo", e) }
        }
        private val saida = Thread({
            val i = MediaCodec.BufferInfo(); var q = 0; var t = System.nanoTime()
            try { while (anda) {
                var k = m.dequeueOutputBuffer(i, 100_000); if (k < 0) continue
                // Chegaram vários juntos: mostra só o mais novo.
                while (true) { val x = m.dequeueOutputBuffer(i, 0); if (x == MediaCodec.INFO_TRY_AGAIN_LATER) break; if (x >= 0) { m.releaseOutputBuffer(k, false); k = x } }
                m.releaseOutputBuffer(k, true); q++
                if (!visto) { visto = true; diz(true) }
                val a = System.nanoTime(); if (a - t > 1_000_000_000) { resumo = "${alto}p, ${(q * 1e9 / (a - t)).toInt()} quadros/s"; q = 0; t = a }
            } } catch (_: IllegalStateException) {}
        }, "video-saida").apply { start() }
        fun poe(b: ByteArray) {
            try { var k = -1; var v = 0; while (anda && k < 0) { k = m.dequeueInputBuffer(50_000); if (k < 0 && ++v > 40) throw IOException("O vídeo do celular travou") }
                if (k >= 0) { m.getInputBuffer(k)!!.put(b); m.queueInputBuffer(k, 0, b.size, System.nanoTime() / 1000, 0) } }
            catch (e: IllegalStateException) { throw IOException("O vídeo do celular parou", e) }
        }
        fun fecha() { anda = false; try { saida.join(500) } catch (_: InterruptedException) {}; try { m.stop() } catch (_: Exception) {}; m.release() }
    }
}
/** A Ponte respondeu e disse não: não adianta insistir. */
class Recusa(s: String) : IOException(s)
