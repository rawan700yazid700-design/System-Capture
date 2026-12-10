package com.system.capture

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.*
import android.widget.TextView
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper
import java.lang.reflect.Method
import java.nio.ByteBuffer
import kotlin.math.*

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var vdisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var imInstance: Any? = null
    private var injectMethod: Method? = null
    private var windowManager: WindowManager? = null
    private var overlayBtn: TextView? = null
    
    private var screenW = 0
    private var screenH = 0
    
    private val fireX = 2200 
    private val fireY = 800  
    private val snapStrength = 1.1f

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "START") {
            // إصلاح مهم لأندرويد 14
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1, createNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            } else {
                startForeground(1, createNotification())
            }
            
            val data = intent.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
            val code = intent.getIntExtra("code", 0)
            
            val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = mpm.getMediaProjection(code, data)
            
            val dm = resources.displayMetrics
            screenW = dm.widthPixels
            screenH = dm.heightPixels
            
            reader = ImageReader.newInstance(screenW, screenH, PixelFormat.RGBA_8888, 2)
            vdisplay = projection?.createVirtualDisplay("cap", screenW, screenH, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null)
            
            initInjector()
            setupOverlayButton()
        }
        return START_STICKY
    }

    private fun triggerSnap() {
        val img = reader?.acquireLatestImage() ?: return
        try {
            val plane = img.planes[0]
            val buffer: ByteBuffer = plane.buffer
            val rs = plane.rowStride
            val ps = plane.pixelStride
            val cx = screenW / 2
            val cy = screenH / 2
            
            var sumX = 0L
            var sumY = 0L
            var count = 0

            for (y in (cy - 400)..(cy + 400) step 5) {
                for (x in (cx - 400)..(cx + 400) step 5) {
                    val idx = y * rs + x * ps
                    if (idx + 3 < buffer.limit()) {
                        val r = buffer.get(idx).toInt() and 0xFF
                        val g = buffer.get(idx + 1).toInt() and 0xFF
                        val b = buffer.get(idx + 2).toInt() and 0xFF
                        
                        if (r > 160 && g < 110 && b < 110) {
                            sumX += x
                            sumY += y
                            count++
                        }
                    }
                }
            }

            if (count > 10) {
                val targetX = (sumX / count).toInt()
                val targetY = (sumY / count).toInt()
                
                val dx = (targetX - cx).toFloat() / snapStrength
                val dy = (targetY - cy).toFloat() / snapStrength

                swipeCamera(dx, dy)
                
                Handler(Looper.getMainLooper()).postDelayed({
                    fire()
                }, 30) 
            } else {
                fire()
            }
        } catch (e: Exception) {
        } finally {
            img.close()
        }
    }

    private fun initInjector() {
        try {
            val imClass = Class.forName("android.hardware.input.InputManager")
            val wrapper = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
            imInstance = imClass.getMethod("asInterface", IBinder::class.java).invoke(null, wrapper)
            injectMethod = imInstance?.javaClass?.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun swipeCamera(dx: Float, dy: Float) {
        val now = SystemClock.uptimeMillis()
        val startX = screenW * 0.8f 
        val startY = screenH * 0.5f
        
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, startX, startY, 0)
        val move = MotionEvent.obtain(now, now + 10, MotionEvent.ACTION_MOVE, startX + dx, startY + dy, 0)
        val up = MotionEvent.obtain(now, now + 20, MotionEvent.ACTION_UP, startX + dx, startY + dy, 0)
        
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        move.source = InputDevice.SOURCE_TOUCHSCREEN
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        
        try {
            injectMethod?.invoke(imInstance, down, 0)
            injectMethod?.invoke(imInstance, move, 0)
            injectMethod?.invoke(imInstance, up, 0)
        } catch (e: Exception) {}
        
        down.recycle()
        move.recycle()
        up.recycle()
    }

    private fun fire() {
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, fireX.toFloat(), fireY.toFloat(), 0)
        val up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, fireX.toFloat(), fireY.toFloat(), 0)
        
        down.source = InputDevice.SOURCE_TOUCHSCREEN
        up.source = InputDevice.SOURCE_TOUCHSCREEN
        
        try {
            injectMethod?.invoke(imInstance, down, 0)
            injectMethod?.invoke(imInstance, up, 0)
        } catch (e: Exception) {}
        
        down.recycle()
        up.recycle()
    }

    private fun setupOverlayButton() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        overlayBtn = TextView(this).apply {
            text = "O"
            setTextColor(Color.WHITE)
            textSize = 18f
            setPadding(25, 15, 25, 15)
            val drawable = GradientDrawable()
            drawable.setColor(Color.parseColor("#1E88E5"))
            drawable.cornerRadius = 40f
            background = drawable
            
            setOnClickListener {
                triggerSnap()
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 150
        }

        try {
            overlayBtn?.let { windowManager?.addView(it, params) }
        } catch (e: Exception) {
            // لو صلاحية الرسم فوق التطبيقات مقفولة
            e.printStackTrace()
        }
    }

    private fun createNotification(): Notification {
        val channel = NotificationChannel("sys", "System Service", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        return Notification.Builder(this, "sys").setContentTitle("Audio Monitor Running").setSmallIcon(android.R.drawable.ic_menu_view).build()
    }

    override fun onDestroy() {
        reader?.close()
        vdisplay?.release()
        projection?.stop()
        try {
            overlayBtn?.let { windowManager?.removeView(it) }
        } catch (e: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
