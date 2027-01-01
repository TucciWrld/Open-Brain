package com.ultron.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.os.Bundle
import androidx.core.app.NotificationCompat

class WakeWordService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listening = false
    private var paused = true
    private var retryMs = 500L
    private val listenAgain = Runnable { listen() }

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences(DevicePlugin.PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(DevicePlugin.WAKE_ENABLED, false).apply()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> paused = true
            ACTION_RESUME -> paused = false
            else -> paused = !getSharedPreferences(DevicePlugin.PREFS, Context.MODE_PRIVATE)
                .getBoolean(DevicePlugin.WAKE_ENABLED, false)
        }
        try {
            startForegroundNotification()
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (paused) stopRecognition() else scheduleListen(250)
        return START_STICKY
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Hey Brain background wake", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stop = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Hey Brain background wake is on")
            .setContentText(if (paused) "Microphone listening pauses while Brain is open." else "Listening for “Hey Brain” on this device.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Turn off", stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun scheduleListen(delay: Long) {
        if (!paused) handler.removeCallbacks(listenAgain).also { handler.postDelayed(listenAgain, delay) }
    }

    private fun listen() {
        if (paused || listening) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            paused = true
            startForegroundNotification()
            return
        }
        val service = recognizer ?: SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { rec ->
            recognizer = rec
            rec.setRecognitionListener(listener)
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putStringArrayListExtra("android.speech.extra.BIASING_STRINGS", arrayListOf("Hey Brain", "Brain", "Brian"))
        }
        try {
            listening = true
            service.startListening(intent)
        } catch (_: Exception) {
            listening = false
            isListening = false
            scheduleListen(retryMs)
            retryMs = (retryMs * 2).coerceAtMost(5000)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle) {
            listening = false
            isListening = false
            retryMs = 500L
            val words = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            val match = WAKE.matchEntire(words.trim())
            if (match != null) {
                val spoken = match.groupValues[1].trim()
                onWake(spoken)
            } else {
                scheduleListen(250)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            // Wait for final results so a partial "Hey Brain" does not cut off the command that follows it.
        }

        override fun onError(error: Int) {
            listening = false
            isListening = false
            scheduleListen(retryMs)
            retryMs = (retryMs * 2).coerceAtMost(5000)
        }

        override fun onReadyForSpeech(params: Bundle?) { isListening = true }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { isListening = false }
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun onWake(spoken: String) {
        paused = true
        handler.removeCallbacks(listenAgain)
        val phrase = spoken.replace(Regex("""^\s*[,.:!?-]+\s*"""), "").trim()
        getSharedPreferences(DevicePlugin.PREFS, Context.MODE_PRIVATE).edit()
            .putString(DevicePlugin.PENDING_ACTION, "wake")
            .putString(DevicePlugin.PENDING_PHRASE, phrase)
            .apply()

        val launch = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(BubbleService.EXTRA_ACTION, "wake")
            .putExtra(DevicePlugin.PENDING_PHRASE, phrase)
        try {
            startActivity(launch)
        } catch (_: Exception) {
            // Android can block background launches; the persistent notification remains the safe fallback.
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notificationWithWake())
        }
        listening = false
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notificationWithWake())
    }

    private fun notificationWithWake(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Hey Brain background wake", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val open = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(BubbleService.EXTRA_ACTION, "wake")
                .putExtra(DevicePlugin.PENDING_PHRASE, getSharedPreferences(DevicePlugin.PREFS, Context.MODE_PRIVATE).getString(DevicePlugin.PENDING_PHRASE, "")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Brain heard its wake phrase")
            .setContentText("Tap to open Brain. Your phrase is not shown in this notification.")
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Turn off", stop)
            .build()
    }

    private fun stopRecognition() {
        handler.removeCallbacks(listenAgain)
        listening = false
        isListening = false
        runCatching { recognizer?.cancel() }
    }

    override fun onDestroy() {
        stopRecognition()
        recognizer?.destroy()
        recognizer = null
        running = false
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_PAUSE = "com.tuccicybernation.brian.WAKE_PAUSE"
        const val ACTION_RESUME = "com.tuccicybernation.brian.WAKE_RESUME"
        const val ACTION_STOP = "com.tuccicybernation.brian.WAKE_STOP"
        private const val CHANNEL = "brain_wake"
        private const val NOTIFICATION_ID = 8202
        private val WAKE = Regex("""(?i)^\s*(?:hey|hay)\s+(?:brain|brian|bryan)\b[\s,.:!?-]*(.*)$""")
        @Volatile var running = false
            private set
        @Volatile var isListening = false
            private set

        fun pause(context: Context) {
            if (running) context.startService(Intent(context, WakeWordService::class.java).setAction(ACTION_PAUSE))
        }

        fun resume(context: Context) {
            if (running) context.startService(Intent(context, WakeWordService::class.java).setAction(ACTION_RESUME))
        }
    }
}
