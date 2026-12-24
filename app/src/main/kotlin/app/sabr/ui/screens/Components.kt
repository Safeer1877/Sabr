package app.sabr.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.ui.LocalWindowColors
import app.sabr.ui.OnGround
import app.sabr.ui.Spacing
import app.sabr.ui.design.SabrSwitch
import app.sabr.ui.design.edgeFade
import app.sabr.ui.design.rememberTapFeedback

/**
 * The scrolling page every screen sits in, clear of the status bar, notch and gesture bar. [sideMargin]
 * lies inside the scrolling area, so light at the sides is not cut off.
 */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    scroll: ScrollState = rememberScrollState(),
    sideMargin: Dp = 0.dp,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.xs),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .edgeFade()
            .verticalScroll(scroll)
            .padding(start = sideMargin, end = sideMargin, bottom = Spacing.xl),
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** The words right under what floats in the window: one line that says it, and one that explains it. */
@Composable
fun UnderStage(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalWindowColors.current.inkSoft,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier
            .padding(start = Spacing.lg, end = Spacing.lg, top = 28.dp, bottom = Spacing.xs)
            .semantics { heading() },
    )
}

/** Rows that belong together. They lie straight on the window; only the space around them says so. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = modifier.fillMaxWidth(), content = content)
}

@Composable
fun RowIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, tint = LocalWindowColors.current.ink, modifier = Modifier.size(24.dp))
}

@Composable
fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = LocalWindowColors.current.inkSoft,
    )
}

@Composable
fun SettingRow(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val feedback = rememberTapFeedback()
    RowLayout(
        title = title,
        detail = detail,
        leading = leading,
        trailing = trailing,
        modifier = if (onClick != null) {
            modifier.clickable(
                interactionSource = null,
                indication = ripple(color = LocalWindowColors.current.ink),
                role = Role.Button,
            ) {
                feedback()
                onClick()
            }
        } else {
            modifier
        },
    )
}

/** A row whose whole width flips the switch, not only the switch itself. */
@Composable
fun SwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val feedback = rememberTapFeedback()
    RowLayout(
        title = title,
        detail = detail,
        leading = null,
        trailing = { SabrSwitch(checked = checked, enabled = enabled) },
        modifier = modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            interactionSource = null,
            indication = ripple(color = LocalWindowColors.current.ink),
        ) {
            feedback()
            onCheckedChange(it)
        },
    )
}

@Composable
private fun RowLayout(
    title: String,
    detail: String,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .padding(horizontal = Spacing.lg, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalWindowColors.current.inkSoft,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    val back = stringResource(R.string.back)
    val feedback = rememberTapFeedback()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.sm, end = Spacing.lg, top = Spacing.md, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = back, role = Role.Button) {
                    feedback()
                    onBack()
                },
        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = back) }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = LocalWindowColors.current.inkSoft,
        modifier = modifier.padding(horizontal = Spacing.lg, vertical = Spacing.xs),
    )
}

/** A piece of solid ground, for the one thing on a page that needs the user's attention. */
@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    OnGround {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
                .clip(MaterialTheme.shapes.medium)
                .background(LocalWindowColors.current.ground)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text,
                    style = MaterialTheme.typography.labelLarge,
                    color = LocalWindowColors.current.ink,
                    modifier = Modifier.weight(1f),
                )
                if (onClick != null) Chevron()
            }
            action?.invoke()
        }
    }
}

/** One plain fact with an icon in front. */
@Composable
fun FactRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RowIcon(icon)
        Text(text = text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

/** Room at the end of a tab so its last row can scroll clear of the horizon. */
@Composable
fun HorizonSpace() = Spacer(
    Modifier
        .navigationBarsPadding()
        .height(HORIZON_HEIGHT.dp + Spacing.lg),
)
