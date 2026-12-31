package br.kr.controle

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONObject

/** Situação do computador: bateria, uso, som, brilho, música, área de transferência e energia. */
class Computador(private val a: Activity, private val m: () -> Maquina, private val abrir: (String, Array<View>) -> Folha, private val fechar: () -> Unit, private val mudou: (JSONObject?) -> Unit, private val escolher: () -> Unit, private val video: () -> String) {
    private val ui = Handler(Looper.getMainLooper())
    private var vez = 0
    var ultimo: JSONObject? = null; private set
    private fun avisa(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()
    private fun nota(s: String) = TextView(a).apply { text = s; textSize = 13f; setTextColor(Tom.APAGADO) }

    /** Pergunta de tempos em tempos enquanto o app está à vista. */
    fun liga() { vez++; busca(vez) }
    fun desliga() { vez++; ultimo = null; mudou(null) }
    private fun busca(minha: Int) { if (minha != vez) return; val q = m()
        q.ponte.pede("/painel", falhou = { if (minha == vez) ui.postDelayed({ busca(minha) }, 15000) }) { r -> if (minha == vez) { recebe(q, r); ui.postDelayed({ busca(minha) }, 10000) } } }
    private fun recebe(q: Maquina, r: JSONObject) { ultimo = r; r.optJSONArray("macs")?.let { x -> if (x.length() > 0) q.macs = (0 until x.length()).map(x::getString) }; mudou(r) }
    /** Linha do topo: ícone e número, para caber em pé. */
    fun resumo(r: JSONObject): CharSequence = android.text.SpannableStringBuilder().apply {
        fun p(k: String, i: Int) { val v = r.optInt(k, -1); if (v < 0) return
            if (isNotEmpty()) append("  "); val d = a.getDrawable(i)!!.mutate().apply { setBounds(0, 0, 14.dp, 14.dp); setTint(Tom.DESTAQUE) }
            append("i", android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_CENTER), 0); append(" $v") }
        p("bateria", if (r.optBoolean("carregando")) R.drawable.ic_battery_charging else R.drawable.ic_battery); p("cpu", R.drawable.ic_gauge); p("volume", if (r.optBoolean("mudo")) R.drawable.ic_volume_x else R.drawable.ic_volume_2)
        if (isEmpty()) append(m().nome)
    }

    /** Volume, com o "tec" da régua. Também vai no menu de atalhos. */
    fun volume(): View? { val r = ultimo ?: return null; val v = r.optInt("volume", -1); if (v < 0) return null; var mudo = r.optBoolean("mudo")
        return linha(R.drawable.ic_volume_2, "Volume", v, 0f, { b -> mudo = !mudo; b.aceso = mudo; b.icone(if (mudo) R.drawable.ic_volume_x else R.drawable.ic_volume_2); ajusta("mudo", mudo) }, mudo) { ajusta("volume", it) } }
    private var esperando = 0
    /** Só o último valor da régua importa: não enche a fila enquanto o dedo anda. */
    private fun ajusta(k: String, v: Any) { ultimo?.put(k, v); if (k == "volume") ultimo?.put("mudo", false); mudou(ultimo); val eu = ++esperando; ui.postDelayed({ if (eu == esperando) m().ponte.pede("/ajusta", k to v, falhou = ::avisa) }, 70) }
    private fun linha(r: Int, nome: String, valor: Int, min: Float, toca: ((Placa) -> Unit)?, aceso: Boolean, muda: (Int) -> Unit) = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; val n = TextView(a).apply { text = "$valor%"; textSize = 14f; setTextColor(Tom.TINTA); gravity = Gravity.END }
        addView(Placa(a, "").icone(if (toca != null && aceso) R.drawable.ic_volume_x else r).apply { contentDescription = if (toca != null) "Mudo" else nome; this.aceso = aceso; if (toca != null) setOnClickListener { toca(this) } else { isClickable = false } }, LinearLayout.LayoutParams(48.dp, 48.dp))
        addView(regua(a, nome, min, 100f, valor.toFloat()) { n.text = "${it.toInt()}%"; muda(it.toInt()) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(n, LinearLayout.LayoutParams(44.dp, -2))
    }

    fun mostra() {
        val q = m(); val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val f = abrir(q.nome, arrayOf(c)); fun poe(v: View, topo: Int = 8) = c.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = topo.dp })
        fun desenha() {
            c.removeAllViews(); val r = ultimo ?: return
            val dados = listOfNotNull(r.optInt("bateria", -1).takeIf { it >= 0 }?.let { "$it%" to if (r.optBoolean("carregando")) "na tomada" else "bateria" }, r.optInt("cpu", -1).takeIf { it >= 0 }?.let { "$it%" to "processador" }, r.optInt("memoria", -1).takeIf { it >= 0 }?.let { "$it%" to "memória" }, r.optInt("graus", -1).takeIf { it >= 0 }?.let { "$it°" to "temperatura" })
            poe(LinearLayout(a).apply { background = GradientDrawable().apply { setColor(Tom.PLACA); cornerRadius = 18f.dp }; setPadding(6.dp, 12.dp, 6.dp, 12.dp)
                dados.forEach { (n, t) -> addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; addView(TextView(a).apply { text = n; textSize = 19f; setTextColor(Tom.TINTA) }); addView(nota(t).apply { textSize = 11.5f }) }, LinearLayout.LayoutParams(0, -2, 1f)) } })
            volume()?.let { poe(it) }
            r.optInt("brilho", -1).takeIf { it >= 0 }?.let { poe(linha(R.drawable.ic_sun, "Brilho", it.coerceAtLeast(3), 3f, null, false) { x -> ajusta("brilho", x) }, 0) }
            if (r.has("musica") || !q.pc) {
                poe(TextView(a).apply { text = r.optString("musica").ifEmpty { "Música" }; textSize = 15f; setTextColor(Tom.TINTA); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 12)
                r.optString("artista").takeIf { it.isNotEmpty() }?.let { poe(nota(it), 0) }
                fun b(i: Int, n: String, k: String) = Placa(a, "").icone(i).apply { contentDescription = n; setOnClickListener { q.ponte.pede("/musica", "acao" to k, falhou = ::avisa) { ui.postDelayed({ q.ponte.pede("/painel") { x -> recebe(q, x); if (f.isShowing) desenha() } }, 500) } } }
                poe(Grupo(a).apply { listOf(b(R.drawable.ic_skip_back, "Anterior", "anterior") to 1f, b(R.drawable.ic_play, "Tocar ou pausar", "tocar").apply { aceso = r.optBoolean("tocando") } to 1.6f, b(R.drawable.ic_skip_forward, "Próxima", "proxima") to 1f).forEach { (v, p) -> addView(v, LinearLayout.LayoutParams(0, 52.dp, p)) } })
            }
            poe(nota("Entre o celular e o ${q.nome}"), 14)
            fun t(n: String, i: Int, fn: () -> Unit) = Placa(a, n).icone(i, 24).apply { setOnClickListener { fn() } }
            poe(grade(a, listOf(t("Colar lá", R.drawable.ic_clipboard_paste) { daqui(q) }, t("Trazer copiado", R.drawable.ic_copy) { delá(q) }, t("Mandar foto", R.drawable.ic_image_up) { fechar(); escolher() }, t("Bloquear", R.drawable.ic_lock) { energia(q, "bloquear", "${q.nome} bloqueado") })))
            poe(nota("Energia"), 4)
            poe(grade(a, listOfNotNull(t("Apagar a tela", R.drawable.ic_monitor_off) { energia(q, "apagar", "Tela apagada") }, t("Acender a tela", R.drawable.ic_monitor) { energia(q, "acender", "Tela acesa") },
                if (q.pc) t("Suspender", R.drawable.ic_moon) { certeza("Suspender o ${q.nome}?", "Para ligar de novo daqui, o ${q.outra.nome} precisa estar ligado na mesma rede.", "Suspender") { energia(q, "suspender", "Suspendendo…") } } else null,
                if (q.pc) t("Reiniciar", R.drawable.ic_refresh_cw) { certeza("Reiniciar o ${q.nome}?", "O que não foi salvo se perde.", "Reiniciar") { energia(q, "reiniciar", "Reiniciando…") } } else null,
                if (q.pc) t("Desligar", R.drawable.ic_power) { certeza("Desligar o ${q.nome}?", "Desligado por completo, ele não liga pelo Wi-Fi. Para poder ligar daqui, use Suspender.", "Desligar") { energia(q, "desligar", "Desligando…") } } else null,
                if (q.outra.macs.isNotEmpty() && q.outra.pc) t("Ligar o ${q.outra.nome}", R.drawable.ic_power) { q.outra.acorda(::avisa) { avisa("Chamado enviado. Se estava suspenso, volta em alguns segundos.") } } else null)))
            video().takeIf { it.isNotEmpty() }?.let { poe(nota("Vídeo agora: $it"), 4) }
        }
        if (ultimo != null) desenha() else c.addView(nota("Buscando…"))
        q.ponte.pede("/painel", falhou = { if (f.isShowing && ultimo == null) { c.removeAllViews(); c.addView(nota(it)) } }) { r -> val novo = ultimo == null; recebe(q, r); if (f.isShowing && novo) desenha() }
    }
    private fun energia(q: Maquina, k: String, diz: String) = q.ponte.pede("/energia", "acao" to k, falhou = ::avisa) { avisa(diz) }
    private fun certeza(t: String, d: String, sim: String, fn: () -> Unit) { abrir(t, arrayOf(nota(d), principal(a, sim) { fechar(); fn() }, Placa(a, "Cancelar").apply { som = Sente::cancela; setOnClickListener { fechar() } })) }
    private val area get() = a.getSystemService(android.content.ClipboardManager::class.java)
    private fun daqui(q: Maquina) { val t = area.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(a)?.toString().orEmpty()
        if (t.isEmpty()) avisa("Não há texto copiado no celular") else q.ponte.pede("/poe", "texto" to t, falhou = ::avisa) { avisa("Copiado no ${q.nome}: é só colar lá") } }
    private fun delá(q: Maquina) = q.ponte.pede("/pega", falhou = ::avisa) { r -> val t = r.getString("texto"); if (t.isEmpty()) avisa("Não há texto copiado no ${q.nome}") else { area.setPrimaryClip(android.content.ClipData.newPlainText("Controle", t)); avisa("Copiado para o celular") } }
}
