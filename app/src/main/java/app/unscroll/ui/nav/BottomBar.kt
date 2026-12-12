package app.unscroll.ui.nav

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.unscroll.R
import app.unscroll.ui.components.UnscrollIcons
import app.unscroll.ui.theme.UnscrollColors

/** The tabs of the bottom bar, in display order. Settings opens from Today. */
enum class TopLevelDestination(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    TODAY(Routes.TODAY, R.string.tab_today, UnscrollIcons.Home),
    QUESTS(Routes.QUESTS, R.string.tab_quests, UnscrollIcons.Flag),
    REFLECT(Routes.REFLECTION, R.string.tab_reflect, UnscrollIcons.Leaf),
    GROUPS(Routes.GROUPS, R.string.tab_groups, UnscrollIcons.People)
}

/** The floating white pill of the handoff; the current tab sits on a soft amber pill. */
@Composable
fun BottomBar(currentRoute: String?, onSelect: (TopLevelDestination) -> Unit) {
    Surface(
        modifier = Modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 18.dp, top = 8.dp)
            .fillMaxWidth()
            .height(68.dp),
        shape = RoundedCornerShape(26.dp),
        color = Color.White,
        shadowElevation = 8.dp
    ) {
        Row(
            Modifier.padding(6.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentRoute == destination.route
                val color = if (selected) UnscrollColors.Ink else UnscrollColors.Label
                Column(
                    Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) UnscrollColors.AmberSoft else Color.Transparent)
                        .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(destination) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                ) {
                    // The label already names the tab for TalkBack.
                    Icon(destination.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
                    Text(stringResource(destination.label), style = MaterialTheme.typography.labelSmall, color = color)
                }
            }
        }
    }
}
