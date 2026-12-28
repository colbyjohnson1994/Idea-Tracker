@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.ideavault.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ideavault.data.SettingsStore

/**
 * Settings: backend URL, backend token, GitHub PAT — saved to SharedPreferences.
 */
@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }

    var backendUrl by remember { mutableStateOf(settings.backendUrl) }
    var backendToken by remember { mutableStateOf(settings.backendToken) }
    var githubToken by remember { mutableStateOf(settings.githubToken) }
    var saved by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            SectionHeader("Server")
            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text("Backend URL") },
                placeholder = { Text("https://ideas.example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = backendToken,
                onValueChange = { backendToken = it },
                label = { Text("Backend token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            SectionHeader("GitHub access")
            OutlinedTextField(
                value = githubToken,
                onValueChange = { githubToken = it },
                label = { Text("GitHub token (PAT)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "The GitHub token needs read access to repositories " +
                    "(fine-grained: Contents/Read, or classic: 'repo' scope). " +
                    "It is sent per-request to your server and never stored there.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    settings.backendUrl = backendUrl
                    settings.backendToken = backendToken
                    settings.githubToken = githubToken
                    saved = true
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Save")
            }

            if (saved) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Saved. Changes take effect the next time a screen loads data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}