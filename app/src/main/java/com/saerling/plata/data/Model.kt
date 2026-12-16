package com.saerling.plata.data

enum class Kind { EXPENSE, INCOME }

enum class Source(val label: String) { MANUAL("Manual"), NOTIF("Notificación"), TEXT("Texto"), VOICE("Voz"), PHOTO("Recibo"), RECURRING("Programado"), IMPORT("Importado"), SHARE("Compartido") }

/** Un movimiento. Montos en pesos enteros (el peso colombiano no usa centavos en la práctica). */
data class Tx(
    val id: Long = 0,
    val amount: Long,
    val kind: Kind,
    val category: String,
    val merchant: String = "",
    val note: String = "",
    val ts: Long = System.currentTimeMillis(),
    val source: Source = Source.MANUAL,
    val account: String = "",
    val method: String = "",
    val pending: Boolean = false,
    val recurringId: Long = 0,
    val raw: String = "",
) {
    val signed: Long get() = if (kind == Kind.INCOME) amount else -amount
    val title: String get() = merchant.ifBlank { note.ifBlank { category } }
}

data class Category(
    val name: String,
    val emoji: String,
    val color: Long,
    val kind: Kind = Kind.EXPENSE,
    val budget: Long = 0,
)

enum class Period(val label: String) { WEEKLY("Semanal"), BIWEEKLY("Quincenal"), MONTHLY("Mensual"), YEARLY("Anual") }

data class Recurring(
    val id: Long = 0,
    val name: String,
    val amount: Long,
    val kind: Kind,
    val category: String,
    val period: Period,
    val next: Long,
    val active: Boolean = true,
    val autoAdd: Boolean = false,
)

/** Un movimiento del fondo de emergencia: positivo al apartar, negativo al usarlo. */
data class FundMove(val id: Long = 0, val amount: Long, val ts: Long = System.currentTimeMillis(), val note: String = "")

data class Goal(val id: Long = 0, val name: String, val emoji: String, val target: Long, val saved: Long, val deadline: Long = 0)

object Defaults {
    val categories = listOf(
        Category("Restaurantes", "🍽️", 0xFFE07A5F),
        Category("Gasto hormiga", "🐜", 0xFFD4A373),
        Category("Mercado", "🛒", 0xFF81B29A),
        Category("Transporte", "🚌", 0xFF6D9DC5),
        Category("Casa", "🏠", 0xFF9C89B8),
        Category("Facturas", "🧾", 0xFFB5838D),
        Category("Suscripciones", "🔁", 0xFF7C9885),
        Category("Salud", "🩺", 0xFFE5989B),
        Category("Gym", "🏋️", 0xFF5E9C8F),
        Category("Educación", "📚", 0xFF8E9AAF),
        Category("Compras", "🛍️", 0xFFCB997E),
        Category("Ocio", "🎮", 0xFFA98467),
        Category("Viajes", "✈️", 0xFF6B9080),
        Category("Regalos", "🎁", 0xFFF4A261),
        Category("Mascotas", "🐾", 0xFFBC8A5F),
        Category("Transferencias", "↗️", 0xFF8D99AE),
        Category("Inversiones", "📈", 0xFF52796F),
        Category("Otros", "•", 0xFFADB5BD),
        Category("Salario", "💼", 0xFF2FA36B, Kind.INCOME),
        Category("Ventas", "🏷️", 0xFF40916C, Kind.INCOME),
        Category("Transferencias recibidas", "↙️", 0xFF52B788, Kind.INCOME),
        Category("Rendimientos", "🌱", 0xFF74C69D, Kind.INCOME),
        Category("Otros ingresos", "➕", 0xFF95D5B2, Kind.INCOME),
    )

    /** Palabras del comercio o del texto → categoría. Lo que el usuario corrige se aprende aparte. */
    val keywords: List<Pair<String, String>> = listOf(
        "rappi" to "Restaurantes", "ifood" to "Restaurantes", "didi food" to "Restaurantes", "restaurante" to "Restaurantes",
        "almuerzo" to "Restaurantes", "cena" to "Restaurantes", "pizza" to "Restaurantes", "burger" to "Restaurantes",
        "hamburguesa" to "Restaurantes", "crepes" to "Restaurantes", "frisby" to "Restaurantes", "kfc" to "Restaurantes",
        "mcdonald" to "Restaurantes", "el corral" to "Restaurantes", "sushi" to "Restaurantes", "comida" to "Restaurantes",
        "cafe" to "Gasto hormiga", "café" to "Gasto hormiga", "juan valdez" to "Gasto hormiga", "tostao" to "Gasto hormiga",
        "oma" to "Gasto hormiga", "starbucks" to "Gasto hormiga", "urbania" to "Gasto hormiga", "panader" to "Gasto hormiga",
        "tinto" to "Gasto hormiga", "snack" to "Gasto hormiga", "empanada" to "Gasto hormiga", "oxxo" to "Gasto hormiga",
        "tienda" to "Gasto hormiga", "dulce" to "Gasto hormiga", "gaseosa" to "Gasto hormiga", "helado" to "Gasto hormiga",
        "exito" to "Mercado", "éxito" to "Mercado", "carulla" to "Mercado", "d1" to "Mercado", "ara" to "Mercado",
        "olimpica" to "Mercado", "olímpica" to "Mercado", "jumbo" to "Mercado", "metro" to "Mercado", "makro" to "Mercado",
        "pricesmart" to "Mercado", "mercado" to "Mercado", "isimo" to "Mercado", "surtimax" to "Mercado", "zapatoca" to "Mercado",
        "uber" to "Transporte", "didi" to "Transporte", "cabify" to "Transporte", "indrive" to "Transporte", "taxi" to "Transporte",
        "transmilenio" to "Transporte", "tullave" to "Transporte", "metro de medellin" to "Transporte", "civica" to "Transporte",
        "gasolina" to "Transporte", "terpel" to "Transporte", "primax" to "Transporte", "texaco" to "Transporte", "biomax" to "Transporte",
        "parqueadero" to "Transporte", "peaje" to "Transporte", "bus" to "Transporte", "sitp" to "Transporte",
        "arriendo" to "Casa", "administracion" to "Casa", "administración" to "Casa", "homecenter" to "Casa", "easy" to "Casa",
        "epm" to "Facturas", "enel" to "Facturas", "codensa" to "Facturas", "vanti" to "Facturas", "acueducto" to "Facturas",
        "claro" to "Facturas", "movistar" to "Facturas", "tigo" to "Facturas", "wom" to "Facturas", "etb" to "Facturas",
        "internet" to "Facturas", "luz" to "Facturas", "gas natural" to "Facturas", "celular" to "Facturas", "factura" to "Facturas",
        "netflix" to "Suscripciones", "spotify" to "Suscripciones", "disney" to "Suscripciones", "hbo" to "Suscripciones",
        "max " to "Suscripciones", "prime video" to "Suscripciones", "amazon prime" to "Suscripciones", "youtube" to "Suscripciones",
        "apple.com" to "Suscripciones", "icloud" to "Suscripciones", "google one" to "Suscripciones", "chatgpt" to "Suscripciones",
        "openai" to "Suscripciones", "claude" to "Suscripciones", "anthropic" to "Suscripciones", "crunchyroll" to "Suscripciones",
        "paramount" to "Suscripciones", "canva" to "Suscripciones", "notion" to "Suscripciones", "github" to "Suscripciones",
        "drogueria" to "Salud", "droguería" to "Salud", "farmatodo" to "Salud", "cruz verde" to "Salud", "cafam" to "Salud",
        "colsubsidio" to "Salud", "eps" to "Salud", "medic" to "Salud", "odontolog" to "Salud", "laboratorio" to "Salud",
        "smart fit" to "Gym", "smartfit" to "Gym", "bodytech" to "Gym", "gym" to "Gym", "gimnasio" to "Gym", "stark" to "Gym",
        "universidad" to "Educación", "matricula" to "Educación", "matrícula" to "Educación", "curso" to "Educación",
        "udemy" to "Educación", "platzi" to "Educación", "libro" to "Educación", "panamericana" to "Educación", "fotocop" to "Educación",
        "falabella" to "Compras", "zara" to "Compras", "h&m" to "Compras", "amazon" to "Compras", "mercadolibre" to "Compras",
        "mercado libre" to "Compras", "temu" to "Compras", "shein" to "Compras", "alkosto" to "Compras", "ktronix" to "Compras",
        "tennis" to "Compras", "arturo calle" to "Compras", "koaj" to "Compras", "ropa" to "Compras",
        "cine" to "Ocio", "cinecolombia" to "Ocio", "cinemark" to "Ocio", "procinal" to "Ocio", "steam" to "Ocio",
        "playstation" to "Ocio", "xbox" to "Ocio", "nintendo" to "Ocio", "bar " to "Ocio", "cerveza" to "Ocio", "concierto" to "Ocio",
        "tuboleta" to "Ocio", "eticket" to "Ocio", "rumba" to "Ocio",
        "avianca" to "Viajes", "latam" to "Viajes", "wingo" to "Viajes", "airbnb" to "Viajes", "booking" to "Viajes",
        "hotel" to "Viajes", "despegar" to "Viajes", "veterinari" to "Mascotas", "petco" to "Mascotas", "laika" to "Mascotas",
        "regalo" to "Regalos", "cumple" to "Regalos", "trii" to "Inversiones", "tyba" to "Inversiones", "cdt" to "Inversiones",
        "binance" to "Inversiones", "fiducuenta" to "Inversiones",
        "salario" to "Salario", "nomina" to "Salario", "nómina" to "Salario", "sueldo" to "Salario", "pago de nomina" to "Salario",
        "venta" to "Ventas", "intereses" to "Rendimientos", "rendimiento" to "Rendimientos",
    )
}
