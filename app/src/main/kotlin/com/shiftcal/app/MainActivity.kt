package com.shiftcal.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.shiftcal.app.icon.DynamicIconManager
import com.shiftcal.app.notifications.ShiftReminderScheduler
import com.shiftcal.app.ui.CalendarViewModel
import com.shiftcal.app.ui.ShiftCalApp
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val viewModel: CalendarViewModel by viewModels {
        val app = application as ShiftCalApplication
        CalendarViewModel.Factory(app.repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // If opened from a shift reminder notification, jump directly to that shift's date
        val targetEpochDay = intent?.getLongExtra(ShiftReminderScheduler.EXTRA_DATE_EPOCH_DAY, Long.MIN_VALUE)
        if (targetEpochDay != null && targetEpochDay != Long.MIN_VALUE) {
            viewModel.selectDate(LocalDate.ofEpochDay(targetEpochDay), openSheet = true)
        }

        setContent {
            ShiftCalApp(viewModel = viewModel)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onPermissionsUpdated()
    }

    override fun onStop() {
        super.onStop()
        // Sync launcher icon when leaving the foreground so the active window never flickers
        DynamicIconManager.syncToDate(this)
    }
}
