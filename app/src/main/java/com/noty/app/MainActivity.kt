package com.noty.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private var pending: Uri? = null
    private var loaded = false
    private var cb: ValueCallback<Array<Uri>>? = null

    private val pick = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        cb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        cb = null
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        web = WebView(this)
        setContentView(web)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, u: String?) {
                loaded = true
                pending?.let { send(it); pending = null }
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                w: WebView?, c: ValueCallback<Array<Uri>>?, p: FileChooserParams?
            ): Boolean {
                cb?.onReceiveValue(null)
                cb = c
                return try {
                    pick.launch(p!!.createIntent())
                    true
                } catch (e: Exception) {
                    cb = null
                    false
                }
            }
        }
        web.loadUrl("file:///android_asset/Inkwell.html")
        handle(intent)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        handle(i)
    }

    private fun handle(i: Intent?) {
        val u = i?.data ?: return
        if (loaded) send(u) else pending = u
    }

    private fun send(u: Uri) {
        if (u.scheme == "http" || u.scheme == "https") {
            Toast.makeText(this, "Downloading PDF...", Toast.LENGTH_SHORT).show()
            Thread {
                try {
                    val c = java.net.URL(u.toString()).openConnection() as java.net.HttpURLConnection
                    c.connectTimeout = 15000
                    c.readTimeout = 30000
                    c.instanceFollowRedirects = true
                    val bytes = c.inputStream.use { it.readBytes() }
                    runOnUiThread { push(bytes) }
                } catch (e: Exception) {
                    runOnUiThread {
                        Toast.makeText(this, "Could not download the PDF", Toast.LENGTH_LONG).show()
                    }
                }
            }.start()
        } else {
            val bytes = contentResolver.openInputStream(u)?.use { it.readBytes() } ?: return
            push(bytes)
        }
    }

    private fun push(bytes: ByteArray) {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        web.evaluateJavascript("inkwellOpenPdf('$b64','document.pdf')", null)
    }
}
