package com.example.igshield

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private lateinit var root: LinearLayout

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Build.VERSION.SDK_INT >= 33)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 80, 40, 40) }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() { super.onResume(); build() }

    private fun accessOn() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        ?.contains(packageName) == true

    private fun build() {
        root.removeAllViews()
        title("IG Shield")
        root.addView(TextView(this).apply {
            text = if (accessOn()) "Status: ACTIVE" else "Status: notification access is OFF"
        })
        btn("1. Allow notification access") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        btn("2. Battery: set to Unrestricted") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                .setData(Uri.parse("package:$packageName")))
        }
        btn("3. App settings (enable Autostart)") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:$packageName")))
        }

        title("Settings")
        sw("Hide ALL Instagram DMs (off = chosen people only)", Store.hideAll(this)) { Store.setHideAll(this, it) }
        sw("Block likes/follows/comments", Store.blockOther(this)) { Store.setBlockOther(this, it) }
        sw("Silent hidden notifications", Store.silent(this)) { Store.setSilent(this, it) }

        title("Chosen people")
        val name = EditText(this).apply { hint = "Instagram name (as shown in notification)" }
        val alias = EditText(this).apply { hint = "Show as (optional)" }
        root.addView(name); root.addView(alias)
        btn("Add person") {
            if (name.text.isNotBlank()) { Store.addPerson(this, name.text.toString(), alias.text.toString().trim()); build() }
        }
        Store.people(this).sorted().forEach { p ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(TextView(this).apply {
                text = p + (Store.alias(this@MainActivity, p)?.let { "  →  $it" } ?: "")
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            })
            row.addView(Button(this).apply { text = "Rename"; setOnClickListener { rename(p) } })
            row.addView(Button(this).apply { text = "X"; setOnClickListener { Store.removePerson(this@MainActivity, p); build() } })
            root.addView(row)
        }
    }

    private fun rename(p: String) {
        val et = EditText(this).apply { setText(Store.alias(this@MainActivity, p) ?: "") }
        AlertDialog.Builder(this).setTitle("Rename $p").setView(et)
            .setPositiveButton("Save") { _, _ -> Store.addPerson(this, p, et.text.toString().trim()); build() }
            .setNegativeButton("Cancel", null).show()
    }

    private fun title(t: String) = root.addView(TextView(this).apply { text = t; textSize = 22f; setPadding(0, 40, 0, 10) })
    private fun btn(t: String, f: () -> Unit) = root.addView(Button(this).apply { text = t; setOnClickListener { f() } })
    private fun sw(t: String, v: Boolean, f: (Boolean) -> Unit) = root.addView(Switch(this).apply {
        text = t; isChecked = v; setOnCheckedChangeListener { _, c -> f(c) }
    })
}
