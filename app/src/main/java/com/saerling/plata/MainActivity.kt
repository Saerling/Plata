package com.saerling.plata

import android.Manifest
import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.BitmapFactory
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.saerling.plata.data.Adjust
import com.saerling.plata.data.Asistente
import com.saerling.plata.data.Backup
import com.saerling.plata.data.Category
import com.saerling.plata.data.FundMove
import com.saerling.plata.data.Goal
import com.saerling.plata.data.Ia
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Market
import com.saerling.plata.data.Nube
import com.saerling.plata.data.Recurring
import com.saerling.plata.data.Repo
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx
import com.saerling.plata.detect.Draft
import com.saerling.plata.detect.ReceiptParser
import com.saerling.plata.sys.BankListener
import com.saerling.plata.sys.Updater
import com.saerling.plata.ui.Actions
import com.saerling.plata.ui.App
import com.saerling.plata.ui.Cover
import com.saerling.plata.ui.Notice
import com.saerling.plata.ui.Overlay
import com.saerling.plata.ui.PillButton
import com.saerling.plata.ui.PlataTheme
import com.saerling.plata.ui.Fondo
import com.saerling.plata.ui.luzCalma
import com.saerling.plata.ui.luzCorre
import java.io.File

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_ADD = "com.saerling.plata.action.ADD"
        const val ACTION_VOICE = "com.saerling.plata.action.VOICE"
        const val ACTION_ASK = "com.saerling.plata.action.ASK"
    }

    private val repo: Repo by lazy { (application as PlataApp).repo }
    private var overlay by mutableStateOf<Overlay?>(null)
    private var access by mutableStateOf(false)
    private var readerStuck by mutableStateOf(false)
    private var lastSeen by mutableStateOf<Triple<Long, String, String>?>(null)
    private val checkReader = Runnable { readerStuck = true }
    private var unlocked by mutableStateOf(false)
    private var update by mutableStateOf(Updater.found)
    private var pendingTx by mutableLongStateOf(0L)
    /** La hora con la que se calcula «hoy»: se refresca al volver, para no mostrar las cifras de ayer. */
    private var now by mutableLongStateOf(System.currentTimeMillis())
    /** Cuándo se abrió la cámara, el dictado o un archivo: volver de ahí no pide la huella otra vez. */
    private var away = 0L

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

    private val keyguardLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == RESULT_OK) unlocked = true else declined = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        super.onCreate(savedInstanceState)
        if (repo.settings().lock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        repo.load()
        // Al recrearse o volver desde Recientes, Android entrega otra vez el mismo intent: sin esto se reabría el registro.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handle(intent)
        if (repo.settings().autoUpdate && Updater.due(this)) checkUpdate(manual = false)
        setContent {
            val s by repo.state.collectAsStateWithLifecycle()
            // Plata pinta toda la pantalla: el fondo de la ventana solo sirve para abrir, después sería pintar dos veces cada cuadro.
            LaunchedEffect(Unit) { withFrameNanos {}; window.setBackgroundDrawable(null) }
            PlataTheme(s.settings.theme) {
                LaunchedEffect(s.settings.lock) {
                    if (s.settings.lock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                if (s.settings.lock && !unlocked) {
                    remember { luzCalma = 0f }
                    LaunchedEffect(Unit) { luzCorre() }
                    Box(Modifier.fillMaxSize()) {
                        Fondo()
                        Cover(null, null, 0L, false)
                        PillButton("Desbloquear", Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 48.dp), primary = false) { authenticate() }
                    }
                } else {
                    LaunchedEffect(pendingTx, s.loaded) {
                        if (pendingTx != 0L && s.loaded) { s.txs.firstOrNull { it.id == pendingTx }?.let { overlay = Overlay.Edit(it) }; pendingTx = 0L }
                    }
                    App(s, actions, overlay = overlay, update = update, now = now, onOverlay = { overlay = it })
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
        now = System.currentTimeMillis()
        access = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        // Solo si Android soltó el lector (pasa tras actualizar la app).
        readerStuck = false
        BankListener.heal(this)
        if (access && !BankListener.connected) {
            // El aviso en pantalla espera a que termine el intento de reconectar.
            window.decorView.removeCallbacks(checkReader)
            window.decorView.postDelayed(checkReader, 6_000)
        }
        lastSeen = BankListener.lastSeen(this)
        if (away != 0L && SystemClock.elapsedRealtime() - away > 3 * 60_000) unlocked = false
        away = 0L
        // Si acabas de cancelar, se queda el botón «Desbloquear» en vez de volver a preguntar sin parar.
        if (repo.settings().lock && !unlocked) { if (!declined) authenticate(); declined = false } else unlocked = true
        if (repo.state.value.loaded) {
            repo.refreshRecurring()
            // Lo que ya pasó (una fecha de pago vencida, días sin pasaje que terminaron) se borra solo.
            repo.update { val live = Market.live(it.adjusts, now); if (live.size != it.adjusts.size) it.copy(adjusts = live) else it }
        }
        // El instalador solo se abre con Plata al frente; si la descarga terminó mientras estabas fuera, se abre al volver.
        Updater.onReady = { uri -> runOnUiThread { Notice.now = null; runCatching { Updater.install(this, uri) }.onFailure { toast("No se pudo abrir el instalador") } } }
        Updater.ready?.let { Updater.onReady?.invoke(it) }
    }

    override fun onPause() {
        super.onPause()
        window.decorView.removeCallbacks(checkReader)
        Updater.onReady = null
    }

    override fun onStop() {
        super.onStop()
        if (repo.settings().lock && !isChangingConfigurations && away == 0L) unlocked = false
        if (!asking) declined = false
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

    private var asking = false
    private var declined = false

    /** Huella, cara o el PIN del teléfono, con el diálogo de Android. */
    private fun authenticate() {
        if (asking) return
        val kg = getSystemService(KeyguardManager::class.java)
        if (!kg.isDeviceSecure) { unlocked = true; return }
        if (Build.VERSION.SDK_INT < 29) {
            @Suppress("DEPRECATION") val i = kg.createConfirmDeviceCredentialIntent("Desbloquear Plata", null)
            if (i == null) unlocked = true else keyguardLauncher.launch(i)
            return
        }
        val b = BiometricPrompt.Builder(this).setTitle("Desbloquear Plata")
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
        asking = true
        b.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { asking = false; unlocked = true }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) { asking = false; declined = true }
        })
    }

    /** Abre otra app para traer algo (foto, voz, archivo) sin que el bloqueo borre lo que ibas escribiendo. */
    private fun <I> ActivityResultLauncher<I>.go(input: I) {
        away = SystemClock.elapsedRealtime()
        try { launch(input) } catch (e: Exception) { away = 0L; throw e }
    }

    /** Decodifica la foto reducida (≈1600 px) fuera del hilo principal: suficiente para leer el recibo sin gastar 48 MB. */
    private fun ocrScaled(uri: Uri) {
        Thread {
            val bmp = runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                var sample = 1
                while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1600) sample *= 2
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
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
                    repo.importBackup(r)
                    r.tx.size
                } else {
                    val l = Backup.fromCsv(text) { d, k -> repo.guessCategory(d, k) }
                    repo.importCsv(l); l.size
                }
            }.getOrElse { -1 }
            runOnUiThread { if (n < 0) toast("No reconocí el formato") else toast("Leí $n movimientos; los que ya tenías no se repiten") }
        }.start()
    }

    private fun checkUpdate(manual: Boolean) {
        Thread {
            val r = runCatching { Updater.latest() }.onSuccess { Updater.checked(this) }
            runOnUiThread {
                r.onSuccess { update = it; Updater.found = it; if (manual) toast(if (it == null) "Tienes la última versión" else "Hay una versión nueva: ${it.name}") }
                    .onFailure { if (manual) toast("No pude consultar GitHub ahora") }
            }
        }.start()
    }

    /** Avisos propios: la píldora sobre la barra. */
    private fun toast(m: String) = Notice.show(m)

    /** Quita el aviso de un movimiento que ya resolviste aquí. */
    private fun read(id: Long) = NotificationManagerCompat.from(this).cancel(id.toInt())

    private val actions = object : Actions {
        override fun save(t: Tx) {
            // Al anotar algo nuevo, si con eso llegas al 80 % o pasas el tope, lo dice.
            if (t.id == 0L) repo.capNotice(t)?.let(::toast) else read(t.id)
            repo.save(t)
        }
        override fun confirm(t: Tx) { repo.confirm(t); read(t.id) }
        override fun confirmAll() { repo.state.value.pending.forEach { read(it.id) }; repo.confirmAll() }
        override fun delete(t: Tx) { repo.delete(t.id); read(t.id) }
        override fun restore(t: Tx) { repo.restore(t) }
        override fun addDrafts(list: List<Draft>, source: Source) {
            val cap = repo.capNotice(list)
            repo.addDrafts(list, source); toast(cap ?: if (list.size == 1) "Anotado" else "Anotados ${list.size} movimientos")
        }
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
            runCatching { voiceLauncher.go(i) }.onFailure { toast("Tu teléfono no tiene dictado por voz") }
        }
        override fun photo(fromGallery: Boolean, onResult: (Draft?) -> Unit) {
            onPhoto = onResult
            runCatching {
                if (fromGallery) galleryLauncher.go(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                else {
                    cameraLauncher.go(photoUri)
                }
            }.onFailure { toast("No hay cámara disponible") }
        }
        override fun exportJson() { exportText = Backup.toJson(repo.state.value, full = true); createJson.go("plata-copia.json") }
        override fun exportCsv() { exportText = Backup.toCsv(repo.state.value.txs); createCsv.go("plata-movimientos.csv") }
        override fun importFile() { openDoc.go(arrayOf("application/json", "text/*", "text/csv", "text/comma-separated-values")) }
        override fun openNotificationAccess() {
            val cn = ComponentName(this@MainActivity, BankListener::class.java)
            val detail = if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, cn.flattenToString()) else null
            runCatching { startActivity(detail ?: Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                .onFailure { runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        }
        override fun notificationAccess(): Boolean = access
        override fun readerDown(): Boolean = access && readerStuck && !BankListener.connected
        override fun readerLast(): Triple<Long, String, String>? = lastSeen
        override fun openBattery() {
            runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))) }
        }
        override fun requestPostNotifications() { if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }
        override fun addFund(amount: Long, note: String) { repo.addFund(amount, note); toast(if (amount > 0) "Apartado al fondo" else "Retirado del fondo") }
        override fun deleteFund(id: Long) { repo.deleteFund(id) }
        override fun restoreFund(m: FundMove) { repo.restoreFund(m) }
        override fun testAi(key: String, model: String) {
            if (key.isBlank()) { toast("Escribe la clave"); return }
            Notice.show("Probando con Gemini", busy = true)
            Thread {
                val r = Ia.test(key, model)
                runOnUiThread {
                    r.onSuccess { m -> if (m != model) repo.update { it.copy(aiModel = m) }; toast("Gemini responde con $m") }
                        .onFailure { toast("No funcionó: revisa la clave o el modelo") }
                }
            }.start()
        }
        override fun checkUpdate() { this@MainActivity.checkUpdate(manual = true) }
        override fun installUpdate() {
            val r = update ?: return
            if (!Updater.canInstall(this@MainActivity)) {
                // Aviso del sistema: el propio quedaría tapado por la pantalla de permisos que se abre.
                android.widget.Toast.makeText(this@MainActivity, "Permite que Plata instale su actualización y vuelve a tocar Actualizar", android.widget.Toast.LENGTH_LONG).show()
                Updater.askInstallPermission(this@MainActivity)
                return
            }
            val started = Updater.download(this@MainActivity, r) { msg -> runOnUiThread { toast(msg) } }
            if (started) Notice.show("Descargando Plata ${r.name}", busy = true) else toast("La descarga ya está en curso")
        }
        override fun cloud(on: Boolean) {
            repo.update { it.copy(cloudOn = on) }
            if (!on) Nube.forget(this@MainActivity) { ok ->
                runOnUiThread { toast(if (ok) "Copia de la nube borrada" else "Desconectado, pero no pude borrar la copia: conéctate y vuelve a intentarlo") }
            }
        }
        override fun cloudRetry() { Nube.push(this@MainActivity, repo.state.value, force = true) }
        override fun cloudCode() {
            val code = Nube.code(this@MainActivity)
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Código de Plata", "Autoriza mi Plata con este código: $code"))
            toast("Código copiado: pégalo en tu chat con Claude")
        }
        override fun wipe() { repo.wipe(); toast("Datos borrados") }
        override fun toast(msg: String) { this@MainActivity.toast(msg) }
        override fun plan(text: String): String? {
            val r = Asistente.applyPlan(text, repo.state.value) ?: return null
            if (r.first != repo.state.value.settings.adjusts) repo.update { it.copy(adjusts = r.first) }
            return r.second
        }
        override fun setAdjusts(l: List<Adjust>) { repo.update { it.copy(adjusts = l) } }
    }
}
