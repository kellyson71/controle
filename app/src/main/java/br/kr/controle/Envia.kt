package br.kr.controle

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import android.widget.TextView
import android.widget.Toast

/** Manda arquivos, um de cada vez, para a pasta "Do celular" do computador. */
fun mandarArquivos(c: Context, m: Maquina, us: List<Uri>, diz: (String) -> Unit, fim: (Boolean, Boolean) -> Unit) {
    val ui = Handler(Looper.getMainLooper()); val app = c.applicationContext
    Thread {
        var copiou = false
        try {
            acordaVpn(app)
            us.forEachIndexed { i, u ->
                // Outro app só pode mandar o que é dele: nada de arquivo interno deste.
                if (u.scheme != "content" || u.authority?.startsWith(app.packageName) == true) throw java.io.IOException("Não consigo ler esse arquivo")
                var nome = "arquivo"; var n = -1L
                app.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { q -> if (q.moveToFirst()) { nome = q.getString(0) ?: nome; if (!q.isNull(1)) n = q.getLong(1) } }
                val tipo = app.contentResolver.getType(u) ?: ""; val qual = if (us.size > 1) "${i + 1} de ${us.size}" else nome
                val r = if (n > 0) app.contentResolver.openInputStream(u)!!.use { m.ponte.arquivo(nome, tipo, n, it) { p -> ui.post { diz("$qual: $p%") } } }
                    else { val t = java.io.File.createTempFile("envio", null, app.cacheDir); try { app.contentResolver.openInputStream(u)!!.use { e -> t.outputStream().use { e.copyTo(it) } }; t.inputStream().use { m.ponte.arquivo(nome, tipo, t.length(), it) { p -> ui.post { diz("$qual: $p%") } } } } finally { t.delete() } }
                copiou = r.optBoolean("copiou")
            }
            ui.post { diz(if (copiou) "Chegou no ${m.nome}. A imagem já está copiada: é só colar." else "Chegou no ${m.nome}, na pasta Do celular."); fim(true, copiou) }
        } catch (e: Exception) { ui.post { diz(e.message ?: "Não foi"); fim(false, false) } }
    }.start()
}

/** Abre pelo Compartilhar do Android: escolhe o computador e manda. */
class Envia : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b); val aj = Ajustes(this); Sente.prepara(this, aj)
        @Suppress("DEPRECATION") val us = if (intent.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty() else listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        val texto = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty(); val link = Regex("https?://\\S+").find(texto)?.value
        if (us.isEmpty() && texto.isEmpty()) { finish(); return }
        val d = TextView(this).apply { text = if (us.isNotEmpty()) "${if (us.size == 1) "1 arquivo" else "${us.size} arquivos"} para a pasta Do celular" else texto.take(200); textSize = 14f; setTextColor(Tom.APAGADO) }
        val v = mutableListOf<View>(d); val bs = mutableListOf<Placa>()
        fun fala(s: String) { d.text = s }
        fun trava(x: Boolean) = bs.forEach { it.isEnabled = !x }
        fun pede(m: Maquina, rota: String, k: String, t: String, ok: String) { trava(true); val app = applicationContext; Thread { acordaVpn(app); m.ponte.pede(rota, k to t, falhou = { fala(it); trava(false) }) { Toast.makeText(app, ok, Toast.LENGTH_SHORT).show(); finish() } }.start() }
        val prontas = aj.maquinas.filter { it.ip.isNotEmpty() }
        if (prontas.isEmpty()) fala("Abra o Controle e configure um computador primeiro.")
        prontas.forEach { m ->
            fun b(s: String, fn: () -> Unit) { v += Placa(this, s).apply { minimumHeight = 56.dp; textSize = 16f; setOnClickListener { fn() } }.also { bs += it } }
            if (us.isNotEmpty()) b("Mandar para o ${m.nome}") { trava(true); mandarArquivos(this, m, us, ::fala) { _, _ -> trava(false) } }
            else { if (link != null) b("Abrir no ${m.nome}") { pede(m, "/abrir", "link", link, "Aberto no ${m.nome}") }; b("Copiar no ${m.nome}") { pede(m, "/poe", "texto", texto, "Copiado no ${m.nome}") } }
        }
        Folha(this, "Mandar para o computador", *v.toTypedArray()).apply { setOnDismissListener { finish() }; show() }
    }
}
