package br.kr.controle

import android.app.Activity
import android.content.*
import android.graphics.*
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.TextUtils
import android.view.*
import android.widget.*
import org.json.JSONObject

fun tamanho(n: Long) = when { n >= 1L shl 30 -> "%.1f GB".format(n / 1073741824.0); n >= 1 shl 20 -> "%.1f MB".format(n / 1048576.0); n >= 1024 -> "${n / 1024} KB"; else -> "$n B" }
private fun quando(t: Long): String { val s = System.currentTimeMillis() / 1000 - t; return when { s < 60 -> "agora"; s < 3600 -> "há ${s / 60} min"; s < 86400 -> "há ${s / 3600} h"; s < 172800 -> "ontem"; else -> "há ${s / 86400} dias" } }

/** Vai direto para Downloads, sem passar pela memória; pela metade, some. Chamar fora da tela principal. */
fun paraDownloads(c: Context, q: Maquina, x: JSONObject, andou: (Int) -> Unit): Uri {
    val r = c.contentResolver; val nome = x.getString("nome")
    val tipo = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(nome.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
    val u = r.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, nome); put(MediaStore.Downloads.MIME_TYPE, tipo); put(MediaStore.Downloads.IS_PENDING, 1) })!!
    try { r.openOutputStream(u)!!.use { s -> q.ponte.baixa(x.getString("f"), s, andou) }; r.update(u, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null); return u }
    catch (e: Exception) { r.delete(u, null, null); throw e }
}

/** Arquivos do computador: os mais novos primeiro, um toque baixa para o celular. */
class Arquivos(private val a: Activity, private val m: () -> Maquina, private val abrir: (String, Array<View>) -> Folha) {
    private val ui = Handler(Looper.getMainLooper())
    private fun nota(s: String) = TextView(a).apply { text = s; textSize = 13f; setTextColor(Tom.APAGADO) }
    private val baixados = HashMap<String, Uri>()

    fun mostra() {
        val q = m(); val tira = Tira(a).apply { setPadding(0, 0, 0, 0) }; val lista = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(buscando(a)) }; val f = abrir("Arquivos do ${q.nome}", arrayOf(tira, lista))
        var vez = 0; val botoes = mutableListOf<Placa>(); var montou = false
        fun erro(s: String) { if (f.isShowing) { lista.removeAllViews(); lista.addView(nota(s)) } }
        fun enche(r: JSONObject, acima: (() -> Unit)?, entrar: (String) -> Unit) {
            lista.removeAllViews(); r.optString("aviso").takeIf { it.isNotEmpty() }?.let { lista.addView(nota(it)) }
            if (acima != null) lista.addView(Placa(a, "Voltar uma pasta").apply { setOnClickListener { acima() } }, LinearLayout.LayoutParams(-1, 48.dp).apply { bottomMargin = 6.dp })
            val v = r.getJSONArray("itens"); if (v.length() == 0) lista.addView(nota("Nada por aqui"))
            for (i in 0 until v.length()) { val x = v.getJSONObject(i); lista.addView(linha(q, x, f, i < 24) { entrar(x.getString("f")) }, LinearLayout.LayoutParams(-1, 60.dp).apply { bottomMargin = 6.dp }) }
            entra(lista)
        }
        fun pasta(p: String) { val eu = ++vez; q.ponte.pede("/pasta", "f" to p, falhou = { if (eu == vez) erro(it) }) { r -> if (f.isShowing && eu == vez) enche(r, r.getString("acima").takeIf { it.isNotEmpty() }?.let { c -> { pasta(c) } }, ::pasta) } }
        fun recentes() { val eu = ++vez; q.ponte.pede("/recentes", falhou = { if (eu == vez) erro(it) }) { r -> if (f.isShowing && eu == vez) {
            if (!montou) { montou = true; val ps = r.getJSONArray("pastas"); fun aba(n: String, fn: () -> Unit) { tira.fila.addView(Placa(a, n).apply { setOnClickListener { botoes.forEach { b -> b.aceso = b === this }; fn() } }.also { botoes += it }, LinearLayout.LayoutParams(-2, 48.dp)) }
                aba("Recentes") { recentes() }; botoes[0].aceso = true
                aba("Print agora") { val meu = ++vez; q.ponte.pede("/print", falhou = { if (meu == vez) erro(it) }) { x -> if (f.isShowing && meu == vez) { botoes.forEach { b -> b.aceso = b === botoes[0] }; recentes(); baixa(q, x) { s -> Toast.makeText(a, s, Toast.LENGTH_SHORT).show() } } } }
                for (i in 0 until ps.length()) { val p = ps.getJSONObject(i); aba(p.getString("nome")) { pasta(p.getString("f")) } } }
            enche(r, null, ::pasta)
        } } }
        recentes()
    }
    private fun linha(q: Maquina, x: JSONObject, folha: Folha, comFoto: Boolean, entrar: () -> Unit): View {
        val nome = x.getString("nome"); val dir = x.getBoolean("pasta"); val ext = nome.substringAfterLast('.', "").lowercase(); val foto = ext in setOf("png", "jpg", "jpeg", "webp"); val chave = q.id + x.getString("f") + x.getLong("t")
        val info = nota(if (dir) "Pasta" else "${quando(x.getLong("t"))} · ${tamanho(x.getLong("n"))}")
        val figura = ImageView(a).apply { setImageResource(if (dir) R.drawable.ic_folder else if (foto) R.drawable.ic_image else if (ext in setOf("mp4", "mkv", "mov", "webm")) R.drawable.ic_film else R.drawable.ic_file); setPadding(11.dp, 11.dp, 11.dp, 11.dp)
            clipToOutline = true; background = android.graphics.drawable.GradientDrawable().apply { setColor(Tom.TRILHO); cornerRadius = 12f.dp } }
        if (foto && comFoto) q.ponte.pede("/mini", "f" to x.getString("f")) { r -> val b = android.util.Base64.decode(r.getString("jpg"), 0); if (folha.isShowing && b.isNotEmpty()) BitmapFactory.decodeByteArray(b, 0, b.size)?.let { figura.setPadding(0, 0, 0, 0); figura.scaleType = ImageView.ScaleType.CENTER_CROP; figura.setImageBitmap(it) } }
        val seta = ImageView(a).apply { setImageResource(if (dir) R.drawable.ic_corner_down_left else R.drawable.ic_download); setPadding(13.dp, 13.dp, 13.dp, 13.dp); alpha = .7f; if (dir) visibility = View.INVISIBLE }
        return LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), android.graphics.drawable.GradientDrawable().apply { setColor(Tom.PLACA); cornerRadius = 16f.dp }, null); setPadding(8.dp, 0, 4.dp, 0); contentDescription = nome
            addView(figura, LinearLayout.LayoutParams(44.dp, 44.dp)); addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(TextView(a).apply { text = nome; textSize = 15f; setTextColor(Tom.TINTA); isSingleLine = true; ellipsize = TextUtils.TruncateAt.MIDDLE }); addView(info) }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 12.dp }); addView(seta, LinearLayout.LayoutParams(46.dp, 46.dp))
            var indo = false
            setOnClickListener { Sente.tecla(); if (dir) entrar() else baixados[chave]?.let(::ver) ?: run { if (!indo) { indo = true; info.setTextColor(Tom.DESTAQUE); baixa(q, x) { s -> info.text = s; if (baixados[chave] != null || !s.endsWith("%")) indo = false } } } } }
    }
    private fun ver(u: Uri) = try { a.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(u, a.contentResolver.getType(u)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)) } catch (_: ActivityNotFoundException) { Toast.makeText(a, "Está em Downloads", Toast.LENGTH_SHORT).show() }
    private fun baixa(q: Maquina, x: JSONObject, diz: (String) -> Unit) {
        val app = a.applicationContext; val chave = q.id + x.getString("f") + x.getLong("t"); diz("0%")
        Thread {
            try {
                val u = paraDownloads(app, q, x) { p -> ui.post { diz("$p%") } }; ui.post { baixados[chave] = u; Sente.confirma(); diz("Baixado. Toque para abrir") }
            } catch (e: Exception) { ui.post { Sente.falhou(); diz(e.message ?: "Não baixou") } }
        }.start()
    }
}
