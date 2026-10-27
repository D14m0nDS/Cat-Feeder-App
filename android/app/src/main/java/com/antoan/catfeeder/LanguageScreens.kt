package com.antoan.catfeeder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
fun ChooseLanguageScreen(
    onChosen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Choose a language",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = "Изберете език",
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = "English is the default.",
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Button(
            onClick = { onChosen(AppLanguage.ENGLISH) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("English")
        }
        OutlinedButton(
            onClick = { onChosen(AppLanguage.BULGARIAN) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Български")
        }
    }
}

@Composable
fun LanguageSettingsScreen(
    selectedCode: String,
    onSelected: (String) -> Unit,
    currentBaseUrl: String,
    onAddressSaved: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var address by remember(currentBaseUrl) { mutableStateOf(currentBaseUrl) }
    var addressError by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) {
            Text(stringResource(R.string.back))
        }
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = stringResource(R.string.settings_language),
            style = MaterialTheme.typography.titleMedium,
        )
        if (selectedCode == AppLanguage.ENGLISH) {
            Button(
                onClick = { onSelected(AppLanguage.ENGLISH) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("English")
            }
            OutlinedButton(
                onClick = { onSelected(AppLanguage.BULGARIAN) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Български")
            }
        } else {
            OutlinedButton(
                onClick = { onSelected(AppLanguage.ENGLISH) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("English")
            }
            Button(
                onClick = { onSelected(AppLanguage.BULGARIAN) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Български")
            }
        }
        Text(
            text = stringResource(R.string.settings_server),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(stringResource(R.string.settings_server_help))
        if (currentBaseUrl == ApiServer.EMULATOR) {
            Button(
                onClick = { onAddressSaved(ApiServer.EMULATOR) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_emulator))
            }
            OutlinedButton(
                onClick = { onAddressSaved(ApiServer.LAPTOP) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_laptop))
            }
        } else if (currentBaseUrl == ApiServer.LAPTOP) {
            OutlinedButton(
                onClick = { onAddressSaved(ApiServer.EMULATOR) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_emulator))
            }
            Button(
                onClick = { onAddressSaved(ApiServer.LAPTOP) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_laptop))
            }
        } else {
            OutlinedButton(
                onClick = { onAddressSaved(ApiServer.EMULATOR) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_emulator))
            }
            OutlinedButton(
                onClick = { onAddressSaved(ApiServer.LAPTOP) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.settings_server_laptop))
            }
        }
        OutlinedTextField(
            value = address,
            onValueChange = {
                address = it
                addressError = false
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.settings_server)) },
            singleLine = true,
            isError = addressError,
            supportingText = if (addressError) {
                { Text(stringResource(R.string.settings_server_invalid)) }
            } else {
                null
            },
        )
        Button(
            onClick = {
                val normalized = ApiServer.normalize(address)
                if (normalized == null) {
                    addressError = true
                } else {
                    address = normalized
                    onAddressSaved(normalized)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.settings_server_save))
        }
    }
}
