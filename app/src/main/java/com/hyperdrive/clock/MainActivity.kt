package com.hyperdrive.clock

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.ComponentName
import android.app.WallpaperManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var assetLoader: WebViewAssetLoader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.mediaPlaybackRequiresUserGesture = false
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(HyperdriveBridge(this), "HyperdriveNative")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?) =
                request?.url?.let { assetLoader.shouldInterceptRequest(it) }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                if (uri.host == "appassets.androidplatform.net") return false
                startActivity(Intent(Intent.ACTION_VIEW, uri))
                return true
            }
        }
        setContentView(webView)
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    class HyperdriveBridge(private val activity: MainActivity) {
        @JavascriptInterface
        fun scheduleAlarm(alarmJson: String) {
            try { AlarmScheduler.scheduleFromJson(activity, alarmJson) }
            catch (_: Exception) { activity.runOnUiThread { Toast.makeText(activity, "Could not schedule this alarm", Toast.LENGTH_SHORT).show() } }
        }

        @JavascriptInterface
        fun cancelAlarm(alarmId: String) {
            AlarmScheduler.cancel(activity, alarmId)
        }

        @JavascriptInterface
        fun requestAlarmPermissions() {
            activity.runOnUiThread {
                if (Build.VERSION.SDK_INT >= 33 &&
                    activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 4102)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !activity.getSystemService(android.app.AlarmManager::class.java).canScheduleExactAlarms()) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + activity.packageName))
                    activity.startActivity(intent)
                }
                Toast.makeText(activity, "Allow notifications and Alarms & reminders for reliable alarms.", Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun openLiveWallpaperPicker() {
            activity.runOnUiThread { launchWallpaperPicker(false) }
        }

        @JavascriptInterface
        fun applyWallpaperTheme(themeId: String) {
            val allowedThemes = setOf("default", "nebula", "solar", "aurora", "ice", "crimson", "ocean", "violet", "eclipse", "supernova", "emerald", "rose")
            val selectedTheme = if (allowedThemes.contains(themeId)) themeId else "default"
            val themeBackground = when (selectedTheme) {
                "nebula" -> "nebula"
                "solar" -> "solar"
                "aurora" -> "aurora"
                "ice" -> "ice"
                "crimson" -> "crimson"
                "ocean" -> "ocean"
                "violet" -> "violet"
                "eclipse" -> "eclipse"
                "supernova" -> "supernova"
                "emerald" -> "emerald"
                "rose" -> "rose"
                else -> "deep"
            }
            activity.getSharedPreferences("hyperdrive_wallpaper_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("theme", selectedTheme).putString("background", themeBackground).apply()
            activity.runOnUiThread { launchWallpaperPicker(true) }
        }

        private fun launchWallpaperPicker(showThemeMessage: Boolean) {
            try {
                val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                    putExtra(
                        WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                        ComponentName(activity, HyperdriveWallpaperService::class.java)
                    )
                }
                activity.startActivity(intent)
                if (showThemeMessage) {
                    Toast.makeText(activity, "Theme preview ready. Confirm SET WALLPAPER to apply it.", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                Toast.makeText(activity, "Live wallpaper setup is unavailable on this device.", Toast.LENGTH_LONG).show()
            }
        }

        @JavascriptInterface
        fun setWallpaperVisualSettings(reactorTheme: String, engineEffect: String, orbitSpeed: Float,
                                       background: String, accent: String, use24: Boolean) {
            val allowedThemes = setOf("default", "violet", "sunrise", "emerald", "ice")
            val allowedEffects = setOf("ion", "plasma", "solar", "ghost")
            val allowedBackgrounds = setOf("deep", "nebula", "aurora", "void", "solar", "ice", "crimson", "ocean", "violet", "eclipse", "supernova", "emerald", "rose")
            activity.getSharedPreferences("hyperdrive_wallpaper_prefs", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("reactor_theme", if (reactorTheme in allowedThemes) reactorTheme else "default")
                .putString("engine_effect", if (engineEffect in allowedEffects) engineEffect else "ion")
                .putFloat("orbit_speed", orbitSpeed.coerceIn(1.2f, 4.5f))
                .putString("background", if (background in allowedBackgrounds) background else "deep")
                .putString("accent", if (accent.matches(Regex("^#[0-9A-Fa-f]{6}$"))) accent else "#59eaff")
                .putBoolean("use24", use24)
                .apply()
        }

        @JavascriptInterface
        fun vibrate() {
            val vibrator = activity.getSystemService(android.os.Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 180, 100, 180, 100, 350), -1))
            else legacyVibrate(vibrator)
        }

        @Suppress("DEPRECATION")
        private fun legacyVibrate(vibrator: android.os.Vibrator?) {
            vibrator?.vibrate(longArrayOf(0, 180, 100, 180, 100, 350), -1)
        }
    }
}
