package br.kr.controle

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.Executors
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

class SenhaErrada(m: String) : IOException(m)
class ChaveMudou : IOException("O certificado deste computador mudou")

/** Onde a imagem recebida é pintada. */
interface Tela {
    fun tamanho(w: Int, h: Int)
    fun pinta(px: IntArray, x: Int, y: Int, w: Int, h: Int)
    fun copia(sx: Int, sy: Int, x: Int, y: Int, w: Int, h: Int)
    fun pronto()
}

/** Cliente VNC: login do macOS (tipo 30) e VeNCrypt com TLS + usuário e senha (wayvnc). */
class Rfb(
    private val host: String, private val porta: Int, private val usuario: String, private val senha: String,
    private val certificado: String?, private val aoConhecer: (String) -> Unit, private val tela: Tela,
) {
    private var soquete = Socket()
    private lateinit var ent: DataInputStream
    private lateinit var sai: DataOutputStream
    private val fila = Executors.newSingleThreadExecutor()
    @Volatile var largura = 0; private set
    @Volatile var altura = 0; private set
    @Volatile private var imagem = false
    @Volatile private var fechado = false
    @Volatile private var ultimo = 0L
    private val inflar = Inflater()

    fun conectar(espera: Int) {
        soquete.connect(InetSocketAddress(host, porta), espera)
        soquete.tcpNoDelay = true
        soquete.soTimeout = 10000
        abrir(soquete)
        val ver = ByteArray(12).also(ent::readFully).decodeToString()
        if (!ver.startsWith("RFB ")) throw IOException("Isto não é uma tela remota")
        sai.write("RFB 003.008\n".toByteArray()); sai.flush()
        val n = ent.readUnsignedByte()
        if (n == 0) throw IOException(motivo())
        val tipos = ByteArray(n).also(ent::readFully).map { it.toInt() and 255 }
        when {
            19 in tipos -> vencrypt()
            30 in tipos -> { sai.write(30); sai.flush(); apple() }
            else -> throw IOException("Este computador não oferece um login seguro conhecido")
        }
        if (ent.readInt() != 0) throw SenhaErrada("Usuário ou senha recusados")
        sai.write(1); sai.flush()
        largura = ent.readUnsignedShort(); altura = ent.readUnsignedShort()
        ent.skipBytesTodos(16)
        ent.skipBytesTodos(ent.readInt())
        tela.tamanho(largura, altura)
        sai.write(byteArrayOf(0, 0, 0, 0, 32, 24, 0, 1, 0, -1, 0, -1, 0, -1, 16, 8, 0, 0, 0, 0))
        val cod = intArrayOf(16, 1, 0, -223)
        sai.writeByte(2); sai.writeByte(0); sai.writeShort(cod.size); cod.forEach(sai::writeInt)
        sai.flush()
        ultimo = System.nanoTime()
    }

    private fun abrir(s: Socket) {
        ent = DataInputStream(BufferedInputStream(s.getInputStream(), 65536))
        sai = DataOutputStream(object : OutputStream() {
            // Junta cada mensagem inteira num pacote só.
            val b = ByteArrayOutputStream(); val o = s.getOutputStream()
            override fun write(x: Int) = b.write(x)
            override fun write(x: ByteArray, i: Int, n: Int) = b.write(x, i, n)
            override fun flush() { b.writeTo(o); b.reset(); o.flush() }
        })
    }
    private fun motivo() = ByteArray(ent.readInt().coerceIn(0, 2000)).also(ent::readFully).decodeToString()

    private fun apple() {
        val g = ent.readUnsignedShort(); val n = ent.readUnsignedShort()
        if (n !in 64..1024) throw IOException("Login do Mac inválido")
        val p = BigInteger(1, ByteArray(n).also(ent::readFully)); val deles = BigInteger(1, ByteArray(n).also(ent::readFully))
        val meu = BigInteger(n * 8 - 1, SecureRandom())
        val chave = MessageDigest.getInstance("MD5").digest(fixo(deles.modPow(meu, p), n))
        val dados = ByteArray(128).also(SecureRandom()::nextBytes)
        fun por(s: String, em: Int) { val b = s.toByteArray(); if (b.size > 63) throw SenhaErrada("Usuário ou senha longos demais"); b.copyInto(dados, em); dados[em + b.size] = 0 }
        por(usuario, 0); por(senha, 64)
        val c = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(chave, "AES")) }
        sai.write(c.doFinal(dados)); sai.write(fixo(BigInteger.valueOf(g.toLong()).modPow(meu, p), n)); sai.flush()
    }

    private fun vencrypt() {
        sai.write(19); sai.flush()
        ent.readUnsignedShort(); sai.write(byteArrayOf(0, 2)); sai.flush()
        if (ent.readUnsignedByte() != 0) throw IOException("Versão de segurança não aceita")
        val subs = List(ent.readUnsignedByte()) { ent.readInt() }
        if (262 !in subs) throw IOException("O computador não oferece TLS com usuário e senha")
        sai.writeInt(262); sai.flush()
        if (ent.readUnsignedByte() != 1) throw IOException("TLS recusado")
        // Certificado próprio do computador: guardado na primeira vez e exigido igual depois.
        var visto = ""
        val confere = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>, a: String) = throw java.security.cert.CertificateException()
            override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {
                visto = MessageDigest.getInstance("SHA-256").digest(c[0].encoded).joinToString("") { "%02x".format(it) }
                if (certificado != null && certificado != visto) throw java.security.cert.CertificateException("mudou")
            }
            override fun getAcceptedIssuers() = arrayOf<X509Certificate>()
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(confere), null) }.socketFactory.createSocket(soquete, host, porta, true) as SSLSocket
        try { ssl.startHandshake() } catch (e: IOException) { if (visto != "" && certificado != null && visto != certificado) throw ChaveMudou(); throw e }
        soquete = ssl; abrir(ssl)
        val u = usuario.toByteArray(); val s = senha.toByteArray()
        sai.writeInt(u.size); sai.writeInt(s.size); sai.write(u); sai.write(s); sai.flush()
        // Só confia no certificado depois que a senha for aceita.
        ent.mark(8); val r = ent.readInt(); ent.reset()
        if (r == 0 && certificado == null) aoConhecer(visto)
    }

    /** Lê até a conexão cair. */
    fun ler() {
        soquete.soTimeout = 9000
        pulso()
        var mudo = 0
        while (!fechado) when (val t = try { ent.readUnsignedByte().also { mudo = 0 } } catch (e: java.net.SocketTimeoutException) { if (++mudo > 2) throw e; -1 }) {
            // Silêncio é normal no modo touchpad: só cai depois de duas perguntas sem resposta.
            -1 -> pulso()
            0 -> { quadro(); ultimo = System.nanoTime(); if (imagem) pedir(true) }
            1 -> { ent.skipBytesTodos(3); ent.skipBytesTodos(ent.readUnsignedShort() * 6) }
            2 -> {}
            3 -> { ent.skipBytesTodos(3); ent.skipBytesTodos(ent.readInt().let { if (it < 0) -it else it }) }
            else -> throw IOException("Mensagem desconhecida ($t)")
        }
    }

    /** Pede um ponto da tela: a resposta prova que o outro lado está vivo, quase sem gastar rede. */
    fun pulso() = manda { it.write(byteArrayOf(3, 0, 0, 0, 0, 0, 0, 1, 0, 1)) }
    fun ver(sim: Boolean) { imagem = sim; if (sim) pedir(false) }
    private fun pedir(so: Boolean) = manda { it.writeByte(3); it.writeByte(if (so) 1 else 0); it.writeInt(0); it.writeShort(largura); it.writeShort(altura) }

    private fun quadro() {
        ent.skipBytesTodos(1)
        repeat(ent.readUnsignedShort()) {
            val x = ent.readUnsignedShort(); val y = ent.readUnsignedShort(); val w = ent.readUnsignedShort(); val h = ent.readUnsignedShort()
            when (val c = ent.readInt()) {
                0 -> { val l = ByteArray(w * 4); val px = IntArray(w); for (j in 0 until h) { ent.readFully(l); for (i in 0 until w) px[i] = cor(l, i * 4); tela.pinta(px, x, y + j, w, 1) } }
                1 -> tela.copia(ent.readUnsignedShort(), ent.readUnsignedShort(), x, y, w, h)
                16 -> zrle(x, y, w, h)
                -223 -> { largura = w; altura = h; tela.tamanho(w, h); if (imagem) pedir(false) }
                else -> throw IOException("Imagem em formato desconhecido ($c)")
            }
        }
        tela.pronto()
    }
    private fun cor(b: ByteArray, i: Int) = -0x1000000 or ((b[i + 2].toInt() and 255) shl 16) or ((b[i + 1].toInt() and 255) shl 8) or (b[i].toInt() and 255)

    private val px = IntArray(4096); private val pal = IntArray(128); private val buf = ByteArray(16384); private var pos = 0; private var fim = 0
    private fun z(): Int {
        if (pos == fim) { pos = 0; fim = inflar.inflate(buf); if (fim == 0) throw IOException("Imagem incompleta") }
        return buf[pos++].toInt() and 255
    }
    private fun zc(): Int { val b = z(); val g = z(); return -0x1000000 or (z() shl 16) or (g shl 8) or b }
    private fun corrida(): Int { var n = 1; while (true) { val b = z(); n += b; if (b != 255) return n } }
    private fun zrle(x: Int, y: Int, w: Int, h: Int) {
        val n = ent.readInt(); if (n < 0 || n > 64 shl 20) throw IOException("Imagem grande demais")
        inflar.setInput(ByteArray(n).also(ent::readFully)); pos = 0; fim = 0
        for (ty in 0 until h step 64) for (tx in 0 until w step 64) {
            val tw = minOf(64, w - tx); val th = minOf(64, h - ty); val tot = tw * th
            val t = z()
            when {
                t == 0 -> for (i in 0 until tot) px[i] = zc()
                t == 1 -> px.fill(zc(), 0, tot)
                t <= 16 -> {
                    for (i in 0 until t) pal[i] = zc()
                    val bits = if (t == 2) 1 else if (t <= 4) 2 else 4
                    for (j in 0 until th) { var b = 0; var r = 0; for (i in 0 until tw) { if (r == 0) { b = z(); r = 8 }; r -= bits; px[j * tw + i] = pal[(b shr r) and ((1 shl bits) - 1)] } }
                }
                t == 128 -> { var i = 0; while (i < tot) { val c = zc(); val f = minOf(tot, i + corrida()); px.fill(c, i, f); i = f } }
                t >= 130 -> {
                    for (i in 0 until t - 128) pal[i] = zc()
                    var i = 0
                    while (i < tot) { val k = z(); val f = if (k < 128) i + 1 else minOf(tot, i + corrida()); px.fill(pal[k and 127], i, f); i = f }
                }
                else -> throw IOException("Bloco de imagem inválido")
            }
            tela.pinta(px, x + tx, y + ty, tw, th)
        }
    }

    private fun manda(f: (DataOutputStream) -> Unit) {
        if (fechado) return
        try { fila.execute { try { f(sai); sai.flush() } catch (_: Exception) { fechar() } } } catch (_: java.util.concurrent.RejectedExecutionException) {}
    }
    fun ponteiro(x: Int, y: Int, botoes: Int) = manda { it.writeByte(5); it.writeByte(botoes); it.writeShort(x); it.writeShort(y) }
    fun tecla(sim: Int, desce: Boolean) = manda { it.writeByte(4); it.writeByte(if (desce) 1 else 0); it.writeShort(0); it.writeInt(sim) }
    fun esperar(ms: Long) = manda { Thread.sleep(ms) }
    fun copiar(t: String) = manda { val b = t.toByteArray(Charsets.ISO_8859_1); it.writeByte(6); it.write(ByteArray(3)); it.writeInt(b.size); it.write(b) }
    fun fechar() { fechado = true; try { soquete.close() } catch (_: Exception) {}; fila.shutdown() }

    companion object {
        fun fixo(v: BigInteger, n: Int): ByteArray { val b = v.toByteArray(); val r = ByteArray(n); val k = minOf(n, b.size); b.copyInto(r, n - k, b.size - k); return r }
    }
}
private fun DataInputStream.skipBytesTodos(n: Int) { var f = n; while (f > 0) { val k = skipBytes(f); if (k == 0) { readByte(); f-- } else f -= k } }
