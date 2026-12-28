package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.ClassMonth
import com.goelinfosys.tuitionmanager.feature.classes.classTimesText
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors

private const val MONTHS_SHOWN = 6

/** FR-22: the date of every class held, under its month. A tap on a month lists its classes with their times. */
@Composable
fun ClassHistory(months: List<ClassMonth>) {
    var all by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(vertical = 8.dp)) {
            (if (all) months else months.take(MONTHS_SHOWN)).forEachIndexed { i, m ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                val key = m.month.toString()
                Month(m, open == key) { open = if (open == key) null else key }
            }
            if (months.size > MONTHS_SHOWN) {
                TextButton(onClick = { all = !all }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (all) stringResource(R.string.show_fewer) else stringResource(R.string.show_all_months, months.size))
                }
            }
        }
    }
}

@Composable
private fun Month(m: ClassMonth, open: Boolean, onTap: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().clickable(onClick = onTap).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.showMonth(m.month), style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        stringResource(R.string.count_held, m.held.size),
                        if (m.absent > 0) stringResource(R.string.count_absent, m.absent) else null,
                        if (m.off > 0) stringResource(R.string.count_no_class, m.off) else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = quiet,
                )
            }
            m.presentPercent?.let {
                Pill(stringResource(R.string.percent_present, it), if (it >= 80) StatusColors.held else StatusColors.overdue)
            }
            Icon(
                if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                stringResource(if (open) R.string.hide_class_times else R.string.show_class_times),
                Modifier.padding(start = 6.dp), tint = quiet,
            )
        }
        AnimatedVisibility(!open && m.held.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                m.held.forEach { Pill(Dates.showWeekdayDate(it.on), StatusColors.held) }
            }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 4.dp)) {
                val severalCourses = m.classes.map { it.course }.distinct().size > 1
                m.classes.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Dates.showWeekdayShort(c.on), style = MaterialTheme.typography.bodyMedium)
                            Text("${Dates.showTime(c.start)} - ${Dates.showTime(c.end)}" + if (severalCourses) " · ${c.course}" else "",
                                style = MaterialTheme.typography.bodySmall, color = quiet)
                            classTimesText(c.arrived, c.left)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = StatusColors.held)
                            }
                        }
                        when (c.status) {
                            "held" -> Pill(stringResource(R.string.held), StatusColors.held)
                            "absent" -> Pill(stringResource(R.string.absent), StatusColors.absent)
                            else -> Pill(stringResource(R.string.no_class), StatusColors.cancelled)
                        }
                    }
                }
            }
        }
    }
}
