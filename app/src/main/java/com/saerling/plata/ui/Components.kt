package com.saerling.plata.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saerling.plata.data.Category
import com.saerling.plata.data.Dates
import com.saerling.plata.data.Kind
import com.saerling.plata.data.Money
import com.saerling.plata.data.Source
import com.saerling.plata.data.Tx

val LocalHide = androidx.compose.runtime.staticCompositionLocalOf { false }

fun money(v: Long, hide: Boolean, sign: Boolean = false) = if (hide) "$ ••••" else Money.fmt(v, sign)

@Composable
fun MoneyText(v: Long, style: TextStyle, color: Color = P.ink, sign: Boolean = false, modifier: Modifier = Modifier) {
    Text(money(v, LocalHide.current, sign), style = style, color = color, modifier = modifier, maxLines = 1)
}

/** Botón que se hunde un poco al tocarlo: respuesta inmediata sin animaciones caras. */
@Composable
fun Modifier.press(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "press")
    return this.graphicsLayer { scaleX = s; scaleY = s }.clickable(src, indication = null, onClick = onClick)
}

@Composable
fun Panel(modifier: Modifier = Modifier, pad: Dp = 18.dp, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val p = P
    var m = modifier.clip(RoundedCornerShape(22.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(22.dp))
    if (onClick != null) m = m.press(onClick)
    Box(m.padding(pad)) { content() }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = T.mono, color = P.label, modifier = Modifier.weight(1f))
        if (action != null) Text(action, style = T.small, color = P.accent, modifier = Modifier.clip(CircleShape).clickable { onAction?.invoke() }.padding(6.dp))
    }
}

@Composable
fun Ring(pct: Float, size: Dp = 64.dp, stroke: Dp = 7.dp, label: String? = null) {
    val p = P
    val a by animateFloatAsState(pct.coerceIn(0f, 1f), tween(900), label = "ring")
    val color = when { pct >= 1f -> p.expense; pct >= 0.8f -> p.warn; else -> p.accent }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val sw = stroke.toPx()
            val r = Size(this.size.width - sw, this.size.height - sw)
            drawArc(p.surface2, -90f, 360f, false, Offset(sw / 2, sw / 2), r, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * a, false, Offset(sw / 2, sw / 2), r, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Text(label ?: "${(pct * 100).toInt()}%", style = T.label, color = p.ink)
    }
}

@Composable
fun Bar(pct: Float, color: Color = P.accent, height: Dp = 6.dp) {
    val a by animateFloatAsState(pct.coerceIn(0f, 1f), tween(700), label = "bar")
    val p = P
    Box(Modifier.fillMaxWidth().height(height).clip(CircleShape).background(p.surface2)) {
        Box(Modifier.fillMaxWidth(a).height(height).clip(CircleShape).background(color))
    }
}

@Composable
fun CatDot(c: Category, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.36f)).background(Color(c.color).copy(alpha = if (P.dark) 0.22f else 0.16f)), contentAlignment = Alignment.Center) {
        Text(c.emoji, style = TextStyle(fontSize = (size.value * 0.45f).let { androidx.compose.ui.unit.TextUnit(it, androidx.compose.ui.unit.TextUnitType.Sp) }))
    }
}

@Composable
fun TxRow(t: Tx, cat: Category, onClick: () -> Unit) {
    val p = P
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        CatDot(cat)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = T.bodyM, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = buildString {
                append(cat.name)
                if (t.account.isNotBlank()) append(" · ").append(t.account)
                if (t.source == Source.NOTIF) append(" · auto")
                if (t.pending) append(" · por confirmar")
            }
            Text(sub, style = T.small, color = if (t.pending) p.warn else p.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            MoneyText(t.signed, T.num, if (t.kind == Kind.INCOME) p.accent else p.ink, sign = true)
            Text(Dates.time(t.ts), style = T.small, color = p.faint)
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, leading: String? = null) {
    val p = P
    Row(
        Modifier.clip(CircleShape).background(if (selected) p.ink else p.surface2).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Text(leading, style = T.small); Spacer(Modifier.width(6.dp)) }
        Text(text, style = T.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = if (selected) p.bg else p.ink, maxLines = 1)
    }
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = P
    Row(
        modifier.clip(CircleShape).background(if (primary) p.ink else p.surface2).press(onClick).padding(PaddingValues(horizontal = 20.dp, vertical = 14.dp)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (primary) p.bg else p.ink, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = T.bodyM, color = if (primary) p.bg else p.ink)
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = P.ink, bg: Color = Color.Transparent, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
fun RowScope.Stat(label: String, value: Long, color: Color, icon: ImageVector) {
    Panel(Modifier.weight(1f), pad = 16.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(label, style = T.small, color = P.muted)
            }
            Spacer(Modifier.height(10.dp))
            MoneyText(value, T.big.copy(fontSize = androidx.compose.ui.unit.TextUnit(19f, androidx.compose.ui.unit.TextUnitType.Sp)))
        }
    }
}

/** Los movimientos de un día en una tarjeta: fecha en mono arriba con el neto del día, filas separadas por líneas finas. */
@Composable
fun DayCard(day: Long, list: List<Tx>, s: com.saerling.plata.data.Snapshot, modifier: Modifier = Modifier, onOpen: (Tx) -> Unit) {
    val p = P
    Column(modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.dayLabel(day).uppercase(), style = T.mono, color = p.label, modifier = Modifier.weight(1f))
            Text(money(list.filter { !it.pending }.sumOf { it.signed }, LocalHide.current, true), style = T.mono, color = p.muted)
        }
        Panel(Modifier.fillMaxWidth(), pad = 4.dp) {
            Column {
                list.forEachIndexed { i, t ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 60.dp, end = 10.dp).height(1.dp).background(p.line))
                    Box(Modifier.padding(horizontal = 6.dp)) { TxRow(t, s.cat(t.category)) { onOpen(t) } }
                }
            }
        }
    }
}
