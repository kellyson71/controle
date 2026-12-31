package br.kr.controle
import org.junit.Assert.*
import org.junit.Test
class TeclasTeste {
    @Test fun acentos() {
        assertEquals(listOf(0xfe53 to false, 'a'.code to false, 'O'.code to true), Teclas.texto("ãO", true))
        assertEquals(listOf(0xe3 to false, 0xe7 to false), Teclas.texto("ãç", false))
        assertEquals(listOf(0xe7 to false), Teclas.texto("ç", true))
    }
    @Test fun atalhos() {
        assertEquals(listOf(Teclas.Combo(listOf(Teclas.SUPER, Teclas.ENTER)), Teclas.Pausa(1200), Teclas.Escreve("a; b"), Teclas.Combo(listOf(Teclas.ENTER))), Teclas.atalho("super+return; 1200; 'a; b'; return"))
        assertEquals(listOf(Teclas.Combo(listOf('1'.code))), Teclas.atalho("1"))
        assertThrows(IllegalArgumentException::class.java) { Teclas.atalho("super+naoexiste") }
        for (l in (Maquina.MAC + "\n" + Maquina.PC).lines()) assertTrue(Teclas.atalho(l.split('\t')[1]).isNotEmpty())
    }
    @Test fun numeroFixo() { assertArrayEquals(byteArrayOf(0, 0, 1, 0), Rfb.fixo(java.math.BigInteger.valueOf(256), 4)); assertArrayEquals(byteArrayOf(-1, -1), Rfb.fixo(java.math.BigInteger.valueOf(65535), 2)) }
}
