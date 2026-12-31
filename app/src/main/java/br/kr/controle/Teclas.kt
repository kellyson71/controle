package br.kr.controle

/** Nomes de teclas, texto com acento e atalhos escritos como "super+Return; 900; 'claude'; Return". */
object Teclas {
    const val SHIFT = 0xffe1; const val CTRL = 0xffe3; const val ALT = 0xffe9; const val SUPER = 0xffeb
    const val ENTER = 0xff0d; const val APAGA = 0xff08; const val ESC = 0xff1b; const val TAB = 0xff09
    private val nomes = mapOf("return" to ENTER, "enter" to ENTER, "esc" to ESC, "tab" to TAB, "space" to 32, "backspace" to APAGA, "delete" to 0xffff,
        "left" to 0xff51, "up" to 0xff52, "right" to 0xff53, "down" to 0xff54, "home" to 0xff50, "end" to 0xff57, "pageup" to 0xff55, "pagedown" to 0xff56,
        "shift" to SHIFT, "ctrl" to CTRL, "alt" to ALT, "option" to ALT, "super" to SUPER, "cmd" to SUPER, "plus" to 43, "grave" to 96,
        "volup" to 0x1008ff13, "voldown" to 0x1008ff11, "mute" to 0x1008ff12, "play" to 0x1008ff14, "prev" to 0x1008ff16, "next" to 0x1008ff17, "brightup" to 0x1008ff02, "brightdown" to 0x1008ff03) + (1..12).associate { "f$it" to 0xffbd + it }
    // No PC (teclado ABNT2) o acento é uma tecla morta seguida da letra.
    private val mortas = mapOf('\u0300' to 0xfe50, '\u0301' to 0xfe51, '\u0302' to 0xfe52, '\u0303' to 0xfe53, '\u0308' to 0xfe57)

    fun simbolo(cp: Int) = when { cp == 10 -> ENTER; cp == 9 -> TAB; cp < 256 -> cp; else -> 0x1000000 or cp }

    /** Sequência de símbolos (já com maiúscula marcada) para um texto. */
    fun texto(s: String, pc: Boolean): List<Pair<Int, Boolean>> = buildList {
        for (cp in s.codePoints().toArray()) {
            val d = if (pc && cp > 127 && cp != 'ç'.code && cp != 'Ç'.code) java.text.Normalizer.normalize(String(Character.toChars(cp)), java.text.Normalizer.Form.NFD) else ""
            val morta = if (d.length == 2) mortas[d[1]] else null
            if (morta != null) { add(morta to false); add(d[0].code to d[0].isUpperCase()) } else add(simbolo(cp) to Character.isUpperCase(cp))
        }
    }

    sealed interface Passo
    data class Combo(val teclas: List<Int>) : Passo
    data class Escreve(val texto: String) : Passo
    data class Pausa(val ms: Long) : Passo

    fun atalho(s: String): List<Passo> {
        val partes = Regex("\\s*'[^']*'|[^;]+").findAll(s).map { it.value.trim() }.filter { it.isNotEmpty() }
        return partes.map { p ->
            when {
                p.startsWith("'") -> Escreve(p.trim('\''))
                p.length > 1 && p.all(Char::isDigit) -> Pausa(p.toLong().coerceAtMost(5000))
                else -> Combo(p.split('+').map { k -> val n = k.trim().lowercase(); nomes[n] ?: n.singleOrNull()?.code ?: throw IllegalArgumentException("Não conheço a tecla \"$k\"") })
            }
        }.toList()
    }
}
