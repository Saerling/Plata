package com.saerling.plata.sys

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.saerling.plata.BuildConfig
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Release(val code: Int, val name: String, val notes: String, val url: String, val size: Long)

/**
 * Actualizaciones desde las Releases de GitHub: una consulta pequeña (unos KB) y, si hay versión nueva,
 * la descarga con el gestor de descargas de Android. No envía ningún dato tuyo.
 */
object Updater {
    private const val API = "https://api.github.com/repos/Saerling/Plata/releases/latest"
    private const val EVERY = 12 * 3_600_000L

    /** Versión encontrada; vive en el proceso para no perderse al girar la pantalla. */
    @Volatile var found: Release? = null
    @Volatile private var activeId = -1L
    /** APK listo para instalar; la actividad lo abre al estar al frente (Android bloquea abrirlo desde segundo plano). */
    @Volatile var ready: Uri? = null
    var onReady: ((Uri) -> Unit)? = null

    /** Devuelve la versión nueva, null si ya estás al día, o lanza si no se pudo consultar. */
    fun latest(): Release? {
        val c = (URL(API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000; readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Plata-Android")
        }
        try {
            if (c.responseCode != 200) error("GitHub respondió ${c.responseCode}")
            val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val tag = j.getString("tag_name")
            val code = tag.substringAfterLast('.').filter { it.isDigit() }.toIntOrNull() ?: return null
            if (code <= BuildConfig.VERSION_CODE) return null
            val assets = j.getJSONArray("assets")
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
            val url = apk.getString("browser_download_url")
            if (!url.startsWith("https://github.com/Saerling/Plata/releases/download/")) return null
            return Release(code, tag.removePrefix("v"), j.optString("body").lines().firstOrNull().orEmpty().take(140), url, apk.optLong("size"))
        } finally { c.disconnect() }
    }

    /** ¿Toca revisar sola? Como mucho cada 12 horas. */
    fun due(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences("plata", Context.MODE_PRIVATE)
        val last = p.getLong("updCheck", 0)
        return System.currentTimeMillis() - last !in 0 until EVERY
    }

    /** Se anota solo si GitHub respondió: sin internet, vuelve a intentarlo la próxima vez. */
    fun checked(ctx: Context) = ctx.getSharedPreferences("plata", Context.MODE_PRIVATE).edit().putLong("updCheck", System.currentTimeMillis()).apply()

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun askInstallPermission(ctx: Context) {
        ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Descarga el APK y, al terminar, abre el instalador de Android (que pide confirmar). */
    fun download(ctx: Context, r: Release, onError: (String) -> Unit): Boolean {
        val app = ctx.applicationContext
        val dm = app.getSystemService(DownloadManager::class.java)
        // Si cancelaste la descarga anterior desde las notificaciones, se puede volver a empezar.
        if (activeId != -1L && running(dm, activeId)) return false
        app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.listFiles()?.forEach { if (it.name.endsWith(".apk")) it.delete() }
        val req = DownloadManager.Request(Uri.parse(r.url))
            .setTitle("Plata ${r.name}")
            .setDescription("Descargando la versión nueva")
            .setMimeType("application/vnd.android.package-archive")
            .setDestinationInExternalFilesDir(app, Environment.DIRECTORY_DOWNLOADS, "Plata-${r.name}.apk")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        val id = dm.enqueue(req)
        activeId = id
        val rx = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1) != id) return
                runCatching { app.unregisterReceiver(this) }
                activeId = -1L
                val uri = dm.getUriForDownloadedFile(id)
                if (uri == null) { onError("La descarga falló"); return }
                ready = uri
                onReady?.invoke(uri)
            }
        }
        ContextCompat.registerReceiver(app, rx, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED)
        return true
    }

    private fun running(dm: DownloadManager, id: Long): Boolean = runCatching {
        dm.query(DownloadManager.Query().setFilterById(id)).use { it.moveToFirst() && it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)).let { s -> s != DownloadManager.STATUS_FAILED && s != DownloadManager.STATUS_SUCCESSFUL } }
    }.getOrDefault(false)

    fun install(ctx: Context, uri: Uri) {
        ready = null
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
