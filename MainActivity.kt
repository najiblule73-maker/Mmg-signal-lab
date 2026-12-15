package com.mmgsignallab

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private val captureRequest = 4102
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 13, 22)
        window.navigationBarColor = android.graphics.Color.rgb(8, 13, 22)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 36)
            setBackgroundColor(android.graphics.Color.rgb(8, 13, 22))
        }
        fun text(value: String, size: Float, color: Int = 0xFFFFFFFF.toInt()) =
            TextView(this).apply { this.text = value; textSize = size; setTextColor(color); setPadding(0, 12, 0, 12) }

        layout.addView(text("MMG SIGNAL LAB", 26f, 0xFF19C37D.toInt()))
        layout.addView(text("Version 2.0  •  Native AI analysis", 14f, 0xFF9AA7B8.toInt()))
        status = text("Status: Ready. Start monitoring when MMG is visible.", 16f)
        layout.addView(status)

        val start = Button(this).apply {
            text = "START LIVE MONITORING"
            setOnClickListener { requestCapture() }
        }
        layout.addView(start)

        val overlay = Button(this).apply {
            text = "ENABLE FLOATING ASSISTANT"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")))
                } else {
                    startService(Intent(this@MainActivity, FloatingAssistantService::class.java))
                    Toast.makeText(this@MainActivity, "Floating assistant started", Toast.LENGTH_SHORT).show()
                }
            }
        }
        layout.addView(overlay)

        layout.addView(Button(this).apply {
            text = "STOP MONITORING"
            setOnClickListener { stopService(Intent(this@MainActivity, CaptureService::class.java)); status.text = "Status: Stopped" }
        })
        layout.addView(text("Signals are analytical estimates, not guaranteed outcomes. Keep sensitive information off-screen during capture.", 13f, 0xFFFFC857.toInt()))
        setContentView(layout)
    }

    private fun requestCapture() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Deprecated Android callback retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == Activity.RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            androidx.core.content.ContextCompat.startForegroundService(this, service)
            status.text = "Status: Live capture active"
        } else if (requestCode == captureRequest) {
            status.text = "Status: Screen capture permission not granted"
        }
    }
}
