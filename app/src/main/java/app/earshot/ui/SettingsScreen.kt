package app.earshot.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.earshot.data.Prefs

private val skipChoices = listOf(5, 10, 15, 30, 45, 60)

@Composable
fun SettingsScreen(bottomInset: Dp, onBack: () -> Unit) {
    val theme by Prefs.theme.collectAsStateWithLifecycle()
    val amoled by Prefs.amoled.collectAsStateWithLifecycle()
    val back by Prefs.skipBackSeconds.collectAsStateWithLifecycle()
    val forward by Prefs.skipForwardSeconds.collectAsStateWithLifecycle()
    val headphoneSkips by Prefs.headphoneSkips.collectAsStateWithLifecycle()
    val useFileNames by Prefs.useFileNames.collectAsStateWithLifecycle()
    val showDates by Prefs.showDates.collectAsStateWithLifecycle()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pad)
                .padding(horizontal = 16.dp)
                .padding(bottom = bottomInset + 24.dp),
        ) {
            SectionTitle("Appearance", Modifier.padding(start = 8.dp))
            Group(
                {
                    Column {
                        RowTitle("Theme")
                        Spacer(Modifier.height(12.dp))
                        Choices(
                            options = listOf("System", "Light", "Dark"),
                            selected = theme,
                            onSelect = Prefs::setTheme,
                        )
                    }
                },
                {
                    SwitchRow(
                        title = "Pure black",
                        subtitle = "Black background in dark mode. Saves battery on OLED screens.",
                        checked = amoled,
                        onChange = Prefs::setAmoled,
                    )
                },
            )

            Spacer(Modifier.height(16.dp))
            SectionTitle("Episodes", Modifier.padding(start = 8.dp))
            Group(
                {
                    SwitchRow(
                        title = "Use file names as titles",
                        subtitle = "Show each file's name instead of the title stored inside it.",
                        checked = useFileNames,
                        onChange = Prefs::setUseFileNames,
                    )
                },
                {
                    SwitchRow(
                        title = "Show file dates",
                        subtitle = "The date a file was last changed on your phone, which is often not when the episode came out.",
                        checked = showDates,
                        onChange = Prefs::setShowDates,
                    )
                },
            )

            Spacer(Modifier.height(16.dp))
            SectionTitle("Playback", Modifier.padding(start = 8.dp))
            Group(
                {
                    Column {
                        RowTitle("Skip back", "$back seconds")
                        Spacer(Modifier.height(12.dp))
                        Choices(
                            options = skipChoices.map { "$it" },
                            selected = skipChoices.indexOf(back),
                            onSelect = { Prefs.setSkipBack(skipChoices[it]) },
                        )
                    }
                },
                {
                    Column {
                        RowTitle("Skip forward", "$forward seconds")
                        Spacer(Modifier.height(12.dp))
                        Choices(
                            options = skipChoices.map { "$it" },
                            selected = skipChoices.indexOf(forward),
                            onSelect = { Prefs.setSkipForward(skipChoices[it]) },
                        )
                    }
                },
                {
                    SwitchRow(
                        title = "Headphone controls skip",
                        subtitle = "Next and previous on headphones (like swipes) jump forward and back instead of changing episode.",
                        checked = headphoneSkips,
                        onChange = Prefs::setHeadphoneSkips,
                    )
                },
            )
        }
    }
}

/** Rows in one rounded block, with small gaps between them. */
@Composable
private fun Group(vararg rows: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEachIndexed { i, row ->
            val top = if (i == 0) 28.dp else 6.dp
            val bottom = if (i == rows.lastIndex) 28.dp else 6.dp
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(top, top, bottom, bottom))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) { row() }
        }
    }
}

@Composable
private fun RowTitle(title: String, value: String? = null) {
    Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Choices(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 18.dp)
    ) {
        options.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {},
            ) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
