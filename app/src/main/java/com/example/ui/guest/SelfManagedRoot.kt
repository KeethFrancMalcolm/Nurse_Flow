package com.example.ui.guest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.GuestSession
import com.example.domain.RosterPeriodCalculator
import com.example.model.RosterCycleType
import java.io.IOException
import java.time.LocalDate

private enum class GuestStartup { LOADING, READY, STORAGE_ERROR }

@Composable
internal fun SelfManagedRoot(session: GuestSession, onOpenCloud: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val startup by produceState(GuestStartup.LOADING, session, attempt) {
        value = GuestStartup.LOADING
        value = try {
            session.ownerId()
            GuestStartup.READY
        } catch (_: IOException) {
            GuestStartup.STORAGE_ERROR
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.self_managed_title), style = MaterialTheme.typography.headlineMedium)
            when (startup) {
                GuestStartup.LOADING -> Text(stringResource(R.string.guest_loading))
                GuestStartup.STORAGE_ERROR -> {
                    Text(stringResource(R.string.guest_storage_error))
                    TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.guest_retry)) }
                }
                GuestStartup.READY -> {
                    val period = RosterPeriodCalculator.computePeriodForAnchor(
                        LocalDate.now(), RosterCycleType.CALENDAR_MONTH, fixedStartDay = 1
                    )
                    Text(stringResource(R.string.guest_period, period.label))
                }
            }
            Button(onClick = onOpenCloud) { Text(stringResource(R.string.open_connected_workspace)) }
        }
    }
}
