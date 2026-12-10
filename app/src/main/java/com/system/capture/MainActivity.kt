package com.system.capture

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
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

    private val shizukuListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            status.text = "تم منح الشيزوكو، جاري طلب تسجيل الشاشة..."
            requestProjection()
        } else {
            status.text = "تم رفض صلاحية الشيزوكو!"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(shizukuListener)

        // طلب صلاحية الإشعارات (مهمة جداً لأندرويد 13+)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }

        // طلب صلاحية الرسم فوق التطبيقات
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            startActivity(intent)
        }

        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(50, 300, 50, 50) }
        status = TextView(this).apply { text = "اضغط ابدأ ووافق على الصلاحيات"; textSize = 20f }
        val btn = Button(this).apply {
            text = "ابدأ"
            setOnClickListener {
                if (Shizuku.pingBinder()) {
                    if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                        requestProjection()
                    } else {
                        status.text = "جاري طلب صلاحية الشيزوكو..."
                        Shizuku.requestPermission(0)
                    }
                } else {
                    status.text = "شغل الشيزوكو الأول!"
                    Toast.makeText(this@MainActivity, "افتح Shizuku وشغله", Toast.LENGTH_SHORT).show()
                }
            }
        }
        layout.addView(status)
        layout.addView(btn)
        setContentView(layout)
    }

    private fun requestProjection() {
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuListener)
        super.onDestroy()
    }
}
