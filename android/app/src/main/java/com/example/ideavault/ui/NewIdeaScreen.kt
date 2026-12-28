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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ideavault.data.IdeaRepository
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch

/**
 * New idea screen with two tabs:
 *  0 — "Attach to repo": pick a repo from GET /api/repos, add title + body.
 *  1 — "New project": title + body + project name (no repo yet).
 *
 * If the GitHub token is missing or the repo fetch fails, the repo tab shows
 * a friendly message; the project tab always works (as long as the backend
 * is configured).
 */
@Composable
fun NewIdeaScreen(navController: NavController) {
    val context = LocalContext.current
    val client = remember(context) { IdeaRepository.client(context) }
    val hasGithubToken = remember { !IdeaRepository.githubTokenMissing(context) }
    var tab by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var projectName by remember { mutableStateOf("") }
    var selectedRepo by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New idea") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Attach to repo") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("New project") })
            }
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))

            when (tab) {
                0 -> {
                    // Attach-to-repo tab.
                    if (!hasGithubToken) {
                        Text(
                            "No GitHub token set. Add one in Settings to browse repos — " +
                                "or switch to the \"New project\" tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (client == null) {
                        Text(
                            "Backend not configured. Open Settings first.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        RepoPicker(
                            client = client,
                            selectedFullName = selectedRepo,
                            onSelected = { repo -> selectedRepo = repo.fullName },
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            if (selectedRepo != null) "Selected repo: $selectedRepo"
                            else "Tap a repo in the list above to select it.",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
                1 -> {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it },
                        label = { Text("Project name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "This idea won't be linked to a repo yet. You can link it later from its detail screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (errorMsg != null) {
                ErrorBanner(errorMsg!!)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Button(
                onClick = {
                    val c = client ?: run {
                        errorMsg = "Configure your backend in Settings first."
                        return@Button
                    }
                    if (title.isBlank()) {
                        errorMsg = "A title is required."
                        return@Button
                    }
                    if (tab == 1 && projectName.isBlank()) {
                        errorMsg = "Project ideas need a project name."
                        return@Button
                    }
                    busy = true
                    errorMsg = null
                    scope.launch {
                        try {
                            when (tab) {
                                0 -> {
                                    val repo = selectedRepo
                                    if (repo == null) {
                                        errorMsg = "Pick a repo from the list first."
                                        busy = false
                                        return@launch
                                    }
                                    c.createIdea(title, body, repoFullName = repo, projectName = null)
                                }
                                1 -> {
                                    c.createIdea(title, body, repoFullName = null, projectName = projectName.trim())
                                }
                            }
                            navController.navigateUp()
                        } catch (e: Exception) {
                            errorMsg = e.message ?: "Something went wrong"
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && title.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (busy) "Creating…" else "Create idea")
            }
        }
    }
}