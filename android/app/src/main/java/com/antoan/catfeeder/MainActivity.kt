package com.antoan.catfeeder

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.antoan.catfeeder.ui.theme.CatFeederTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val start = if (AppLanguage.isChosen(this)) {
                AppScreen.Schedules
            } else {
                AppScreen.ChooseLanguage
            }
            var screen by remember { mutableStateOf(start) }
            var listNotice by remember { mutableStateOf<String?>(null) }
            var scheduleToEdit by remember { mutableStateOf<ScheduleSummary?>(null) }
            val apiBaseUrl = ApiServer.current(this)
            val repository = remember(apiBaseUrl) {
                ScheduleRepository(createCatFeederApi(apiBaseUrl))
            }

            CatFeederTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    when (screen) {
                        AppScreen.ChooseLanguage -> ChooseLanguageScreen(
                            modifier = Modifier.padding(innerPadding),
                            onChosen = { languageCode ->
                                AppLanguage.save(this, languageCode)
                                recreate()
                            },
                        )

                        AppScreen.Schedules -> ScheduleListScreen(
                            repository = repository,
                            modifier = Modifier.padding(innerPadding),
                            onOpenSettings = { screen = AppScreen.Settings },
                            onCreateSchedule = { screen = AppScreen.CreateSchedule },
                            onEditSchedule = { schedule ->
                                scheduleToEdit = schedule
                                screen = AppScreen.EditSchedule
                            },
                            initialNotice = listNotice,
                            onNoticeShown = { listNotice = null },
                        )

                        AppScreen.EditSchedule -> CreateScheduleScreen(
                            repository = repository,
                            modifier = Modifier.padding(innerPadding),
                            existing = scheduleToEdit,
                            onBack = { screen = AppScreen.Schedules },
                            onCreated = { message ->
                                listNotice = message
                                screen = AppScreen.Schedules
                            },
                        )

                        AppScreen.CreateSchedule -> CreateScheduleScreen(
                            repository = repository,
                            modifier = Modifier.padding(innerPadding),
                            onBack = { screen = AppScreen.Schedules },
                            onCreated = { message ->
                                listNotice = message
                                screen = AppScreen.Schedules
                            },
                        )

                        AppScreen.Settings -> LanguageSettingsScreen(
                            modifier = Modifier.padding(innerPadding),
                            selectedCode = AppLanguage.currentCode(this),
                            currentBaseUrl = apiBaseUrl,
                            onBack = { screen = AppScreen.Schedules },
                            onSelected = { languageCode ->
                                if (languageCode != AppLanguage.currentCode(this)) {
                                    AppLanguage.save(this, languageCode)
                                    recreate()
                                }
                            },
                            onAddressSaved = { baseUrl ->
                                if (baseUrl != ApiServer.current(this)) {
                                    ApiServer.save(this, baseUrl)
                                    recreate()
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private enum class AppScreen {
    ChooseLanguage,
    Schedules,
    CreateSchedule,
    EditSchedule,
    Settings,
}
