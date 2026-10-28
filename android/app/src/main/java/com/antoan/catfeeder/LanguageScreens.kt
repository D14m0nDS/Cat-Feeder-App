package com.antoan.catfeeder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var apiKeyDraft by remember { mutableStateOf("") }
    var keySaved by remember { mutableStateOf(ApiCredential.hasKey(context)) }

    Column(
        modifier = modifier
            .fillMaxSize()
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
            text = stringResource(R.string.settings_api_key),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(text = stringResource(R.string.settings_api_key_help))
        Text(
            text = stringResource(
                if (keySaved) {
                    R.string.settings_api_key_saved
                } else {
                    R.string.settings_api_key_missing
                },
            ),
        )
        OutlinedTextField(
            value = apiKeyDraft,
            onValueChange = { apiKeyDraft = it },
            label = { Text(stringResource(R.string.settings_api_key)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                val trimmed = apiKeyDraft.trim()
                if (trimmed.isNotEmpty()) {
                    ApiCredential.save(context, trimmed)
                    apiKeyDraft = ""
                    keySaved = true
                }
            },
            enabled = apiKeyDraft.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.save))
        }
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
    }
}
