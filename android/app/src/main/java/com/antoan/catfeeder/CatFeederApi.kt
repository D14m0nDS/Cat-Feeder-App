package com.antoan.catfeeder

import android.content.Context
import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class FeedingBody(
    val time: String,
    val compartments: Int,
)

data class ScheduleBody(
    val name: String,
    val feedings: List<FeedingBody>,
)

data class FeedingResponse(
    val time: String,
    val compartments: Int,
)

data class ScheduleResponse(
    val id: String,
    val name: String,
    @SerializedName("is_active") val isActive: Boolean,
    val feedings: List<FeedingResponse>,
    @SerializedName("device_status") val deviceStatus: String? = null,
    @SerializedName("device_detail") val deviceDetail: String? = null,
)

data class FeedCommandBody(
    val compartments: Int,
)

data class WaterCommandBody(
    @SerializedName("duration_ms") val durationMs: Int,
)

data class DeviceCommandResponse(
    val command: String,
    @SerializedName("device_status") val deviceStatus: String,
    @SerializedName("device_detail") val deviceDetail: String? = null,
)

data class DeviceStatusBody(
    @SerializedName("device_status") val deviceStatus: String,
    @SerializedName("device_detail") val deviceDetail: String? = null,
    @SerializedName("stored_count") val storedCount: Int? = null,
    @SerializedName("local_time") val localTime: String? = null,
)

data class ScheduleDeleteResponse(
    @SerializedName("was_active") val wasActive: Boolean,
    @SerializedName("device_status") val deviceStatus: String? = null,
    @SerializedName("device_detail") val deviceDetail: String? = null,
)

interface CatFeederApi {
    @GET("schedule")
    fun listSchedules(): Call<List<ScheduleResponse>>

    @POST("schedule")
    fun createSchedule(@Body body: ScheduleBody): Call<ScheduleResponse>

    @PUT("schedule/{id}")
    fun updateSchedule(
        @Path("id") id: String,
        @Body body: ScheduleBody,
    ): Call<ScheduleResponse>

    @DELETE("schedule/{id}")
    fun deleteSchedule(@Path("id") id: String): Call<ScheduleDeleteResponse>

    @POST("schedule/{id}/activate")
    fun activateSchedule(@Path("id") id: String): Call<ScheduleResponse>

    @POST("schedule/{id}/deactivate")
    fun deactivateSchedule(@Path("id") id: String): Call<ScheduleResponse>

    @POST("device/feed")
    fun feed(@Body body: FeedCommandBody): Call<DeviceCommandResponse>

    @POST("device/water")
    fun water(@Body body: WaterCommandBody): Call<DeviceCommandResponse>

    @POST("device/stop")
    fun stop(): Call<DeviceCommandResponse>

    @GET("device/status")
    fun deviceStatus(): Call<DeviceStatusBody>
}

fun createCatFeederApi(
    context: Context,
    baseUrl: String = BuildConfig.API_BASE_URL,
): CatFeederApi {
    val appContext = context.applicationContext
    val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val key = ApiCredential.read(appContext)
            val request = if (key.isEmpty()) {
                chain.request()
            } else {
                chain.request().newBuilder()
                    .header("X-API-Key", key)
                    .build()
            }
            chain.proceed(request)
        }
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    return Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(CatFeederApi::class.java)
}
