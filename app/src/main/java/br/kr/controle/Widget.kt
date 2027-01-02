package br.kr.controle

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Os dois computadores na tela inicial: bateria, uso, música, print e energia, sem abrir o Controle.
 * Tocar num computador escolhe em qual os botões mexem. Sozinho, só se atualiza de meia em meia hora e se o Tailscale já estiver ligado.
 */
class Widget : AppWidgetProvider() {
    companion object {
        private const val CONFIRMA = 6000L
        private val ACOES = setOf("mac", "pc", "tocar", "anterior", "proxima", "print", "bloquear", "energia", "atualizar")
        fun temVpn(c: Context): Boolean { val m = c.getSystemService(ConnectivityManager::class.java); @Suppress("DEPRECATION") return m.allNetworks.any { m.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true } }
        private fun ids(c: Context) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, Widget::class.java))
        /** O aplicativo acabou de falar com o computador: aproveita o que ele já sabe. */
        fun soube(c: Context, m: Maquina, r: JSONObject) { if (ids(c).isNotEmpty()) { guarda(c, m, r); pinta(c) } }
        private fun p(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)
        private fun guarda(c: Context, m: Maquina, r: JSONObject?) = p(c).edit().apply {
            putBoolean("${m.id}.no", r != null); if (r != null) { putString("${m.id}.dados", JSONObject().apply { for (k in listOf("bateria", "carregando", "cpu", "musica", "artista", "tocando")) if (r.has(k)) put(k, r.get(k)) }.toString()); putLong("${m.id}.quando", System.currentTimeMillis()) }
        }.apply()
        private fun diz(c: Context, s: String, print: Uri? = null) { p(c).edit().putString("recado", s).putString("print", print?.toString()).apply(); pinta(c) }
        private fun hora() = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date())

        fun pinta(c: Context) { val g = AppWidgetManager.getInstance(c); val i = ids(c); if (i.isNotEmpty()) g.updateAppWidget(i, RemoteViews(mapOf(SizeF(160f, 40f) to faixa(c), SizeF(230f, 200f) to cheio(c)))) }
        private fun toque(c: Context, k: String): PendingIntent = PendingIntent.getBroadcast(c, 0, Intent(c, Widget::class.java).setAction(k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun tela(c: Context, n: Int, i: Intent): PendingIntent = PendingIntent.getActivity(c, n, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        private fun comum(c: Context, r: RemoteViews) {
            val s = p(c); val aj = Ajustes(c); val m = aj.maquinas[aj.atual]; val d = JSONObject(s.getString("${m.id}.dados", null) ?: "{}"); val no = s.getBoolean("${m.id}.no", false)
            for ((id, k) in listOf(R.id.w_tocar to "tocar", R.id.w_proxima to "proxima", R.id.w_print to "print", R.id.w_bloquear to "bloquear", R.id.w_energia to "energia")) r.setOnClickPendingIntent(id, toque(c, k))
            r.setImageViewResource(R.id.w_tocar, if (no && d.optBoolean("tocando")) R.drawable.ic_pause else R.drawable.ic_play)
            val certeza = System.currentTimeMillis() < s.getLong("certeza", 0)
            r.setImageViewResource(R.id.w_energia, if (!m.pc) R.drawable.ic_monitor_off else if (no) R.drawable.ic_moon else R.drawable.ic_power)
            r.setContentDescription(R.id.w_energia, if (!m.pc) "Apagar a tela do ${m.nome}" else if (!no) "Ligar o ${m.nome}" else if (certeza) "Confirmar: suspender o ${m.nome}" else "Suspender o ${m.nome}")
            r.setInt(R.id.w_energia, "setBackgroundResource", if (certeza) R.drawable.widget_certeza else R.drawable.widget_botao)
            val olho = c.packageManager.getLaunchIntentForPackage("br.kr.olho"); r.setViewVisibility(R.id.w_camera, if (olho == null) View.GONE else View.VISIBLE)
            if (olho != null) r.setOnClickPendingIntent(R.id.w_camera, tela(c, 2, olho))
        }
        private fun faixa(c: Context) = RemoteViews(c.packageName, R.layout.widget).also { comum(c, it) }
        private fun cheio(c: Context) = RemoteViews(c.packageName, R.layout.widget_cheio).also { r ->
            comum(c, r); val s = p(c); val aj = Ajustes(c); val vpn = temVpn(c)
            fun cartao(m: Maquina, fundo: Int, logo: Int, nome: Int, info: Int, barra: Int, figura: Int) {
                val d = JSONObject(s.getString("${m.id}.dados", null) ?: "{}"); val no = s.getBoolean("${m.id}.no", false)
                r.setInt(fundo, "setBackgroundResource", if (aj.maquinas[aj.atual] === m) R.drawable.widget_escolhido else R.drawable.widget_botao)
                r.setImageViewResource(logo, figura); r.setInt(logo, "setImageAlpha", if (no) 255 else 110); r.setTextViewText(nome, m.nome)
                r.setTextViewText(info, if (!no) (if (!s.contains("${m.id}.no")) "Toque para ver" else "Sem resposta") else listOfNotNull(if (d.has("bateria")) "${d.getInt("bateria")}%" + (if (d.optBoolean("carregando")) " ⚡" else "") else null, if (d.has("cpu")) "uso ${d.getInt("cpu")}%" else null).joinToString(" · ").ifEmpty { "Ligado" })
                r.setProgressBar(barra, 100, if (no) d.optInt("bateria", 0) else 0, false); r.setViewVisibility(barra, if (d.has("bateria")) View.VISIBLE else View.INVISIBLE)
                r.setOnClickPendingIntent(fundo, toque(c, m.id)); r.setContentDescription(fundo, "Escolher ${m.nome}")
            }
            cartao(aj.maquinas[0], R.id.w_mac, R.id.w_mac_logo, R.id.w_mac_nome, R.id.w_mac_info, R.id.w_mac_barra, R.drawable.logo_apple)
            cartao(aj.maquinas[1], R.id.w_pc, R.id.w_pc_logo, R.id.w_pc_nome, R.id.w_pc_info, R.id.w_pc_barra, if ("cachy" in aj.maquinas[1].nome.lowercase()) R.drawable.logo_cachyos else R.drawable.ic_monitor)
            val m = aj.maquinas[aj.atual]; val d = JSONObject(s.getString("${m.id}.dados", null) ?: "{}"); val no = s.getBoolean("${m.id}.no", false)
            r.setTextViewText(R.id.w_musica, if (no && d.has("musica")) d.getString("musica") else "Música"); r.setTextViewText(R.id.w_artista, if (no) d.optString("artista") else "")
            r.setViewVisibility(R.id.w_artista, if (no && d.optString("artista").isNotEmpty()) View.VISIBLE else View.GONE); r.setOnClickPendingIntent(R.id.w_anterior, toque(c, "anterior"))
            val quando = s.getLong("${m.id}.quando", 0); val foto = s.getString("print", null)
            r.setTextViewText(R.id.w_recado, s.getString("recado", null) ?: if (quando == 0L) "Toque para atualizar" else "Visto às ${SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(quando))}" + if (vpn) "" else " · Tailscale off")
            r.setOnClickPendingIntent(R.id.w_recado, if (foto == null) toque(c, "atualizar") else tela(c, 3, Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(foto), "image/png").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)))
            r.setOnClickPendingIntent(R.id.w_atualizar, toque(c, "atualizar")); r.setOnClickPendingIntent(R.id.w_abrir, tela(c, 1, Intent(c, MainActivity::class.java)))
        }
    }

    override fun onUpdate(c: Context, g: AppWidgetManager, ids: IntArray) {
        pinta(c); if (!temVpn(c)) return
        val app = c.applicationContext; faz { p(app).edit().remove("recado").remove("print").apply(); olha(app, Ajustes(app).maquinas); pinta(app) }
    }
    override fun onReceive(c: Context, i: Intent) { val k = i.action; if (k in ACOES) { val app = c.applicationContext; faz { age(app, k!!) } } else super.onReceive(c, i) }
    /** O sistema dá cerca de um minuto a quem trabalha fora da tela principal. */
    private fun faz(f: () -> Unit) { val fica: BroadcastReceiver.PendingResult? = goAsync(); thread(name = "widget") { try { f() } catch (_: Exception) {} finally { fica?.finish() } } }
    /** Pergunta às máquinas ao mesmo tempo: uma desligada não atrasa a outra. */
    private fun olha(c: Context, ms: List<Maquina>) = ms.filter { it.ip.isNotEmpty() }.map { m -> thread { guarda(c, m, try { m.ponte.ja("/painel") } catch (_: Exception) { null }) } }.forEach { it.join() }

    private fun age(c: Context, k: String) {
        val aj = Ajustes(c); val s = p(c); val certo = System.currentTimeMillis() < s.getLong("certeza", 0); s.edit().remove("certeza").remove("print").apply()
        if (k == "mac" || k == "pc") aj.atual = if (k == "pc") 1 else 0
        val m = aj.maquinas[aj.atual]; val no = s.getBoolean("${m.id}.no", false)
        // Suspender derruba o que estiver aberto: pede um segundo toque.
        if (k == "energia" && m.pc && no && !certo) {
            s.edit().putLong("certeza", System.currentTimeMillis() + CONFIRMA).apply(); diz(c, "Toque de novo para suspender"); Thread.sleep(CONFIRMA + 100)
            if (s.contains("certeza") && System.currentTimeMillis() >= s.getLong("certeza", 0)) { s.edit().remove("certeza").remove("recado").apply(); pinta(c) }
            return
        }
        diz(c, if (!temVpn(c)) "Ligando o Tailscale…" else when (k) { "print" -> "Tirando o print do ${m.nome}…"; "energia" -> if (!m.pc) "Apagando a tela…" else if (no) "Suspendendo…" else "Chamando o ${m.nome}…"; "bloquear" -> "Bloqueando…"; else -> "Atualizando…" }); acordaVpn(c)
        try {
            when (k) {
                "tocar", "proxima", "anterior" -> { m.ponte.ja("/musica", "acao" to k); Thread.sleep(500); olha(c, listOf(m)) }
                "bloquear" -> { m.ponte.ja("/energia", "acao" to "bloquear"); return diz(c, "${m.nome} bloqueado às ${hora()}") }
                "print" -> { val x = m.ponte.ja("/print"); val u = paraDownloads(c, m, x) { }; return diz(c, "Print salvo às ${hora()}. Toque para ver", u) }
                "energia" -> if (!m.pc) { m.ponte.ja("/energia", "acao" to "apagar"); return diz(c, "Tela do ${m.nome} apagada") }
                    else if (no) { m.ponte.ja("/energia", "acao" to "suspender"); guarda(c, m, null); return diz(c, "${m.nome} suspenso às ${hora()}") }
                    else { if (m.macs.isEmpty()) throw Recusa("Abra o app com o ${m.nome} ligado"); m.outra.ponte.ja("/acordar", "macs" to org.json.JSONArray(m.macs)); val fim = System.currentTimeMillis() + 35000
                        while (System.currentTimeMillis() < fim) { Thread.sleep(3000); olha(c, listOf(m)); if (s.getBoolean("${m.id}.no", false)) return diz(c, "${m.nome} acordou") }
                        return diz(c, "${m.nome} não acordou") }
                else -> olha(c, aj.maquinas)
            }
            s.edit().remove("recado").apply(); pinta(c)
        } catch (e: Exception) {
            val fora = e is java.net.ConnectException || e is java.net.SocketTimeoutException || e is java.net.NoRouteToHostException; if (fora && k != "energia") guarda(c, m, null)
            diz(c, if (fora) "O ${if (k == "energia" && m.pc && !no) m.outra.nome else m.nome} não respondeu" else e.message ?: "Não deu certo")
        }
    }
}
