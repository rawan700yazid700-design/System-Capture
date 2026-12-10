package com.system.capture

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView

    private val projectionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, CaptureService::class.java).apply {
                action = "START"
                putExtra("data", result.data)
                putExtra("code", result.resultCode)
            }
            startForegroundService(intent)
            status.text = "شغال! روح للعبة."
            moveTaskToBack(true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(50, 300, 50, 50) }
        status = TextView(this).apply { text = "اضغط ابدأ ووافق على الصلاحيات"; textSize = 20f }
        val btn = Button(this).apply {
            text = "ابدأ"
            setOnClickListener {
                if (Shizuku.pingBinder()) {
                    if (Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        projectionLauncher.launch(mpm.createScreenCaptureIntent())
                    } else {
                        Shizuku.requestPermission(0)
                    }
                } else {
                    status.text = "شغل الشيزوكو الأول!"
                }
            }
        }
        layout.addView(status)
        layout.addView(btn)
        setContentView(layout)
    }
}
