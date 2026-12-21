package com.goelinfosys.tuitionmanager.feature.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.classesTaken
import com.goelinfosys.tuitionmanager.data.repo.dues
import com.goelinfosys.tuitionmanager.data.repo.feeCollection
import com.goelinfosys.tuitionmanager.data.repo.studentList
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.domain.report.Cell
import com.goelinfosys.tuitionmanager.domain.report.Report
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

private val kinds = listOf("Fees collected", "Dues", "Classes", "Students")

/** RP-01 to RP-04: pick a report and its filters, see it, save it as PDF or Excel. */
@Composable
fun ReportsScreen(vm: AppViewModel, snap: Snapshot, settings: Settings, padding: PaddingValues) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = Dates.today()
    var kind by rememberSaveable { mutableStateOf(0) }
    var from by rememberSaveable { mutableStateOf(today.withDayOfMonth(1).toString()) }
    var to by rememberSaveable { mutableStateOf(today.toString()) }
    var mode by rememberSaveable { mutableStateOf<String?>(null) }
    var late by rememberSaveable { mutableStateOf(0L) }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var status by rememberSaveable { mutableStateOf<String?>("active") }

    val report: Report = remember(snap, kind, from, to, mode, late, month, status) {
        when (kind) {
            0 -> snap.feeCollection(LocalDate.parse(from), LocalDate.parse(to), mode, today)
            1 -> snap.dues(today, late)
            2 -> snap.classesTaken(YearMonth.parse(month))
            else -> snap.studentList(status)
        }
    }
    val fileBase = "${report.title.lowercase().replace(' ', '-')}-${today}"

    fun save(write: (java.io.OutputStream) -> Unit, uri: android.net.Uri?) {
        if (uri == null) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)!!.use(write) }.isSuccess
            }
            vm.toast(if (ok) "Report saved" else "Could not save the report")
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        save({ ReportExport.pdf(ctx, report, settings, it) }, uri)
    }
    val xlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    ) { uri -> save({ ReportExport.xlsx(report, settings, it) }, uri) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 8.dp, 16.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEachIndexed { i, k -> FilterChip(kind == i, { kind = i }, label = { Text(k) }) }
            }
        }
        item {
            AnimatedContent(kind, label = "filters") { k ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (k) {
                        0 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DateButton("From", LocalDate.parse(from), { from = it.toString() }, Modifier.weight(1f), latest = today)
                                DateButton("To", LocalDate.parse(to), { to = it.toString() }, Modifier.weight(1f), latest = today)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(null to "All modes", "cash" to "Cash", "upi" to "UPI", "bank" to "Bank").forEach { (v, l) ->
                                    FilterChip(mode == v, { mode = v }, label = { Text(l) })
                                }
                            }
                        }
                        1 -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0L to "All dues", 7L to "7+ days late", 30L to "30+ days late").forEach { (v, l) ->
                                FilterChip(late == v, { late = v }, label = { Text(l) })
                            }
                        }
                        2 -> Row(verticalAlignment = Alignment.CenterVertically) {
                            val m = YearMonth.parse(month)
                            IconButton(onClick = { month = m.minusMonths(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                            Text(Dates.showMonth(m), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                            IconButton(onClick = { month = m.plusMonths(1).toString() }, enabled = m.isBefore(YearMonth.from(today))) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
                            }
                        }
                        else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(null to "All", "active" to "Active", "completed" to "Completed", "left" to "Left").forEach { (v, l) ->
                                FilterChip(status == v, { status = v }, label = { Text(l) })
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pdfLauncher.launch("$fileBase.pdf") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PictureAsPdf, null); Text("  PDF")
                }
                FilledTonalButton(onClick = { xlsxLauncher.launch("$fileBase.xlsx") }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.TableChart, null); Text("  Excel")
                }
            }
        }
        item {
            Text(report.subtitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { ReportTable(report) }
    }
}

/** The report as a table that scrolls sideways when it is wider than the phone. */
@Composable
private fun ReportTable(r: Report) {
    val unit = 84.dp
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(16.dp))
            .horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
    ) {
        @Composable
        fun line(cells: List<Cell>, bold: Boolean) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                cells.forEachIndexed { i, c ->
                    Text(
                        c.text(), Modifier.width(unit * r.weights[i]).padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.bodySmall, fontWeight = if (bold) FontWeight.Bold else null,
                        textAlign = if (c is Cell.Text) TextAlign.Start else TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        line(r.columns.map { Cell.Text(it) }, true)
        if (r.rows.isEmpty()) Text("Nothing to show for this choice.", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        r.rows.forEach { line(it, false) }
        r.totals?.let { line(it, true) }
    }
}
