package com.antoan.catfeeder

import retrofit2.Response

class ScheduleRepository(
    private val api: CatFeederApi = createCatFeederApi(),
) {
    fun fetchSchedules(): List<ScheduleSummary> {
        return api.listSchedules().execute().bodyOrThrow().map { schedule ->
            schedule.toSummary()
        }
    }

    fun createSchedule(name: String, feedings: List<FeedingLine>) {
        api.createSchedule(
            ScheduleBody(
                name = name,
                feedings = feedings.map { FeedingBody(it.time, it.compartments) },
            )
        ).execute().bodyOrThrow()
    }

    fun deleteSchedule(scheduleId: String): ScheduleCommandResult {
        val body = api.deleteSchedule(scheduleId).execute().bodyOrThrow()
        return ScheduleCommandResult(
            deviceStatus = body.deviceStatus ?: "not_sent",
            deviceDetail = body.deviceDetail,
        )
    }

    fun activate(scheduleId: String): ScheduleCommandResult {
        return api.activateSchedule(scheduleId).execute().bodyOrThrow().toCommandResult()
    }

    fun deactivate(scheduleId: String): ScheduleCommandResult {
        return api.deactivateSchedule(scheduleId).execute().bodyOrThrow().toCommandResult()
    }

    companion object {
        const val EMULATOR_API_BASE_URL = "http://10.0.2.2:8002/"
    }
}

private fun ScheduleResponse.toSummary(): ScheduleSummary {
    return ScheduleSummary(
        id = id,
        name = name,
        isActive = isActive,
        feedings = feedings.map { FeedingLine(it.time, it.compartments) },
    )
}

private fun ScheduleResponse.toCommandResult(): ScheduleCommandResult {
    return ScheduleCommandResult(
        deviceStatus = deviceStatus ?: "unknown",
        deviceDetail = deviceDetail,
    )
}

private fun <T> Response<T>.bodyOrThrow(): T {
    if (!isSuccessful) {
        throw IllegalStateException("HTTP ${code()}")
    }
    return body() ?: throw IllegalStateException("HTTP ${code()}")
}
