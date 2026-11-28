package com.example.igshield

import android.app.*
import android.content.*
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

object Store {
    private fun p(c: Context) = c.getSharedPreferences("p", Context.MODE_PRIVATE)
    fun hideAll(c: Context) = p(c).getBoolean("hideAll", false)
    fun setHideAll(c: Context, v: Boolean) = p(c).edit().putBoolean("hideAll", v).apply()
    fun blockOther(c: Context) = p(c).getBoolean("blockOther", false)
    fun setBlockOther(c: Context, v: Boolean) = p(c).edit().putBoolean("blockOther", v).apply()
    fun silent(c: Context) = p(c).getBoolean("silent", false)
    fun setSilent(c: Context, v: Boolean) = p(c).edit().putBoolean("silent", v).apply()
    fun people(c: Context): Set<String> = HashSet(p(c).getStringSet("people", emptySet())!!)
    fun alias(c: Context, name: String): String? = p(c).getString("alias_$name", null)?.ifBlank { null }
    // case-insensitive, ignores a leading @
    fun match(c: Context, title: String): String? =
        people(c).firstOrNull { it.equals(title.trim().removePrefix("@"), true) }
    fun addPerson(c: Context, name: String, alias: String) {
        val n = name.trim().removePrefix("@")
        p(c).edit().putStringSet("people", people(c) + n).putString("alias_$n", alias).apply()
    }
    fun removePerson(c: Context, name: String) {
        p(c).edit().putStringSet("people", people(c) - name).remove("alias_$name").apply()
    }
}

class IgListener : NotificationListenerService() {

    private val activityWords = listOf("liked", "started following", "commented", "mentioned you",
        "tagged you", "requested to follow", "followed you", "accepted your follow")

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.instagram.android") return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim() ?: return
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val person = Store.match(this, title)

        val isDm = person != null || n.category == Notification.CATEGORY_MESSAGE ||
            n.channelId?.contains("direct", true) == true ||
            ex.containsKey(Notification.EXTRA_MESSAGES)

        if (!isDm) {
            // only block when it clearly looks like like/follow/comment, never risk eating a DM
            if (Store.blockOther(this) && activityWords.any { text.contains(it, true) || title.contains(it, true) })
                cancelNotification(sbn.key)
            return
        }

        if (!(Store.hideAll(this) || person != null)) return

        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return // don't swallow the message if we can't replace it

        cancelNotification(sbn.key)

        val low = text.lowercase()
        val isReel = low.contains("reel") && (low.contains("sent") || low.contains("shared"))
        val shown = Store.alias(this, person ?: title) ?: title
        val body = if (isReel) "$shown sent a reel" else "$shown sent a msg"

        val silent = Store.silent(this)
        val chId = if (silent) "ig_quiet" else "ig_loud"
        nm.createNotificationChannel(
            NotificationChannel(chId, if (silent) "Hidden DMs (silent)" else "Hidden DMs",
                if (silent) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH)
        )
        val b = Notification.Builder(this, chId)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(shown)
            .setContentText(body)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
        n.contentIntent?.let { b.setContentIntent(it) }
        nm.notify(title.hashCode(), b.build())
    }

    override fun onListenerDisconnected() {
        requestRebind(ComponentName(this, IgListener::class.java))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        NotificationListenerService.requestRebind(ComponentName(c, IgListener::class.java))
    }
}
