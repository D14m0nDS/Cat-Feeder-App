package com.antoan.catfeeder

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private val timePattern = Regex("^(?:[01]\\d|2[0-3]):[0-5]\\d$")

data class SlotDraft(
    val time: String,
    val compartments: Int,
)

@Composable
fun CreateScheduleScreen(
    repositoryOverride: ScheduleRepository? = null,
    existing: ScheduleSummary? = null,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var slots by remember(existing?.id) {
        mutableStateOf(
            existing?.feedings?.map { SlotDraft(it.time, it.compartments) }
                ?: listOf(SlotDraft("08:00", 1))
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val repository = repositoryOverride ?: remember(context) {
        ScheduleRepository(context.applicationContext)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack, enabled = !busy) {
            Text(stringResource(R.string.back))
        }
        Text(
            text = stringResource(
                if (existing == null) R.string.new_schedule else R.string.edit_schedule
            ),
            style = MaterialTheme.typography.headlineMedium,
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.schedule_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        slots.forEachIndexed { index, slot ->
            SlotEditor(
                slot = slot,
                canRemove = slots.size > 1 && !busy,
                onChange = { updated ->
                    slots = slots.toMutableList().also { it[index] = updated }
                },
                onRemove = {
                    slots = slots.filterIndexed { slotIndex, _ -> slotIndex != index }
                },
            )
        }
        if (slots.size < 3) {
            OutlinedButton(
                onClick = { slots = slots + SlotDraft("12:00", 1) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.add_slot))
            }
        }
        if (error != null) {
            Text(text = error ?: "")
        }
        Button(
            onClick = {
                val trimmedName = name.trim()
                val validationError = when {
                    trimmedName.isEmpty() -> context.getString(R.string.schedule_name_required)
                    slots.any { !timePattern.matches(it.time) } ->
                        context.getString(R.string.schedule_invalid_time)
                    slots.map { it.time }.distinct().size != slots.size ->
                        context.getString(R.string.schedule_duplicate_time)
                    else -> null
                }
                if (validationError != null) {
                    error = validationError
                    return@Button
                }
                busy = true
                error = null
                val handler = Handler(Looper.getMainLooper())
                val feedings = slots.map { FeedingLine(it.time, it.compartments) }
                Thread {
                    val outcome = try {
                        val edited = existing
                        if (edited == null) {
                            repository.createSchedule(trimmedName, feedings)
                            Result.success(context.getString(R.string.schedule_saved))
                        } else {
                            val result = repository.updateSchedule(edited.id, trimmedName, feedings)
                            Result.success(scheduleCommandMessage(context, result, edited = true))
                        }
                    } catch (caught: Exception) {
                        Result.failure(caught)
                    }
                    handler.post {
                        busy = false
                        outcome.fold(
                            onSuccess = onCreated,
                            onFailure = { failure ->
                                error = context.getString(
                                    R.string.schedule_action_error,
                                    failure.message ?: "Request failed",
                                )
                            },
                        )
                    }
                }.start()
            },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.save))
        }
    }
}

@Composable
private fun SlotEditor(
    slot: SlotDraft,
    canRemove: Boolean,
    onChange: (SlotDraft) -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = slot.time,
            onValueChange = { onChange(slot.copy(time = it)) },
            label = { Text(stringResource(R.string.schedule_time)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.schedule_compartments_label))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (count in 1..3) {
                if (count == slot.compartments) {
                    Button(onClick = { onChange(slot.copy(compartments = count)) }) {
                        Text(count.toString())
                    }
                } else {
                    OutlinedButton(onClick = { onChange(slot.copy(compartments = count)) }) {
                        Text(count.toString())
                    }
                }
            }
        }
        if (canRemove) {
            TextButton(onClick = onRemove) {
                Text(stringResource(R.string.remove_slot))
            }
        }
    }
}
