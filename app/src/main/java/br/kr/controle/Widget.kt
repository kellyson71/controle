package br.kr.controle

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import android.widget.Toast

/** Botões na tela inicial: música, bloquear, ligar o PC e abrir a câmera, sem abrir o Controle. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, g: AppWidgetManager, ids: IntArray) {
        val r = RemoteViews(c.packageName, R.layout.widget)
        fun manda(id: Int, k: String) = r.setOnClickPendingIntent(id, PendingIntent.getBroadcast(c, id, Intent(c, Widget::class.java).setAction(k), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        manda(R.id.w_tocar, "tocar"); manda(R.id.w_proxima, "proxima"); manda(R.id.w_bloquear, "bloquear"); manda(R.id.w_ligar, "ligar")
        val olho = c.packageManager.getLaunchIntentForPackage("br.kr.olho") ?: Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        r.setOnClickPendingIntent(R.id.w_camera, PendingIntent.getActivity(c, R.id.w_camera, olho, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        ids.forEach { g.updateAppWidget(it, r) }
    }
    override fun onReceive(c: Context, i: Intent) {
        val k = i.action; if (k !in setOf("tocar", "proxima", "bloquear", "ligar")) { super.onReceive(c, i); return }
        val app = c.applicationContext; val aj = Ajustes(app); val m = aj.maquinas[aj.atual]; val fica = goAsync(); val ui = Handler(Looper.getMainLooper())
        fun fim(s: String?) { ui.post { s?.let { Toast.makeText(app, it, Toast.LENGTH_SHORT).show() }; fica.finish() } }
        Thread {
            acordaVpn(app); val pc = aj.maquinas[1]
            when (k) { "ligar" -> pc.acorda(::fim) { fim("Chamando o ${pc.nome}…") }
                "bloquear" -> m.ponte.pede("/energia", "acao" to k, falhou = ::fim) { fim("${m.nome} bloqueado") }
                else -> m.ponte.pede("/musica", "acao" to k!!, falhou = ::fim) { fim(null) } }
        }.start()
    }
}
