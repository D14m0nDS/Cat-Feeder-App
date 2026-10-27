package com.antoan.catfeeder

import org.json.JSONObject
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
        api.createSchedule(scheduleBody(name, feedings)).execute().bodyOrThrow()
    }

    fun updateSchedule(
        scheduleId: String,
        name: String,
        feedings: List<FeedingLine>,
    ): ScheduleCommandResult {
        return api.updateSchedule(scheduleId, scheduleBody(name, feedings))
            .execute()
            .bodyOrThrow()
            .toCommandResult()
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

    fun feed(compartments: Int): ScheduleCommandResult {
        return api.feed(FeedCommandBody(compartments)).execute().bodyOrThrow().toCommandResult()
    }

    fun water(): ScheduleCommandResult {
        return api.water(WaterCommandBody(WATER_DURATION_MS)).execute().bodyOrThrow().toCommandResult()
    }

    fun stop(): ScheduleCommandResult {
        return api.stop().execute().bodyOrThrow().toCommandResult()
    }

    fun fetchDeviceStatus(): DeviceStatusBody {
        return api.deviceStatus().execute().bodyOrThrow()
    }

    companion object {
        const val EMULATOR_API_BASE_URL = "http://10.0.2.2:8002/"
        const val WATER_DURATION_MS = 3000
    }
}

private fun scheduleBody(name: String, feedings: List<FeedingLine>): ScheduleBody {
    return ScheduleBody(
        name = name,
        feedings = feedings.map { FeedingBody(it.time, it.compartments) },
    )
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

private fun DeviceCommandResponse.toCommandResult(): ScheduleCommandResult {
    return ScheduleCommandResult(
        deviceStatus = deviceStatus,
        deviceDetail = deviceDetail,
    )
}

private fun <T> Response<T>.bodyOrThrow(): T {
    if (!isSuccessful) {
        val raw = errorBody()?.string().orEmpty()
        val detail = try {
            JSONObject(raw).opt("detail")?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        val message = if (detail.isNotBlank() && !detail.startsWith("[")) {
            detail
        } else {
            "HTTP ${code()}"
        }
        throw IllegalStateException(message)
    }
    return body() ?: throw IllegalStateException("HTTP ${code()}")
}
