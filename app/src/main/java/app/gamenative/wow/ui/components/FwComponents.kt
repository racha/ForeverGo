package app.gamenative.wow.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key as groupKey
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gamenative.R
import app.gamenative.wow.ui.theme.Fw
import kotlin.math.roundToInt

private val RowShape = RoundedCornerShape(6.dp)
private val SoftIvory = Color(0xFFE6DCCB)

/**
 * Focus ring for a controller: 2.dp [ringColor], drawn 3.dp outside [shape].
 * [lift] stays for existing callers; the ring no longer scales the control.
 */
@Composable
fun Modifier.fwFocus(
    interaction: MutableInteractionSource,
    shape: Shape,
    lift: Boolean = true,
    ringColor: Color = Fw.Link,
): Modifier {
    val focused by interaction.collectIsFocusedAsState()
    return drawBehind {
        if (!focused || size.minDimension <= 0f) return@drawBehind
        drawFocusRing(shape, ringColor)
    }
}

enum class FwButtonKind { Primary, Ghost, Danger }

@Composable
fun FwButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: FwButtonKind = FwButtonKind.Primary,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val fg = if (!enabled) Fw.Disabled else when (kind) {
        FwButtonKind.Primary -> Fw.OnAction
        FwButtonKind.Ghost -> Fw.Bone
        FwButtonKind.Danger -> Fw.Danger
    }
    val bg = when {
        !enabled -> Fw.Raised
        kind == FwButtonKind.Primary -> Fw.Action
        else -> Color.Transparent
    }
    val border = when {
        !enabled || kind == FwButtonKind.Primary -> null
        kind == FwButtonKind.Ghost -> Fw.Control
        else -> Color(0xFF5A2A2C)
    }
    Box(
        modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .background(bg, Fw.Shape)
            .then(if (border != null) Modifier.border(1.dp, border, Fw.Shape) else Modifier)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = Fw.Heading.copy(fontSize = 14.sp, color = fg), maxLines = 1)
            icon?.let { Icon(it, contentDescription = null, tint = fg, modifier = Modifier.height(16.dp)) }
        }
    }
}

/** A quiet text link for a side path, focusable like the buttons so a controller reaches it. */
@Composable
fun FwLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Secondary.copy(color = Fw.Link))
    }
}

/** A pill toggle. The current choice uses the selected fill. */
@Composable
fun FwChip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Pill, lift = false)
            .background(if (on) Fw.Selected else Fw.Raised, Fw.Pill)
            .border(1.dp, if (on) Fw.Accent else Color(0xFF2E4351), Fw.Pill)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Text.copy(fontSize = 13.sp, fontWeight = FontWeight(500), color = Fw.Bone), maxLines = 1)
    }
}

/** A selectable list row. Selection uses the accent border; focus uses the link ring. */
@Composable
fun FwRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onFocus: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    if (focused && onFocus != null) onFocus()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .fwFocus(interaction, RowShape, lift = false)
            .background(if (selected) Fw.Selected else Fw.Stone, RowShape)
            .then(if (selected) Modifier.border(1.dp, Fw.Accent, RowShape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun FwTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    val back = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .fwFocus(back, Fw.Shape, lift = false)
                    .clickable(interactionSource = back, indication = null, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.fw_back),
                    tint = SoftIvory,
                )
            }
            Text(
                title,
                style = Fw.Title.copy(fontSize = 18.sp),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            actions()
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Fw.Rule))
    }
}

/** A thin rounded progress bar; indeterminate when [fraction] is null. */
@Composable
fun FwProgress(fraction: Float?, modifier: Modifier = Modifier) {
    val track = Color(0xFF263845)
    val bar = modifier.fillMaxWidth().height(4.dp).clip(Fw.Pill)
    if (fraction == null) {
        LinearProgressIndicator(bar, color = Fw.Accent, trackColor = track)
    } else {
        Box(bar.background(track)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(Fw.Accent))
        }
    }
}

@Composable
fun FwDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** The second button's label; null leaves it out. */
    dismiss: String? = stringResource(R.string.fw_cancel),
    /** Confirm uses [Fw.DangerFill] when the action destroys something. */
    destructive: Boolean = false,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = Fw.Title.copy(fontSize = 17.sp, lineHeight = 22.sp)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(message, style = Fw.Secondary.copy(fontSize = 13.sp, lineHeight = 19.sp))
                extra()
            }
        },
        confirmButton = {
            if (destructive) FwDangerConfirm(confirm, onConfirm) else FwButton(confirm, onConfirm)
        },
        dismissButton = dismiss?.let { label -> { FwQuietButton(label, onDismiss) } },
        modifier = Modifier.widthIn(max = 420.dp).topStroke(Fw.DialogLine, Fw.SheetShape),
        containerColor = Fw.Dialog,
        shape = Fw.SheetShape,
        // Tonal elevation would mix Action into the flat dialog color.
        tonalElevation = 0.dp,
    )
}

@Composable
fun FwSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val thumbX by animateDpAsState(if (checked) 19.dp else 3.dp, label = "switch")
    Box(
        modifier
            .size(width = 44.dp, height = 44.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = null,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(40.dp, 24.dp)
                .fwFocus(interaction, Fw.Pill, lift = false)
                .background(if (checked) Fw.Action else Fw.Control, RoundedCornerShape(12.dp)),
        ) {
            Box(
                Modifier
                    .offset(x = thumbX, y = 3.dp)
                    .size(18.dp)
                    .background(if (checked) Fw.Bone else SoftIvory, CircleShape),
            )
        }
    }
}

@Composable
fun FwSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Fw.Raised, RoundedCornerShape(6.dp)).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            groupKey(index) {
                val interaction = remember { MutableInteractionSource() }
                val on = index == selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .fwFocus(interaction, RoundedCornerShape(4.dp), lift = false)
                        .clickable(interactionSource = interaction, indication = null) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(32.dp)
                            .background(if (on) Color(0xFF33495A) else Color.Transparent, RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            option,
                            style = Fw.Heading.copy(fontSize = 13.sp, lineHeight = 16.sp, color = if (on) Fw.Bone else Fw.Ash),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FwSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    onChange: (Float) -> Unit,
    valueLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val snap = { raw: Float ->
        val stepped = if (step > 0f) (raw / step).roundToInt() * step else raw
        stepped.coerceIn(range.start, range.endInclusive)
    }
    val steps = if (step > 0f) ((range.endInclusive - range.start) / step).roundToInt() - 1 else 0
    val interaction = remember { MutableInteractionSource() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Slider(
            value = snap(value),
            onValueChange = { onChange(snap(it)) },
            modifier = Modifier
                .weight(1f)
                .fwFocus(interaction, Fw.Pill, lift = false)
                .onPreviewKeyEvent { event ->
                    if (!enabled || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val delta = when (event.key) {
                        Key.DirectionLeft -> -step
                        Key.DirectionRight -> step
                        else -> return@onPreviewKeyEvent false
                    }
                    onChange(snap(value + delta))
                    true
                },
            enabled = enabled,
            valueRange = range,
            steps = steps.coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = Fw.Bone,
                activeTrackColor = Fw.Accent,
                activeTickColor = Color.Transparent,
                inactiveTrackColor = Fw.Control,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = Fw.Disabled,
                disabledActiveTrackColor = Fw.Control,
                disabledInactiveTrackColor = Fw.Control,
                disabledActiveTickColor = Color.Transparent,
                disabledInactiveTickColor = Color.Transparent,
            ),
            interactionSource = interaction,
        )
        Text(
            valueLabel,
            style = Fw.Data,
            modifier = Modifier.width(48.dp),
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class FwTone { Ok, Warn, Neutral }

@Composable
fun FwStatusPill(text: String, tone: FwTone, modifier: Modifier = Modifier) {
    val dot = when (tone) {
        FwTone.Ok -> Fw.Ok
        FwTone.Warn -> Fw.Warn
        FwTone.Neutral -> Fw.Muted
    }
    Row(
        modifier
            .heightIn(min = 26.dp)
            .clip(Fw.Pill)
            .background(Fw.Ground.copy(alpha = 0.82f))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(dot, CircleShape))
        Text(text, style = Fw.Data.copy(color = SoftIvory, fontWeight = FontWeight(600)), textAlign = TextAlign.End)
    }
}

@Composable
fun FwBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.height(16.dp).widthIn(min = 16.dp).background(Fw.Accent, Fw.Pill).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = Fw.Label.copy(color = Fw.Ground, fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.sp),
            maxLines = 1,
        )
    }
}

@Composable
fun FwSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val click = onClick
    val activate = if (click == null) {
        Modifier
    } else {
        Modifier
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null) { click() }
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (enabled) Modifier else Modifier.alpha(0.4f))
            .drawBehind {
                val stroke = 1.dp.toPx()
                val y = size.height - stroke / 2f
                drawLine(Fw.Rule, Offset(0f, y), Offset(size.width, y), stroke)
            }
            .then(activate)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Fw.Text.copy(fontWeight = FontWeight(500)))
            if (subtitle != null) Text(subtitle, style = Fw.Secondary)
        }
        trailing()
    }
}

data class FwRailItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val badge: String? = null,
    val dot: Boolean = false,
)

@Composable
fun FwRail(
    items: List<FwRailItem>,
    selected: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    top: @Composable () -> Unit = {},
) {
    Column(modifier.width(64.dp).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { top() }
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            items.forEach { item -> RailEntry(item, on = item.route == selected, onSelect = onSelect) }
        }
    }
}

@Composable
private fun RailEntry(item: FwRailItem, on: Boolean, onSelect: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(8.dp)
    val tint = if (on) Fw.Bone else Color(0xFF9A8F7E)
    val description = if (item.badge != null) "${item.label}, ${item.badge}" else item.label
    Box(Modifier.width(64.dp).height(50.dp)) {
        if (on) {
            Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(24.dp).background(Fw.Accent))
        }
        Box(
            Modifier
                .align(Alignment.Center)
                .size(52.dp, 50.dp)
                .fwFocus(interaction, shape, lift = false)
                .background(if (on) Color(0xFF213441) else Color.Transparent, shape)
                .clickable(interactionSource = interaction, indication = null, role = Role.Tab) { onSelect(item.route) }
                .semantics {
                    selected = on
                    contentDescription = description
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp).clearAndSetSemantics {})
                Text(
                    item.label,
                    style = Fw.Heading.copy(fontSize = 9.sp, lineHeight = 11.sp, color = tint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            item.badge?.let { badge ->
                FwBadge(badge, Modifier.align(Alignment.TopEnd).offset(4.dp, 6.dp).clearAndSetSemantics {})
            }
            if (item.dot) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(8.dp, 13.dp)
                        .size(9.dp)
                        .background(Fw.Accent, CircleShape)
                        .border(2.dp, Fw.Rail, CircleShape)
                        .clearAndSetSemantics {},
                )
            }
        }
    }
}

@Composable
private fun FwQuietButton(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Heading.copy(fontSize = 14.sp, color = SoftIvory), maxLines = 1)
    }
}

@Composable
private fun FwDangerConfirm(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .background(Fw.DangerFill, Fw.Shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Heading.copy(fontSize = 14.sp, color = Color.White), maxLines = 1)
    }
}

private fun DrawScope.drawFocusRing(shape: Shape, color: Color) {
    val out = 3.dp.toPx()
    val stroke = Stroke(2.dp.toPx())
    when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Rounded -> drawPath(Path().apply { addRoundRect(outline.roundRect.grow(out)) }, color, style = stroke)
        is Outline.Rectangle -> {
            val rect = outline.rect
            drawRect(color, Offset(rect.left - out, rect.top - out), Size(rect.width + out * 2, rect.height + out * 2), style = stroke)
        }
        is Outline.Generic -> translate(-out, -out) {
            drawOutline(
                shape.createOutline(Size(size.width + out * 2, size.height + out * 2), layoutDirection, this),
                color,
                style = stroke,
            )
        }
    }
}

private fun RoundRect.grow(out: Float) = RoundRect(
    left - out,
    top - out,
    right + out,
    bottom + out,
    CornerRadius(topLeftCornerRadius.x + out, topLeftCornerRadius.y + out),
    CornerRadius(topRightCornerRadius.x + out, topRightCornerRadius.y + out),
    CornerRadius(bottomRightCornerRadius.x + out, bottomRightCornerRadius.y + out),
    CornerRadius(bottomLeftCornerRadius.x + out, bottomLeftCornerRadius.y + out),
)

/** 1.dp stroke drawn inside [shape], on top of the content, so art and dialog fill don't cover it. */
private fun Modifier.topStroke(color: Color, shape: Shape, width: Dp = 1.dp): Modifier = drawWithContent {
    drawContent()
    val stroke = width.toPx()
    if (size.width <= stroke || size.height <= stroke) return@drawWithContent
    val half = stroke / 2f
    translate(half, half) {
        drawOutline(
            shape.createOutline(Size(size.width - stroke, size.height - stroke), layoutDirection, this),
            color,
            style = Stroke(stroke),
        )
    }
}
