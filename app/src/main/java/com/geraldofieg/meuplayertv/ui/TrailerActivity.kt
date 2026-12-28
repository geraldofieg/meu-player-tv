package com.geraldofieg.meuplayertv.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.geraldofieg.meuplayertv.debug.AppLog

/** Toca o trailer do YouTube dentro do app, sem sair para outro aplicativo. */
class TrailerActivity : AppCompatActivity() {
    private var web: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var started = false
    private var rawValue = ""
    private var lastState = "página ainda carregando"
    private var closing = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        rawValue = intent.getStringExtra(EXTRA_VALUE).orEmpty()
        val id = Trailer.videoId(rawValue)
        if (id == null) {
            openOutside()
            return
        }
        val view = try {
            WebView(this)
        } catch (error: Throwable) {
            AppLog.e("TRAILER", "este aparelho não tem WebView: ${error.message}")
            openOutside()
            return
        }
        web = view
        view.setBackgroundColor(Color.BLACK)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true || request?.url?.host?.contains("youtube") == true) {
                    AppLog.w("TRAILER", "falha ao carregar ${request?.url?.host}: ${error?.description} (${error?.errorCode})")
                }
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    AppLog.w("TRAILER", "erro na página do player: ${message.message().take(200)}")
                }
                return true
            }
        }
        view.addJavascriptInterface(Bridge(), "Android")

        val hint = TextView(this).apply {
            text = "OK pausa/continua   ◀ ▶ voltam/avançam 10 s   Voltar fecha"
            setTextColor(Color.WHITE)
            setBackgroundColor(0xAA000000.toInt())
            textSize = 15f
            setPadding(24, 12, 24, 12)
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(view, FrameLayout.LayoutParams(-1, -1))
            addView(hint, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = 48 })
        })
        // O YouTube exige saber quem está embutindo o vídeo. Usar "https://www.youtube.com" como endereço
        // da página faz o YouTube recusar (erro 152); sem endereço nenhum ele recusa com erro 153.
        // O recomendado para aplicativos é "https://" + nome do pacote do app.
        val origin = "https://$packageName"
        AppLog.i("TRAILER", "abrindo trailer dentro do app (vídeo $id, ${webViewVersion()})")
        view.loadDataWithBaseURL(origin, html(id, origin), "text/html", "utf-8", null)
        handler.postDelayed({ hint.visibility = View.GONE }, 8_000)
        handler.postDelayed({
            if (!started) {
                AppLog.w("TRAILER", "o trailer não começou em 20 s (último estado: $lastState); abrindo fora do app")
                openOutside()
            }
        }, 20_000)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) Device.immersive(this)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> return run("toggle()")
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> return run("seek(-10)")
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> return run("seek(10)")
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun run(script: String): Boolean {
        web?.evaluateJavascript(script, null)
        return true
    }

    private fun openOutside() {
        if (closing) return
        closing = true
        Trailer.openOutside(this, rawValue)
        finish()
    }

    override fun onPause() {
        web?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web?.destroy()
        web = null
        super.onDestroy()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun onApiReady() {
            runOnUiThread { lastState = "API do YouTube carregada"; AppLog.i("TRAILER", "API do YouTube carregada") }
        }

        @JavascriptInterface
        fun onReady() {
            runOnUiThread { lastState = "player pronto"; AppLog.i("TRAILER", "player pronto, pedindo para tocar") }
        }

        @JavascriptInterface
        fun onError(code: Int) {
            runOnUiThread {
                AppLog.w("TRAILER", "o YouTube recusou tocar aqui (código $code: ${errorMeaning(code)})")
                Toast.makeText(this@TrailerActivity, "Este trailer não pode tocar dentro do app. Abrindo no YouTube…", Toast.LENGTH_LONG).show()
                openOutside()
            }
        }

        @JavascriptInterface
        fun onState(state: Int) {
            runOnUiThread {
                lastState = "estado $state"
                if ((state == 1 || state == 3) && !started) {
                    started = true
                    AppLog.i("TRAILER", "trailer começou a tocar dentro do app")
                }
            }
        }
    }

    private fun errorMeaning(code: Int): String = when (code) {
        2 -> "código do vídeo inválido"
        5 -> "o player não conseguiu tocar este formato"
        100 -> "vídeo removido ou privado"
        101, 150 -> "o dono do vídeo não permite tocar fora do YouTube"
        152 -> "o YouTube recusou o endereço de quem está embutindo"
        153 -> "o YouTube não recebeu o endereço de quem está embutindo"
        else -> "motivo desconhecido"
    }

    private fun webViewVersion(): String {
        if (android.os.Build.VERSION.SDK_INT < 26) return "WebView versão desconhecida"
        return WebView.getCurrentWebViewPackage()?.let { "WebView ${it.versionName}" } ?: "WebView versão desconhecida"
    }

    private fun html(id: String, origin: String): String = """
        <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#p{width:100%;height:100%}</style></head>
        <body><div id="p"></div>
        <script>
        var player;
        function onYouTubeIframeAPIReady(){
          Android.onApiReady();
          player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',
            playerVars:{autoplay:1,controls:0,rel:0,playsinline:1,modestbranding:1,fs:0,iv_load_policy:3,
                        enablejsapi:1,origin:'$origin',widget_referrer:'$origin'},
            events:{onReady:function(e){Android.onReady();e.target.playVideo();},
                    onStateChange:function(e){Android.onState(e.data);},
                    onError:function(e){Android.onError(e.data);}}});
        }
        function toggle(){ if(!player) return; if(player.getPlayerState()==1){player.pauseVideo();}else{player.playVideo();} }
        function seek(d){ if(!player) return; player.seekTo(player.getCurrentTime()+d,true); }
        </script>
        <script src="https://www.youtube.com/iframe_api"></script></body></html>
    """.trimIndent()

    companion object {
        const val EXTRA_VALUE = "trailer_value"
    }
}
