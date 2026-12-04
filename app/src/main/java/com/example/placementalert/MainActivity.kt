package com.example.placementalert

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private val BG = Color.parseColor("#F4F6FB")
    private val PRIMARY = Color.parseColor("#4F46E5")
    private val OK = Color.parseColor("#16A34A")
    private val BAD = Color.parseColor("#DC2626")
    private val TEXT = Color.parseColor("#111827")
    private val SUB = Color.parseColor("#6B7280")
    private val CHIP = Color.parseColor("#EEF2FF")
    private val CHIP_SEEN = Color.parseColor("#F3F4F6")

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val PICK_AUDIO = 77

    private lateinit var content: LinearLayout

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = BG
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val scroll = ScrollView(this).apply {
            setBackgroundColor(BG)
            clipToPadding = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        scroll.addView(content)
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            insets
        }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    // ------------------------------------------------------------------
    // Screen
    // ------------------------------------------------------------------
    private fun render() {
        content.removeAllViews()

        val groups = Prefs.groups(this)
        val keywords = Prefs.keywords(this)
        val listenerOn = isListenerEnabled()
        val notifOn = Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val battOn = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        val enabled = Prefs.enabled(this)

        // ---------- Header ----------
        content.addView(tv("Placement Alert", 26f, TEXT, true))
        val (statusText, statusColor) = when {
            !listenerOn || !notifOn || !battOn -> "● Setup needed" to BAD
            !enabled -> "● Paused" to SUB
            groups.isEmpty() -> "● Add a group below to start" to BAD
            else -> "● Active · watching ${groups.size} group(s)" to OK
        }
        content.addView(tv(statusText, 15f, statusColor, true).apply {
            setPadding(0, dp(4), 0, dp(16))
        })

        // ---------- Setup card (only while something is missing) ----------
        if (!listenerOn || !notifOn || !battOn) {
            val c = card()
            c.addView(tv("Finish setup", 18f, TEXT, true))

            fun step(ok: Boolean, label: String, buttonLabel: String, action: () -> Unit) {
                c.addView(tv((if (ok) "✓  " else "✗  ") + label, 15f, if (ok) OK else BAD).apply {
                    setPadding(0, dp(12), 0, 0)
                })
                if (!ok) c.addView(btn(buttonLabel, true, action))
            }

            step(listenerOn, "Notification access", "Open settings") {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            step(notifOn, "Show alerts", "Allow") {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                }
            }
            step(battOn, "Battery: don't restrict this app", "Allow") {
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
            if (!battOn) {
                c.addView(tv(
                    "If no popup appears: Settings → Apps → Placement Alert → Battery → Unrestricted.",
                    12f, SUB
                ).apply { setPadding(0, dp(8), 0, 0) })
            }
            content.addView(c)
        }

        // ---------- Master switch ----------
        val master = card()
        master.addView(Switch(this).apply {
            text = "Alerts ON"
            textSize = 17f
            setTextColor(TEXT)
            isChecked = enabled
            setOnCheckedChangeListener { _, v ->
                Prefs.setEnabled(this@MainActivity, v)
                content.post { render() }
            }
        })
        content.addView(master)

        // ---------- Groups ----------
        val gc = card()
        gc.addView(tv("Placement groups to watch", 18f, TEXT, true))
        gc.addView(tv(
            "The alarm only rings for chats whose name contains one of these.",
            13f, SUB
        ).apply { setPadding(0, dp(2), 0, dp(8)) })

        if (groups.isEmpty()) {
            gc.addView(tv("No groups yet. Add one below.", 14f, BAD))
        }
        groups.forEach { g ->
            gc.addView(itemRow(g, CHIP) {
                Prefs.removeGroup(this, g)
                render()
            })
        }
        gc.addView(addRow("Group name, e.g. CSE Placements 2027") { name ->
            Prefs.addGroup(this, name)
            render()
        })

        val seen = Prefs.seen(this).filter { s -> groups.none { it.equals(s, true) } }.take(8)
        gc.addView(tv("Recently seen chats (tap to watch)", 14f, TEXT, true).apply {
            setPadding(0, dp(16), 0, dp(4))
        })
        if (seen.isEmpty()) {
            gc.addView(tv(
                "Chats appear here when WhatsApp notifications arrive. Don't mute the groups.",
                13f, SUB
            ))
        }
        seen.forEach { s ->
            gc.addView(tapRow("+  $s", CHIP_SEEN) {
                Prefs.addGroup(this, s)
                render()
            })
        }
        content.addView(gc)

        // ---------- Keywords ----------
        val kc = card()
        kc.addView(tv("Keywords that trigger the alarm", 18f, TEXT, true))
        kc.addView(tv(
            "A message in a watched group must contain one of these.",
            13f, SUB
        ).apply { setPadding(0, dp(2), 0, dp(8)) })

        kc.addView(Switch(this).apply {
            text = "Ring for EVERY message in watched groups"
            textSize = 14f
            setTextColor(TEXT)
            isChecked = Prefs.ringAll(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Prefs.setRingAll(this@MainActivity, v) }
        })
        keywords.forEach { k ->
            kc.addView(itemRow(k, CHIP) {
                Prefs.removeKeyword(this, k)
                render()
            })
        }
        kc.addView(addRow("Add keyword, e.g. internship") { word ->
            Prefs.addKeyword(this, word)
            render()
        })
        content.addView(kc)

        // ---------- Sound ----------
        val sc = card()
        sc.addView(tv("Alarm sound", 18f, TEXT, true))
        val custom = Prefs.soundFile(this).exists()
        sc.addView(tv(
            if (custom) "Custom: ${Prefs.soundName(this) ?: "your file"}" else "Default alarm tone",
            14f, SUB
        ).apply { setPadding(0, dp(2), 0, dp(4)) })
        sc.addView(btn("Choose audio file", true) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                type = "audio/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(i, PICK_AUDIO)
        })
        if (custom) {
            sc.addView(btn("Use default alarm tone", false) {
                Prefs.soundFile(this).delete()
                Prefs.setSoundName(this, null)
                render()
            })
        }
        sc.addView(btn("Test alarm", false) {
            val l = PlacementListener.instance
            if (l == null) {
                toast("Turn on notification access first")
            } else {
                l.fire("Test Placement Group", "New drive! Fill form: https://forms.gle/test")
            }
        })
        sc.addView(btn("Stop alarm", false) {
            PlacementListener.instance?.stopRinging()
        })
        content.addView(sc)

        content.addView(tv(
            "Tip: keep the placement groups un-muted in WhatsApp, or no notification (and no alarm) is created.",
            12f, SUB
        ).apply { setPadding(dp(4), dp(4), dp(4), 0) })
    }

    // ------------------------------------------------------------------
    // Audio picker result
    // ------------------------------------------------------------------
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_AUDIO && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                // Copy the file into the app so it always works, even if the original moves
                contentResolver.openInputStream(uri)?.use { input ->
                    Prefs.soundFile(this).outputStream().use { out -> input.copyTo(out) }
                }
                var name = "Custom sound"
                contentResolver.query(uri, null, null, null, null)?.use { cur ->
                    if (cur.moveToFirst()) {
                        val idx = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = cur.getString(idx)
                    }
                }
                Prefs.setSoundName(this, name)
                toast("Sound saved. Press Test alarm to hear it")
            } catch (e: Exception) {
                toast("Couldn't load that file")
            }
            render()
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------
    private fun isListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: ""
        return flat.contains(packageName)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun bg(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun tv(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bg(Color.WHITE, 16)
        elevation = dp(2).toFloat()
        setPadding(dp(16), dp(16), dp(16), dp(16))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
    }

    private fun btn(label: String, filled: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(if (filled) Color.WHITE else PRIMARY)
        background = if (filled) bg(PRIMARY, 12) else bg(Color.TRANSPARENT, 12, PRIMARY)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
    }

    /** A row showing text with a ✕ button to remove it. */
    private fun itemRow(label: String, color: Int, onRemove: () -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg(color, 10)
            setPadding(dp(14), dp(10), dp(8), dp(10))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
        }
        row.addView(tv(label, 15f, TEXT).apply {
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        })
        row.addView(tv("✕", 18f, BAD, true).apply {
            setPadding(dp(14), dp(4), dp(14), dp(4))
            setOnClickListener { onRemove() }
        })
        return row
    }

    /** A tappable row (used for recently seen chats). */
    private fun tapRow(label: String, color: Int, onTap: () -> Unit): TextView {
        return tv(label, 15f, TEXT).apply {
            background = bg(color, 10)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
            setOnClickListener { onTap() }
        }
    }

    /** Text box + Add button. */
    private fun addRow(hintText: String, onAdd: (String) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
        }
        val input = EditText(this).apply {
            hint = hintText
            textSize = 15f
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        val add = Button(this).apply {
            text = "Add"
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = bg(PRIMARY, 10)
            setOnClickListener {
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) onAdd(t)
            }
        }
        row.addView(input)
        row.addView(add)
        return row
    }
}