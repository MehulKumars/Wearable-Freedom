package io.github.mehulkumars.wearablefreedom.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import io.github.mehulkumars.wearablefreedom.R
import io.github.mehulkumars.wearablefreedom.auto.RuleText
import io.github.mehulkumars.wearablefreedom.devices.DeviceKind
import io.github.mehulkumars.wearablefreedom.rules.Look
import kotlinx.coroutines.launch

/** The space between the edge of the screen and everything on it. */
val EDGE = 24.dp

/** A round sign on the board: a device in its own colour, or a step of a rule. */
@Composable
fun Node(@DrawableRes icon: Int, colour: Color, modifier: Modifier = Modifier, size: Dp = 40.dp, hollow: Boolean = false) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (hollow) MaterialTheme.colorScheme.background else colour)
            .then(if (hollow) Modifier.border(2.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            Modifier.size(size * 0.58f),
            tint = if (hollow) MaterialTheme.colorScheme.onSurfaceVariant else LocalBoard.current.onWire,
        )
    }
}

@Composable
fun wire(colour: Int) = LocalBoard.current.wires.let { it[colour.mod(it.size)] }

@DrawableRes
fun iconOf(kind: DeviceKind) = when (kind) {
    DeviceKind.WATCH -> R.drawable.ic_watch
    DeviceKind.EARPHONES -> R.drawable.ic_earphones
    DeviceKind.SPEAKER -> R.drawable.ic_speaker
    DeviceKind.CAR -> R.drawable.ic_car
}

/** The surface for something you can change. */
@Composable
fun Sheet(
    modifier: Modifier = Modifier,
    shape: Shape = SheetShape,
    colour: Color = LocalBoard.current.sheet,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxWidth(), shape = shape, color = colour, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)), content = content)
    }
}

/** Something the owner should know or do, with at most two ways to go on. */
@Composable
fun Notice(
    title: String,
    text: String,
    button: String? = null,
    onClick: () -> Unit = {},
    other: String? = null,
    onOther: () -> Unit = {},
    urgent: Boolean = false,
) {
    val colours = MaterialTheme.colorScheme
    Sheet(colour = if (urgent) colours.errorContainer else colours.primaryContainer) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (button != null) {
                Spacer(Modifier.height(14.dp))
                MainButton(button, onClick, Modifier.fillMaxWidth())
            }
            if (other != null) QuietButton(other, onOther, Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.defaultMinSize(minHeight = 52.dp), enabled = enabled) { Text(text) }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null) {
    TextButton(onClick, modifier.defaultMinSize(minHeight = 48.dp), enabled = enabled) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text)
    }
}

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

/** The top of a page that was opened from another one. */
@Composable
fun BackRow(onBack: () -> Unit, content: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = EDGE - 14.dp, end = EDGE - 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
        content()
    }
}

/** A setting that is on or off. The whole row is the switch. */
@Composable
fun SwitchRow(title: String, text: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (text != null) Quiet(text, Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(16.dp))
        Switch(on, onCheckedChange = null)
    }
}

@Composable
fun Quiet(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A few short choices of which one applies. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Choices(options: List<T>, chosen: T, onChoose: (T) -> Unit, modifier: Modifier = Modifier, label: @Composable (T) -> Unit) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            val selected = option == chosen
            val colours = MaterialTheme.colorScheme
            Surface(
                Modifier.clip(CircleShape).selectable(selected, role = Role.RadioButton) { onChoose(option) },
                shape = CircleShape,
                color = if (selected) colours.primary else colours.surfaceContainerHighest,
                contentColor = if (selected) colours.onPrimary else colours.onSurface,
            ) {
                Row(
                    Modifier.defaultMinSize(minHeight = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { label(option) }
            }
        }
    }
}

/** A line with a sign. With [onClick] it leads somewhere. */
@Composable
fun LinkRow(@DrawableRes icon: Int, title: String, text: String? = null, tint: Color = MaterialTheme.colorScheme.primary, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = tint)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (text != null) Quiet(text, Modifier.padding(top = 2.dp))
        }
    }
}

private const val START = '\u0001'
private const val END = '\u0002'

/** Puts rules into words, with the names of devices marked for [emphasised]. */
@Composable
fun rememberRuleText(looks: Map<String, Look>): RuleText {
    val context = LocalContext.current
    val resources = LocalResources.current
    return remember(looks, resources) { RuleText(resources, looks, context) { "$START$it$END" } }
}

/** Shows the marked names in bold. */
fun emphasised(text: String): AnnotatedString = buildAnnotatedString {
    var rest = text
    while (true) {
        val start = rest.indexOf(START)
        val end = rest.indexOf(END, startIndex = start + 1)
        if (start < 0 || end < 0) break
        append(rest.substring(0, start))
        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(rest.substring(start + 1, end)) }
        rest = rest.substring(end + 1)
    }
    append(rest)
}

fun plain(text: String) = text.filter { it != START && it != END }

/** Glides to a new place when the things around it change, instead of jumping. */
fun Modifier.glides(): Modifier = composed {
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf(IntOffset.Zero) }
    var place by remember { mutableStateOf<Animatable<IntOffset, AnimationVector2D>?>(null) }
    this
        .onPlaced { target = it.positionInParent().round() }
        .offset {
            val now = place ?: Animatable(target, IntOffset.VectorConverter).also { place = it }
            if (now.targetValue != target) {
                scope.launch { now.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow)) }
            }
            now.value - target
        }
}
