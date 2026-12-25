package com.saerling.plata.detect

import com.saerling.plata.data.Kind
import java.util.Locale

/** Lo que se pudo leer de una notificación o SMS del banco. */
data class Detected(
    val amount: Long,
    val kind: Kind,
    val merchant: String,
    val bank: String,
    val method: String,
    val raw: String,
)

/**
 * Lee notificaciones y SMS de bancos colombianos sin red ni IA: solo expresiones regulares.
 * Nunca pide ni guarda claves; ignora códigos de verificación y mensajes de seguridad.
 */
object BankParser {

    /** Paquetes conocidos de bancos y billeteras (se completa con palabras clave en el texto). */
    val bankPackages = mapOf(
        "com.todo1.mobile" to "Bancolombia",
        "com.bancolombia.app" to "Bancolombia",
        "co.com.bancolombia.personas" to "Bancolombia",
        "co.com.bancolombia.mibancolombia" to "Bancolombia",
        "com.bancolombia.alacarta" to "Bancolombia a la mano",
        "com.nequi.MobileApp" to "Nequi",
        "com.davivienda.daviplataapp" to "Daviplata",
        "com.davivienda.daviviendaapp" to "Davivienda",
        "com.davivienda.mobile" to "Davivienda",
        "com.nu.production" to "Nu",
        "co.com.bbva.mb" to "BBVA",
        "com.bbva.bbvacontigo" to "BBVA",
        "com.grupoaval.bocc" to "Banco de Occidente",
        "com.bancodebogota.bancamovil" to "Banco de Bogotá",
        "com.grupoaval.bancodebogota" to "Banco de Bogotá",
        "com.avvillas.bancamovil" to "AV Villas",
        "com.bancopopular.bancamovil" to "Banco Popular",
        "com.scotiabankcolpatria.mobile" to "Scotiabank Colpatria",
        "com.itau.colombia" to "Itaú",
        "co.com.bancofalabella.mobile" to "Falabella",
        "com.lulobank.app" to "Lulo Bank",
        "com.rappi.pay" to "RappiPay",
        "co.movii.app" to "Movii",
        "com.dale.app" to "dale!",
        "co.bold.app" to "Bold",
        "com.bancocajasocial.mobile" to "Banco Caja Social",
        "com.mibanco.app" to "Mibanco",
        "com.google.android.apps.walletnfcrel" to "Google Wallet",
        "com.samsung.android.spay" to "Samsung Wallet",
        "com.paypal.android.p2pmobile" to "PayPal",
        "com.mercadopago.wallet" to "Mercado Pago",
    )

    /** Apps de mensajes: los SMS del banco llegan como notificación suya (no hace falta permiso de SMS). */
    val smsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.android.messaging",
        "com.motorola.messaging",
        "com.oneplus.mms",
        "com.miui.mms",
    )

    private val bankWords = listOf(
        "bancolombia" to "Bancolombia", "nequi" to "Nequi", "daviplata" to "Daviplata",
        "davivienda" to "Davivienda", "nu colombia" to "Nu", "nubank" to "Nu", "bbva" to "BBVA",
        "banco de bogota" to "Banco de Bogotá", "occidente" to "Banco de Occidente", "av villas" to "AV Villas",
        "popular" to "Banco Popular", "colpatria" to "Scotiabank Colpatria", "itau" to "Itaú",
        "falabella" to "Falabella", "lulo" to "Lulo Bank", "rappipay" to "RappiPay", "rappicard" to "RappiPay",
        "movii" to "Movii", "dale!" to "dale!", "caja social" to "Banco Caja Social", "bre-b" to "Bre-B",
        "mercado pago" to "Mercado Pago", "paypal" to "PayPal",
    )

    /** Códigos cortos de SMS de bancos en Colombia. */
    private val shortCodes = mapOf(
        "85540" to "Bancolombia", "87400" to "Bancolombia", "85954" to "Davivienda", "85888" to "Nequi",
        "890176" to "Bancolombia", "85784" to "Daviplata",
    )

    /** Códigos de verificación, alertas de seguridad, rechazos y publicidad: nunca son movimientos. */
    private val ignore = Regex(
        "(c[oó]digo (de )?(seguridad|verificaci[oó]n|acceso|confirmaci[oó]n)|\\b\\d{4,8}\\b.{0,15}\\b(es (tu|su)|para (tu|su|la|el))\\b|(tu|su|el|la) (c[oó]digo|clave)( de verificaci[oó]n| din[aá]mica| temporal)? (es|para)|no (lo|la) compartas|clave din[aá]mica|\\botp\\b|\\btoken\\b|contrase[nñ]a|" +
            "recibiste (?:una|la|tu) oferta|rechazad|no fue exitos|no exitos|fallid|declinad|intento de|bloquead|actualiza tus datos|pre-?aprobad|sorteo|" +
            "(?:transferencia|env[ií]o|compra|transacci[oó]n).{0,60}(?:devuelt|fue cancelad))",
        RegexOption.IGNORE_CASE,
    )

    /** Palabras de publicidad: solo descartan si el aviso no cuenta algo que ya hiciste o recibiste. */
    private val ads = Regex("(inscri|oferta|\\bgana\\b|\\bpromo(?!tora))", RegexOption.IGNORE_CASE)
    private val done = Regex("(recibiste|pagaste|compraste|enviaste|transferiste)", RegexOption.IGNORE_CASE)

    private val income = Regex(
        "(recibiste|te enviaron|te envi[oó]|te lleg(?:[oó]|aron)|recibid[oa]|te transfirieron|te consignaron|consignaci[oó]n|abono|abonamos|" +
            "te ha(?:n)? (?:enviado|transferido|consignado|pagado|llegado)|(?:envió|transfirió) .{0,40}a tu (?:llave|cuenta|nequi|daviplata)|" +
            "te transfiri[oó]|lleg[oó] (?:plata|dinero)|te (?:hizo|hicieron) una transferencia|" +
            "dep[oó]sito|n[oó]mina|reembolso|devoluci[oó]n|reversi[oó]n|ingres[oó] a tu|te pagaron|recibio|recibi[oó] un pago)",
        RegexOption.IGNORE_CASE,
    )
    private val transfer = Regex("(transferiste|enviaste|le enviaste|giro|transferencia a|bolsillo|colch[oó]n|\\bmeta\\b)", RegexOption.IGNORE_CASE)
    private val payCard = Regex("abono a (tu|su) (tarjeta|cr[eé]dito|obligaci)|pago (a|de) (tu|su) tarjeta", RegexOption.IGNORE_CASE)
    private val spentWords = Regex("(pagaste|compraste|enviaste|transferiste|pasaste|realizaste|hiciste)", RegexOption.IGNORE_CASE)
    private val usd = Regex("(US[$]|USD|U[$]S|d[oó]lares)", RegexOption.IGNORE_CASE)
    private val creditRx = Regex("t\\.? ?cr[eé]d|tarjeta de cr[eé]dito|\\bTC\\b", RegexOption.IGNORE_CASE)
    private val debitRx = Regex("t\\.? ?deb|tarjeta d[eé]bito|\\bTD\\b", RegexOption.IGNORE_CASE)
    private val spaces = Regex("\\s+")
    private val expense = Regex(
        "(compraste|compra |compra\\b|pagaste|pasaste|realizaste|transacci[oó]n|aprobad|pago |pago\\b|retir|avance|d[eé]bito|debitamos|cobro|cobramos|" +
            "transferencia (?:exitosa|realizada|enviada)|env[ií]o (?:exitoso|realizado)|" +
            "recargaste|recarga|transferiste|enviaste|le enviaste|se descont|cargo|usaste)",
        RegexOption.IGNORE_CASE,
    )

    /** Monto con o sin "$" y con separadores colombianos o gringos. */
    private val amountRx = Regex(
        "(?:\\$|COP|cop)\\s?([0-9]{1,3}(?:[.,][0-9]{3})+(?:[.,][0-9]{1,2})?|[0-9]+(?:[.,][0-9]{1,2})?)|([0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]{4,})\\s?(?:pesos|COP)",
    )

    private val merchantRx = listOf(
        Regex("\\b(?:en|EN)\\s+([A-Za-zÁÉÍÓÚÑáéíóúñ0-9*&'.\\- ]{2,40}?)(?=\\s+(?:con|el|desde|por|a las|hoy|usando|tarjeta|T\\.|t\\.)|\\s+\\d{1,2}:\\d{2}|[,.]\\s|[,.]?$|\\s*\\d{2}/)"),
        Regex("\\bpor c[oó]digo QR (?:a|en)\\s+([A-Za-zÁÉÍÓÚÑáéíóúñ0-9*&'.\\- ]{2,40}?)(?=\\s+(?:el|desde|con)|[,.]\\s|[,.]?$)", RegexOption.IGNORE_CASE),
        Regex("\\b(?:a|A)\\s+(?!la cuenta|tu cuenta|las\\b)([A-ZÁÉÍÓÚÑa-záéíóúñ][A-Za-zÁÉÍÓÚÑáéíóúñ.\\- ]{2,40}?)(?=\\s+(?:el|desde|por|con|en tu)|[,.]\\s|[,.]?$)"),
        Regex("\\b(?:de|De)\\s+(?!tu\\b|la cuenta|su\\b)([A-ZÁÉÍÓÚÑ][A-Za-zÁÉÍÓÚÑáéíóúñ.\\- ]{2,40}?)(?=\\s+(?:en|el|a tu|por)|[,.]\\s|[,.]?$)"),
    )

    fun bankFor(pkg: String, appLabel: String?, text: String): String? {
        bankPackages[pkg]?.let { return it }
        val hay = (appLabel.orEmpty() + " " + text).lowercase(Locale.ROOT)
        bankWords.firstOrNull { hay.contains(it.first) }?.let { return it.second }
        shortCodes.entries.firstOrNull { text.contains(it.key) }?.let { return it.value }
        return null
    }

    /** Lectura rápida para descartar el 99 % de notificaciones sin trabajo extra. */
    fun looksLikeMoney(text: CharSequence): Boolean {
        var digit = false
        var sign = false
        for (c in text) {
            if (c in '0'..'9') digit = true else if (c == '$') sign = true
            if (digit && sign) return true
        }
        return digit && (text.contains("COP") || text.contains("pesos"))
    }

    fun parse(pkg: String, appLabel: String?, title: String?, body: String): Detected? {
        val text = listOfNotNull(title, body).joinToString(" · ").replace('\n', ' ').trim()
        if (!looksLikeMoney(text)) return null
        if (ignore.containsMatchIn(text)) return null
        if (ads.containsMatchIn(text) && !done.containsMatchIn(text)) return null
        val bank = bankFor(pkg, appLabel, text) ?: return null
        val am = amountRx.find(text) ?: return null
        val amount = parseAmount(am.groupValues[1].ifEmpty { am.groupValues[2] }) ?: return null
        if (amount <= 0 || amount > 5_000_000_000L) return null
        val kind = when {
            payCard.containsMatchIn(text) -> Kind.EXPENSE
            income.containsMatchIn(text) && !spentWords.containsMatchIn(text) -> Kind.INCOME
            expense.containsMatchIn(text) -> Kind.EXPENSE
            else -> return null
        }
        val method = when {
            usd.containsMatchIn(text) -> "USD"
            payCard.containsMatchIn(text) -> "Pago de tarjeta"
            text.contains("QR", true) -> "QR"
            text.contains("bre-b", true) || text.contains("llave", true) -> "Bre-B"
            creditRx.containsMatchIn(text) -> "Tarjeta de crédito"
            debitRx.containsMatchIn(text) -> "Tarjeta débito"
            text.contains("retir", true) || text.contains("cajero", true) -> "Retiro"
            transfer.containsMatchIn(text) -> "Transferencia"
            else -> "Pago"
        }
        return Detected(amount, kind, merchantOf(text, kind), bank, method, mask(text).take(300))
    }

    fun merchantOf(text: String, kind: Kind): String {
        val order = if (kind == Kind.INCOME) listOf(3, 2, 0, 1) else listOf(1, 0, 2, 3)
        for (i in order) {
            val m = merchantRx[i].find(text)?.groupValues?.get(1)?.trim()?.trimEnd('.', ',') ?: continue
            if (m.length < 2 || m.any { it == '$' } || m.lowercase(Locale.ROOT) in noise) continue
            return niceName(m)
        }
        return ""
    }

    private val acct = Regex("([*xX#]{1,4}\\s?)\\d{2,}")
    private val balance = Regex("saldo[^$\\d]*\\$?\\s?[\\d.,]+", RegexOption.IGNORE_CASE)

    /** Lo guardado del aviso no lleva números de cuenta ni saldos. */
    fun mask(t: String): String = t.replace(acct, "$1••").replace(balance, "saldo ••").trim()

    private val noise = setOf("tu cuenta", "la cuenta", "cuenta", "tu tarjeta", "nequi", "bancolombia", "linea", "línea", "la app", "app")

    /** "URBANIA CAFE  MEDELLIN" → "Urbania Cafe Medellin". */
    fun niceName(s: String): String = s.replace(spaces, " ").trim().split(' ').joinToString(" ") { w ->
        if (w.length <= 3 && w.all { it.isUpperCase() || it.isDigit() } && w.any { it.isLetter() } && w.length > 1 && w != "DE" && w != "LA" && w != "EL") w
        else w.lowercase(Locale("es")).replaceFirstChar { it.titlecase(Locale("es")) }
    }

    /** "36.165,00" / "36,165.00" / "36.165" / "36165" → 36165 (pesos). */
    fun parseAmount(s: String): Long? {
        val t = s.trim()
        val lastDot = t.lastIndexOf('.')
        val lastComma = t.lastIndexOf(',')
        val clean: String = when {
            lastDot >= 0 && lastComma >= 0 -> {
                val dec = maxOf(lastDot, lastComma)
                t.substring(0, dec).filter { it.isDigit() } + "." + t.substring(dec + 1).filter { it.isDigit() }
            }
            lastDot >= 0 || lastComma >= 0 -> {
                val sep = maxOf(lastDot, lastComma)
                val tail = t.length - sep - 1
                val count = t.count { it == t[sep] }
                if (tail == 3 || count > 1) t.filter { it.isDigit() } else t.substring(0, sep).filter { it.isDigit() } + "." + t.substring(sep + 1)
            }
            else -> t.filter { it.isDigit() }
        }
        return clean.toDoubleOrNull()?.let { Math.round(it) }
    }
}
