package com.bdsbienho81.scanbh81

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import java.io.File

class WebBridge(
    private val context: Context,
    private val onParcelReceived: (String) -> Unit,
    private val onCloseScanner: () -> Unit
) {

    private val historyFile: File
        get() = File(context.filesDir, "scanbh81_history_v1.json")

    @JavascriptInterface
    fun showParcelOnNativeMap(parcelJson: String) {
        onParcelReceived(parcelJson)
    }

    @JavascriptInterface
    fun closeScanner() {
        onCloseScanner()
    }

    @JavascriptInterface
    fun saveHistoryJson(fullHistoryJson: String): Boolean {
        return try {
            historyFile.writeText(fullHistoryJson, Charsets.UTF_8)
            true
        } catch (_: Exception) {
            false
        }
    }

    @JavascriptInterface
    fun loadHistoryJson(): String {
        return try {
            if (historyFile.exists()) historyFile.readText(Charsets.UTF_8) else "[]"
        } catch (_: Exception) {
            "[]"
        }
    }

    @JavascriptInterface
    fun openExternalUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
