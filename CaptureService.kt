package com.mmgsignallab

import android.app.*
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import androidx.core.app.NotificationCompat
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "projection_data"
        private const val CHANNEL = "mmg_capture"
    }
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var busy = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(7, NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("MMG Signal Lab is monitoring")
            .setContentText("Screen capture is active. Tap Stop in the app to end.")
            .setSmallIcon(android.R.drawable.ic_menu_view).setOngoing(true).build())

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33)
            intent?.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else @Suppress("DEPRECATION") (intent?.getParcelableExtra(EXTRA_DATA) as? Intent)

        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
        projection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, Handler(Looper.getMainLooper()))

        val metrics = resources.displayMetrics
        reader = ImageReader.newInstance(metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, 2)
        virtualDisplay = projection?.createVirtualDisplay("MMG-Signal-Capture",
            metrics.widthPixels, metrics.heightPixels, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null)

        // Capture every 8 seconds; avoid overlapping uploads.
        executor.scheduleAtFixedRate({ captureAndSend() }, 3, 8, TimeUnit.SECONDS)
        return START_NOT_STICKY
    }

    private fun captureAndSend() {
        if (busy) return
        val image = try { reader?.acquireLatestImage() } catch (_: Exception) { null } ?: return
        busy = true
        try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val bitmap = Bitmap.createBitmap(image.width + rowPadding / pixelStride, image.height, Bitmap.Config.ARGB_8888)
            bitmap.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, image.width, image.height)
            val out = ByteArrayOutputStream()
            cropped.compress(Bitmap.CompressFormat.JPEG, 65, out)
            bitmap.recycle(); cropped.recycle()
            upload(out.toByteArray())
        } catch (_: Exception) {
        } finally {
            image.close()
            busy = false
        }
    }

    private fun upload(bytes: ByteArray) {
        try {
            val base = BuildConfig.API_BASE_URL.trimEnd('/')
            if (base.contains("YOUR-BACKEND")) return
            val conn = (URL("$base/analyze").openConnection() as HttpURLConnection)
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000; conn.readTimeout = 30000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "image/jpeg")
            conn.outputStream.use { it.write(bytes) }
            conn.inputStream.close()
            conn.disconnect()
        } catch (_: Exception) { }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "MMG screen monitoring", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        virtualDisplay?.release(); reader?.close(); projection?.stop()
        super.onDestroy()
    }
}
