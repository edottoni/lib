package br.com.estudos.app.ui.rich

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.estudos.app.domain.rich.LineAlign
import br.com.estudos.app.domain.rich.LineFormat
import br.com.estudos.app.domain.rich.LineKind
import br.com.estudos.app.domain.rich.RichCodec
import br.com.estudos.app.domain.rich.RichDoc
import br.com.estudos.app.domain.rich.RichStyle
import br.com.estudos.app.ui.components.MenuAction

private fun rgb(value: Int): Color = Color(0xFF000000.toInt() or (value and 0xFFFFFF))

private fun spanOf(style: RichStyle): SpanStyle {
    val decoration = when {
        style.underline && style.strike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
        style.underline -> TextDecoration.Underline
        style.strike -> TextDecoration.LineThrough
        else -> null
    }
    return SpanStyle(
        fontWeight = if (style.bold) FontWeight.Bold else null,
        fontStyle = if (style.italic) FontStyle.Italic else null,
        textDecoration = decoration,
        fontSize = style.size?.sp ?: TextUnit.Unspecified,
        color = style.color?.let { rgb(it) } ?: Color.Unspecified,
        background = style.highlight?.let { rgb(it) } ?: Color.Unspecified
    )
}

private fun headingSize(kind: LineKind): TextUnit? = when (kind) {
    LineKind.H1 -> 26.sp
    LineKind.H2 -> 22.sp
    LineKind.H3 -> 18.sp
    else -> null
}

/** Texto para LEITURA: títulos, listas com marcadores/numeração, alinhamento e recuo. */
fun RichDoc.toReadingText(): AnnotatedString = buildAnnotatedString {
    var offset = 0
    var number = 0
    text.split('\n').forEachIndexed { index, line ->
        val f = lines.getOrElse(index) { LineFormat() }
        number = if (f.kind == LineKind.NUMBER) number + 1 else 0
        val indent = (f.indent * 16).sp
        val paragraph = ParagraphStyle(
            textAlign = when (f.align) {
                LineAlign.START -> TextAlign.Start
                LineAlign.CENTER -> TextAlign.Center
                LineAlign.END -> TextAlign.End
                LineAlign.JUSTIFY -> TextAlign.Justify
            },
            textIndent = TextIndent(firstLine = indent, restLine = indent)
        )
        withStyle(paragraph) {
            val head = headingSize(f.kind)
            val base = if (head != null) SpanStyle(fontSize = head, fontWeight = FontWeight.Bold) else SpanStyle()
            withStyle(base) {
                when (f.kind) {
                    LineKind.BULLET -> append("•  ")
                    LineKind.NUMBER -> append("$number.  ")
                    else -> {}
                }
                var runOffset = 0
                for (run in runs) {
                    val runEnd = runOffset + run.length
                    val a = maxOf(offset, runOffset)
                    val b = minOf(offset + line.length, runEnd)
                    if (b > a) withStyle(spanOf(run.style)) { append(text.substring(a, b)) }
                    runOffset = runEnd
                }
                if (line.isEmpty() && f.kind != LineKind.BULLET && f.kind != LineKind.NUMBER) append(" ")
            }
        }
        offset += line.length + 1
    }
}

/** Texto para EDIÇÃO: mesmo comprimento do texto digitado (mapeamento de posições idêntico). */
private fun editingText(doc: RichDoc, current: String): AnnotatedString {
    if (doc.text != current) return AnnotatedString(current)
    return buildAnnotatedString {
        append(doc.text)
        var lineStart = 0
        doc.text.split('\n').forEachIndexed { index, line ->
            val head = headingSize(doc.lines.getOrElse(index) { LineFormat() }.kind)
            if (head != null && line.isNotEmpty()) addStyle(SpanStyle(fontSize = head, fontWeight = FontWeight.Bold), lineStart, lineStart + line.length)
            lineStart += line.length + 1
        }
        var offset = 0
        for (run in doc.runs) {
            if (!run.style.isPlain) addStyle(spanOf(run.style), offset, offset + run.length)
            offset += run.length
        }
    }
}

@Composable
fun RichTextView(code: String, modifier: Modifier = Modifier) {
    val text = remember(code) { RichCodec.parseStored(code).toReadingText() }
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)
}

/** Cartão de texto: recolhido mostra só o título e o começo do texto; tocar expande e recolhe. */
@Composable
fun RichTextCard(
    title: String,
    code: String,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    actions: List<MenuAction>,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable(code.hashCode()) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val doc = remember(code) { RichCodec.parseStored(code) }
    Card(modifier.fillMaxWidth().clickable { expanded = !expanded }) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title.ifBlank { "Texto sem título" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = if (expanded) 4 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleFavorite) {
                    Text(if (favorite) "★" else "☆", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Mais opções do texto") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        actions.forEach { a ->
                            DropdownMenuItem(text = { Text(a.label) }, enabled = a.enabled, onClick = { menu = false; a.onClick() })
                        }
                    }
                }
            }
            if (expanded) {
                RichTextView(code, Modifier.padding(end = 12.dp, top = 6.dp))
            } else {
                val snippet = doc.snippet(140)
                if (snippet.isNotEmpty()) {
                    Text(
                        snippet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 12.dp, top = 2.dp)
                    )
                }
                Text("Toque para ler", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

// ----------------------------------------------------------------------------- editor

/** Estado do editor de texto formatado: documento, seleção, estilo "pendente" para o próximo texto, desfazer e refazer. */
class RichEditorState(initial: RichDoc) {
    var doc by mutableStateOf(initial)
        private set
    var value by mutableStateOf(TextFieldValue(initial.text))
        private set
    var pending by mutableStateOf<RichStyle?>(null)
        private set
    var undoSize by mutableStateOf(0)
        private set
    var redoSize by mutableStateOf(0)
        private set

    private class Snapshot(val doc: RichDoc, val value: TextFieldValue)

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    private fun push() {
        undoStack.addLast(Snapshot(doc, value))
        if (undoStack.size > 100) undoStack.removeFirst()
        redoStack.clear()
        undoSize = undoStack.size
        redoSize = 0
    }

    fun code(): String = RichCodec.encode(doc)

    fun onValueChange(new: TextFieldValue) {
        if (new.text != doc.text) {
            push()
            doc = doc.edit(new.text, pending)
            pending = null
        } else if (new.selection != value.selection) {
            pending = null
        }
        value = new
    }

    private val selMin: Int get() = minOf(value.selection.start, value.selection.end)
    private val selMax: Int get() = maxOf(value.selection.start, value.selection.end)
    private val collapsed: Boolean get() = selMin == selMax

    /** Estilo em vigor na seleção (ou onde o cursor está). */
    fun active(test: (RichStyle) -> Boolean): Boolean =
        if (collapsed) test(pending ?: doc.styleBefore(selMin)) else doc.allInRange(selMin, selMax, test)

    fun changeStyle(change: (RichStyle) -> RichStyle) {
        if (collapsed) {
            pending = change(pending ?: doc.styleBefore(selMin))
        } else {
            push()
            doc = doc.applyStyle(selMin, selMax, change)
        }
    }

    fun toggle(test: (RichStyle) -> Boolean, set: (RichStyle, Boolean) -> RichStyle) {
        val on = active(test)
        changeStyle { set(it, !on) }
    }

    fun lineFormatAtCaret(): LineFormat = doc.lines.getOrElse(doc.lineIndexOf(selMin)) { LineFormat() }

    fun changeLines(change: (LineFormat) -> LineFormat) {
        push()
        doc = doc.updateLines(doc.lineRange(selMin, selMax), change)
    }

    fun setKind(kind: LineKind) {
        val range = doc.lineRange(selMin, selMax)
        val all = range.all { doc.lines.getOrElse(it) { LineFormat() }.kind == kind }
        changeLines { it.copy(kind = if (all) LineKind.NORMAL else kind) }
    }

    fun setAlign(align: LineAlign) = changeLines { it.copy(align = align) }

    fun indent(delta: Int) = changeLines { it.copy(indent = (it.indent + delta).coerceIn(0, LineFormat.MAX_INDENT)) }

    fun undo() {
        val s = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(Snapshot(doc, value))
        doc = s.doc
        value = s.value
        pending = null
        undoSize = undoStack.size
        redoSize = redoStack.size
    }

    fun redo() {
        val s = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(Snapshot(doc, value))
        doc = s.doc
        value = s.value
        pending = null
        undoSize = undoStack.size
        redoSize = redoStack.size
    }
}

private val TEXT_COLORS = listOf(
    "Padrão" to null, "Índigo" to 0x4338CA, "Azul" to 0x0EA5E9, "Verde" to 0x2E7D32,
    "Vermelho" to 0xC62828, "Laranja" to 0xEA580C, "Roxo" to 0x7C3AED, "Cinza" to 0x73748B
)

private val HIGHLIGHTS = listOf(
    "Sem destaque" to null, "Amarelo" to 0xFACC15, "Verde" to 0xBBF7D0, "Azul" to 0xBAE6FD, "Rosa" to 0xFBCFE8, "Laranja" to 0xFED7AA
)

private val SIZES = listOf(12, 14, 16, 18, 22, 26, 32)

@Composable
private fun ToolButton(label: @Composable () -> Unit, description: String, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .padding(3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = description }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { label() }
}

@Composable
private fun TextTool(text: String, description: String, active: Boolean = false, enabled: Boolean = true, bold: Boolean = false, italic: Boolean = false, onClick: () -> Unit) {
    ToolButton(
        label = {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium,
                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
            )
        },
        description = description, active = active, enabled = enabled, onClick = onClick
    )
}

@Composable
private fun MenuTool(text: String, description: String, options: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextTool(text, description) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
}

/** Barra de formatação (só comandos de TEXTO), no estilo de um editor de documentos. */
@Composable
fun RichToolbar(state: RichEditorState, modifier: Modifier = Modifier) {
    val line = state.lineFormatAtCaret()
    Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        TextTool("↶", "Desfazer", enabled = state.undoSize > 0) { state.undo() }
        TextTool("↷", "Refazer", enabled = state.redoSize > 0) { state.redo() }
        TextTool("N", "Negrito", active = state.active { it.bold }, bold = true) { state.toggle({ it.bold }) { s, v -> s.copy(bold = v) } }
        TextTool("I", "Itálico", active = state.active { it.italic }, italic = true) { state.toggle({ it.italic }) { s, v -> s.copy(italic = v) } }
        TextTool("S", "Sublinhado", active = state.active { it.underline }) { state.toggle({ it.underline }) { s, v -> s.copy(underline = v) } }
        TextTool("T̶", "Tachado", active = state.active { it.strike }) { state.toggle({ it.strike }) { s, v -> s.copy(strike = v) } }
        MenuTool("Aa", "Tamanho", SIZES.map { size -> "$size" to { state.changeStyle { it.copy(size = size) } } } +
            listOf("Padrão" to { state.changeStyle { it.copy(size = null) } }))
        MenuTool("A●", "Cor do texto", TEXT_COLORS.map { (name, c) -> name to { state.changeStyle { it.copy(color = c) } } })
        MenuTool("▮", "Destaque", HIGHLIGHTS.map { (name, c) -> name to { state.changeStyle { it.copy(highlight = c) } } })
        MenuTool("T▾", "Títulos", listOf(
            "Texto normal" to { state.changeLines { it.copy(kind = LineKind.NORMAL) } },
            "Título 1" to { state.setKind(LineKind.H1) },
            "Título 2" to { state.setKind(LineKind.H2) },
            "Título 3" to { state.setKind(LineKind.H3) }
        ))
        TextTool("•", "Lista com marcadores", active = line.kind == LineKind.BULLET) { state.setKind(LineKind.BULLET) }
        TextTool("1.", "Lista numerada", active = line.kind == LineKind.NUMBER) { state.setKind(LineKind.NUMBER) }
        TextTool("⇤", "Alinhar à esquerda", active = line.align == LineAlign.START) { state.setAlign(LineAlign.START) }
        TextTool("≡", "Centralizar", active = line.align == LineAlign.CENTER) { state.setAlign(LineAlign.CENTER) }
        TextTool("⇥", "Alinhar à direita", active = line.align == LineAlign.END) { state.setAlign(LineAlign.END) }
        TextTool("☰", "Justificar", active = line.align == LineAlign.JUSTIFY) { state.setAlign(LineAlign.JUSTIFY) }
        TextTool("←", "Diminuir recuo", enabled = line.indent > 0) { state.indent(-1) }
        TextTool("→", "Aumentar recuo", enabled = line.indent < LineFormat.MAX_INDENT) { state.indent(1) }
    }
}

@Composable
fun RichEditor(state: RichEditorState, modifier: Modifier = Modifier, minHeight: Dp = 220.dp) {
    val transformation = remember(state.doc) {
        VisualTransformation { t -> TransformedText(editingText(state.doc, t.text), OffsetMapping.Identity) }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RichToolbar(state)
        BasicTextField(
            value = state.value,
            onValueChange = state::onValueChange,
            visualTransformation = transformation,
            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, lineHeight = 22.sp),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = minHeight)
                .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline), RoundedCornerShape(12.dp))
                .padding(12.dp)
        )
        val line = state.lineFormatAtCaret()
        val kind = when (line.kind) {
            LineKind.NORMAL -> "texto normal"
            LineKind.H1 -> "título 1"
            LineKind.H2 -> "título 2"
            LineKind.H3 -> "título 3"
            LineKind.BULLET -> "lista com marcadores"
            LineKind.NUMBER -> "lista numerada"
        }
        Text(
            "Linha atual: $kind" + (if (line.align != LineAlign.START) ", alinhamento ${line.align.name.lowercase()}" else "") +
                (if (line.indent > 0) ", recuo ${line.indent}" else "") + ". Use “Prévia” para ver o resultado final.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
