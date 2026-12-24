package com.goelinfosys.tuitionmanager.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.work.Reminder
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** The date and time, refreshed at each new minute while the screen is open and at once when it is opened again. */
@Composable
fun rememberNow(): State<LocalDateTime> {
    val owner = LocalLifecycleOwner.current
    return produceState(LocalDateTime.of(Dates.today(), Dates.timeNow()), owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val now = LocalDateTime.of(Dates.today(), Dates.timeNow())
                value = now
                delay((60 - now.second) * 1000L)
            }
        }
    }
}

/** FR-72 / BR-23: the fee reminder of the student whose class is on now, at the top of Home. */
@Composable
fun ClassTimeFeeCard(dc: DayClass, reminder: Reminder, onCollect: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val onColor = MaterialTheme.colorScheme.onPrimaryContainer
    val due = reminder.duePaise > 0
    val amount = Money.rupees(reminder.duePaise)
    Card(
        onClick = onOpen,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.NotificationsActive, null, tint = onColor)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    stringResource(if (due) R.string.fee_at_class_title else R.string.fee_at_class_low_title, reminder.name),
                    style = MaterialTheme.typography.titleMedium, color = onColor,
                )
                Text(
                    when {
                        !due -> stringResource(R.string.fee_at_class_low)
                        reminder.daysLate > 0 -> pluralStringResource(R.plurals.fee_at_class_late, reminder.daysLate.toInt(), amount, reminder.daysLate.toInt())
                        else -> stringResource(R.string.fee_at_class_due_today, amount)
                    },
                    style = MaterialTheme.typography.bodyMedium, color = onColor,
                )
                Text(
                    stringResource(R.string.fee_at_class_time, Dates.showTime(dc.start), Dates.showTime(dc.end)),
                    style = MaterialTheme.typography.bodySmall, color = onColor,
                )
            }
            Button(onClick = onCollect) { Text(stringResource(R.string.fee_at_class_collect)) }
        }
    }
}
