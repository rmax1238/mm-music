package com.lzmhhh.music

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar

    companion object {
        private const val TARGET_URL = "https://music.lzmhhh.com/"
        private const val DEFAULT_DARK_BG = "#161920"

        private val THEME_SYNC_JS = """
            (function() {
                if (window.__androidThemeSyncInstalled) return;
                window.__androidThemeSyncInstalled = true;

                function parseRgba(str) {
                    if (!str) return null;
                    var m = str.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/);
                    if (!m) return null;
                    var a = m[4] === undefined ? 1 : parseFloat(m[4]);
                    if (a < 0.5) return null;
                    return [parseInt(m[1], 10), parseInt(m[2], 10), parseInt(m[3], 10)];
                }

                function detectTopColor() {
                    var el = document.elementFromPoint(Math.floor(window.innerWidth / 2), 2);
                    while (el && el !== document) {
                        var rgb = parseRgba(getComputedStyle(el).backgroundColor);
                        if (rgb) return rgb;
                        el = el.parentElement;
                    }
                    return parseRgba(getComputedStyle(document.body).backgroundColor)
                        || parseRgba(getComputedStyle(document.documentElement).backgroundColor);
                }

                function sync() {
                    var rgb = detectTopColor();
                    if (rgb && window.AndroidTheme) {
                        window.AndroidTheme.updateSystemBars(rgb[0], rgb[1], rgb[2]);
                    }
                }

                sync();
                setTimeout(sync, 400);
                setTimeout(sync, 1200);

                var observer = new MutationObserver(function() {
                    setTimeout(sync, 120);
                });
                observer.observe(document.documentElement, {
                    attributes: true,
                    attributeFilter: ['class', 'style', 'data-theme']
                });
                if (document.body) {
                    observer.observe(document.body, {
                        attributes: true,
                        attributeFilter: ['class', 'style', 'data-theme']
                    });
                }
            })();
        """.trimIndent()
    }

    inner class ThemeBridge {
        @JavascriptInterface
        fun updateSystemBars(r: Int, g: Int, b: Int) {
            val color = Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
            val luminance = 0.299 * r + 0.587 * g + 0.114 * b
            val isLightBg = luminance > 160
            runOnUiThread {
                applySystemBarAppearance(color, isLightBg)
            }
        }
    }

    private fun applySystemBarAppearance(bgColor: Int, isLightBg: Boolean) {
        rootContainer.setBackgroundColor(bgColor)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = isLightBg
        controller.isAppearanceLightNavigationBars = isLightBg
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)

        val defaultBg = Color.parseColor(DEFAULT_DARK_BG)
        applySystemBarAppearance(defaultBg, isLightBg = false)
        webView.setBackgroundColor(defaultBg)

        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, windowInsets ->
            val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            windowInsets
        }

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.addJavascriptInterface(ThemeBridge(), "AndroidTheme")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url ?: return false
                val scheme = url.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    return false
                }
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
                    true
                } catch (_: Exception) {
                    true
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                view?.evaluateJavascript(THEME_SYNC_JS, null)
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(TARGET_URL)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
