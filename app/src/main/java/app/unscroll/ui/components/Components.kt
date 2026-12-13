package app.unscroll.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.theme.UnscrollColors

/** The smallest touch target the handoff allows. */
val MinTouch = 44.dp

/** Room at the end of a tab's content, so the floating tab bar never covers the last item. */
val TabBarClearance = 104.dp

/** A screen's main heading (Fraunces, 32 sp). */
@Composable
fun ScreenTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineLarge
) {
    Text(text, style = style, color = UnscrollColors.Ink, modifier = modifier.semantics { heading() })
}

/** The small uppercase label above a group of content. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = UnscrollColors.Label) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = color, modifier = modifier)
}

/** The dark, 56 dp pill for the main action of a screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    busy: Boolean = false,
    height: Dp = 56.dp,
    containerColor: Color = UnscrollColors.Ink,
    contentColor: Color = Color.White,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = UnscrollColors.Disabled,
            disabledContentColor = UnscrollColors.Label
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(22.dp), color = UnscrollColors.Label, strokeWidth = 2.5.dp)
        } else {
            ButtonLabel(text, icon)
        }
    }
}

/** The white pill with an outline, for the second choice. [onDark] draws it on an ink card. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 52.dp,
    onDark: Boolean = false,
    icon: ImageVector? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        shape = CircleShape,
        border = BorderStroke(2.dp, if (onDark) UnscrollColors.InkLine else UnscrollColors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (onDark) Color.Transparent else Color.White,
            contentColor = if (onDark) Color.White else UnscrollColors.Ink,
            disabledContentColor = UnscrollColors.Label
        ),
        contentPadding = contentPadding
    ) {
        ButtonLabel(text, icon, MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun RowScope.ButtonLabel(
    text: String,
    icon: ImageVector?,
    style: TextStyle = MaterialTheme.typography.labelLarge
) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Box(Modifier.width(8.dp))
    }
    Text(text, style = style)
}

/** A round icon-only button. [description] is required: it is all TalkBack has. */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.White,
    contentColor: Color = UnscrollColors.Ink,
    border: Boolean = false
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(MinTouch).semantics { contentDescription = description },
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = if (border) BorderStroke(2.dp, UnscrollColors.Outline) else null
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, Modifier.size(22.dp)) }
    }
}

/** The back arrow at the top left of a sub-screen, with an optional [title] next to it. */
@Composable
fun BackBar(onBack: () -> Unit, modifier: Modifier = Modifier, title: String? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CircleIconButton(
            UnscrollIcons.Back,
            stringResource(R.string.action_back),
            onBack,
            containerColor = Color.Transparent
        )
        if (title != null) ScreenTitle(title, style = MaterialTheme.typography.headlineMedium.copy())
    }
}

/** A rounded white card. [dark] makes it an ink card with white content. */
@Composable
fun UnscrollCard(
    modifier: Modifier = Modifier,
    color: Color = UnscrollColors.Surface,
    outlined: Boolean = false,
    shape: Shape = RoundedCornerShape(22.dp),
    padding: PaddingValues = PaddingValues(16.dp),
    spacing: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val contentColor = if (color == UnscrollColors.Ink) Color.White else UnscrollColors.Ink
    val border = if (outlined) BorderStroke(2.dp, UnscrollColors.OutlineSoft) else null
    val inner: @Composable () -> Unit = {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
    }
    // Full width by default: a card in a row gets its width from a weight.
    val sized = modifier.fillMaxWidth()
    if (onClick != null) {
        Surface(onClick, sized, shape = shape, color = color, contentColor = contentColor, border = border) {
            inner()
        }
    } else {
        Surface(sized, shape = shape, color = color, contentColor = contentColor, border = border) { inner() }
    }
}

/** A square-ish icon on a soft colour, as in front of list rows. */
@Composable
fun IconBadge(
    icon: ImageVector,
    background: Color,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    corner: Dp = 14.dp,
    tint: Color = UnscrollColors.Ink
) {
    Box(
        modifier.size(size).background(background, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size / 2))
    }
}

/**
 * A tile that can be picked: a 2 dp outline, and when [selected] an ink outline, the soft amber fill and a small check
 * badge. [role] is [Role.Checkbox] for several choices and [Role.RadioButton] for one.
 */
@Composable
fun SelectableTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    role: Role = Role.Checkbox,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(20.dp),
    showCheck: Boolean = true,
    selectedColor: Color = UnscrollColors.AmberSoft,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(shape)
            .background(if (selected) selectedColor else UnscrollColors.Surface)
            .border(2.dp, if (selected) UnscrollColors.Ink else UnscrollColors.TileOutline, shape)
            .toggleable(value = selected, enabled = enabled, role = role, onValueChange = { onClick() })
    ) {
        content()
        if (selected && showCheck) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(22.dp)
                    .background(UnscrollColors.Ink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    UnscrollIcons.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

/** The handoff's switch: teal when on, grey when off. Use it inside a [SwitchRow] so the whole row toggles. */
@Composable
fun UnscrollSwitch(checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: ((Boolean) -> Unit)? = null) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedTrackColor = UnscrollColors.Teal,
            checkedThumbColor = Color.White,
            checkedBorderColor = Color.Transparent,
            uncheckedTrackColor = UnscrollColors.SwitchOff,
            uncheckedThumbColor = Color.White,
            uncheckedBorderColor = Color.Transparent
        ),
        thumbContent = null
    )
}

/** A row with a title, an optional line under it and a switch. The whole row is one switch for TalkBack. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onDark: Boolean = false,
    enabled: Boolean = true
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(22.dp), tint = if (onDark) Color.White else UnscrollColors.Ink)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (onDark) Color.White else UnscrollColors.Ink
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (onDark) UnscrollColors.OnInkMuted else UnscrollColors.Label
                )
            }
        }
        UnscrollSwitch(checked)
    }
}

/** A rounded progress bar that TalkBack reads as [description]. */
@Composable
fun ProgressBar(
    progress: Float,
    description: String,
    modifier: Modifier = Modifier,
    color: Color = UnscrollColors.Teal,
    track: Color = UnscrollColors.TrackLight,
    height: Dp = 8.dp
) {
    val value = progress.coerceIn(0f, 1f)
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(track)
            .progressSemantics(value)
            .semantics { contentDescription = description }
    ) {
        if (value > 0f) {
            Box(Modifier.fillMaxWidth(value).height(height).clip(CircleShape).background(color))
        }
    }
}

/** Equal segments, the first [filled] in ink: the onboarding steps and the plan weeks. */
@Composable
fun SegmentBar(
    filled: Int,
    total: Int,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    gap: Dp = 6.dp,
    color: Color = UnscrollColors.Ink
) {
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = description }.progressSemantics(
            filled.toFloat(),
            0f..total.coerceAtLeast(1).toFloat()
        ),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        repeat(total) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(height)
                    .clip(CircleShape)
                    .background(if (index < filled) color else UnscrollColors.Track)
            )
        }
    }
}

/** The faint dot texture of the Welcome and pause screens. */
fun Modifier.dotTexture(): Modifier = drawBehind {
    val step = 16.dp.toPx()
    val radius = 1.2.dp.toPx()
    var y = step / 2
    while (y < size.height) {
        var x = step / 2
        while (x < size.width) {
            drawCircle(Color(0xFFE2DACA), radius, Offset(x, y))
            x += step
        }
        y += step
    }
}

/** Centered spinner for a screen that is still reading. */
@Composable
fun LoadingScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = UnscrollColors.Ink)
    }
}

/** A short status message in the screen's colours (never red). */
@Composable
fun StatusText(text: String, modifier: Modifier = Modifier, color: Color = UnscrollColors.Body) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = color,
        modifier = modifier
    )
}

/** Gives a dark card's children white text by default. */
@Composable
fun OnInk(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
}

/** A value between round minus and plus buttons. */
@Composable
fun Stepper(
    value: String,
    lessDescription: String,
    moreDescription: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
    onDark: Boolean = false
) {
    val content = if (onDark) Color.White else UnscrollColors.Ink
    val container = if (onDark) UnscrollColors.InkSoft else UnscrollColors.Cream
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StepCircle(UnscrollIcons.Minus, lessDescription, canDecrease, onDecrease, container, content)
        Text(value, style = MaterialTheme.typography.titleSmall, color = content)
        StepCircle(UnscrollIcons.Plus, moreDescription, canIncrease, onIncrease, container, content)
    }
}

@Composable
private fun StepCircle(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    container: Color,
    content: Color
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(MinTouch).semantics { contentDescription = description },
        shape = CircleShape,
        color = container,
        contentColor = if (enabled) content else UnscrollColors.Quiet
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp)) }
    }
}

/** A text field on the cream fill of the handoff, 52 dp tall with a 16 dp radius. */
@Composable
fun UnscrollTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        supportingText = supportingText?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.titleSmall,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = UnscrollColors.Cream,
            unfocusedContainerColor = UnscrollColors.Cream,
            focusedBorderColor = UnscrollColors.Ink,
            unfocusedBorderColor = UnscrollColors.OutlineSoft,
            focusedLabelColor = UnscrollColors.Ink,
            unfocusedLabelColor = UnscrollColors.Label,
            cursorColor = UnscrollColors.Ink
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** A choice between a few pills; the chosen one is ink. */
@Composable
fun <T> PillChoice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val chosen = value == selected
            Surface(
                selected = chosen,
                onClick = { onSelect(value) },
                shape = CircleShape,
                color = if (chosen) UnscrollColors.Ink else UnscrollColors.Cream,
                contentColor = if (chosen) Color.White else UnscrollColors.Ink,
                border = if (chosen) null else BorderStroke(2.dp, UnscrollColors.OutlineSoft),
                modifier = Modifier.heightIn(min = MinTouch).semantics { role = Role.RadioButton }
            ) {
                Box(Modifier.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}
