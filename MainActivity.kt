package com.boss.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("j", MODE_PRIVATE)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        l.addView(TextView(this).apply { text = "Jarvis & Maya\n\n1) API key daalo\n2) Permissions do\n3) Shuru karo"; textSize = 18f })
        val key = EditText(this).apply {
            hint = "Claude API key (sk-ant-...)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(p.getString("key", ""))
        }
        l.addView(key)
        l.addView(Button(this).apply {
            text = "Permissions do"
            setOnClickListener {
                val perms = mutableListOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)
                if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS)
                requestPermissions(perms.toTypedArray(), 1)
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
            }
        })
        l.addView(Button(this).apply {
            text = "Shuru karo"
            setOnClickListener {
                p.edit().putString("key", key.text.toString().trim()).apply()
                startForegroundService(Intent(this@MainActivity, JarvisService::class.java))
                Toast.makeText(this@MainActivity, "Jarvis chalu ho gaya, boss", Toast.LENGTH_SHORT).show()
            }
        })
        l.addView(Button(this).apply {
            text = "Band karo"
            setOnClickListener { stopService(Intent(this@MainActivity, JarvisService::class.java)) }
        })
        setContentView(ScrollView(this).apply { addView(l) })
    }
}
