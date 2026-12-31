package br.kr.controle

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.*
import android.widget.*
import com.google.android.material.loadingindicator.LoadingIndicator

class MainActivity : Activity() {
    private lateinit var aj: Ajustes
    private lateinit var lig: Ligacao
    private lateinit var toque: Toque
    private lateinit var aviso: TextoVivo
    private lateinit var ponto: LoadingIndicator
    private lateinit var chip: LinearLayout
    private lateinit var roda: Roda
    private lateinit var lupa: Placa
    private lateinit var rolo: Rolo
    private lateinit var abertos: Abertos
    private lateinit var area: FrameLayout
    private val deitado get() = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    private lateinit var teclas: Tira
    /** O que some enquanto o teclado do celular está aberto. */
    private var embaixo = listOf<View>()
    private lateinit var raiz: FrameLayout
    private var painel: Folha? = null
    private lateinit var falha: LinearLayout
    private lateinit var falhaTexto: TextoVivo
    private lateinit var falhaBotao: Placa
    private lateinit var caixa: LinearLayout
    private lateinit var campo: EditText
    private val presas = linkedSetOf<Int>()
    private val botaoPreso = HashMap<Int, Placa>()
    private var estado = Ligacao.INDO
    private var ligada = false
    private val m get() = aj.maquinas[aj.atual]

    private fun forma(cor: Int, raio: Int = 14) = GradientDrawable().apply { setColor(cor); cornerRadius = raio.dp.toFloat() }
    private fun botao(s: String, fn: (View) -> Unit) = Placa(this, s).apply { setOnClickListener(fn) }
    private fun icone(r: Int, nome: String, fn: () -> Unit) = ImageView(this).apply { setImageResource(r); contentDescription = nome; setPadding(11.dp, 11.dp, 11.dp, 11.dp); layoutParams = lp(44.dp, 44.dp, dir = 0); setOnClickListener { fn() } }
    private fun lp(w: Int, h: Int, peso: Float = 0f, dir: Int = 6) = LinearLayout.LayoutParams(w, h, peso).apply { marginEnd = dir.dp }
    private fun fila(vararg v: View) = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; v.forEach { addView(it, it.layoutParams ?: lp(-2, 44.dp)) } }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        aj = Ajustes(this); Sente.prepara(this, aj); Tom.DESTAQUE = m.cor
        toque = Toque(this, aj, { lig.rfb.takeIf { estado == Ligacao.LIGADO } }, ::digita, ::tecla, { rodar(m.gestos[it]) }, ::dividiu, { rolo })
        rolo = Rolo({ m.ponte }, aj) { v, mais -> toque.degrau(v, mais) }
        abertos = Abertos(this, { m }, { t, v -> abrir(t, *v); painel!! }, ::fechar, ::rodar) { rodar(m.janelas) }
        lig = Ligacao(applicationContext, toque, ::mudou)
        roda = Roda(this, { rolo }, { toque.doMeio() })
        lupa = Placa(this, "").icone(R.drawable.ic_zoom_in, 20).apply { contentDescription = "Ampliar"; minHeight = 0; setOnClickListener { toque.lupa(); aceso = toque.ampliado } }

        // Situação da conexão: aparece por cima do touchpad só quando há o que dizer.
        ponto = LoadingIndicator(this).apply { setIndicatorSize(24.dp); setContainerWidth(24.dp); setContainerHeight(24.dp); setIndicatorColor(Tom.AMBAR) }
        aviso = TextoVivo(this).apply { textSize = 13f; setTextColor(Tom.TINTA); isSingleLine = true }
        chip = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = forma(0xF0202B2F.toInt(), 18); setPadding(12.dp, 7.dp, 14.dp, 7.dp); addView(ponto, lp(24.dp, 24.dp, dir = 7)); addView(aviso) }
        falhaTexto = TextoVivo(this).apply { textSize = 19f; setTextColor(Tom.TINTA); gravity = Gravity.CENTER; setPadding(0, 0, 0, 18.dp) }
        falhaBotao = principal(this, "") {}
        falha = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(0xF0151D20.toInt()); isClickable = true; visibility = View.GONE; setPadding(24.dp, 0, 24.dp, 0)
            addView(falhaTexto); addView(falhaBotao, LinearLayout.LayoutParams(-2, 56.dp)) }
        area = FrameLayout(this).apply { background = forma(Tom.POCO, 18); clipToOutline = true; addView(toque); addView(lupa, FrameLayout.LayoutParams(44.dp, 44.dp, Gravity.TOP or Gravity.END)); addView(chip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = 10.dp }) }

        // PromptBar: texto longo ou ditado, com o envio dentro da própria barra.
        campo = EditText(this).apply { hint = "Escreva ou dite um pedido"; textSize = 16f; setTextColor(Tom.TINTA); setHintTextColor(Tom.APAGADO); maxLines = 4; background = null
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            setPadding(12.dp, 10.dp, 8.dp, 10.dp); layoutParams = lp(0, -2, 1f) }
        caixa = fila(campo, botao("Só digitar") { mandarTexto(false) }.apply { textSize = 13f; layoutParams = lp(-2, 48.dp) }, botao("Enviar") { mandarTexto(true) }.apply { cor = Tom.AMARELO; som = Sente::confirma; layoutParams = lp(-2, 48.dp, dir = 0) }).apply { background = forma(Tom.TRILHO, 18); setPadding(6.dp, 6.dp, 6.dp, 6.dp); visibility = View.GONE }

        fun presa(nome: String, k: Int) = botao(nome) { if (!presas.remove(k)) presas += k; pintarPresas() }.also { botaoPreso[k] = it }
        // Só aparece com o teclado do celular aberto: o que ele não tem.
        teclas = Tira(this).apply { visibility = View.GONE }
        listOf(solta("Esc", Teclas.ESC).apply { tinta = Tom.VERMELHO; som = Sente::cancela }, solta("Tab", Teclas.TAB), presa("Ctrl", Teclas.CTRL), presa("Alt", Teclas.ALT), presa("Cmd", Teclas.SUPER), presa("Shift", Teclas.SHIFT)).forEach { teclas.fila.addView(it, lp(-2, 48.dp)) }
        teclas.fila.addView(setas(), lp(104.dp, 52.dp))
        listOf("Home" to 0xff50, "End" to 0xff57, "Del" to 0xffff).forEach { (n, k) -> teclas.fila.addView(solta(n, k), lp(-2, 48.dp)) }

        raiz = FrameLayout(this).apply { setBackgroundColor(Tom.FUNDO)
            setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout()); v.setPadding(s.left, s.top, s.right, s.bottom)
                digitando = i.isVisible(WindowInsets.Type.ime()); arrumarTeclado(); WindowInsets.CONSUMED } }
        window.setDecorFitsSystemWindows(false)
        setContentView(raiz); montar()
        toque.tela = aj.tela; arrumarMaquina()
    }
    private var digitando = false
    private var chaveTela: Chave? = null
    private fun arrumarTeclado() {
        teclas.visibility = if (digitando && caixa.visibility == View.GONE) View.VISIBLE else View.GONE
        embaixo.forEach { it.visibility = if (digitando) View.GONE else View.VISIBLE }
    }
    private fun solta(nome: String, k: Int) = botao(nome) {}.apply { repete = { tecla(k) } }
    private fun setas() = Setas(this) { tecla(0xff51 + it) }
    private fun seletor() = Segmentos(this, aj.maquinas.map { it.nome }, aj.atual, listOf(R.drawable.logo_apple, if ("cachy" in aj.maquinas[1].nome.lowercase()) R.drawable.logo_cachyos else R.drawable.ic_monitor)) { aj.atual = it; trocar() }
    private fun verTela() = Chave(this, "Tela", aj.tela, R.drawable.ic_monitor) { aj.tela = it; toque.tela = it; lupa.aceso = false; lig.rfb?.ver(it) }
    private fun nav(r: Int, nome: String, fn: () -> Unit) = botao(nome) { fn() }.icone(r)
    private fun mouse(nome: String, b: Int) = Placa(this, nome).apply { textSize = 13f; setPadding(4.dp, 0, 4.dp, 0); som = Sente::clique; aoApertar = { toque.segura(b, it) } }

    /** Em pé: tudo que se repete fica no alcance do polegar. Deitado: teclas de um lado, mouse do outro. */
    private fun montar() {
        fun tira(v: View) { (v.parent as? ViewGroup)?.removeView(v) }
        listOf(area, roda, falha, caixa, teclas).forEach(::tira); raiz.removeAllViews()
        val esc = solta("Esc", Teclas.ESC).apply { tinta = Tom.VERMELHO; som = Sente::cancela }
        val enter = solta("Enter", Teclas.ENTER).apply { cor = Tom.AMARELO; som = Sente::confirma }
        val apaga = Placa(this, "").icone(R.drawable.ic_delete).apply { contentDescription = "Apagar"; repete = { tecla(Teclas.APAGA) } }
        val navs = listOf(nav(R.drawable.ic_keyboard, "Teclado") { toque.teclado(true) }, nav(R.drawable.ic_message_square_text, "Escrever") { abrirTexto() }, nav(R.drawable.ic_layout_grid, "Atalhos") { menu() }, nav(R.drawable.ic_app_window, "Abertos") { abertos.mostra() })
        window.insetsController?.let { if (deitado) { it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; it.hide(WindowInsets.Type.statusBars()) } else it.show(WindowInsets.Type.statusBars()) }
        val tudo = LinearLayout(this).apply { clipChildren = false }
        if (deitado) {
            fun coluna(vararg v: View) = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; v.forEach { addView(it, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 3.dp; bottomMargin = 3.dp }) } }
            val a = coluna(esc, navs[0], navs[1], navs[2], navs[3], enter).apply { setPadding(8.dp, 4.dp, 8.dp, 4.dp) }
            val b = coluna(roda, setas(), mouse("Esquerdo", 1), mouse("Direito", 4)).apply { setPadding(8.dp, 4.dp, 8.dp, 4.dp); (roda.layoutParams as LinearLayout.LayoutParams).weight = 1.9f }
            val centro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(area, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = 6.dp; bottomMargin = 6.dp }); addView(caixa); addView(teclas) }
            val lados = listOf(a, b).let { if (aj.canhoto) it.reversed() else it }
            tudo.addView(lados[0], LinearLayout.LayoutParams(if (lados[0] === a) 86.dp else 92.dp, -1)); tudo.addView(centro, LinearLayout.LayoutParams(0, -1, 1f)); tudo.addView(lados[1], LinearLayout.LayoutParams(if (lados[1] === a) 86.dp else 92.dp, -1))
            embaixo = listOf(a, b)
        } else {
            tudo.orientation = LinearLayout.VERTICAL
            val margem = 8.dp
            fun linha(alt: Int, vararg v: Pair<View, Float>) = Grupo(this).apply { v.forEach { (x, peso) -> addView(x, LinearLayout.LayoutParams(0, alt.dp, peso)) }; tudo.addView(this, LinearLayout.LayoutParams(-1, -2).apply { setMargins(margem, 6.dp, margem, 0) }) }
            tudo.addView(fila(seletor().apply { layoutParams = lp(0, 48.dp, 1f, 14) }, verTela().also { chaveTela = it }.apply { layoutParams = lp(-2, 48.dp, dir = 6) }, icone(R.drawable.ic_sliders_horizontal, "Ajustes") { ajustes() }).apply { setPadding(8.dp, 6.dp, 4.dp, 6.dp) })
            area.addView(roda, 1, FrameLayout.LayoutParams(46.dp, -1, Gravity.BOTTOM or if (aj.canhoto) Gravity.START else Gravity.END).apply { setMargins(4.dp, 6.dp, 4.dp, 6.dp) })
            tudo.addView(area, LinearLayout.LayoutParams(-1, 0, 1f).apply { marginStart = margem; marginEnd = margem })
            val botoes = if (aj.canhoto) arrayOf(mouse("Direito", 4) to 1f, mouse("Esquerdo", 1) to 1.7f) else arrayOf(mouse("Esquerdo", 1) to 1.7f, mouse("Direito", 4) to 1f)
            embaixo = listOf(linha(50, *botoes), linha(56, esc to 1f, solta("Tab", Teclas.TAB) to 1f, setas() to 1.9f, apaga to 1f, enter to 1.35f), linha(60, *navs.map { it to 1f }.toTypedArray()).apply { (layoutParams as LinearLayout.LayoutParams).bottomMargin = 8.dp })
            tudo.addView(caixa, LinearLayout.LayoutParams(-1, -2).apply { setMargins(margem, 8.dp, margem, 8.dp) }); tudo.addView(teclas, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8.dp })
        }
        area.addView(falha, FrameLayout.LayoutParams(-1, -1))
        raiz.addView(tudo); arrumarTeclado()
    }
    private fun dividiu(corte: Int) { area.post {
        if (roda.parent === area) (roda.layoutParams as FrameLayout.LayoutParams).let { it.height = (area.height - corte - 12.dp).coerceAtLeast(60.dp); roda.layoutParams = it }
        lupa.visibility = if (aj.tela) View.VISIBLE else View.GONE
        (lupa.layoutParams as FrameLayout.LayoutParams).let { it.topMargin = if (corte > 0) corte - 52.dp else 8.dp; it.marginEnd = 8.dp; lupa.layoutParams = it }
    } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); montar() }

    /** Botões de volume do celular mandam no computador. */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val sobe = e.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if ((!sobe && e.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) || estado != Ligacao.LIGADO || m.volume == 2) return super.dispatchKeyEvent(e)
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (m.volume == 0) { Sente.passo(); rodar(if (sobe) "volup" else "voldown"); dizer(if (sobe) "Volume do ${m.nome} +" else "Volume do ${m.nome} −") }
            else { Sente.passo(); rolo.solta(0f, if (sobe) -420f else 420f) }
        }
        return true
    }
    private val sumir = Runnable { chip.animate().alpha(0f).setDuration(220).start() }
    private fun dizer(s: String, fica: Boolean = false) { chip.removeCallbacks(sumir); chip.animate().cancel(); chip.alpha = 1f; aviso.mostra(s); if (!fica) chip.postDelayed(sumir, 1300) }
    private fun abrirTexto() { val abre = caixa.visibility == View.GONE; caixa.visibility = if (abre) View.VISIBLE else View.GONE; val t = getSystemService(android.view.inputmethod.InputMethodManager::class.java); if (abre) { campo.requestFocus(); t.showSoftInput(campo, 0) } else t.hideSoftInputFromWindow(campo.windowToken, 0) }
    @Deprecated("O gesto novo não chega aqui em todas as versões") override fun onBackPressed() { if (caixa.visibility == View.VISIBLE) abrirTexto() else @Suppress("DEPRECATION") super.onBackPressed() }
    override fun onStart() { super.onStart(); ligada = true; conectar(); atualiza.procura { v, u -> oferecer(v, u) } }
    override fun onStop() { super.onStop(); ligada = false; painel?.let { if (isFinishing) it.dismiss() }; toque.soltarTudo(); lig.parar(); aj.maquinas.forEach { it.ponte.desliga() } }

    private val atualiza by lazy { Atualiza(this, BuildConfig.REPO, "Controle.apk") }
    private fun oferecer(v: String, url: String) { if (painel?.isShowing != true && !isFinishing) { val d = nota("Seus computadores e atalhos continuam como estão."); abrir("Controle ${v.removePrefix("v")} disponível", d, principal("Atualizar") { atualiza.instala(url) { d.text = it } }, item("Depois") { fechar() }) } }
    private fun conectar() { if (!ligada) return; mudou(Ligacao.INDO, "Conectando…"); aj.maquinas.forEach { if (it !== m) it.ponte.desliga() }; lig.ligar(m) { aj.tela } }
    private fun trocar() { presas.clear(); toque.soltarTudo(); toque.tamanho(0, 0); Tom.DESTAQUE = m.cor; toque.cores(); chaveTela?.por(aj.tela); lupa.aceso = toque.ampliado; arrumarMaquina(); conectar() }
    private fun arrumarMaquina() {
        botaoPreso[Teclas.SUPER]?.text = if (m.pc) "Super" else "Cmd"; botaoPreso[Teclas.ALT]?.text = if (m.pc) "Alt" else "Option"
        pintarPresas()
    }
    private fun pintarPresas() = botaoPreso.forEach { (k, v) -> v.aceso = k in presas }

    private fun mudou(e: Int, s: String) {
        if (e != estado) { if (e == Ligacao.LIGADO) Sente.conectou() else if (e != Ligacao.INDO) Sente.falhou(); if (e == Ligacao.LIGADO) m.ponte.liga() else m.ponte.desliga() }
        estado = e; dizer(if (e == Ligacao.INDO) "${m.nome}: ${s.replaceFirstChar(Char::lowercase)}" else "${m.nome}: $s", e != Ligacao.LIGADO); aviso.brilha = e == Ligacao.INDO
        ponto.visibility = if (e == Ligacao.INDO) View.VISIBLE else View.GONE
        chip.visibility = if (e == Ligacao.LIGADO || e == Ligacao.INDO) View.VISIBLE else View.GONE
        falha.visibility = if (e == Ligacao.LIGADO || e == Ligacao.INDO) View.GONE else View.VISIBLE
        falhaTexto.mostra(s)
        val (t, fn) = when {
            e == Ligacao.SENHA -> "Entrar" to { entrar() }
            e == Ligacao.CERTIFICADO -> "Ver opções" to { certificado() }
            !lig.vpn() -> "Abrir o Tailscale" to { packageManager.getLaunchIntentForPackage("com.tailscale.ipn")?.let(::startActivity); Unit }
            else -> "Tentar agora" to { conectar() }
        }
        falhaBotao.text = t; falhaBotao.setOnClickListener { fn() }
    }

    // ---- teclas
    private fun real(k: Int) = if (k == Teclas.SUPER) m.comando else k
    private fun aperta(ks: List<Int>) { val r = lig.rfb ?: return; if (estado != Ligacao.LIGADO) return; ks.forEach { r.tecla(real(it), true) }; ks.reversed().forEach { r.tecla(real(it), false) } }
    private fun tecla(k: Int) { aperta(presas + k); soltar() }
    private operator fun Set<Int>.plus(k: Int) = toList() + k
    private fun soltar() { if (presas.isNotEmpty()) { presas.clear(); pintarPresas() } }
    private fun digita(s: String) {
        if (presas.isNotEmpty() && s.isNotEmpty()) { tecla(Teclas.simbolo(s.lowercase().codePointAt(0))); return }
        for ((k, maiuscula) in Teclas.texto(s, m.pc)) aperta(if (maiuscula) listOf(Teclas.SHIFT, k) else listOf(k))
    }
    private fun mandarTexto(enviar: Boolean) {
        if (estado != Ligacao.LIGADO) { Toast.makeText(this, "Ainda não está conectado", Toast.LENGTH_SHORT).show(); return }
        // Quebra de linha no meio não pode virar envio antes da hora: vira espaço.
        digita(campo.text.toString().replace(Regex("\\s*\\n\\s*"), " "))
        if (enviar) { lig.rfb?.esperar(120); aperta(listOf(Teclas.ENTER)) }
        campo.setText("")
    }
    private fun rodar(acao: String) {
        if (estado != Ligacao.LIGADO) { Toast.makeText(this, "Ainda não está conectado", Toast.LENGTH_SHORT).show(); return }
        try { for (p in Teclas.atalho(acao)) when (p) { is Teclas.Combo -> aperta(p.teclas); is Teclas.Escreve -> digita(p.texto); is Teclas.Pausa -> lig.rfb?.esperar(p.ms) } }
        catch (e: IllegalArgumentException) { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() }
    }

    // ---- painéis
    private fun menu() {
        val lista = m.atalhos
        fun do_(g: Int) = lista.withIndex().filter { Maquina.grupo(it.value.first, it.value.second) == g }
        fun tile(x: IndexedValue<Pair<String, String>>) = botao(x.value.first) { fechar(); rodar(x.value.second) }.icone(Maquina.icone(x.value.first, m.pc), 24).apply { setOnLongClickListener { editar(x.index); true } }
        val recados = Tira(this).apply { setPadding(0, 0, 0, 0) }
        do_(1).forEach { x -> recados.fila.addView(botao(x.value.first) { fechar(); rodar(x.value.second) }.apply { setOnLongClickListener { editar(x.index); true } }, lp(-2, 48.dp)) }
        val v = mutableListOf<View>()
        if (deitado) v += fila(seletor().apply { layoutParams = lp(0, 48.dp, 1f, 14) }, verTela().apply { layoutParams = lp(-2, 48.dp, dir = 6) }, icone(R.drawable.ic_sliders_horizontal, "Ajustes") { ajustes() })
        v += grade(this, do_(0).map(::tile)); v += nota("Mandar para o agente"); v += recados
        v += nota("No computador"); v += grade(this, do_(2).map(::tile) + botao("Novo") { editar(-1) }.icone(R.drawable.ic_plus, 24))
        do_(3).takeIf { it.isNotEmpty() }?.let { v += nota("Som"); v += grade(this, it.map(::tile)) }
        abrir("Atalhos do ${m.nome}", *v.toTypedArray())
    }
    private fun abrir(titulo: String, vararg v: View) { painel?.dismiss(); painel = Folha(this, titulo, *v).apply { show() } }
    private fun fechar() { painel?.fechar(); painel = null }
    private fun campoDe(dica: String, valor: String, tipo: Int = InputType.TYPE_CLASS_TEXT) = Campo(this, dica, valor, tipo)
    private fun nota(s: String) = TextView(this).apply { text = s; textSize = 13f; setTextColor(Tom.APAGADO) }
    private fun item(s: String, fn: () -> Unit) = botao(s) { fn() }.apply { gravity = Gravity.CENTER_VERTICAL or Gravity.START; textAlignment = View.TEXT_ALIGNMENT_VIEW_START; minimumHeight = 52.dp; setPadding(16.dp, 0, 16.dp, 0) }
    private fun principal(s: String, fn: () -> Unit) = principal(this, s, fn)

    private fun entrar() {
        val nome = campoDe("Nome", m.nome); val ip = campoDe("Endereço no Tailscale (100.x.x.x)", m.ip); val u = campoDe("Usuário", m.usuario)
        val s = campoDe(if (m.senha == null) "Senha da tela remota" else "Senha (vazio mantém a atual)", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        abrir("Entrar no ${m.nome}", nome, ip, u, s, principal("Conectar") { val novo = nome.texto.trim().ifEmpty { m.nome }; val mudou = novo != m.nome; m.nome = novo; m.ip = ip.texto.trim(); m.usuario = u.texto.trim(); if (s.texto.isNotEmpty()) m.senha = s.texto; fechar(); if (mudou) montar(); conectar() })
    }
    private fun certificado() = abrir("O certificado do ${m.nome} mudou", nota("Isso é normal só se você trocou o certificado ou reinstalou o sistema. Se não foi você, não continue."),
        principal("Não continuar") { fechar() }, item("Fui eu, confiar no novo") { m.certificado = null; fechar(); conectar() })
    private fun ajustes() {
        val v = mutableListOf<View>(nota("Velocidade do cursor"), regua(this, "Velocidade do cursor", .6f, 4f, aj.rapidez) { aj.rapidez = it },
            nota("Velocidade da rolagem"), regua(this, "Velocidade da rolagem", .8f, 5f, aj.rolagem) { aj.rolagem = it },
            nota("Botões de volume do celular"), (if (m.pc) listOf("Som do PC", "Rolar", "Normal") else listOf("Rolar", "Normal")).let { o -> val d = 3 - o.size; Segmentos(this, o, (m.volume - d).coerceAtLeast(0)) { m.volume = it + d } }.apply { minimumHeight = 48.dp },
            Chave(this, "Inverter a rolagem", aj.inverte) { aj.inverte = it }, Chave(this, "Rodinha do lado esquerdo", aj.canhoto) { aj.canhoto = it; fechar(); montar() },
            Chave(this, "Sons", aj.som) { aj.som = it; Sente.som = it }, Chave(this, "Vibração", aj.vibra) { aj.vibra = it; Sente.vibra = it },
            item("Login do ${m.nome}") { entrar() },
            item("Restaurar atalhos do ${m.nome}") { m.atalhos = (if (m.pc) Maquina.PC else Maquina.MAC).lines().map { it.split('\t').let { p -> p[0] to p[1] } }; arrumarMaquina(); fechar() },
            item("Versão ${BuildConfig.VERSION_NAME}: procurar atualização") { fechar(); dizer("Procurando atualização…"); atualiza.procura(true) { v, u -> if (v.isEmpty()) dizer("Você já está na mais nova") else oferecer(v, u) } },
            item("Abrir o Tailscale") { fechar(); packageManager.getLaunchIntentForPackage("com.tailscale.ipn")?.let(::startActivity) })
        if (!m.pc) { val k = intArrayOf(Teclas.SUPER, 0xffe7, Teclas.ALT); v += nota("Command enviado como (mude se Cmd não funcionar)"); v += Segmentos(this, listOf("Super", "Meta", "Alt"), k.indexOf(m.comando).coerceAtLeast(0)) { m.comando = k[it] }.apply { minimumHeight = 48.dp } }
        abrir("Ajustes", *v.toTypedArray())
    }
    private fun editar(i: Int) {
        val lista = m.atalhos; val a = lista.getOrNull(i)
        val nome = campoDe("Nome", a?.first ?: ""); val acao = campoDe("Teclas", a?.second ?: "")
        val v = mutableListOf<View>(nome, acao, nota("Separe os passos com ponto e vírgula. Texto entre aspas simples, pausas em milissegundos.\nEx.: ${if (m.pc) "super+return; 1200; 'codex'; return" else "cmd+space; 400; 'Notas'; return"}"), principal("Salvar") {
            val novo = nome.texto.trim().replace('\t', ' ') to acao.texto.trim().replace(Regex("[\t\n]"), " ")
            try { require(novo.first.isNotEmpty() && Teclas.atalho(novo.second).isNotEmpty()) { "Preencha o nome e as teclas" }; m.atalhos = if (a == null) lista + novo else lista.mapIndexed { k, x -> if (k == i) novo else x }; arrumarMaquina(); fechar() }
            catch (e: IllegalArgumentException) { Toast.makeText(this, e.message, Toast.LENGTH_LONG).show() }
        })
        if (a != null) v += item("Apagar atalho") { m.atalhos = lista.filterIndexed { k, _ -> k != i }; arrumarMaquina(); fechar() }
        abrir(if (a == null) "Novo atalho" else "Editar atalho", *v.toTypedArray())
    }
}
