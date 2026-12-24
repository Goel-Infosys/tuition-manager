package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.ChargeStatus
import java.time.LocalDate

/** BR-20: the fee a payment is for. Null = the oldest unpaid fee first. */
data class PaidFor(val enrolmentId: String, val period: LocalDate)

fun Charge.paidForKey() = PaidFor(enrolmentId, periodOn)

/** BR-28: the fees a payment paid: each course on its own line, then a line for each fee, e.g. "From 15 Nov 2026 to 14 Dec 2026". */
fun coversText(parts: List<Pair<Charge, Long>>): String = parts.groupBy { it.first.course }.entries.joinToString("\n") { (course, fees) ->
    (listOf(course) + fees.map { (c, paid) ->
        if (paid < c.amountPaise) "${c.detail} (${Money.rupees(paid)} of ${Money.rupees(c.amountPaise)})" else c.detail
    }).joinToString("\n")
}

/**
 * Lets the teacher pick which fee a payment is for. [options] are the fees to offer; the first choice is
 * always "Oldest unpaid first". [openCourses] are courses without a fixed fee (BR-31), as id and name;
 * [oldestFirst] is off when the student has no other kind.
 */
@Composable
fun PaidForDialog(
    title: String,
    options: List<ChargeStatus>,
    current: PaidFor?,
    onDismiss: () -> Unit,
    openCourses: List<Pair<PaidFor, String>> = emptyList(),
    oldestFirst: Boolean = true,
    onPick: (PaidFor?) -> Unit,
) {
    var picked by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (oldestFirst) Choice("Oldest unpaid fee first", null, picked == null) { picked = null }
                openCourses.forEach { (key, name) ->
                    Choice(name, stringResource(R.string.no_fixed_fee), picked?.enrolmentId == key.enrolmentId) { picked = key }
                }
                options.forEach { st ->
                    val key = st.charge.paidForKey()
                    val state = when {
                        st.outstandingPaise == 0L -> "paid"
                        st.paidPaise > 0 -> "${Money.rupees(st.outstandingPaise)} left"
                        else -> "due ${Dates.show(st.charge.dueOn)}"
                    }
                    Choice("${st.charge.course}\n${st.charge.detail}", "${Money.rupees(st.charge.amountPaise)} · $state", picked == key) { picked = key }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(picked) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun Choice(text: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, onClick = onClick, role = Role.RadioButton).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.padding(start = 8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
