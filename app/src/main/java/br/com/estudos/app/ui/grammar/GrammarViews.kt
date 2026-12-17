@file:OptIn(ExperimentalLayoutApi::class)

package br.com.estudos.app.ui.grammar

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import br.com.estudos.app.domain.grammar.Piece
import br.com.estudos.app.domain.grammar.Referent
import br.com.estudos.app.domain.grammar.Zone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

val GrammarGreen = Color(0xFF2E7D32)
val GrammarRed = Color(0xFFC62828)

/** Abre um link/vídeo no app externo; devolve false se não houver como abrir. */
fun openExternal(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    true
} catch (e: Exception) {
    false
}

/** Barra dividida em um segmento por questão: verde = acertou, vermelho = errou, cinza = pendente. */
@Composable
fun GrammarProgressBar(results: List<Boolean?>, current: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        results.forEachIndexed { i, r ->
            val color = when (r) {
                true -> GrammarGreen
                false -> GrammarRed
                null -> if (i == current) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant
            }
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}

/**
 * Espaço de sinalização: quadro onde os referentes (chips) são arrastados. As posições são
 * normalizadas (0..1) e guardam o CENTRO do chip. Com [zoneDrawing] ligado, arrastar no quadro
 * desenha um retângulo (zona-alvo) em vez de mover referentes.
 */
@Composable
fun SpaceBoard(
    referents: List<Referent>,
    positions: Map<String, Pair<Float, Float>>,
    showZones: Boolean,
    selectedId: String?,
    interactive: Boolean,
    onMove: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    onTap: (String) -> Unit = {},
    zoneDrawing: Boolean = false,
    onZoneDrawn: (Zone) -> Unit = {}
) {
    val density = LocalDensity.current
    val chipW = with(density) { 84.dp.toPx() }
    val chipH = with(density) { 40.dp.toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Dentro de pointerInput, "size" seria o tamanho do próprio nó; este é o tamanho do QUADRO.
    val boardSize by rememberUpdatedState(size)
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragNow by remember { mutableStateOf<Offset?>(null) }
    val shape = RoundedCornerShape(12.dp)
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1.4f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), shape)
            .onSizeChanged { size = it }
            .then(
                if (zoneDrawing) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { dragStart = it; dragNow = it },
                            onDrag = { change, _ -> dragNow = change.position; change.consume() },
                            onDragEnd = {
                                val a = dragStart
                                val b = dragNow
                                if (a != null && b != null && boardSize.width > 0 && boardSize.height > 0) {
                                    val w = boardSize.width.toFloat()
                                    val h = boardSize.height.toFloat()
                                    val zone = Zone(
                                        (min(a.x, b.x) / w).coerceIn(0f, 1f), (min(a.y, b.y) / h).coerceIn(0f, 1f),
                                        (max(a.x, b.x) / w).coerceIn(0f, 1f), (max(a.y, b.y) / h).coerceIn(0f, 1f)
                                    )
                                    if (zone.right - zone.left > 0.03f && zone.bottom - zone.top > 0.03f) onZoneDrawn(zone)
                                }
                                dragStart = null
                                dragNow = null
                            },
                            onDragCancel = { dragStart = null; dragNow = null }
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (size.width > 0 && size.height > 0) {
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            if (showZones) {
                referents.forEach { r ->
                    val z = r.zone
                    if (z != null) {
                        Box(
                            Modifier
                                .offset { IntOffset((z.left * w).roundToInt(), (z.top * h).roundToInt()) }
                                .size(
                                    width = with(density) { ((z.right - z.left) * w).toDp() },
                                    height = with(density) { ((z.bottom - z.top) * h).toDp() }
                                )
                                .background(primary.copy(alpha = 0.15f))
                                .border(BorderStroke(1.dp, primary))
                        ) {
                            Text(r.label, style = MaterialTheme.typography.labelSmall, color = primary, modifier = Modifier.padding(2.dp), maxLines = 1)
                        }
                    }
                }
            }
            val a = dragStart
            val b = dragNow
            if (zoneDrawing && a != null && b != null) {
                Box(
                    Modifier
                        .offset { IntOffset(min(a.x, b.x).roundToInt(), min(a.y, b.y).roundToInt()) }
                        .size(
                            width = with(density) { kotlin.math.abs(b.x - a.x).toDp() },
                            height = with(density) { kotlin.math.abs(b.y - a.y).toDp() }
                        )
                        .border(BorderStroke(2.dp, primary))
                )
            }
            referents.forEach { r ->
                val pos = positions[r.id] ?: (r.startX to r.startY)
                val latest by rememberUpdatedState(pos)
                val selected = r.id == selectedId
                Box(
                    Modifier
                        .offset { IntOffset((pos.first * w - chipW / 2).roundToInt(), (pos.second * h - chipH / 2).roundToInt()) }
                        .size(84.dp, 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) primary else MaterialTheme.colorScheme.secondaryContainer)
                        .then(
                            if (interactive && !zoneDrawing) {
                                Modifier.pointerInput(r.id) {
                                    detectDragGestures(
                                        onDragStart = { onTap(r.id) },
                                        onDrag = { change, drag ->
                                            change.consume()
                                            val cur = latest
                                            val ww = boardSize.width.toFloat().coerceAtLeast(1f)
                                            val hh = boardSize.height.toFloat().coerceAtLeast(1f)
                                            onMove(r.id, (cur.first + drag.x / ww).coerceIn(0f, 1f), (cur.second + drag.y / hh).coerceIn(0f, 1f))
                                        }
                                    )
                                }
                            } else {
                                Modifier.clickable { onTap(r.id) }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        r.label.ifBlank { "?" },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Resposta montada pelo aluno: lista vertical de peças com altura fixa. Arrastar (segurando) reordena;
 * os botões ↑ ↓ × são a alternativa por toque.
 */
@Composable
fun ReorderableAnswer(
    items: List<Piece>,
    enabled: Boolean,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val rowHeight = 48.dp
    val rowPx = with(LocalDensity.current) { rowHeight.toPx() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableStateOf(0f) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { index, piece ->
            val currentIndex by rememberUpdatedState(index)
            val isDragging = dragging == piece.id
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragging) dy else 0f }
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(piece.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragging = piece.id; dy = 0f },
                                    onDrag = { change, drag -> change.consume(); dy += drag.y },
                                    onDragEnd = {
                                        val target = (currentIndex + (dy / rowPx).roundToInt()).coerceIn(0, max(0, items.size - 1))
                                        if (target != currentIndex) onMove(currentIndex, target)
                                        dragging = null
                                        dy = 0f
                                    },
                                    onDragCancel = { dragging = null; dy = 0f }
                                )
                            }
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${index + 1}.", modifier = Modifier.padding(start = 12.dp).width(28.dp))
                Text(piece.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (enabled) {
                    TextButton(onClick = { onMove(index, index - 1) }, enabled = index > 0) { Text("↑") }
                    TextButton(onClick = { onMove(index, index + 1) }, enabled = index < items.size - 1) { Text("↓") }
                    TextButton(onClick = { onRemove(index) }) { Text("×") }
                }
            }
        }
    }
}
