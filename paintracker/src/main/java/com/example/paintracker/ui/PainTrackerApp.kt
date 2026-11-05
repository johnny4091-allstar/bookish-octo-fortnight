package com.example.paintracker.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.paintracker.domain.PainRecord
import com.example.paintracker.domain.applyFilters
import com.example.paintracker.domain.countSince
import com.example.paintracker.domain.toCsv
import com.example.paintracker.ui.screens.HistoryScreen
import com.example.paintracker.ui.screens.RecordScreen
import com.example.paintracker.ui.screens.ReflectScreen
import com.example.paintracker.ui.screens.ReportsScreen
import com.example.paintracker.ui.theme.Accent
import com.example.paintracker.ui.theme.MutedForeground
import com.example.paintracker.ui.theme.OnPrimary
import com.example.paintracker.ui.theme.Primary
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

private data class TabItem(val tab: Tab, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Tab.Record, "Record", Icons.Outlined.AddCircleOutline),
    TabItem(Tab.History, "History", Icons.Outlined.Checklist),
    TabItem(Tab.Reflect, "Reflect", Icons.Outlined.EditNote),
    TabItem(Tab.Reports, "Reports", Icons.Outlined.BarChart),
)

@Composable
fun PainTrackerApp(vm: PainViewModel = viewModel()) {
    val data by vm.data.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val tab by vm.tab.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val weekCount = remember(data.records) { countSince(data.records, 7, System.currentTimeMillis()) }

    fun notify(message: String, undo: (() -> Unit)? = null) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message,
                actionLabel = if (undo != null) "Undo" else null,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Header(
                recordCount = data.records.size,
                weekCount = weekCount,
                exportEnabled = data.records.isNotEmpty(),
                onExport = {
                    val toExport = if (filters.isActive) applyFilters(data.records, filters) else data.records
                    if (toExport.isEmpty()) notify("No records match the current filters") else shareCsv(context, toExport)
                },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                TABS.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item.tab,
                        onClick = { vm.selectTab(item.tab) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Primary,
                            selectedTextColor = Primary,
                            indicatorColor = Accent,
                            unselectedIconColor = MutedForeground,
                            unselectedTextColor = MutedForeground,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (tab) {
                Tab.Record -> RecordScreen(
                    draft = draft,
                    showWelcome = loaded && data.records.isEmpty(),
                    onChange = vm::updateDraft,
                    onSave = {
                        if (vm.saveDraft()) notify("Record saved") else notify("Pick at least one pain location")
                    },
                )
                Tab.History -> HistoryScreen(
                    records = data.records,
                    filters = filters,
                    onFilters = vm::updateFilters,
                    onDelete = { id ->
                        vm.deleteRecord(id)?.let { removed -> notify("Record deleted") { vm.restoreRecord(removed) } }
                    },
                )
                Tab.Reflect -> ReflectScreen(
                    reflections = data.reflections,
                    onSave = { date, rating, level, notes ->
                        vm.addReflection(date, rating, level, notes)
                        notify("Reflection saved")
                    },
                    onDelete = { id ->
                        vm.deleteReflection(id)?.let { removed -> notify("Reflection deleted") { vm.restoreReflection(removed) } }
                    },
                )
                Tab.Reports -> ReportsScreen(data.records)
            }
        }
    }
}

@Composable
private fun Header(recordCount: Int, weekCount: Int, exportEnabled: Boolean, onExport: () -> Unit) {
    Surface(color = Primary, contentColor = OnPrimary) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Pain Tracker", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "$recordCount records · $weekCount this week",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnPrimary.copy(alpha = 0.8f),
                )
            }
            Surface(
                onClick = onExport,
                enabled = exportEnabled,
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.15f),
                contentColor = OnPrimary.copy(alpha = if (exportEnabled) 1f else 0.4f),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Writes a CSV to the cache and opens the share sheet (save to Drive, email it to a doctor, etc.). */
private fun shareCsv(context: Context, records: List<PainRecord>) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    val file = File(dir, "pain-records-${LocalDate.now()}.csv")
    file.writeText(toCsv(records))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Pain records")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Export pain records"))
}
