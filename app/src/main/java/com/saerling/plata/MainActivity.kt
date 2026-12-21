package com.saerling.plata

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.view.WindowManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.saerling.plata.ui.PillButton
import java.io.File
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.saerling.plata.data.Backup
import com.saerling.plata.data.Category
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Repo
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx
import com.saerling.plata.detect.Draft
import com.saerling.plata.detect.ReceiptParser
import com.saerling.plata.sys.BankListener
import com.saerling.plata.ui.Actions
import com.saerling.plata.ui.App
import com.saerling.plata.ui.Logo
import com.saerling.plata.ui.Overlay
import com.saerling.plata.ui.P
import com.saerling.plata.ui.PlataTheme

class MainActivity : FragmentActivity() {
    companion object {
        const val ACTION_ADD = "com.saerling.plata.action.ADD"
        const val ACTION_VOICE = "com.saerling.plata.action.VOICE"
        const val ACTION_ASK = "com.saerling.plata.action.ASK"
    }

    private val repo: Repo by lazy { (application as PlataApp).repo }
    private var overlay by mutableStateOf<Overlay?>(null)
    private var access by mutableStateOf(false)
    private var unlocked by mutableStateOf(false)
    private var update by mutableStateOf(com.saerling.plata.sys.Updater.found)
    private var pendingTx by mutableStateOf(0L)

    private var onVoice: ((String) -> Unit)? = null
    private var onPhoto: ((Draft?) -> Unit)? = null
    private var exportText: String = ""

    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { onVoice?.invoke(it) }
    }
    private val photoFile by lazy { File(File(cacheDir, "recibos").apply { mkdirs() }, "recibo.jpg") }
    private val photoUri: Uri by lazy { FileProvider.getUriForFile(this, "$packageName.fotos", photoFile) }
    /** Foto a resolución completa (la miniatura no alcanza para leer un recibo). */
    private val cameraLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) onPhoto?.invoke(null) else ocrScaled(photoUri)
    }
    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) onPhoto?.invoke(null) else ocrScaled(uri)
    }
    private val createJson = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(::writeExport) }
    private val createCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(::writeExport) }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(::importFrom) }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repo.load()
        handle(intent)
        if (repo.settings().autoUpdate && com.saerling.plata.sys.Updater.due(this)) checkUpdate(manual = false)
        setContent {
            val s by repo.state.collectAsStateWithLifecycle()
            PlataTheme(s.settings.theme) {
                LaunchedEffect(s.settings.lock) {
                    if (s.settings.lock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (s.settings.lock && !unlocked) {
                    Box(Modifier.fillMaxSize().background(P.bg), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Logo(56.dp)
                            Spacer(Modifier.height(24.dp))
                            PillButton("Desbloquear") { authenticate() }
                        }
                    }
                } else {
                    LaunchedEffect(pendingTx, s.loaded) {
                        if (pendingTx != 0L && s.loaded) { s.txs.firstOrNull { it.id == pendingTx }?.let { overlay = Overlay.Edit(it) }; pendingTx = 0L }
                    }
                    App(s, actions, overlay = overlay, update = update, onOverlay = { overlay = it })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        access = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        if (access && Build.VERSION.SDK_INT >= 24) runCatching { android.service.notification.NotificationListenerService.requestRebind(ComponentName(this, BankListener::class.java)) }
        if (repo.settings().lock && !unlocked) authenticate() else unlocked = true
        if (repo.state.value.loaded) {
            repo.refreshRecurring()
            // Lo que ya pasó (una fecha de pago vencida, días sin pasaje que terminaron) se borra solo.
            val adj = repo.settings().adjusts
            val live = com.saerling.plata.data.Market.live(adj, System.currentTimeMillis())
            if (live.size != adj.size) repo.update { it.copy(adjusts = live) }
        }
        // El instalador solo se abre con Plata al frente; si la descarga terminó mientras estabas fuera, se abre al volver.
        com.saerling.plata.sys.Updater.onReady = { uri -> runOnUiThread { runCatching { com.saerling.plata.sys.Updater.install(this, uri) }.onFailure { toast("No se pudo abrir el instalador") } } }
        com.saerling.plata.sys.Updater.ready?.let { com.saerling.plata.sys.Updater.onReady?.invoke(it) }
    }

    override fun onPause() {
        super.onPause()
        com.saerling.plata.sys.Updater.onReady = null
    }

    override fun onStop() {
        super.onStop()
        if (repo.settings().lock && !isChangingConfigurations) unlocked = false
    }

    private fun handle(i: Intent?) {
        when (i?.action) {
            ACTION_ADD -> overlay = Overlay.Add()
            ACTION_VOICE -> { overlay = Overlay.Add(); actions.voice { overlay = Overlay.Add(text = it) } }
            ACTION_ASK -> overlay = Overlay.Ask()
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let { overlay = Overlay.Add(text = it) }
        }
        val tx = i?.getLongExtra("tx", 0L) ?: 0L
        if (tx != 0L) pendingTx = tx
    }

    private fun authenticate() {
        val bm = BiometricManager.from(this)
        val auth = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK
        if (bm.canAuthenticate(auth) != BiometricManager.BIOMETRIC_SUCCESS) { unlocked = true; return }
        val info = BiometricPrompt.PromptInfo.Builder().setTitle("Desbloquear Plata").setAllowedAuthenticators(auth).apply {
            if (Build.VERSION.SDK_INT < 30) setNegativeButtonText("Cancelar")
        }.build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked = true }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode == BiometricPrompt.ERROR_NO_BIOMETRICS || errorCode == BiometricPrompt.ERROR_HW_NOT_PRESENT) unlocked = true
            }
        }).authenticate(info)
    }

    /** Decodifica la foto reducida (≈1600 px) fuera del hilo principal: suficiente para leer el recibo sin gastar 48 MB. */
    private fun ocrScaled(uri: Uri) {
        Thread {
            val bmp = runCatching {
                val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
                var sample = 1
                while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1600) sample *= 2
                contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
            }.getOrNull()
            runOnUiThread { if (bmp == null) { toast("No pude abrir la foto"); onPhoto?.invoke(null) } else ocr(InputImage.fromBitmap(bmp, 0)) }
        }.start()
    }

    private fun ocr(img: InputImage) {
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        rec.process(img)
            .addOnCompleteListener { rec.close() }
            .addOnSuccessListener { r ->
                val got = ReceiptParser.parse(r.text)
                if (got == null) { toast("No encontré un total en la foto"); onPhoto?.invoke(null) }
                else onPhoto?.invoke(Draft(got.first, Kind.EXPENSE, got.second, System.currentTimeMillis()))
            }
            .addOnFailureListener { toast("No pude leer el recibo"); onPhoto?.invoke(null) }
    }

    private fun writeExport(uri: Uri) {
        Thread {
            runCatching { contentResolver.openOutputStream(uri)?.use { it.write(exportText.toByteArray()) } }
                .onSuccess { runOnUiThread { toast("Listo, archivo guardado") } }
                .onFailure { runOnUiThread { toast("No se pudo guardar") } }
        }.start()
    }

    private fun importFrom(uri: Uri) {
        Thread {
            val text = runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (text.isNullOrBlank()) { runOnUiThread { toast("Archivo vacío") }; return@Thread }
            val n = runCatching {
                if (text.trimStart().startsWith("{")) {
                    val r = Backup.fromJson(text)
                    r.cats.forEach(repo::saveCategory); r.rec.forEach(repo::saveRecurring); r.goals.forEach(repo::saveGoal); repo.importFund(r.fund); repo.importAll(r.tx)
                    r.tx.size
                } else {
                    val l = Backup.fromCsv(text) { d, k -> repo.guessCategory(d, k) }
                    repo.importAll(l); l.size
                }
            }.getOrElse { -1 }
            runOnUiThread { toast(if (n < 0) "No reconocí el formato" else "Importados $n movimientos") }
        }.start()
    }

    private fun checkUpdate(manual: Boolean) {
        Thread {
            val r = runCatching { com.saerling.plata.sys.Updater.latest() }
            runOnUiThread {
                r.onSuccess { update = it; com.saerling.plata.sys.Updater.found = it; if (manual) toast(if (it == null) "Tienes la última versión" else "Hay una versión nueva: ${it.name}") }
                    .onFailure { if (manual) toast("No pude consultar GitHub ahora") }
            }
        }.start()
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private val actions = object : Actions {
        override fun save(t: Tx) { repo.save(t) }
        override fun confirm(t: Tx) { repo.confirm(t); NotificationManagerCompat.from(this@MainActivity).cancel(t.id.toInt()) }
        override fun confirmAll() { repo.confirmAll() }
        override fun delete(t: Tx) { repo.delete(t.id); NotificationManagerCompat.from(this@MainActivity).cancel(t.id.toInt()) }
        override fun restore(t: Tx) { repo.restore(t) }
        override fun addDrafts(list: List<Draft>, source: Source) { repo.addDrafts(list, source); toast(if (list.size == 1) "Anotado" else "Anotados ${list.size} movimientos") }
        override fun guess(text: String, kind: Kind) = repo.guessCategory(text, kind)
        override fun settings(f: (com.saerling.plata.data.Settings) -> com.saerling.plata.data.Settings) { repo.update(f) }
        override fun saveCategory(c: Category) { repo.saveCategory(c) }
        override fun deleteCategory(name: String) { repo.deleteCategory(name) }
        override fun saveRecurring(r: Recurring) { repo.saveRecurring(r) }
        override fun deleteRecurring(id: Long) { repo.deleteRecurring(id) }
        override fun saveGoal(g: Goal) { repo.saveGoal(g) }
        override fun deleteGoal(id: Long) { repo.deleteGoal(id) }
        override fun voice(onText: (String) -> Unit) {
            onVoice = onText
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-CO")
                .putExtra(RecognizerIntent.EXTRA_PROMPT, "Dime tus movimientos: «almuerzo dieciocho mil, uber doce mil»")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            runCatching { voiceLauncher.launch(i) }.onFailure { toast("Tu teléfono no tiene dictado por voz") }
        }
        override fun photo(fromGallery: Boolean, onResult: (Draft?) -> Unit) {
            onPhoto = onResult
            runCatching {
                if (fromGallery) galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                else {
                    cameraLauncher.launch(photoUri)
                }
            }.onFailure { toast("No hay cámara disponible") }
        }
        override fun exportJson() { exportText = Backup.toJson(repo.state.value); createJson.launch("plata-copia.json") }
        override fun exportCsv() { exportText = Backup.toCsv(repo.state.value.txs); createCsv.launch("plata-movimientos.csv") }
        override fun importFile() { openDoc.launch(arrayOf("application/json", "text/*", "text/csv", "text/comma-separated-values")) }
        override fun openNotificationAccess() {
            val cn = ComponentName(this@MainActivity, BankListener::class.java)
            val detail = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()) else null
            runCatching { startActivity(detail ?: Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .onFailure { runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        }
        override fun notificationAccess(): Boolean = access
        override fun requestPostNotifications() { if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }
        override fun addFund(amount: Long, note: String) { repo.addFund(amount, note); toast(if (amount > 0) "Apartado al fondo" else "Retirado del fondo") }
        override fun deleteFund(id: Long) { repo.deleteFund(id) }
        override fun testAi(key: String, model: String) {
            if (key.isBlank()) { toast("Escribe la clave"); return }
            Thread {
                val r = com.saerling.plata.data.Ia.test(key, model)
                runOnUiThread {
                    r.onSuccess { m -> if (m != model) repo.update { it.copy(aiModel = m) }; toast("Gemini responde con $m") }
                        .onFailure { toast("No funcionó: revisa la clave o el modelo") }
                }
            }.start()
        }
        override fun checkUpdate() { this@MainActivity.checkUpdate(manual = true) }
        override fun installUpdate() {
            val r = update ?: return
            if (!com.saerling.plata.sys.Updater.canInstall(this@MainActivity)) {
                toast("Permite que Plata instale su actualización y vuelve a tocar Actualizar")
                com.saerling.plata.sys.Updater.askInstallPermission(this@MainActivity)
                return
            }
            val started = com.saerling.plata.sys.Updater.download(this@MainActivity, r) { msg -> runOnUiThread { toast(msg) } }
            toast(if (started) "Descargando Plata ${r.name}…" else "La descarga ya está en curso")
        }
        override fun cloud(on: Boolean) {
            repo.update { it.copy(cloudOn = on) }
            if (!on) com.saerling.plata.data.Nube.forget(this@MainActivity) { ok ->
                runOnUiThread { toast(if (ok) "Copia de la nube borrada" else "Desconectado, pero no pude borrar la copia: conéctate y vuelve a intentarlo") }
            }
        }
        override fun cloudRetry() { com.saerling.plata.data.Nube.push(this@MainActivity, repo.state.value, force = true) }
        override fun cloudCode() {
            val code = com.saerling.plata.data.Nube.code(this@MainActivity)
            getSystemService(android.content.ClipboardManager::class.java).setPrimaryClip(android.content.ClipData.newPlainText("Código de Plata", "Autoriza mi Plata con este código: $code"))
            toast("Código copiado: pégalo en tu chat con Claude")
        }
        override fun wipe() { repo.wipe(); toast("Datos borrados") }
        override fun toast(msg: String) { this@MainActivity.toast(msg) }
        override fun plan(text: String): String? {
            val r = com.saerling.plata.data.Asistente.applyPlan(text, repo.state.value) ?: return null
            if (r.first != repo.state.value.settings.adjusts) repo.update { it.copy(adjusts = r.first) }
            return r.second
        }
        override fun setAdjusts(l: List<com.saerling.plata.data.Adjust>) { repo.update { it.copy(adjusts = l) } }
    }
}
