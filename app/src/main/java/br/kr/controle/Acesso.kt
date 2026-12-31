package br.kr.controle

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.os.*
import android.view.View
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.Socket
import java.util.PriorityQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Deixa os agentes dos computadores verem os arquivos do celular. Desligado por padrão e some sozinho em uma hora.
 *  O celular é quem liga para a Ponte: nenhuma porta se abre aqui. Apagar sempre depende de um toque na tela. */
class Acesso : Service() {
    companion object {
        @Volatile var ligado = false; private set
        private const val HORA = 3_600_000L; private const val CANAL = "acesso"; private const val PEDIDOS = "pedidos"
        @Volatile var pendente: Pedido? = null
        fun liga(c: Context) = c.startForegroundService(Intent(c, Acesso::class.java))
        fun desliga(c: Context) { c.stopService(Intent(c, Acesso::class.java)) }
        val permitido get() = Environment.isExternalStorageManager()
    }
    class Pedido(val quem: String, val arquivos: List<File>) { private val trinco = CountDownLatch(1); @Volatile var sim = false; private set
        fun responde(x: Boolean) { sim = x; trinco.countDown() }; fun espera() = trinco.await(150, TimeUnit.SECONDS) && sim }

    private val ui = Handler(Looper.getMainLooper()); private val linhas = java.util.Collections.synchronizedSet(HashSet<Socket>()); @Volatile private var vivo = false
    private val raiz: File by lazy { Environment.getExternalStorageDirectory().canonicalFile }
    override fun onBind(i: Intent?) = null
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "fim" || !permitido) { if (!vivo) startForeground(1, aviso(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); stopSelf(); return START_NOT_STICKY }
        startForeground(1, aviso(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); ui.removeCallbacksAndMessages(null); ui.postDelayed({ stopSelf() }, HORA)
        if (!vivo) { vivo = true; ligado = true; Ajustes(this).maquinas.filter { it.ip.isNotEmpty() }.forEach { m -> Thread({ linha(m) }, "acesso").start() } }
        return START_NOT_STICKY
    }
    override fun onTimeout(id: Int, tipo: Int) = stopSelf()
    override fun onDestroy() { vivo = false; ligado = false; pendente?.responde(false); ui.removeCallbacksAndMessages(null); synchronized(linhas) { linhas.toList() }.forEach { s -> Thread { runCatching { s.close() } }.start() }; super.onDestroy() }
    private val nm get() = getSystemService(NotificationManager::class.java)
    private fun aviso(): Notification {
        nm.createNotificationChannel(NotificationChannel(CANAL, "Agentes no celular", NotificationManager.IMPORTANCE_LOW)); nm.createNotificationChannel(NotificationChannel(PEDIDOS, "Pedidos dos agentes", NotificationManager.IMPORTANCE_HIGH))
        val fim = PendingIntent.getService(this, 0, Intent(this, Acesso::class.java).setAction("fim"), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CANAL).setSmallIcon(R.drawable.ic_smartphone).setContentTitle("Agentes podem ver seus arquivos").setContentText("Desliga sozinho em 1 hora").setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Desligar", fim).build()).build()
    }

    private fun linha(m: Maquina) {
        while (vivo) {
            try { m.ponte.fluxo("/celular", JSONObject()).use { s -> linhas += s; if (!vivo) return; s.soTimeout = 60000; val e = s.getInputStream().bufferedReader(); val o = s.getOutputStream()
                while (vivo) { val l = e.readLine() ?: break; val d = JSONObject(l); var manda: File? = null
                    val r = try { when (d.getString("op")) { "vivo" -> JSONObject().put("ok", true); "baixar" -> { val f = dentro(d.getJSONArray("arquivos").getString(0)); require(f.isFile && f.canRead()) { "Não achei esse arquivo" }; manda = f; JSONObject().put("nome", f.name).put("n", f.length()) }; else -> faz(m, d) } } catch (x: Exception) { manda = null; JSONObject().put("erro", x.message ?: "Falhou") }
                    o.write((r.toString() + "\n").toByteArray())
                    manda?.let { f -> var falta = r.getLong("n"); val b = ByteArray(1 shl 16); f.inputStream().use { while (falta > 0) { val n = it.read(b, 0, minOf(b.size.toLong(), falta).toInt()); if (n < 0) throw java.io.IOException("O arquivo mudou"); o.write(b, 0, n); falta -= n } } } }
                linhas -= s } } catch (_: Exception) {}
            linhas.removeAll { it.isClosed }; if (vivo) try { Thread.sleep(15000) } catch (_: InterruptedException) {}
        }
    }
    /** Caminho do armazenamento do celular; nada fora dele. */
    private fun dentro(p: String): File { val f = (if (p.startsWith("/")) File(p) else File(raiz, p)).canonicalFile; require(f == raiz || f.path.startsWith(raiz.path + "/")) { "Só o armazenamento do celular" }; return f }
    private fun item(f: File, n: Long) = JSONObject().put("f", f.path).put("n", n).put("pasta", f.isDirectory)
    private fun arquivos(p: File) = p.walkTopDown().onEnter { vivo && !java.nio.file.Files.isSymbolicLink(it.toPath()) }.filter { it.isFile }
    private fun faz(m: Maquina, d: JSONObject): JSONObject {
        val ps = d.optJSONArray("arquivos") ?: JSONArray(); val r = JSONObject(); val v = JSONArray()
        when (d.getString("op")) {
            "espaco" -> { val s = StatFs(raiz.path); r.put("livre", s.availableBytes).put("total", s.totalBytes); raiz.listFiles().orEmpty().map { it to if (it.isDirectory) arquivos(it).sumOf(File::length) else it.length() }.sortedByDescending { it.second }.take(25).forEach { (f, n) -> v.put(item(f, n)) } }
            "maiores" -> { val n = d.optInt("n", 30).coerceIn(1, 200); val q = PriorityQueue<Pair<File, Long>>(compareBy { it.second }); arquivos(raiz).forEach { q += it to it.length(); if (q.size > n) q.poll() }; q.sortedByDescending { it.second }.forEach { (f, t) -> v.put(item(f, t)) } }
            "pasta" -> dentro(ps.optString(0)).let { p -> require(p.isDirectory) { "Não é uma pasta" }; p.listFiles().orEmpty().sortedWith(compareBy({ !it.isDirectory }, { it.name })).take(500).forEach { v.put(item(it, if (it.isDirectory) 0 else it.length())) } }
            "apagar" -> return apagar(m, List(ps.length()) { dentro(ps.getString(it)) })
            else -> throw IllegalArgumentException("Pedido desconhecido")
        }
        return r.put("itens", v)
    }
    private fun apagar(m: Maquina, fs: List<File>): JSONObject {
        require(fs.isNotEmpty() && fs.size <= 500) { "De 1 a 500 arquivos por vez" }; fs.firstOrNull { !it.isFile }?.let { throw IllegalArgumentException("Só arquivos, um por um. Não é arquivo: ${it.name}") }
        require(nm.areNotificationsEnabled()) { "As notificações do Controle estão desligadas no celular; sem elas o dono não vê o pedido" }
        val p = Pedido(m.nome, fs); synchronized(Acesso) { require(pendente == null) { "Já há um pedido esperando o dono" }; pendente = p }
        try {
            nm.notify(2, Notification.Builder(this, PEDIDOS).setSmallIcon(R.drawable.ic_smartphone).setContentTitle("Apagar ${fs.size} ${if (fs.size == 1) "arquivo" else "arquivos"}?").setContentText("Pedido do ${m.nome}: ${tamanho(fs.sumOf(File::length))}. Toque para ver a lista").setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(this, 1, Intent(this, Pergunta::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)).build())
            require(p.espera()) { "O dono não confirmou" }
            var n = 0L; val foram = fs.filter { val t = it.length(); it.delete().also { ok -> if (ok) n += t } }
            android.media.MediaScannerConnection.scanFile(this, foram.map { it.path }.toTypedArray(), null, null)
            return JSONObject().put("diz", "${foram.size} de ${fs.size} apagados, ${tamanho(n)} liberados")
        } finally { pendente = null; nm.cancel(2) }
    }
}

/** A lista do que um agente quer apagar. Sem resposta, nada acontece. */
class Pergunta : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val p = Acesso.pendente; if (p == null) { finish(); return }; Sente.prepara(this, Ajustes(this))
        fun texto(s: String) = TextView(this).apply { text = s; textSize = 14f; setTextColor(Tom.APAGADO) }
        lateinit var f: Folha
        f = Folha(this, "Apagar ${p.arquivos.size} ${if (p.arquivos.size == 1) "arquivo" else "arquivos"}?", texto("Pedido de um agente do ${p.quem}. Não dá para desfazer."), texto(p.arquivos.joinToString("\n") { "${it.path.removePrefix(Environment.getExternalStorageDirectory().path + "/")}  (${tamanho(it.length())})" }),
            principal(this, "Não apagar") { p.responde(false); f.fechar() }, Placa(this, "Apagar de vez").apply { tinta = Tom.VERMELHO; minimumHeight = 52.dp; setOnClickListener { p.responde(true); f.fechar() } })
        f.setOnDismissListener { p.responde(false); finish() }; f.show()
    }
}
