package com.example.placementalert

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class PlacementListener : NotificationListenerService() {

    companion object {
        private const val CHANNEL_ID = "placement_alert"
        private const val ALERT_ID = 4242
        private const val MAX_RING_MS = 3 * 60 * 1000L // alarm stops by itself after 3 minutes
        private val WHATSAPP = setOf("com.whatsapp", "com.whatsapp.w4b")

        var instance: PlacementListener? = null
    }

    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var lastHandled = ""

    override fun onListenerConnected() {
        instance = this
    }

    override fun onListenerDisconnected() {
        instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in WHATSAPP) return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val e = n.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val convTitle = e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString().orEmpty()
        val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val big = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        // Only look at the NEWEST message, so old messages in the same chat don't re-trigger
        @Suppress("DEPRECATION")
        val bundles = e.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.filterIsInstance<Bundle>().orEmpty()
        val lastMsg = bundles.lastOrNull()
        val latest = lastMsg?.getCharSequence("text")?.toString().orEmpty()
            .ifBlank { big.ifBlank { text } }
        val msgTime = lastMsg?.getLong("time") ?: 0L

        val groupName = cleanName(if (convTitle.isNotBlank()) convTitle else title)
        if (groupName.isBlank() || groupName.equals("WhatsApp", true)) return

        // Remember this chat name so you can tap to add it inside the app
        Prefs.addSeen(this, groupName)

        if (!Prefs.enabled(this)) return

        // 1) Is it one of YOUR watched groups?
        val haystack = (groupName + " " + title + " " + convTitle).lowercase()
        val watched = Prefs.groups(this)
        if (watched.none { haystack.contains(it.lowercase()) }) return

        // 2) Does the message contain one of YOUR keywords?
        if (!Prefs.ringAll(this)) {
            val msg = latest.lowercase()
            if (Prefs.keywords(this).none { msg.contains(it.lowercase()) }) return
        }

        // 3) Don't ring twice for the same message
        val signature = "$groupName|$msgTime|$latest"
        if (signature == lastHandled) return
        lastHandled = signature

        fire(groupName, latest)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        // You tapped or swiped our alert -> stop the alarm
        if (sbn.packageName == packageName && sbn.id == ALERT_ID) stopRinging()
    }

    private fun cleanName(raw: String): String {
        var s = raw
        if (s.contains(" @ ")) s = s.substringAfterLast(" @ ")
        s = s.replace(Regex("\\s*\\(\\d+ (new )?messages?\\)$"), "")
        return s.trim()
    }

    fun fire(group: String, body: String) {
        val link = Regex("https?://\\S+").findAll(body).map { it.value.trimEnd('.', ',', ')', '!') }
            .toList().let { all ->
                all.firstOrNull { it.contains("forms.gle") || it.contains("docs.google.com/forms") }
                    ?: all.firstOrNull()
            }

        val openIntent = if (link != null) {
            Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            WHATSAPP.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
                ?: Intent(this, MainActivity::class.java)
        }
        val pi = PendingIntent.getActivity(
            this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Placement alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // we play our own sound
                enableVibration(false)
            }
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("PLACEMENT ALERT: $group")
            .setContentText(body.take(200))
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(ALERT_ID, notification)

        startRinging()
    }

    private fun buildPlayer(custom: Boolean): MediaPlayer {
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        if (custom) {
            mp.setDataSource(Prefs.soundFile(applicationContext).absolutePath)
        } else {
            mp.setDataSource(applicationContext, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        }
        mp.isLooping = true
        mp.prepare()
        return mp
    }

    private fun startRinging() {
        stopRinging()

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)

        // Try your custom sound first; if missing or broken, fall back to the default alarm tone
        player = try {
            buildPlayer(Prefs.soundFile(this).exists())
        } catch (e: Exception) {
            try {
                buildPlayer(false)
            } catch (e2: Exception) {
                null
            }
        }
        player?.start()

        @Suppress("DEPRECATION")
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0))

        handler.postDelayed({ stopRinging() }, MAX_RING_MS)
    }

    fun stopRinging() {
        handler.removeCallbacksAndMessages(null)
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        @Suppress("DEPRECATION")
        (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel()
    }
}