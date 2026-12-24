package com.goelinfosys.tuitionmanager.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.feature.fees.EditPaymentDialog
import com.goelinfosys.tuitionmanager.feature.students.MonthFeeDialog
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi", application = TestTuitionApp::class)
class ProbeScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private fun show(touch: Boolean = false, c: @Composable () -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(touch)
        compose.setContent(c); compose.waitForIdle()
    }
    private val charge = Charge("e", "Java, x", LocalDate.parse("2026-12-01"), 300000, course = "Java", detail = "x")
    private val pay = PaymentEntity("p", "r", "2026-27", 1, "s", null, "2026-12-01", 1000, "cash", "", createdAt = "", updatedAt = "")

    @Test fun editPayment() = show { EditPaymentDialog(pay, {}) { _, _, _ -> } }
    @Test fun monthFeeScroll() = show { MonthFeeDialog(charge, 300000, {}) {} }
    @Test fun monthFeeScrollTouch() = show(true) { MonthFeeDialog(charge, 300000, {}) {} }
    @Test fun plainField() = show {
        AlertDialog({}, confirmButton = {}, text = { Column { OutlinedTextField("1", {}, modifier = Modifier.fillMaxWidth()) } })
    }
    @Test fun plainFieldWithHint() = show {
        AlertDialog({}, confirmButton = {}, text = { Column { OutlinedTextField("1", {}, modifier = Modifier.fillMaxWidth(), supportingText = { Text("Hint") }) } })
    }
}
