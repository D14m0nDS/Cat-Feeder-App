package com.antoan.catfeeder

import android.content.Context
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.antoan.catfeeder.ui.theme.CatFeederTheme

data class FeedingLine(
    val time: String,
    val compartments: Int,
)

data class ScheduleSummary(
    val id: String,
    val name: String,
    val isActive: Boolean,
    val feedings: List<FeedingLine>,
)

data class ScheduleCommandResult(
    val deviceStatus: String,
    val deviceDetail: String?,
)

sealed interface ScheduleListState {
    data object Loading : ScheduleListState
    data class Ready(val schedules: List<ScheduleSummary>) : ScheduleListState
    data class Failed(val message: String) : ScheduleListState
}

sealed interface FeederStatusState {
    data object Loading : FeederStatusState
    data class Ready(val body: DeviceStatusBody) : FeederStatusState
    data class Failed(val message: String) : FeederStatusState
}

@Composable
fun ScheduleListScreen(
    repositoryOverride: ScheduleRepository? = null,
    onOpenSettings: () -> Unit = {},
    onCreateSchedule: () -> Unit = {},
    onEditSchedule: (ScheduleSummary) -> Unit = {},
    initialNotice: String? = null,
    onNoticeShown: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var state by remember { mutableStateOf<ScheduleListState>(ScheduleListState.Loading) }
    var reloadToken by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf(initialNotice) }
    var pendingDelete by remember { mutableStateOf<ScheduleSummary?>(null) }
    var feederStatus by remember { mutableStateOf<FeederStatusState>(FeederStatusState.Loading) }
    var statusToken by remember { mutableIntStateOf(0) }
    val context = LocalContext.current
    val repository = repositoryOverride ?: remember(context) {
        ScheduleRepository(context.applicationContext)
    }

    DisposableEffect(initialNotice) {
        if (initialNotice != null) {
            onNoticeShown()
        }
        onDispose { }
    }

    DisposableEffect(repository, reloadToken) {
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

    DisposableEffect(repository, reloadToken, statusToken) {
        val handler = Handler(Looper.getMainLooper())
        val thread = Thread {
            val next = try {
                FeederStatusState.Ready(repository.fetchDeviceStatus())
            } catch (error: Exception) {
                FeederStatusState.Failed(error.message ?: "Request failed")
            }
            handler.post { feederStatus = next }
        }
        thread.start()
        onDispose { }
    }

    fun changeSchedule(reload: Boolean = true, block: () -> ScheduleCommandResult) {
        if (busy) {
            return
        }
        busy = true
        notice = null
        val handler = Handler(Looper.getMainLooper())
        Thread {
            val outcome = try {
                Result.success(block())
            } catch (error: Exception) {
                Result.failure(error)
            }
            handler.post {
                busy = false
                outcome.fold(
                    onSuccess = { result ->
                        notice = scheduleCommandMessage(context, result)
                        if (reload) {
                            reloadToken += 1
                        }
                    },
                    onFailure = { error ->
                        notice = context.getString(
                            R.string.schedule_action_error,
                            error.message ?: "Request failed",
                        )
                    },
                )
            }
        }.start()
    }

    ScheduleListContent(
        state = state,
        notice = notice,
        busy = busy,
        onOpenSettings = onOpenSettings,
        onCreateSchedule = onCreateSchedule,
        onEditSchedule = onEditSchedule,
        onActivate = { scheduleId -> changeSchedule { repository.activate(scheduleId) } },
        onDeactivate = { scheduleId -> changeSchedule { repository.deactivate(scheduleId) } },
        onDelete = { schedule -> pendingDelete = schedule },
        onFeed = { compartments ->
            changeSchedule(reload = false) { repository.feed(compartments) }
        },
        onWater = { changeSchedule(reload = false) { repository.water() } },
        onStop = { changeSchedule(reload = false) { repository.stop() } },
        feederStatus = feederStatus,
        onRefreshStatus = {
            feederStatus = FeederStatusState.Loading
            statusToken += 1
        },
        modifier = modifier,
    )

    val scheduleToDelete = pendingDelete
    if (scheduleToDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) pendingDelete = null },
            title = { Text(stringResource(R.string.schedule_delete_title)) },
            text = { Text(stringResource(R.string.schedule_delete_body, scheduleToDelete.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        changeSchedule { repository.deleteSchedule(scheduleToDelete.id) }
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
fun ScheduleListContent(
    state: ScheduleListState,
    notice: String? = null,
    busy: Boolean = false,
    onOpenSettings: () -> Unit = {},
    onCreateSchedule: () -> Unit = {},
    onEditSchedule: (ScheduleSummary) -> Unit = {},
    onActivate: (String) -> Unit = {},
    onDeactivate: (String) -> Unit = {},
    onDelete: (ScheduleSummary) -> Unit = {},
    onFeed: (Int) -> Unit = {},
    onWater: () -> Unit = {},
    onStop: () -> Unit = {},
    feederStatus: FeederStatusState = FeederStatusState.Loading,
    onRefreshStatus: () -> Unit = {},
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
        TextButton(onClick = onCreateSchedule, enabled = !busy) {
            Text(stringResource(R.string.new_schedule))
        }
        FeederStatusLine(feederStatus)
        TextButton(onClick = onRefreshStatus, enabled = !busy) {
            Text(stringResource(R.string.feeder_status_refresh))
        }
        ManualControls(
            enabled = !busy,
            onFeed = onFeed,
            onWater = onWater,
            onStop = onStop,
        )
        if (notice != null) {
            Text(
                text = notice,
                modifier = Modifier.padding(top = 8.dp),
            )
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
                        items(state.schedules, key = { it.id }) { schedule ->
                            ScheduleCard(
                                schedule = schedule,
                                enabled = !busy,
                                onActivate = { onActivate(schedule.id) },
                                onDeactivate = { onDeactivate(schedule.id) },
                                onEdit = { onEditSchedule(schedule) },
                                onDelete = { onDelete(schedule) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeederStatusLine(status: FeederStatusState) {
    val context = LocalContext.current
    val text = when (status) {
        FeederStatusState.Loading -> stringResource(R.string.feeder_status_loading)
        is FeederStatusState.Failed -> stringResource(R.string.schedule_list_error, status.message)
        is FeederStatusState.Ready -> feederStatusText(context, status.body)
    }
    Text(text = text, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ManualControls(
    enabled: Boolean,
    onFeed: (Int) -> Unit,
    onWater: () -> Unit,
    onStop: () -> Unit,
) {
    var compartments by remember { mutableIntStateOf(1) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.manual_controls),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(R.string.feed_compartments))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (count in 1..3) {
                if (count == compartments) {
                    Button(
                        onClick = { compartments = count },
                        enabled = enabled,
                    ) {
                        Text(count.toString())
                    }
                } else {
                    OutlinedButton(
                        onClick = { compartments = count },
                        enabled = enabled,
                    ) {
                        Text(count.toString())
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onFeed(compartments) },
                enabled = enabled,
            ) {
                Text(stringResource(R.string.feed_action))
            }
            Button(
                onClick = onWater,
                enabled = enabled,
            ) {
                Text(stringResource(R.string.water_action))
            }
            Button(
                onClick = onStop,
                enabled = enabled,
            ) {
                Text(stringResource(R.string.stop_action))
            }
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: ScheduleSummary,
    enabled: Boolean,
    onActivate: () -> Unit,
    onDeactivate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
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
            TextButton(
                onClick = if (schedule.isActive) onDeactivate else onActivate,
                enabled = enabled,
            ) {
                Text(
                    text = stringResource(
                        if (schedule.isActive) {
                            R.string.schedule_deactivate
                        } else {
                            R.string.schedule_activate
                        }
                    )
                )
            }
            TextButton(onClick = onEdit, enabled = enabled) {
                Text(stringResource(R.string.edit))
            }
            TextButton(onClick = onDelete, enabled = enabled) {
                Text(stringResource(R.string.delete))
            }
        }
    }
}

fun scheduleCommandMessage(
    context: android.content.Context,
    result: ScheduleCommandResult,
    edited: Boolean = false,
): String {
    return when (result.deviceStatus) {
        "accepted" -> when (result.deviceDetail) {
            "stored" -> context.getString(R.string.schedule_stored)
            "cleared" -> context.getString(R.string.schedule_cleared)
            else -> context.getString(R.string.schedule_stored)
        }
        "timeout" -> context.getString(R.string.schedule_timeout)
        "rejected" -> context.getString(R.string.schedule_rejected)
        "logged" -> context.getString(R.string.device_logged)
        "publish_failed" -> context.getString(R.string.schedule_publish_failed)
        "not_sent" -> context.getString(
            if (edited) R.string.schedule_edit_inactive else R.string.schedule_deleted
        )
        else -> result.deviceStatus
    }
}

private fun feederStatusText(context: Context, body: DeviceStatusBody): String {
    val count = body.storedCount
    val time = body.localTime
    return when (body.deviceStatus) {
        "ok" -> when {
            count != null && !time.isNullOrBlank() ->
                context.getString(R.string.feeder_status_line, time, count)
            count != null ->
                context.getString(R.string.feeder_status_no_clock, count)
            else ->
                context.getString(R.string.feeder_status_unknown, body.deviceStatus)
        }
        "timeout" -> context.getString(R.string.feeder_status_timeout)
        "rejected" -> context.getString(R.string.feeder_status_rejected)
        "publish_failed" -> context.getString(R.string.schedule_publish_failed)
        else -> context.getString(R.string.feeder_status_unknown, body.deviceStatus)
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
                        id = "morning",
                        name = "Пример сутрин",
                        isActive = true,
                        feedings = listOf(FeedingLine("08:00", 2)),
                    ),
                    ScheduleSummary(
                        id = "evening",
                        name = "Пример вечер",
                        isActive = false,
                        feedings = listOf(FeedingLine("20:00", 1)),
                    ),
                )
            )
        )
    }
}
