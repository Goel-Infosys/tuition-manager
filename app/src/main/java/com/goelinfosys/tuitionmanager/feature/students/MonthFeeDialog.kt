package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.domain.fee.Charge

/** BR-33: the fee of one month. [usualPaise] is the monthly fee of the course. */
@Composable
fun MonthFeeDialog(charge: Charge, usualPaise: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var amount by remember { mutableStateOf(Money.plain(charge.amountPaise)) }
    val paise = Money.toPaise(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.month_fee_title)) },
        text = { MonthFeeForm(charge, usualPaise, amount) { amount = it } },
        confirmButton = { TextButton(enabled = paise != null, onClick = { paise?.let(onSave) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** The inside of the dialog, on its own so a test can show it: the test tool hangs on a text box in a dialog. */
@Composable
fun MonthFeeForm(charge: Charge, usualPaise: Long, amount: String, onAmount: (String) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("${charge.course}\n${charge.detail}")
        OutlinedTextField(amount, { onAmount(it.filter { c -> c.isDigit() || c == '.' }) }, label = { Text(stringResource(R.string.month_fee_amount)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            supportingText = { Text(stringResource(R.string.month_fee_hint, Money.rupees(usualPaise))) })
    }
}
