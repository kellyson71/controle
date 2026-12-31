package br.kr.controle

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class Maquina(val id: String, private val nomePadrao: String, val pc: Boolean, private val a: Ajustes) {
    var nome get() = a.p.getString("$id.nome", nomePadrao)!!; set(v) = a.p.edit().putString("$id.nome", v).apply()
    var ip get() = a.p.getString("$id.ip", "")!!; set(v) = a.p.edit().putString("$id.ip", v).apply()
    var usuario get() = a.p.getString("$id.usuario", "")!!; set(v) = a.p.edit().putString("$id.usuario", v).apply()
    /** Senha fixa, que veio de pessoal.properties (fora do git). A digitada no app vale mais, até ser recusada. */
    private val fixa get() = a.abrir(a.p.getString("$id.fixa", null))
    /** A compilação pessoal deixa os dados guardados e cifrados; a versão pública, que vem depois por atualização, encontra tudo aqui. */
    fun semear(dados: String) {
        if (dados.isEmpty()) return
        val (n, i, u, s) = dados.split('\n'); val marca = dados.hashCode(); if (a.p.getInt("$id.semente", 0) == marca) return
        a.p.edit().putString("$id.nome", n).putString("$id.ip", i).putString("$id.usuario", u).putString("$id.fixa", a.fechar(s)).putInt("$id.semente", marca).apply()
    }
    fun recusada(): Boolean { val era = senha; if (fixa == null || era == fixa) return false; senha = null; return true }
    val ponte by lazy { Ponte(this) }
    var chave get() = a.abrir(a.p.getString("$id.ponte", null)); set(v) = a.p.edit().putString("$id.ponte", v?.let(a::fechar)).apply()
    var senha get() = a.abrir(a.p.getString("$id.senha", null)) ?: fixa; set(v) = a.p.edit().putString("$id.senha", v?.let(a::fechar)).apply()
    var certificado get() = a.p.getString("$id.cert", null); set(v) = a.p.edit().putString("$id.cert", v).apply()
    /** Tecla que o Mac entende como Command. */
    var comando get() = a.p.getInt("$id.cmd", Teclas.SUPER); set(v) = a.p.edit().putInt("$id.cmd", v).apply()
    /** O que os botões de volume do celular fazem: 0 volume do computador, 1 rolagem, 2 volume do celular. */
    var volume get() = a.p.getInt("$id.volume", if (pc) 0 else 1); set(v) = a.p.edit().putInt("$id.volume", v).apply()
    val cor get() = if (pc) Tom.CACHY else Tom.MAC
    /** Placas de rede, aprendidas quando está ligado: é por elas que o outro computador o acorda. */
    var macs get() = a.p.getString("$id.macs", "")!!.split(' ').filter { it.isNotEmpty() }; set(v) = a.p.edit().putString("$id.macs", v.joinToString(" ")).apply()
    /** Último agente usado em "Rodar um pedido". */
    var agente get() = a.p.getString("$id.agente", "")!!; set(v) = a.p.edit().putString("$id.agente", v).apply()
    val outra get() = a.maquinas.first { it !== this }
    fun acorda(falhou: (String) -> Unit, deu: () -> Unit) = outra.ponte.pede("/acordar", "macs" to org.json.JSONArray(macs), falhou = falhou) { deu() }
    val gestos get() = if (pc) listOf("ctrl+super+right", "super+tab", "ctrl+super+left", "super+tab") else listOf("ctrl+right", "ctrl+up", "ctrl+left", "ctrl+down")
    val janelas get() = gestos[1]
    var atalhos: List<Pair<String, String>>
        get() = (a.p.getString("$id.atalhos", null) ?: if (pc) PC else MAC).lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.filter { "${it.first}\t${it.second}" !in RECADOS.lines() }
        set(v) = a.p.edit().putString("$id.atalhos", v.joinToString("\n") { "${it.first}\t${it.second}" }).apply()

    companion object {
        private const val AGENTE = "Trocar modo\tshift+tab\nInterromper\tctrl+c"
        /** Vinham prontos até a 1.1; o dono não quis. Somem também de quem já os tinha salvos. */
        private const val RECADOS = "Continua\t'continua'; return\nPode fazer\t'pode fazer'; return\nTesta tudo\t'testa tudo e me diz o que falhou'; return\nExplica simples\t'me explica de um jeito simples'; return\nResume\t'resume o que foi feito e o que falta'; return"
        const val MAC = "Claude\tcmd+space; 400; 'Claude.app'; 600; return\nClaude Code\tcmd+space; 400; 'iTerm'; 600; return; 1500; cmd+n; 900; 'claude'; return\n" +
            "Codex\tcmd+space; 400; 'iTerm'; 600; return; 1500; cmd+n; 900; 'codex'; return\nChatGPT\tcmd+space; 400; 'ChatGPT.app'; 600; return\n$AGENTE\n" +
            "Buscar\tcmd+space\nTrocar app\tcmd+tab\nTela cheia\tctrl+cmd+f\nPrint\tcmd+shift+5\nCopiar\tcmd+c\nColar\tcmd+v\nDesfazer\tcmd+z\nFechar\tcmd+w"
        const val PC = "Claude Code\tsuper+return; 1200; 'claude'; return\nCodex\tsuper+return; 1200; 'codex'; return\nTerminal\tsuper+return\nNavegador\tsuper+w\n$AGENTE\n" +
            "Buscar\tsuper\nTela cheia\tsuper+f\nPrint\tsuper+shift+s\nCopiar\tctrl+c\nColar\tctrl+v\nColar no terminal\tctrl+shift+v\nDesfazer\tctrl+z\nFechar\tsuper+q\nBloquear\tsuper+l\nVoltar faixa\tprev\nTocar\tplay\nPróxima\tnext\nMudo\tmute"
        private val LOGOS = mapOf("claude" to R.drawable.logo_claude, "claude code" to R.drawable.logo_claude_code, "codex" to R.drawable.logo_codex, "chatgpt" to R.drawable.logo_openai, "iterm" to R.drawable.logo_iterm)
        private val ICONES = mapOf("nova aba" to R.drawable.ic_plus, "nova conversa" to R.drawable.ic_plus, "nova janela" to R.drawable.ic_plus, "recarregar" to R.drawable.ic_refresh_cw, "voltar" to R.drawable.ic_chevron_left, "aceitar" to R.drawable.ic_corner_down_left, "endereço" to R.drawable.ic_globe, "fechar aba" to R.drawable.ic_x, "reabrir aba" to R.drawable.ic_undo_2, "próxima aba" to R.drawable.ic_arrow_right_left, "abrir arquivo" to R.drawable.ic_folder, "subir pasta" to R.drawable.ic_folder, "agente" to R.drawable.ic_message_square_text, "comandos" to R.drawable.ic_layout_grid, "buscar em tudo" to R.drawable.ic_search, "ir para" to R.drawable.ic_search, "surdo" to R.drawable.ic_volume_x,
            "trocar modo" to R.drawable.ic_shuffle, "parar" to R.drawable.ic_circle_stop, "interromper" to R.drawable.ic_ban, "tela cheia" to R.drawable.ic_maximize, "print" to R.drawable.ic_camera, "bloquear" to R.drawable.ic_lock,
            "voltar faixa" to R.drawable.ic_skip_back, "tocar" to R.drawable.ic_play, "próxima" to R.drawable.ic_skip_forward, "mudo" to R.drawable.ic_volume_x, "buscar" to R.drawable.ic_search, "trocar app" to R.drawable.ic_arrow_right_left,
            "janelas" to R.drawable.ic_app_window, "copiar" to R.drawable.ic_copy, "colar" to R.drawable.ic_clipboard_paste, "colar no terminal" to R.drawable.ic_clipboard_list, "desfazer" to R.drawable.ic_undo_2, "fechar" to R.drawable.ic_x)
        /** 0 abrir, 1 recado para o agente, 2 controle, 3 som. */
        fun grupo(nome: String, acao: String): Int { val n = nome.lowercase(); return if (n in LOGOS || n == "terminal" || n == "navegador") 0 else if (Regex("'[^']*'; *(return|enter)").matches(acao)) 1 else if (acao in setOf("prev", "play", "next", "mute", "volup", "voldown")) 3 else 2 }
        fun icone(nome: String, pc: Boolean): Int { val n = nome.lowercase(); return LOGOS[n] ?: ICONES[n] ?: when { n == "terminal" -> if (pc) R.drawable.logo_kitty else R.drawable.logo_iterm; n == "navegador" -> R.drawable.logo_chrome; n.startsWith("área") -> R.drawable.ic_layers; else -> R.drawable.ic_mouse_pointer_click } }
    }
}

class Ajustes(c: Context) {
    val p = c.getSharedPreferences("controle", Context.MODE_PRIVATE)
    val maquinas = listOf(Maquina("mac", "Mac", false, this), Maquina("pc", "Linux", true, this))
    init { maquinas[0].semear(BuildConfig.MAC); maquinas[1].semear(BuildConfig.PC) }
    var atual get() = p.getInt("atual", 0).coerceIn(0, 1); set(v) = p.edit().putInt("atual", v).apply()
    var tela get() = p.getBoolean("tela", false); set(v) = p.edit().putBoolean("tela", v).apply()
    /** Inverte rodinha e dois dedos. */
    var inverte get() = p.getBoolean("inverte", false); set(v) = p.edit().putBoolean("inverte", v).apply()
    var rolagem get() = p.getFloat("rolagem", 2.2f); set(v) = p.edit().putFloat("rolagem", v).apply()
    var canhoto get() = p.getBoolean("canhoto", false); set(v) = p.edit().putBoolean("canhoto", v).apply()
    var som get() = p.getBoolean("som", true); set(v) = p.edit().putBoolean("som", v).apply()
    var vibra get() = p.getBoolean("vibra", true); set(v) = p.edit().putBoolean("vibra", v).apply()
    var rapidez get() = p.getFloat("rapidez", 1.6f); set(v) = p.edit().putFloat("rapidez", v).apply()

    // A senha é cifrada com uma chave que não sai do aparelho.
    private fun chave(): SecretKey {
        val k = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (k.getKey("senhas", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("senhas", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    fun fechar(s: String): String { val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chave()) }; return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP) }
    fun abrir(s: String?): String? = try {
        s?.let { val b = Base64.decode(it, Base64.NO_WRAP); Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, chave(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12).decodeToString() }
    } catch (_: Exception) { null }
}
