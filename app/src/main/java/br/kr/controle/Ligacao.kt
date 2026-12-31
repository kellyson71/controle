package br.kr.controle

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import java.io.IOException

/** Pede ao Tailscale para ligar e espera um pouco. Chamar fora da tela principal. */
fun acordaVpn(c: Context) {
    val m = c.getSystemService(ConnectivityManager::class.java)
    @Suppress("DEPRECATION") fun no() = m.allNetworks.any { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    if (no()) return
    c.sendBroadcast(Intent("com.tailscale.ipn.CONNECT_VPN").setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver"))
    for (i in 0 until 40) { if (no()) return; Thread.sleep(150) }
}

/** Mantém uma conexão com a máquina escolhida e liga o Tailscale quando ele está desligado. */
class Ligacao(private val c: Context, private val tela: Tela, private val estado: (Int, String) -> Unit) {
    companion object { const val INDO = 0; const val LIGADO = 1; const val FALHA = 2; const val SENHA = 3; const val CERTIFICADO = 4 }
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var vez = 0
    @Volatile var rfb: Rfb? = null; private set

    fun vpn(): Boolean {
        val m = c.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION") return m.allNetworks.any { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }
    private fun ligarTailscale() = c.sendBroadcast(Intent("com.tailscale.ipn.CONNECT_VPN").setClassName("com.tailscale.ipn", "com.tailscale.ipn.IPNReceiver"))

    fun parar() { vez++; rfb?.fechar(); rfb = null }

    fun ligar(m: Maquina, imagem: () -> Boolean) {
        parar()
        val minha = vez
        fun diz(e: Int, s: String) = ui.post { if (minha == vez) estado(e, s) }
        val senha = m.senha
        if (senha.isNullOrEmpty() || m.ip.isEmpty()) { diz(SENHA, if (m.ip.isEmpty()) "Configure este computador" else "Falta a senha"); return }
        Thread({
            var falhas = 0
            while (minha == vez) {
                val r = Rfb(m.ip.substringBefore(':'), m.ip.substringAfter(':', "5900").toIntOrNull() ?: 5900, m.usuario, senha, m.certificado, { m.certificado = it }, tela)
                try {
                    if (!vpn()) {
                        diz(INDO, "Ligando o Tailscale…")
                        ligarTailscale()
                        for (i in 0 until 40) { if (vpn() || minha != vez) break; Thread.sleep(150) }
                    }
                    if (minha != vez) return@Thread
                    diz(INDO, "Conectando…")
                    rfb = r
                    r.conectar(4000)
                    if (minha != vez) { r.fechar(); return@Thread }
                    falhas = 0
                    diz(LIGADO, "Conectado")
                    if (imagem()) r.ver(true)
                    r.ler()
                } catch (e: SenhaErrada) { r.fechar(); if (minha == vez && m.recusada()) { ui.post { if (minha == vez) ligar(m, imagem) }; return@Thread }; diz(SENHA, e.message!!); return@Thread
                } catch (e: ChaveMudou) { r.fechar(); diz(CERTIFICADO, e.message!!); return@Thread
                } catch (e: Exception) {
                    r.fechar()
                    if (minha != vez) return@Thread
                    falhas++
                    diz(if (falhas > 1) FALHA else INDO, when {
                        !vpn() -> "O Tailscale está desligado"
                        e is java.net.SocketTimeoutException || e is java.net.ConnectException || e is java.net.NoRouteToHostException -> "${m.nome} não responde"
                        e is IOException -> "Conexão caiu. Tentando de novo…"
                        else -> e.message ?: "Falhou"
                    })
                    Thread.sleep(minOf(500L * falhas, 5000))
                }
            }
        }, "rfb").start()
    }
}
