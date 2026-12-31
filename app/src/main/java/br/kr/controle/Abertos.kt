package br.kr.controle

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.core.widget.NestedScrollView
import org.json.JSONArray
import org.json.JSONObject

/** Um programa conhecido: nome, logo e os comandos que valem dentro dele ("|" separa CachyOS de Mac). */
class Programa(val nome: String, val icone: Int, private val ids: List<String>, private val comandos: String) {
    fun comandos(pc: Boolean) = comandos.lines().filter { it.isNotBlank() }.map { l -> val (n, a) = l.trim().split('\t'); n to (if ('|' in a) a.split('|')[if (pc) 0 else 1] else if (pc) a else a.replace("ctrl+", "cmd+")) }.filter { it.second.isNotBlank() }
    companion object {
        private const val AGENTE = "Nova conversa\tctrl+n\nInterromper\tesc\nAceitar\treturn\nTrocar modo\tshift+tab\nBuscar\tctrl+k\nColar\tctrl+v"
        private const val EDITOR = "Agente\tctrl+l\nComandos\tctrl+shift+p\nAbrir arquivo\tctrl+p\nTerminal\tctrl+grave|ctrl+grave\nSalvar\tctrl+s\nBuscar em tudo\tctrl+shift+f\nLateral\tctrl+b\nDesfazer\tctrl+z"
        private val TODOS = listOf(
            Programa("Claude", R.drawable.logo_claude, listOf("anthropic.claude"), AGENTE),
            Programa("ChatGPT", R.drawable.logo_openai, listOf("openai.chat", "chatgpt"), AGENTE),
            Programa("Codex", R.drawable.logo_codex, listOf("openai.codex", "codex"), AGENTE),
            Programa("Antigravity", R.drawable.logo_antigravity, listOf("antigravity"), EDITOR),
            Programa("VS Code", R.drawable.ic_code, listOf("vscode", "code-oss", "code"), EDITOR),
            Programa("Terminal", R.drawable.logo_kitty, listOf("kitty", "iterm", "apple.terminal", "foot"), "Interromper\tctrl+c|ctrl+c\nLimpar\tctrl+l|ctrl+l\nAnterior\tup|up\nCompletar\ttab|tab\nNova aba\tctrl+shift+t|cmd+t\nPróxima aba\tctrl+shift+right|cmd+shift+]\nColar\tctrl+shift+v|cmd+v\nSair\tctrl+d|ctrl+d"),
            Programa("Chrome", R.drawable.logo_chrome, listOf("chrome", "chromium", "zen", "firefox", "safari"), "Endereço\tctrl+l\nNova aba\tctrl+t\nFechar aba\tctrl+w\nReabrir aba\tctrl+shift+t\nPróxima aba\tctrl+tab|ctrl+tab\nVoltar\talt+left|cmd+left\nRecarregar\tctrl+r\nBuscar\tctrl+f"),
            Programa("Spotify", R.drawable.logo_spotify, listOf("spotify"), "Buscar\tctrl+k\nCurtir\talt+shift+b|option+shift+b\nAleatório\tctrl+s\nRepetir\tctrl+r"),
            Programa("Discord", R.drawable.logo_discord, listOf("discord", "vesktop"), "Microfone\tctrl+shift+m\nSurdo\tctrl+shift+d\nIr para\tctrl+k\nPróximo canal\talt+down|option+down"),
            Programa("WhatsApp", R.drawable.logo_whatsapp, listOf("whatsapp"), "Buscar\tctrl+f\nNova conversa\tctrl+n\nPróxima\tctrl+tab|ctrl+tab"),
            Programa("Arquivos", R.drawable.ic_folder, listOf("nautilus", "finder", "dolphin"), "Nova janela\tctrl+n\nBuscar\tctrl+f\nVoltar\talt+left|cmd+[\nSubir pasta\talt+up|cmd+up\nCopiar\tctrl+c\nColar\tctrl+v"))
        private val GERAL = Programa("", R.drawable.ic_app_window, emptyList(), "Copiar\tctrl+c\nColar\tctrl+v\nDesfazer\tctrl+z\nBuscar\tctrl+f\nSalvar\tctrl+s\nNova janela\tctrl+n")
        fun de(id: String) = TODOS.firstOrNull { p -> p.ids.any { it in id.lowercase() } } ?: GERAL
        fun agente(tipo: String) = when (tipo) { "claude" -> R.drawable.logo_claude_code; "codex" -> R.drawable.logo_codex; "antigravity" -> R.drawable.logo_antigravity; else -> R.drawable.ic_terminal }
    }
}

/** O que está aberto no computador: janelas, sessões de agentes e terminais, cada um com a própria tela. */
class Abertos(private val a: Activity, private val m: () -> Maquina, private val abrir: (String, Array<View>) -> Folha, private val fechar: () -> Unit, private val rodar: (String) -> Unit, private val aproxima: (List<Float>) -> Unit, private val pc: Computador, private val verTudo: () -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    private fun nota(s: String) = TextView(a).apply { text = s; textSize = 13f; setTextColor(Tom.APAGADO) }
    private fun coluna() = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private fun LinearLayout.poe(v: View, topo: Int = 8) = addView(v, LinearLayout.LayoutParams(-1, -2).apply { topMargin = topo.dp })
    private fun forma(cor: Int, raio: Int) = GradientDrawable().apply { setColor(cor); cornerRadius = raio.dp.toFloat() }
    private fun avisa(s: String) = Toast.makeText(a, s, Toast.LENGTH_LONG).show()
    private fun JSONArray.itens() = (0 until length()).map { getJSONObject(it) }
    private fun tempo(s: Int) = when { s < 60 -> "agora"; s < 3600 -> "há ${s / 60} min"; s < 86400 -> "há ${s / 3600} h"; else -> "há ${s / 86400} d" }

    fun mostra() {
        val c = coluna().apply { poe(nota("Buscando…")) }; val maq = m()
        val f = abrir("Abertos no ${maq.nome}", arrayOf(c))
        maq.ponte.pede("/estado", falhou = { if (f.isShowing) { c.removeAllViews(); c.poe(nota("$it.\nO touchpad e os atalhos continuam funcionando.")); c.poe(Placa(a, "Ver as janelas na tela").apply { setOnClickListener { fechar(); verTudo() } }) } }) { r -> if (f.isShowing) desenha(c, maq, r) }
    }
    private fun desenha(c: LinearLayout, maq: Maquina, r: JSONObject) {
        c.removeAllViews()
        c.addView(grade(a, r.getJSONArray("janelas").itens().map { j -> val id = j.getString("id"); val app = j.getString("app"); val p = Programa.de(if (maq.pc) app else id)
            Placa(a, p.nome.ifEmpty { app.substringAfterLast('.') }.let { if (it == "Terminal" && !maq.pc) app else it }).icone(if (p.nome == "Terminal" && !maq.pc) R.drawable.logo_iterm else p.icone, 24).apply { aceso = j.optBoolean("ativo"); contentDescription = "$text ${j.optString("titulo")}"; setOnClickListener { focar(maq, id, app, j.optString("titulo"), p, j.optJSONArray("area")?.let { x -> List(4) { x.optDouble(it).toFloat() } }) } } } +
            Placa(a, "Ver todas").icone(R.drawable.ic_layers, 24).apply { setOnClickListener { fechar(); verTudo() } }))
        c.poe(nota("Abrir para usar daqui"))
        val novos = Tira(a).apply { setPadding(0, 0, 0, 0) }
        listOf("claude" to "Claude Code", "codex" to "Codex", "antigravity" to "Antigravity", "terminal" to "Terminal").forEach { (t, n) -> if (t != "antigravity" || maq.pc) novos.fila.addView(Placa(a, n).apply { setOnClickListener { novo(maq, t, "", n) } }, LinearLayout.LayoutParams(-2, 48.dp)) }
        c.poe(novos)
        if (!r.optBoolean("tmux")) c.poe(nota("Falta instalar o tmux no ${maq.nome} para usar terminais e continuar sessões daqui."))
        val ss = r.getJSONArray("sessoes").itens(); val ts = r.getJSONArray("terminais").itens().filter { t -> ss.none { it.optString("terminal") == t.getString("id") } }
        if (ts.isNotEmpty()) { c.poe(nota("Terminais")); ts.forEach { t -> val id = t.getString("id"); c.poe(linha(Programa.agente(id.substringBefore('-')), t.optString("roda"), t.optString("pasta").substringAfterLast('/')) { terminal(maq, id, t.optString("roda")) }, 6) } }
        c.poe(nota("Sessões de agentes"), 12)
        ss.forEach { s -> val e = when (s.optString("estado")) { "busy", "mexendo" -> "trabalhando"; "waiting" -> "esperando você"; "" -> ""; else -> "aberta" }
            c.poe(linha(Programa.agente(s.getString("tipo")), s.getString("nome"), listOf(e, s.optString("pasta").substringAfterLast('/'), tempo(s.optInt("ha"))).filter { it.isNotEmpty() }.joinToString(" · "), e == "esperando você") { conversa(maq, s) }, 6) }
        c.poe(Chave(a, "Pausar o Tailscale em chamadas do Discord", r.optBoolean("discord", true)) { x -> maq.ponte.pede("/discord", "liga" to x, falhou = ::avisa) }, 12)
    }
    private fun linha(icone: Int, nome: String, sub: String, chama: Boolean = false, fn: () -> Unit) = LinearLayout(a).apply {
        gravity = Gravity.CENTER_VERTICAL; background = forma(Tom.PLACA, 16); setPadding(14.dp, 9.dp, 14.dp, 9.dp); minimumHeight = 56.dp; contentDescription = nome
        addView(ImageView(a).apply { setImageResource(icone) }, LinearLayout.LayoutParams(24.dp, 24.dp).apply { marginEnd = 12.dp })
        addView(coluna().apply { addView(TextView(a).apply { text = nome; textSize = 15f; setTextColor(Tom.TINTA); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }); addView(TextView(a).apply { text = sub; textSize = 12.5f; setTextColor(if (chama) Tom.AMARELO else Tom.APAGADO); maxLines = 1 }) }, LinearLayout.LayoutParams(0, -2, 1f))
        setOnClickListener { Sente.tecla(); fn() }
    }

    // ---- controles próprios de cada programa
    private fun focar(maq: Maquina, id: String, app: String, titulo: String, p: Programa, area: List<Float>?) = maq.ponte.pede("/focar", "id" to id, falhou = ::avisa) { r -> if (r.optBoolean("ok")) { area?.let(aproxima); controles(maq, app, titulo, p) } else avisa("O computador não trouxe essa janela para a frente") }
    private fun controles(maq: Maquina, app: String, titulo: String, p: Programa) {
        val campo = Campo(a, "Escrever aqui dentro", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        val v = mutableListOf<View>(); if (titulo.isNotEmpty()) v += nota(titulo).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
        if (p.nome == "Spotify") { pc.volume()?.let { v += it }
            fun b(i: Int, n: String, k: String) = Placa(a, "").icone(i, 26).apply { contentDescription = n; setOnClickListener { maq.ponte.pede("/musica", "acao" to k, falhou = ::avisa) } }
            v += Grupo(a).apply { listOf(b(R.drawable.ic_skip_back, "Anterior", "anterior") to 1f, b(R.drawable.ic_play, "Tocar ou pausar", "tocar") to 1.6f, b(R.drawable.ic_skip_forward, "Próxima", "proxima") to 1f).forEach { (x, w) -> addView(x, LinearLayout.LayoutParams(0, 60.dp, w)) } } }
        v += grade(a, p.comandos(maq.pc).map { (n, k) -> Placa(a, n).icone(Maquina.icone(n, maq.pc), 22).apply { setOnClickListener { rodar(k) } } })
        v += campo
        v += dupla(Placa(a, "Só digitar").apply { setOnClickListener { rodar("'" + campo.limpo() + "'") } }, principal(a, "Enviar") { rodar("'" + campo.limpo() + "'; 120; return") })
        v += Placa(a, "Usar o touchpad").apply { setOnClickListener { fechar() } }
        abrir(p.nome.ifEmpty { app.substringAfterLast('.') }, v.toTypedArray())
    }
    private fun dupla(x: View, y: View) = LinearLayout(a).apply { addView(x, LinearLayout.LayoutParams(0, 56.dp, 1f).apply { marginEnd = 6.dp }); addView(y, LinearLayout.LayoutParams(0, 56.dp, 1.4f)) }
    // O formato dos atalhos usa aspas simples para marcar texto.
    private fun Campo.limpo() = texto.replace('\'', '’').also { limpa() }

    // ---- sessões
    private fun novo(maq: Maquina, tipo: String, sessao: String, nome: String) = maq.ponte.pede("/novo", "tipo" to tipo, "sessao" to sessao, falhou = ::avisa) { terminal(maq, it.getString("id"), nome) }
    private fun conversa(maq: Maquina, s: JSONObject) {
        val id = s.getString("id"); val nome = s.getString("nome"); val t = s.optString("terminal"); val c = coluna().apply { poe(nota("Abrindo…")) }
        val acao = when { t.isNotEmpty() -> principal(a, "Responder no terminal") { terminal(maq, t, nome) }
            s.optBoolean("aberta") -> nota("Está aberta no ${maq.nome}. Para responder, abra a janela dela em Abertos ou use o controle remoto do próprio programa.")
            else -> principal(a, "Continuar daqui") { novo(maq, s.getString("tipo"), id, nome) } }
        val f = abrir(nome, arrayOf(acao, c)); var antes = ""
        fun busca() { if (f.isShowing) maq.ponte.pede("/conversa", "id" to id, falhou = { if (f.isShowing && antes.isEmpty()) { c.removeAllViews(); c.poe(nota(it)) } }) { r ->
            if (!f.isShowing) return@pede
            val x = r.getJSONArray("falas"); if (x.toString() != antes) { antes = x.toString(); c.removeAllViews()
                // A mais nova em cima: é a que interessa ao abrir.
                x.itens().reversed().forEach { d -> val eu = d.getString("quem") == "eu"
                    c.addView(TextView(a).apply { text = d.getString("texto"); textSize = 14.5f; setTextColor(if (eu) Tom.ESCURO else Tom.TINTA); setTextIsSelectable(true); background = forma(if (eu) Tom.DESTAQUE else Tom.PLACA, 16); setPadding(14.dp, 10.dp, 14.dp, 10.dp) }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8.dp; if (eu) marginStart = 44.dp else marginEnd = 20.dp }) }
                if (x.length() == 0) c.poe(nota("Ainda não há mensagens de texto aqui.")) }
            ui.postDelayed({ busca() }, 4000) } }
        busca()
    }

    // ---- pedidos rápidos e controle remoto
    fun pedir() {
        val maq = m(); val c = coluna().apply { poe(nota("Buscando…")) }; val f = abrir("Rodar um pedido no ${maq.nome}", arrayOf(c))
        maq.ponte.pede("/agentes", falhou = { if (f.isShowing) { c.removeAllViews(); c.poe(nota(it)) } }) { r -> if (f.isShowing) {
            c.removeAllViews(); val tem = r.getJSONArray("agentes").let { x -> List(x.length(), x::getString) }; if (tem.isEmpty()) { c.poe(nota("Nenhum agente instalado no ${maq.nome}")); return@pede }
            val nomes = mapOf("claude" to "Claude", "codex" to "Codex", "gemini" to "Gemini"); var qual = maq.agente.takeIf { it in tem } ?: tem[0]; var pasta = r.getString("base")
            c.poe(Segmentos(a, tem.map { nomes[it]!! }, tem.indexOf(qual)) { qual = tem[it]; maq.agente = qual })
            val campo = Campo(a, "O que fazer", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT); c.poe(campo)
            c.poe(nota("Pasta")); val t = Tira(a).apply { setPadding(0, 0, 0, 0) }; val ps = listOf(pasta) + r.getJSONArray("pastas").let { x -> List(x.length(), x::getString) }.filter { it != pasta }; val bs = mutableListOf<Placa>()
            ps.forEach { p -> t.fila.addView(Placa(a, p.substringAfterLast('/')).apply { aceso = p == pasta; setOnClickListener { pasta = p; bs.forEach { b -> b.aceso = b === this } }; bs += this }, LinearLayout.LayoutParams(-2, 48.dp)) }; c.poe(t)
            c.poe(principal(a, "Rodar") { maq.ponte.pede("/rodar", "tipo" to qual, "pedido" to campo.texto, "pasta" to pasta, falhou = ::avisa) { terminal(maq, it.getString("id"), nomes[qual]!!) } })
        } }
    }
    fun remoto(tipo: String, nome: String) { val maq = m(); maq.ponte.pede("/remoto", "tipo" to tipo, falhou = ::avisa) { r -> val id = r.getString("id")
        if (id.isEmpty()) { fechar(); avisa("O controle remoto do $nome já está ligado no ${maq.nome}") } else { if (r.optBoolean("ja")) avisa("Já estava ligado"); terminal(maq, id, "$nome remoto") } } }

    // ---- terminal
    private fun terminal(maq: Maquina, id: String, nome: String) {
        val tela = TextView(a).apply { typeface = Typeface.MONOSPACE; setTextColor(Tom.TINTA); setTextIsSelectable(true); includeFontPadding = false
            val largura = resources.displayMetrics.widthPixels.coerceAtMost(640.dp) - 56.dp; setTextSize(TypedValue.COMPLEX_UNIT_PX, 100f); setTextSize(TypedValue.COMPLEX_UNIT_PX, 100f * largura / (paint.measureText("0") * 64)) }
        val rolo = NestedScrollView(a).apply { background = forma(Tom.POCO, 14); setPadding(12.dp, 10.dp, 12.dp, 10.dp); addView(tela) }
        val campo = Campo(a, "Mensagem ou comando", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        lateinit var f: Folha; var antes = "\u0000"; var vez = 0
        fun busca(minha: Int) { if (f.isShowing && minha == vez) maq.ponte.pede("/ler", "id" to id, falhou = { if (f.isShowing) { tela.text = it; ui.postDelayed({ busca(minha) }, 3000) } }) { r ->
            val t = r.getString("texto"); if (t != antes) { val fim = antes == "\u0000" || rolo.scrollY + rolo.height >= tela.height; antes = t; tela.text = t; if (fim) rolo.post { rolo.scrollTo(0, tela.height) } }
            ui.postDelayed({ busca(minha) }, 900) } }
        fun manda(texto: String, tecla: String) = maq.ponte.pede("/escrever", "id" to id, "texto" to texto, "tecla" to tecla, falhou = ::avisa) { busca(++vez) }
        fun t(n: String, k: String, corTinta: Int = 0) = Placa(a, n).apply { if (corTinta != 0) tinta = corTinta; setOnClickListener { manda("", k) } }
        val teclas = Tira(a).apply { setPadding(0, 0, 0, 0) }
        listOf(t("Esc", "Escape", Tom.VERMELHO), t("Ctrl C", "C-c", Tom.VERMELHO), t("↑", "Up"), t("↓", "Down"), t("Tab", "Tab"), t("Modo", "BTab"), t("Apagar", "BSpace"), t("Enter", "Enter")).forEach { teclas.fila.addView(it, LinearLayout.LayoutParams(-2, 48.dp)) }
        val alto = LinearLayout(a).apply { addView(rolo, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * .42f).toInt())) }
        var certeza = false
        f = abrir(nome, arrayOf(alto, teclas, campo, dupla(Placa(a, "Encerrar").apply { tinta = Tom.VERMELHO; som = Sente::cancela; setOnClickListener { if (!certeza) { certeza = true; text = "Encerrar mesmo?" } else maq.ponte.pede("/fechar", "id" to id, falhou = ::avisa) { fechar() } } }, principal(a, "Enviar") { val x = campo.texto; campo.limpa(); manda(x, "Enter") })))
        busca(vez)
    }
}
