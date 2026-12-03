package com.bitdroid.bitpet

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.widget.RemoteViews

class PetWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Ticker.schedule(ctx)
        refreshAll(ctx)
    }

    override fun onEnabled(ctx: Context) = Ticker.schedule(ctx)

    override fun onDisabled(ctx: Context) {
        // keep ticking for notifications as long as a pet exists; nothing to do
    }

    companion object {
        fun refreshAll(ctx: Context, state: PetState? = null) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PetWidget::class.java))
            if (ids.isEmpty()) return
            val s = state ?: PetStore.fresh(ctx)
            val views = build(ctx, s)
            mgr.updateAppWidget(ids, views)
        }

        private fun build(ctx: Context, s: PetState): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_pet)
            val open = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.widget_root, open)

            if (!s.adopted) {
                v.setImageViewBitmap(R.id.pet_image, PetRenderer.render(Species.CAT, Coat.ORANGE, Mood.SLEEPING, 360))
                v.setTextViewText(R.id.pet_feeling, "No pet yet")
                v.setTextViewText(R.id.pet_needs, "Tap to adopt one")
                for (id in intArrayOf(R.id.bar_food, R.id.bar_water, R.id.bar_fun, R.id.bar_clean)) v.setProgressBar(id, 100, 0, false)
                return v
            }

            val mood = Sim.mood(s)
            val dark = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val fx = if (dark) 0xFFEDE7F6.toInt() else 0xFF3A2E55.toInt()
            val frame = ((System.currentTimeMillis() / 60_000L) % 2).toInt()
            v.setImageViewBitmap(
                R.id.pet_image,
                PetRenderer.render(s.species, s.coat, mood, 360, frame, s.poops, s.clean < 30f, fx),
            )
            v.setTextViewText(R.id.pet_feeling, Sim.feeling(s))
            val needs = Sim.needs(s)
            val line = when {
                s.ranAway -> "Open bitPet"
                needs.isEmpty() -> if (s.asleep) "Let them rest" else "All good · give some pets"
                else -> needs.take(2).joinToString(" · ") { (n, urgent) -> if (urgent) "⚠ $n" else n }
            }
            v.setTextViewText(R.id.pet_needs, line)
            v.setProgressBar(R.id.bar_food, 100, s.food.toInt(), false)
            v.setProgressBar(R.id.bar_water, 100, s.water.toInt(), false)
            v.setProgressBar(R.id.bar_fun, 100, s.joy.toInt(), false)
            v.setProgressBar(R.id.bar_clean, 100, s.clean.toInt(), false)
            return v
        }
    }
}

/** Wakes up every ~15 min to advance the pet, update the widget and nag you. */
object Ticker {
    const val ACTION_TICK = "com.bitdroid.bitpet.TICK"

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, TickReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
            AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi,
        )
    }
}

class TickReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Ticker.schedule(ctx)
        }
        val s = PetStore.load(ctx)
        val wasGone = s.ranAway
        Sim.catchUp(s, System.currentTimeMillis())
        Nagger.maybeNotify(ctx, s, wasGone)
        PetStore.save(ctx, s)
        PetWidget.refreshAll(ctx, s)
    }
}

object Nagger {
    private const val CH = "needs"

    fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH, "Pet needs", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When your pet needs you"
            },
        )
    }

    fun maybeNotify(ctx: Context, s: PetState, wasGone: Boolean) {
        if (!s.adopted) return
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (!ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("notify", true)) return
        val now = System.currentTimeMillis()
        val title: String
        val body: String
        if (s.ranAway) {
            if (wasGone) return
            title = "${s.name} ran away 💔"; body = "They weren't taken care of. Open bitPet."
        } else {
            val urgent = Sim.needs(s).filter { it.second }
            if (urgent.isEmpty() || s.asleep) return
            if (now - s.lastNotify < 2 * 3_600_000L) return
            title = Sim.feeling(s); body = urgent.joinToString(" · ") { it.first }
        }
        channel(ctx)
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = android.app.Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_paw)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java)?.notify(7, n)
        s.lastNotify = now
    }
}
