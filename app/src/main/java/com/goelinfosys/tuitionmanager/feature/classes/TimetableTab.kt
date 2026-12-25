package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.AppViewModel

/** The Timetable tab: classes of one date (FR-14, FR-20), or the regular week (FR-78). */
@Composable
fun TimetableTab(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    var weekly by rememberSaveable { mutableStateOf(false) }
    // Keeps the picked date and the scroll position while the other view is open.
    val views = rememberSaveableStateHolder()
    val inner = PaddingValues(bottom = padding.calculateBottomPadding())
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            listOf(false to R.string.timetable_by_date, true to R.string.timetable_every_week).forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = weekly == value, onClick = { weekly = value },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label)) }
            }
        }
        AnimatedContent(
            weekly, Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) }, label = "timetableView",
        ) { w ->
            views.SaveableStateProvider(if (w) "week" else "date") {
                if (w) WeekSchedule(vm, snap, inner, openStudent) else TimetableScreen(vm, snap, inner, openStudent)
            }
        }
    }
}
