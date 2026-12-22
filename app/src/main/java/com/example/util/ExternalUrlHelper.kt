package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.net.URI
import java.util.Locale

/**
 * Valida y abre enlaces externos restringidos exclusivamente a HTTPS
 * con host válido y sin credenciales incrustadas.
 */
object ExternalUrlHelper {

    fun isSafeHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.any { it.isISOControl() || it.isWhitespace() }) return false
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https") return false
        val host = uri.host?.trim() ?: return false
        if (host.isEmpty()) return false
        if (uri.userInfo != null) return false
        return true
    }

    fun openSafeHttpsUrl(
        context: Context,
        rawUrl: String,
        fallbackMessage: String
    ): Boolean {
        if (!isSafeHttpsUrl(rawUrl)) {
            Toast.makeText(context, fallbackMessage, Toast.LENGTH_SHORT).show()
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl.trim()))
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, fallbackMessage, Toast.LENGTH_SHORT).show()
            false
        } catch (_: SecurityException) {
            Toast.makeText(context, fallbackMessage, Toast.LENGTH_SHORT).show()
            false
        }
    }
}
