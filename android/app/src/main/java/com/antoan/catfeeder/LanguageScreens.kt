package com.antoan.catfeeder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
