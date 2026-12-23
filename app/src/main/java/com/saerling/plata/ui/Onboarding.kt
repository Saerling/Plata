package com.saerling.plata.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Bienvenida sobre la luz de Plata: el signo te mira y te cuenta lo que hace. */
@Composable
fun Onboarding(a: Actions) {
    var awake by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(500); awake = true }
    val soft = Color.White.copy(alpha = 0.78f)
    Column(Modifier.fillMaxSize().light().statusBarsPadding().navigationBarsPadding().padding(24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(24.dp))
            Sign(112.dp, Color.White, awake = awake)
            Spacer(Modifier.height(24.dp))
            Text("Tus gastos se anotan solos", style = T.title, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text("Pagas con Bancolombia, Nequi o tu tarjeta, llega el aviso del banco y Plata lo registra con su categoría. Sin claves, sin conectar tu cuenta, sin internet.", color = soft)
            Spacer(Modifier.height(28.dp))
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Point(Ico.Bell, "Lee el aviso, no tu banco", "Android le muestra a Plata las notificaciones; Plata solo toma las que traen un monto.", soft)
                Point(Ico.Mic, "Escribe, dicta o fotografía", "«almuerzo 18k, uber 12.500 ayer» o una foto del recibo, y quedan anotados.", soft)
                Point(Ico.Wallet, "Sabe cuánto puedes gastar hoy", "Resta tus pagos programados y te dice tu monto seguro del día.", soft)
            }
            Spacer(Modifier.height(24.dp))
        }
        Action("Activar detección automática", Color.White, Color(0xFF070D33)) { a.requestPostNotifications(); a.openNotificationAccess(); a.settings { it.copy(onboarded = true) } }
        Spacer(Modifier.height(8.dp))
        Action("Ahora no", Color(0x2EFFFFFF), Color.White) { a.settings { it.copy(onboarded = true) } }
    }
}

@Composable
private fun Action(text: String, bg: Color, ink: Color, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().press(onClick).clip(CircleShape).background(bg).height(48.dp), contentAlignment = Alignment.Center) { Text(text, style = T.bodyM, color = ink) }

@Composable
private fun Point(icon: ImageVector, title: String, body: String, soft: Color) {
    Row {
        Bubble(icon, Color.White, Color(0x2EFFFFFF), 40.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = T.bodyM, color = Color.White)
            Text(body, style = T.small, color = soft)
        }
    }
}
