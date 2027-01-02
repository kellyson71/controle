package br.kr.controle

import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.exp

/** Fala com ponte.py, que roda no computador: rolagem fina, janelas, sessões e terminais. Só pelo Tailscale. */
class Ponte(private val m: Maquina) {
    private val ui = Handler(Looper.getMainLooper())
    private val fila = Executors.newFixedThreadPool(2) { Thread(it, "ponte").apply { isDaemon = true } }
    private fun abre(espera: Int) = Socket().apply { try { connect(InetSocketAddress(m.ip.substringBefore(':'), 8788), espera); tcpNoDelay = true; soTimeout = 15000 } catch (e: Exception) { close(); throw e } }
    private fun manda(s: Socket, rota: String, corpo: ByteArray, chave: String) {
        s.getOutputStream().write("POST $rota HTTP/1.1\r\nHost: ponte\r\nX-Controle: 1\r\nX-Chave: $chave\r\nContent-Type: application/json\r\nConnection: close\r\nContent-Length: ${corpo.size}\r\n\r\n".toByteArray() + corpo)
    }
    private fun cabeca(e: java.io.InputStream): Pair<Int, Long> {
        fun linha(): String { val b = StringBuilder(); while (true) { val c = e.read(); if (c < 0) throw IOException("Conexão caiu"); if (c == 10) return b.toString().trim(); b.append(c.toChar()) } }
        val cod = linha().split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("Resposta estranha"); var n = 0L
        while (true) { val l = linha(); if (l.isEmpty()) break; if (l.startsWith("content-length:", true)) n = l.substringAfter(':').trim().toLong() }
        return cod to n
    }
    private fun le(s: Socket): Pair<Int, JSONObject> { val e = s.getInputStream(); val (c, n) = cabeca(e); return c to corpo(e, n) }
    private fun corpo(e: java.io.InputStream, n: Long): JSONObject {
        val b = ByteArray(n.coerceIn(0, 4L shl 20).toInt()); var i = 0
        while (i < b.size) { val k = e.read(b, i, b.size - i); if (k < 0) throw IOException("Conexão caiu"); i += k }
        return JSONObject(b.decodeToString())
    }
    @Synchronized private fun chave(velha: String?): String {
        m.chave?.let { if (it != velha) return it }
        return abre(2500).use { manda(it, "/parear", "{}".toByteArray(), ""); val (c, r) = le(it); if (c != 200) throw IOException(r.optString("erro")); r.getString("chave").also { k -> m.chave = k } }
    }
    /** Devolve a resposta e a conexão ainda aberta. */
    private fun fala(rota: String, corpo: JSONObject): Pair<Socket, JSONObject> {
        var k = chave(null)
        repeat(2) { vez ->
            val s = abre(2500)
            try { manda(s, rota, corpo.toString().toByteArray(), k); val (c, r) = le(s); if (c == 200) return s to r; s.close(); if (c == 401 && vez == 0) k = chave(k) else throw Recusa(r.optString("erro", "Falhou")) }
            catch (e: Exception) { s.close(); throw e }
        }
        throw IOException("Falhou")
    }
    fun pede(rota: String, vararg dados: Pair<String, Any>, falhou: (String) -> Unit = {}, deu: (JSONObject) -> Unit = {}) = fila.execute {
        try { val (s, r) = fala(rota, JSONObject().apply { dados.forEach { put(it.first, it.second) } }); s.close(); ui.post { deu(r) } }
        catch (e: Exception) { val t = if (e is java.net.ConnectException || e is java.net.SocketTimeoutException) "A ponte do ${m.nome} não respondeu" else e.message ?: "Falhou"; ui.post { falhou(t) } }
    }

    /** Espera a resposta aqui mesmo. Chamar fora da tela principal. */
    fun ja(rota: String, vararg dados: Pair<String, Any>): JSONObject { val (s, r) = fala(rota, JSONObject().apply { dados.forEach { put(it.first, it.second) } }); s.close(); return r }
    fun fluxo(rota: String, corpo: JSONObject) = fala(rota, corpo).first
    /** Manda um arquivo sem carregá-lo na memória. Chamar fora da tela principal. */
    fun arquivo(nome: String, tipo: String, tamanho: Long, dados: java.io.InputStream, andou: (Int) -> Unit): JSONObject {
        val k = chave(null)
        abre(4000).use { s ->
            s.soTimeout = 60000; val o = s.getOutputStream()
            o.write("POST /arquivo HTTP/1.1\r\nHost: ponte\r\nX-Controle: 1\r\nX-Chave: $k\r\nX-Nome: ${android.net.Uri.encode(nome)}\r\nX-Tipo: ${tipo.filter { it > ' ' && it < '\u007f' }}\r\nConnection: close\r\nContent-Length: $tamanho\r\n\r\n".toByteArray())
            val b = ByteArray(1 shl 16); var foi = 0L; var antes = -1
            while (foi < tamanho) { val n = dados.read(b, 0, minOf(b.size.toLong(), tamanho - foi).toInt()); if (n < 0) throw IOException("O arquivo acabou antes da hora"); o.write(b, 0, n); foi += n; val p = (foi * 100 / tamanho).toInt(); if (p != antes) { antes = p; andou(p) } }
            val (c, r) = le(s); if (c != 200) throw IOException(r.optString("erro", "Falhou")); return r
        }
    }
    /** Traz um arquivo do computador. Chamar fora da tela principal. */
    fun baixa(f: String, saida: java.io.OutputStream, andou: (Int) -> Unit) = abre(4000).use { s ->
        s.soTimeout = 60000; manda(s, "/baixa", JSONObject().put("f", f).toString().toByteArray(), chave(null)); val e = s.getInputStream(); val (c, n) = cabeca(e); if (c != 200) throw IOException(corpo(e, n).optString("erro", "Falhou"))
        val b = ByteArray(1 shl 16); var foi = 0L; var antes = -1
        while (foi < n) { val k = e.read(b, 0, minOf(b.size.toLong(), n - foi).toInt()); if (k < 0) throw IOException("Conexão caiu"); saida.write(b, 0, k); foi += k; val p = (foi * 100 / n).toInt(); if (p != antes) { antes = p; andou(p) } }
    }
    // ---- fio da rolagem
    private val passos = LinkedBlockingQueue<String>(); @Volatile private var vez = 0
    /** Falso: sem fio, a rolagem volta a ser por cliques de rodinha. */
    @Volatile var rola = false; private set
    fun liga() {
        val minha = ++vez
        Thread({
            while (minha == vez) {
                try {
                    val (s, r) = fala("/fio", JSONObject())
                    s.use { if (r.optBoolean("rola")) { passos.clear(); rola = true; val o = it.getOutputStream()
                        while (minha == vez) o.write((passos.poll(20, TimeUnit.SECONDS) ?: "v").plus("\n").toByteArray()) } }
                } catch (_: Exception) {}
                if (minha == vez) { rola = false; try { Thread.sleep(4000) } catch (_: InterruptedException) {} }
            }
        }, "fio").start()
    }
    fun desliga() { vez++; rola = false; passos.offer("p") }
    fun anda(x: Float, y: Float) { passos.offer(String.format(java.util.Locale.US, "r %.2f %.2f", x, y)) }
    fun para() { passos.offer("p") }
}

/** Junta o movimento de cada quadro num envio só e segue no embalo depois que o dedo sai. */
class Rolo(private val ponte: () -> Ponte, private val aj: Ajustes, private val degrau: (Boolean, Boolean) -> Unit) : Choreographer.FrameCallback {
    private var x = 0f; private var y = 0f; private var vx = 0f; private var vy = 0f; private var vivo = false; private var embalo = false; private var antes = 0L
    private var gx = 0f; private var gy = 0f
    private fun acorda() { if (!vivo) { vivo = true; antes = 0; Choreographer.getInstance().postFrameCallback(this) } }
    /** Em dp do dedo; positivo desce a página. */
    fun anda(dx: Float, dy: Float) { embalo = false; x += dx; y += dy; acorda() }
    fun segura() { embalo = false; vx = 0f; vy = 0f }
    fun solta(dx: Float, dy: Float) {
        vx = dx.coerceIn(-3500f, 3500f); vy = dy.coerceIn(-3500f, 3500f)
        // Quase reto vira reto, como num touchpad.
        if (abs(vx) < abs(vy) * .5f) vx = 0f; if (abs(vy) < abs(vx) * .5f) vy = 0f
        embalo = maxOf(abs(vx), abs(vy)) > 90; if (embalo) acorda() else ponte().para()
    }
    override fun doFrame(t: Long) {
        val dt = if (antes == 0L) .016f else ((t - antes) / 1e9f).coerceAtMost(.05f); antes = t
        if (embalo) { x += vx * dt; y += vy * dt; val f = exp(-dt / .325f); vx *= f; vy *= f; if (maxOf(abs(vx), abs(vy)) < 14) { embalo = false; ponte().para() } }
        if (x != 0f || y != 0f) manda()
        if (embalo) Choreographer.getInstance().postFrameCallback(this) else vivo = false
    }
    private fun manda() {
        val s = if (aj.inverte) -aj.rolagem else aj.rolagem; val p = ponte()
        if (p.rola) p.anda(x * s, y * s)
        else { gx += x * s; gy += y * s; while (abs(gy) >= 34) { degrau(true, gy > 0); gy -= if (gy > 0) 34 else -34 }; while (abs(gx) >= 34) { degrau(false, gx > 0); gx -= if (gx > 0) 34 else -34 } }
        x = 0f; y = 0f
    }
}
