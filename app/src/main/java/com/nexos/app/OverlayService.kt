package com.nexos.app

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.view.WindowManager

class OverlayService : Service() {
    private lateinit var floating: FloatingWindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var foregroundStarted = false
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var recordingPath: String? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!Settings.canDrawOverlays(this@OverlayService)) {
                stopSelf()
                return
            }
            floating.tick()
            floating.updateTimers()
            val refresh = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getFloat("aura_refresh_interval", 2f).coerceIn(1f, 10f)
            handler.postDelayed(this, (refresh * 1000f).toLong())
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        if (!startOverlayForeground()) {
            stopSelf()
            return
        }
        floating = FloatingWindowManager(this)
        floating.start()
        OverlayRuntimeState.running = true
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(KEY_OVERLAY_ENABLED, true).apply()
        handler.post(tickRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TAKE_SCREENSHOT, ACTION_START_RECORD -> {
                val data = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                val resultCode = intent.getIntExtra(EXTRA_PROJECTION_CODE, Activity.RESULT_CANCELED)
                if (data != null && resultCode == Activity.RESULT_OK) {
                    if (intent.action == ACTION_TAKE_SCREENSHOT) takeScreenshot(resultCode, data)
                    else startRecording(resultCode, data)
                }
            }
            ACTION_STOP_RECORD -> stopRecording()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        if (::floating.isInitialized) floating.stop()
        stopRecording()
        OverlayRuntimeState.running = false
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putBoolean(KEY_OVERLAY_ENABLED, false).apply()
        if (foregroundStarted) runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun startOverlayForeground(): Boolean {
        val channelId = "nexos_overlay"
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(channelId, "Nexos AURA FLOAT", NotificationManager.IMPORTANCE_LOW))
        }
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("NEXOS AURA FLOAT")
            .setContentText("Floating gaming environment active")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
        return runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIFICATION_ID, notification)
            foregroundStarted = true
            true
        }.getOrDefault(false)
    }

    private fun ensureMediaForeground() {
        if (Build.VERSION.SDK_INT >= 29 && foregroundStarted) {
            val channelId = "nexos_overlay"
            val notification = Notification.Builder(this, channelId)
                .setContentTitle(if (recordingPath != null) "NEXOS screen recording" else "NEXOS screen capture")
                .setContentText("MediaProjection is active")
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setOngoing(true)
                .build()
            if (Build.VERSION.SDK_INT >= 34) {
                runCatching { startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) }
            }
        }
    }

    private fun takeScreenshot(resultCode: Int, data: Intent) {
        stopRecording()
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { pm.getMediaProjection(resultCode, data) }.getOrNull() ?: return
        mediaProjection = projection
        val dm = resources.displayMetrics
        val reader = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
        val vd = projection.createVirtualDisplay(
            "NexosScreenshot", dm.widthPixels, dm.heightPixels, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler
        )
        handler.postDelayed({
            val image = reader.acquireLatestImage()
            if (image != null) {
                val plane = image.planes[0]
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * dm.widthPixels
                val bmp = Bitmap.createBitmap(dm.widthPixels + rowPadding / pixelStride, dm.heightPixels, Bitmap.Config.ARGB_8888)
                bmp.copyPixelsFromBuffer(plane.buffer)
                image.close()
                val cropped = Bitmap.createBitmap(bmp, 0, 0, dm.widthPixels, dm.heightPixels)
                saveScreenshot(cropped)
                bmp.recycle()
                cropped.recycle()
            }
            reader.close()
            vd.release()
            projection.stop()
            mediaProjection = null
        }, 250L)
    }

    private fun saveScreenshot(bitmap: Bitmap) {
        val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
        dir.mkdirs()
        val file = java.io.File(dir, "NEXOS_${System.currentTimeMillis()}.png")
        runCatching { file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(this@OverlayService, "${packageName}.fileprovider", file))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(Intent.createChooser(intent, "Share screenshot").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun startRecording(resultCode: Int, data: Intent) {
        if (recorder != null) return
        val pm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = runCatching { pm.getMediaProjection(resultCode, data) }.getOrNull() ?: return
        val dm = resources.displayMetrics
        val dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
        dir.mkdirs()
        val file = java.io.File(dir, "NEXOS_${System.currentTimeMillis()}.mp4")
        val r = MediaRecorder()
        runCatching {
            r.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            r.setVideoEncodingBitRate(8_000_000)
            r.setVideoFrameRate(30)
            r.setVideoSize(dm.widthPixels.coerceAtMost(1920), dm.heightPixels.coerceAtMost(1080))
            r.setOutputFile(file.absolutePath)
            r.prepare()
            mediaProjection = projection
            ensureMediaForeground()
            val vd = projection.createVirtualDisplay(
                "NexosRecording", dm.widthPixels, dm.heightPixels, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler
            )
            mediaProjection = projection
            virtualDisplay = vd
            recorder = r
            recordingPath = file.absolutePath
            ensureMediaForeground()
            r.start()
        }.onFailure {
            runCatching { r.reset(); r.release() }
            projection.stop()
            recordingPath = null
        }
    }

    private fun stopRecording() {
        val r = recorder ?: return
        runCatching { r.stop() }
        runCatching { r.reset() }
        runCatching { r.release() }
        recorder = null
        virtualDisplay?.release()
        virtualDisplay = null
        mediaProjection?.stop()
        mediaProjection = null
        val finished = recordingPath
        recordingPath = null
        if (finished != null) Handler(Looper.getMainLooper()).post {
            android.widget.Toast.makeText(this, "Recording saved in NEXOS app Movies folder", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val ACTION_TAKE_SCREENSHOT = "com.nexos.app.action.TAKE_SCREENSHOT"
        const val ACTION_START_RECORD = "com.nexos.app.action.START_RECORD"
        const val ACTION_STOP_RECORD = "com.nexos.app.action.STOP_RECORD"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        const val EXTRA_PROJECTION_CODE = "projection_code"
        private const val NOTIFICATION_ID = 47080
        private const val PREFS_NAME = "nexos_prefs"
        private const val KEY_OVERLAY_ENABLED = "nexos_overlay_enabled"
    }
}
