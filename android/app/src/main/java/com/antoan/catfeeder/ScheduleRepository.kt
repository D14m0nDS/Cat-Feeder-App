package com.antoan.catfeeder

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ScheduleRepository(
    private val baseUrl: String = EMULATOR_API_BASE_URL,
) {
    fun fetchSchedules(): List<ScheduleSummary> {
        val connection = URL("$baseUrl/schedule").openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.requestMethod = "GET"

        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return parseSchedules(body)
        } finally {
            connection.disconnect()
        }
    }

    fun activate(scheduleId: String): ScheduleCommandResult {
        return postCommand("/schedule/$scheduleId/activate")
    }

    fun deactivate(scheduleId: String): ScheduleCommandResult {
        return postCommand("/schedule/$scheduleId/deactivate")
    }

    private fun postCommand(path: String): ScheduleCommandResult {
        val connection = URL("$baseUrl$path").openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 15000
        connection.requestMethod = "POST"
        connection.doOutput = false

        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            val json = JSONObject(body)
            val detail = json.optString("device_detail")
            return ScheduleCommandResult(
                deviceStatus = json.optString("device_status", "unknown"),
                deviceDetail = detail.ifEmpty { null },
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val EMULATOR_API_BASE_URL = "http://10.0.2.2:8002"
    }
}

fun parseSchedules(body: String): List<ScheduleSummary> {
    val array = JSONArray(body)
    return buildList {
        for (index in 0 until array.length()) {
            val item = array.getJSONObject(index)
            val feedingsJson = item.getJSONArray("feedings")
            val feedings = buildList {
                for (feedingIndex in 0 until feedingsJson.length()) {
                    val feeding = feedingsJson.getJSONObject(feedingIndex)
                    add(
                        FeedingLine(
                            time = feeding.getString("time"),
                            compartments = feeding.getInt("compartments"),
                        )
                    )
                }
            }
            add(
                ScheduleSummary(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    isActive = item.getBoolean("is_active"),
                    feedings = feedings,
                )
            )
        }
    }
}
