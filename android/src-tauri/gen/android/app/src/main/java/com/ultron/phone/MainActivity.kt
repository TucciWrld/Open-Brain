package com.ultron.phone

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : TauriActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    // Brain is always dark: light status and navigation icons, whatever the phone's theme.
    enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
    super.onCreate(savedInstanceState)
    saveBrainLaunchAction(intent)
    // Edge to edge, Android no longer makes room for the keyboard: lift Brain above it.
    ViewCompat.setOnApplyWindowInsetsListener(findViewById<View>(android.R.id.content)) { view, insets ->
      view.setPadding(0, 0, 0, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
      insets
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    saveBrainLaunchAction(intent)
  }

  override fun onResume() {
    super.onResume()
    WakeWordService.pause(this)
  }

  override fun onStop() {
    super.onStop()
    if (getSharedPreferences(DevicePlugin.PREFS, MODE_PRIVATE).getBoolean(DevicePlugin.WAKE_ENABLED, false)) {
      WakeWordService.resume(this)
    }
  }

  private fun saveBrainLaunchAction(intent: Intent?) {
    val action = intent?.getStringExtra(BubbleService.EXTRA_ACTION) ?: return
    val edit = getSharedPreferences(DevicePlugin.PREFS, MODE_PRIVATE).edit()
      .putString(DevicePlugin.PENDING_ACTION, action)
    intent.getStringExtra(DevicePlugin.PENDING_PHRASE)?.let { edit.putString(DevicePlugin.PENDING_PHRASE, it) }
    edit.apply()
  }
}
