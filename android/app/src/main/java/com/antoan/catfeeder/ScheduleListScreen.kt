package com.antoan.catfeeder

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.antoan.catfeeder.ui.theme.CatFeederTheme

data class FeedingLine(
    val time: String,
    val compartments: Int,
)

data class ScheduleSummary(
    val name: String,
    val isActive: Boolean,
    val feedings: List<FeedingLine>,
)

sealed interface ScheduleListState {
    data object Loading : ScheduleListState
    data class Ready(val schedules: List<ScheduleSummary>) : ScheduleListState
    data class Failed(val message: String) : ScheduleListState
}

@Composable
fun ScheduleListScreen(
    repository: ScheduleRepository = ScheduleRepository(),
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var state by remember { mutableStateOf<ScheduleListState>(ScheduleListState.Loading) }

    DisposableEffect(repository) {
        val handler = Handler(Looper.getMainLooper())
        val thread = Thread {
            val next = try {
                ScheduleListState.Ready(repository.fetchSchedules())
            } catch (error: Exception) {
                ScheduleListState.Failed(error.message ?: "Request failed")
            }
            handler.post { state = next }
        }
        thread.start()
        onDispose { }
    }

    ScheduleListContent(
        state = state,
        onOpenSettings = onOpenSettings,
        modifier = modifier,
    )
}

@Composable
fun ScheduleListContent(
    state: ScheduleListState,
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.schedule_list_title),
                style = MaterialTheme.typography.headlineMedium,
            )
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.settings))
            }
        }

        when (state) {
            ScheduleListState.Loading -> {
                Text(
                    text = stringResource(R.string.schedule_list_loading),
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            is ScheduleListState.Failed -> {
                Text(
                    text = stringResource(R.string.schedule_list_error, state.message),
                    modifier = Modifier.padding(top = 16.dp),
                )
            }

            is ScheduleListState.Ready -> {
                if (state.schedules.isEmpty()) {
                    Text(
                        text = stringResource(R.string.schedule_list_empty),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                } else {
                    val activeName = state.schedules.firstOrNull { it.isActive }?.name
                    Text(
                        text = if (activeName == null) {
                            stringResource(R.string.schedule_none_active)
                        } else {
                            stringResource(R.string.schedule_active_name, activeName)
                        },
                        modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
                    )
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(state.schedules, key = { it.name }) { schedule ->
                            ScheduleCard(schedule)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleCard(schedule: ScheduleSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = schedule.name,
                style = MaterialTheme.typography.titleMedium,
            )
            if (schedule.isActive) {
                Text(
                    text = stringResource(R.string.schedule_badge_active),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            schedule.feedings.forEach { feeding ->
                Text(
                    text = stringResource(
                        R.string.schedule_slot,
                        feeding.time,
                        feeding.compartments,
                    )
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ScheduleListPreview() {
    CatFeederTheme {
        ScheduleListContent(
            onOpenSettings = {},
            state = ScheduleListState.Ready(
                schedules = listOf(
                    ScheduleSummary(
                        name = "Пример сутрин",
                        isActive = true,
                        feedings = listOf(FeedingLine("08:00", 2)),
                    ),
                    ScheduleSummary(
                        name = "Пример вечер",
                        isActive = false,
                        feedings = listOf(FeedingLine("20:00", 1)),
                    ),
                )
            )
        )
    }
}
