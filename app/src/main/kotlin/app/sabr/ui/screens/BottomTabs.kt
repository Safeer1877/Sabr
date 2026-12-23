package app.sabr.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.sabr.R
import app.sabr.ui.Destination
import app.sabr.ui.LocalGlass
import app.sabr.ui.Spacing
import app.sabr.ui.TestTags
import app.sabr.ui.design.GlassSurface
import app.sabr.ui.design.rememberTapFeedback

/** The four places in Sabr. Everything else is one step inside one of them. */
enum class Tab(val destination: Destination, val label: Int, val icon: Int) {
    HOME(Destination.HOME, R.string.tab_home, R.drawable.ic_home),
    GUARD(Destination.GUARD, R.string.tab_guard, R.drawable.ic_shield),
    PRAYER(Destination.PRAYER, R.string.tab_prayer, R.drawable.ic_prayer),
    HEART(Destination.HEART, R.string.tab_heart, R.drawable.ic_heart),
}

@Composable
fun BottomTabs(selected: Tab, onNavigate: (Destination) -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier = modifier
            .navigationBarsPadding()
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        // Solid, so content scrolling behind it never mixes with the labels.
        tint = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.xs)
                .selectableGroup(),
        ) {
            Tab.entries.forEach { tab -> TabItem(tab, isSelected = tab == selected, onNavigate = onNavigate) }
        }
    }
}

@Composable
private fun RowScope.TabItem(tab: Tab, isSelected: Boolean, onNavigate: (Destination) -> Unit) {
    val feedback = rememberTapFeedback()
    val color = if (isSelected) LocalGlass.current.accent else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                interactionSource = null,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
            ) {
                feedback()
                onNavigate(tab.destination)
            }
            .heightIn(min = 56.dp)
            .padding(vertical = Spacing.xs)
            .testTag(TestTags.tab(tab.name)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(tab.icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(stringResource(tab.label), style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}
