package com.saerling.plata.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Snapshot

@Composable
fun Onboarding(s: Snapshot, a: Actions) {
    val p = P
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Spacer(Modifier.height(40.dp))
        Logo(56.dp)
        Spacer(Modifier.height(28.dp))
        Text("Tus gastos se anotan solos.", style = T.hero.copy(fontSize = T.title.fontSize * 1.3f), color = p.ink)
        Spacer(Modifier.height(12.dp))
        Text("Pagas con Bancolombia, Nequi o tu tarjeta, llega el aviso del banco y Plata lo registra con su categoría. Sin claves, sin conectar tu cuenta, sin internet.", style = T.body, color = p.muted)
        Spacer(Modifier.height(30.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Point("1", "Lee el aviso, no tu banco", "Android le muestra a Plata las notificaciones; Plata solo toma las que traen un monto.")
            Point("2", "Escribe, dicta o fotografía", "«almuerzo 18k, uber 12.500 ayer» o una foto del recibo, y quedan anotados.")
            Point("3", "Sabe cuánto puedes gastar hoy", "Resta tus pagos programados y te dice tu monto seguro del día.")
        }
        Spacer(Modifier.height(36.dp))
        PillButton("Activar detección automática", Modifier.fillMaxWidth(), icon = Icons.Rounded.NotificationsActive) {
            a.requestPostNotifications(); a.openNotificationAccess(); a.settings { it.copy(onboarded = true) }
        }
        Spacer(Modifier.height(10.dp))
        PillButton("Ahora no", Modifier.fillMaxWidth(), primary = false) { a.settings { it.copy(onboarded = true) } }
    }
}

@Composable
private fun Point(n: String, title: String, body: String) {
    val p = P
    Row {
        Text(n, style = T.h2, color = p.accent, modifier = Modifier.width(28.dp))
        Column {
            Text(title, style = T.bodyM, color = p.ink)
            Text(body, style = T.small, color = p.muted)
        }
    }
}
