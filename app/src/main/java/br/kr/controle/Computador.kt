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
class Computador(private val a: Activity, private val m: () -> Maquina, private val abrir: (String, Array<View>) -> Folha, private val fechar: () -> Unit, private val escolher: () -> Unit, private val arquivos: () -> Unit, private val video: () -> String) {
    private val ui = Handler(Looper.getMainLooper())
    private var vez = 0
    var ultimo: JSONObject? = null; private set
    private fun avisa(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()
    private fun nota(s: String) = TextView(a).apply { text = s; textSize = 13f; setTextColor(Tom.APAGADO) }

    /** Uma pergunta ao conectar; depois, só com o painel aberto. */
    fun liga() { vez++; busca(vez, 3) }
    fun desliga() { vez++; ultimo = null }
    private fun busca(minha: Int, chances: Int) { if (minha != vez) return; val q = m()
        q.ponte.pede("/painel", falhou = { if (minha == vez && chances > 0) ui.postDelayed({ busca(minha, chances - 1) }, 8000) }) { r -> if (minha == vez) recebe(q, r) } }
    private fun recebe(q: Maquina, r: JSONObject) { ultimo = r; r.optJSONArray("macs")?.let { x -> if (x.length() > 0) q.macs = (0 until x.length()).map(x::getString) }; Widget.soube(a.applicationContext, q, r) }

    /** Volume, com o "tec" da régua. Também vai no menu de atalhos. */
    fun volume(): View? { val r = ultimo ?: return null; val v = r.optInt("volume", -1); if (v < 0) return null; var mudo = r.optBoolean("mudo")
        return linha(R.drawable.ic_volume_2, "Volume", v, 0f, { b -> mudo = !mudo; b.aceso = mudo; b.icone(if (mudo) R.drawable.ic_volume_x else R.drawable.ic_volume_2); ajusta("mudo", mudo) }, mudo) { ajusta("volume", it) } }
    private var esperando = 0
    /** Só o último valor da régua importa: não enche a fila enquanto o dedo anda. */
    private fun ajusta(k: String, v: Any) { ultimo?.put(k, v); if (k == "volume") ultimo?.put("mudo", false); val eu = ++esperando; ui.postDelayed({ if (eu == esperando) m().ponte.pede("/ajusta", k to v, falhou = ::avisa) }, 70) }
    private fun linha(r: Int, nome: String, valor: Int, min: Float, toca: ((Placa) -> Unit)?, aceso: Boolean, muda: (Int) -> Unit) = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; val n = TextView(a).apply { text = "$valor%"; textSize = 14f; setTextColor(Tom.TINTA); gravity = Gravity.END }
        addView(Placa(a, "").icone(if (toca != null && aceso) R.drawable.ic_volume_x else r).apply { contentDescription = if (toca != null) "Mudo" else nome; this.aceso = aceso; if (toca != null) setOnClickListener { toca(this) } else { isClickable = false } }, LinearLayout.LayoutParams(48.dp, 48.dp))
        addView(regua(a, nome, min, 100f, valor.toFloat()) { n.text = "${it.toInt()}%"; muda(it.toInt()) }, LinearLayout.LayoutParams(0, -2, 1f)); addView(n, LinearLayout.LayoutParams(44.dp, -2))
    }

    fun mostra() {
        val q = m(); val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val f = abrir(q.nome, arrayOf(c)); fun poe(v: View, topo: Int = 8) = c.addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = topo.dp })
        val medidores = HashMap<String, Medidor>()
        fun atualiza(r: JSONObject) { medidores.forEach { (k, v) -> v.por(r.optInt(k)); if (k == "bateria") v.nota = if (r.optBoolean("carregando")) "na tomada" else "bateria" } }
        fun desenha() {
            c.removeAllViews(); val r = ultimo ?: return
            medidores.clear(); val linha = LinearLayout(a)
            fun medidor(k: String, n: String, suf: String, alerta: Int) { if (r.optInt(k, -1) >= 0) linha.addView(Medidor(a, n, suf, alerta).also { medidores[k] = it }, LinearLayout.LayoutParams(0, 88.dp, 1f)) }
            medidor("bateria", "bateria", "%", -20); medidor("cpu", "processador", "%", 90); medidor("memoria", "memória", "%", 92); medidor("graus", "temperatura", "°", 90); poe(linha); atualiza(r)
            volume()?.let { poe(it) }
            r.optInt("brilho", -1).takeIf { it >= 0 }?.let { poe(linha(R.drawable.ic_sun, "Brilho", it.coerceAtLeast(3), 3f, null, false) { x -> ajusta("brilho", x) }, 6) }
            if (r.has("musica") || !q.pc) {
                poe(TextView(a).apply { text = r.optString("musica").ifEmpty { "Música" }; textSize = 15f; setTextColor(Tom.TINTA); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, 12)
                r.optString("artista").takeIf { it.isNotEmpty() }?.let { poe(nota(it), 0) }
                fun b(i: Int, n: String, k: String) = Placa(a, "").icone(i).apply { contentDescription = n; setOnClickListener { q.ponte.pede("/musica", "acao" to k, falhou = ::avisa) { ui.postDelayed({ q.ponte.pede("/painel") { x -> recebe(q, x); if (f.isShowing) desenha() } }, 500) } } }
                poe(Grupo(a).apply { listOf(b(R.drawable.ic_skip_back, "Anterior", "anterior") to 1f, b(R.drawable.ic_play, "Tocar ou pausar", "tocar").apply { aceso = r.optBoolean("tocando") } to 1.6f, b(R.drawable.ic_skip_forward, "Próxima", "proxima") to 1f).forEach { (v, p) -> addView(v, LinearLayout.LayoutParams(0, 52.dp, p)) } })
            }
            chaves(q, r, ::poe)
            poe(nota("Entre o celular e o ${q.nome}"), 14)
            fun t(n: String, i: Int, fn: () -> Unit) = Placa(a, n).icone(i, 24).apply { setOnClickListener { fn() } }
            poe(grade(a, listOf(t("Arquivos", R.drawable.ic_folder) { arquivos() }, t("Colar lá", R.drawable.ic_clipboard_paste) { daqui(q) }, t("Trazer copiado", R.drawable.ic_copy) { delá(q) }, t("Mandar foto", R.drawable.ic_image_up) { fechar(); escolher() })))
            poe(nota("Energia e processos"), 4)
            poe(grade(a, listOfNotNull(t("Processos", R.drawable.ic_activity) { processos(q) }, t("Bloquear", R.drawable.ic_lock) { energia(q, "bloquear", "${q.nome} bloqueado") }, t("Apagar a tela", R.drawable.ic_monitor_off) { energia(q, "apagar", "Tela apagada") }, t("Acender a tela", R.drawable.ic_monitor) { energia(q, "acender", "Tela acesa") },
                if (q.pc) t("Suspender", R.drawable.ic_moon) { certeza("Suspender o ${q.nome}?", "Para ligar de novo daqui, o ${q.outra.nome} precisa estar ligado na mesma rede.", "Suspender") { energia(q, "suspender", "Suspendendo…") } } else null,
                if (q.pc) t("Reiniciar", R.drawable.ic_refresh_cw) { certeza("Reiniciar o ${q.nome}?", "O que não foi salvo se perde.", "Reiniciar") { energia(q, "reiniciar", "Reiniciando…") } } else null,
                if (q.pc) t("Desligar", R.drawable.ic_power) { certeza("Desligar o ${q.nome}?", "Desligado por completo, ele não liga pelo Wi-Fi. Para poder ligar daqui, use Suspender.", "Desligar") { energia(q, "desligar", "Desligando…") } } else null,
                if (q.outra.macs.isNotEmpty() && q.outra.pc) t("Ligar o ${q.outra.nome}", R.drawable.ic_power) { q.outra.acorda(::avisa) { avisa("Chamado enviado. Se estava suspenso, volta em alguns segundos.") } } else null)))
            video().takeIf { it.isNotEmpty() }?.let { poe(nota("Vídeo agora: $it"), 4) }
        }
        if (ultimo != null) { desenha(); entra(c) } else c.addView(buscando(a))
        fun renova() { if (!f.isShowing || q !== m()) return; val novo = ultimo == null
            q.ponte.pede("/painel", falhou = { if (f.isShowing && ultimo == null) { c.removeAllViews(); c.addView(nota(it)) } }) { r -> recebe(q, r); if (f.isShowing) { if (novo) { desenha(); entra(c) } else atualiza(r); ui.postDelayed(::renova, 4000) } } }
        renova()
    }
    private fun chaves(q: Maquina, r: JSONObject, poe: (View, Int) -> Unit) {
        if (r.has("wifi")) { lateinit var w: Chave; val nome = r.optString("rede")
            w = Chave(a, if (nome.isEmpty()) "Wi-Fi" else "Wi-Fi: $nome", r.getBoolean("wifi")) { x ->
                if (x) q.ponte.pede("/rede", "wifi" to true, falhou = { w.por(false); avisa(it) }) { avisa("Wi-Fi ligado") } else { w.por(true); tirarWifi(q) } }
            poe(w, 10) }
        if (r.has("bluetooth")) { lateinit var b: Chave; fun muda(x: Boolean) = q.ponte.pede("/rede", "bluetooth" to x, falhou = { b.por(!x); avisa(it) }) { ultimo?.put("bluetooth", x); avisa(if (x) "Bluetooth ligado" else "Bluetooth desligado") }
            b = Chave(a, "Bluetooth", r.getBoolean("bluetooth")) { x -> if (x) muda(true) else { b.por(true); certeza("Desligar o Bluetooth do ${q.nome}?", "Fone, teclado e mouse sem fio param na hora.", "Desligar") { muda(false) } } }
            poe(b, 0) }
    }
    /** O celular chega ao computador por essa rede: sem querer, ele ficaria inalcançável. */
    private fun tirarWifi(q: Maquina) {
        fun vai(volta: Int, diz: String) { fechar(); q.ponte.pede("/rede", "wifi" to false, "volta" to volta, falhou = ::avisa) { avisa(diz) } }
        abrir("Você vai ser desconectado", arrayOf(nota("Este celular fala com o ${q.nome} pelo Wi-Fi dele. Sem ele, só dá para religar no próprio computador."), principal(a, "Manter ligado") { fechar() },
            Placa(a, "Desligar e religar em 5 minutos").apply { minimumHeight = 52.dp; setOnClickListener { vai(5, "O Wi-Fi volta sozinho em 5 minutos") } },
            Placa(a, "Desligar de vez").apply { minimumHeight = 52.dp; tinta = Tom.VERMELHO; setOnClickListener { certeza("Tem certeza mesmo?", "O ${q.nome} fica fora do alcance até alguém ligar o Wi-Fi nele.", "Desligar o Wi-Fi") { vai(0, "Wi-Fi desligado") } } }))
    }

    private fun processos(q: Maquina) {
        val c = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(buscando(a)) }; val f = abrir("Processos do ${q.nome}", arrayOf(nota("Os que mais usam memória. Toque para encerrar."), c))
        q.ponte.pede("/processos", falhou = { if (f.isShowing) { c.removeAllViews(); c.addView(nota(it)) } }) { r -> if (f.isShowing) { c.removeAllViews(); val v = r.getJSONArray("itens")
            for (i in 0 until v.length()) { val x = v.getJSONObject(i); val n = x.getInt("n"); val nome = x.getString("nome"); val quanto = "${tamanho(x.getLong("mem"))} · ${x.getInt("cpu")}%"
                c.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(16.dp, 0, 16.dp, 0); contentDescription = nome; background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33FFFFFF), GradientDrawable().apply { setColor(Tom.PLACA); cornerRadius = 16f.dp }, null)
                    addView(TextView(a).apply { text = if (n > 1) "$nome ($n)" else nome; textSize = 15f; setTextColor(Tom.TINTA); isSingleLine = true; ellipsize = android.text.TextUtils.TruncateAt.END }, LinearLayout.LayoutParams(0, -2, 1f)); addView(nota(quanto))
                    setOnClickListener { Sente.tecla(); encerra(q, nome, n, false) } }, LinearLayout.LayoutParams(-1, 50.dp).apply { bottomMargin = 6.dp }) }
            entra(c) } }
    }
    private fun encerra(q: Maquina, nome: String, n: Int, forca: Boolean): Unit = certeza(if (forca) "$nome não fechou" else "Encerrar $nome?", if (forca) "Forçar fecha na hora, sem chance de salvar." else (if (n > 1) "São $n processos com esse nome. " else "") + "O que não foi salvo nele pode se perder.", if (forca) "Forçar" else "Encerrar") {
        q.ponte.pede("/encerrar", "nome" to nome, "forca" to forca, falhou = ::avisa) { r -> if (r.getInt("restam") == 0) { avisa("$nome encerrado"); processos(q) } else if (!forca) encerra(q, nome, r.getInt("restam"), true) else avisa("$nome continua aberto") } }
    private fun energia(q: Maquina, k: String, diz: String) = q.ponte.pede("/energia", "acao" to k, falhou = ::avisa) { avisa(diz) }
    private fun certeza(t: String, d: String, sim: String, fn: () -> Unit) { abrir(t, arrayOf(nota(d), principal(a, sim) { fechar(); fn() }, Placa(a, "Cancelar").apply { som = Sente::cancela; setOnClickListener { fechar() } })) }
    private val area get() = a.getSystemService(android.content.ClipboardManager::class.java)
    private fun daqui(q: Maquina) { val t = area.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(a)?.toString().orEmpty()
        if (t.isEmpty()) avisa("Não há texto copiado no celular") else q.ponte.pede("/poe", "texto" to t, falhou = ::avisa) { avisa("Copiado no ${q.nome}: é só colar lá") } }
    private fun delá(q: Maquina) = q.ponte.pede("/pega", falhou = ::avisa) { r -> val t = r.getString("texto"); if (t.isEmpty()) avisa("Não há texto copiado no ${q.nome}") else { area.setPrimaryClip(android.content.ClipData.newPlainText("Controle", t)); avisa("Copiado para o celular") } }
}
