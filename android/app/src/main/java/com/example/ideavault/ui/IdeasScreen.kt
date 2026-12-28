@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.ideavault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ideavault.data.Idea
import com.example.ideavault.data.IdeaRepository
import com.example.ideavault.data.UpdateChecker
import kotlinx.coroutines.launch

/**
 * Main list screen. Two tabs: Open / Closed.
 * Each card shows title, a kind chip, body snippet, updated date, notes count.
 */
@Composable
fun IdeasScreen(navController: NavController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val client = remember(context) { IdeaRepository.client(context) }
    var tab by remember { mutableIntStateOf(0) } // 0 = Open, 1 = Closed
    var ideas by remember { mutableStateOf<List<Idea>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Update check: runs once when the screen first appears. Failures are
    // silent — a broken update check must never block the idea list.
    val checker = remember { UpdateChecker() }
    var updateInfo by remember { mutableStateOf<UpdateChecker.UpdateInfo?>(null) }
    var updateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(checker) {
        updateInfo = checker.checkForUpdate()
    }

    // Refetch whenever the tab changes.
    LaunchedEffect(tab, client) {
        if (client == null) {
            ideas = null
            error = "Open Settings to configure your backend URL and token."
            return@LaunchedEffect
        }
        try {
            val status = if (tab == 0) "open" else "closed"
            ideas = client.listIdeas(status).ideas
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Failed to load ideas"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("IdeaVault") },
                actions = {
                    IconButton(onClick = { navController.navigate("settings") }) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { navController.navigate("new") }) {
                Icon(Icons.Filled.Add, contentDescription = "New idea")
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Open") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Closed") })
            }

            when {
                error != null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    ErrorBanner(error!!)
                }
                ideas == null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator()
                }
                else -> {
                    val list = ideas!!
                    if (list.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            EmptyState(
                                icon = Icons.Filled.Add,
                                title = "No ideas here yet",
                                subtitle = "Tap + to capture your first thought",
                            )
                        }
                    } else {
                        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                            items(list.size) { i ->
                                IdeaCard(list[i]) { idea ->
                                    navController.navigate("ideas/${idea.id}")
                                }
                                if (i < list.size - 1) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Update prompt (shown over the list when a newer release exists).
    if (updateInfo != null) {
        AlertDialog(
            onDismissRequest = { updateInfo = null },
            title = { Text("Update available") },
            text = {
                Text(
                    if (updateError != null) {
                        "Update failed: $updateError"
                    } else {
                        "IdeaVault ${updateInfo!!.version} is available. Update now?"
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val info = updateInfo ?: return@Button
                        scope.launch {
                            try {
                                updateError = null
                                val apk = checker.downloadApk(context, info.apkDownloadUrl)
                                checker.installApk(context, apk)
                                updateInfo = null // installer takes over
                            } catch (e: Exception) {
                                updateError = e.message ?: "Download failed"
                            }
                        }
                    },
                ) {
                    Text(if (updateError != null) "Retry" else "Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { updateInfo = null }) { Text("Later") }
            },
        )
    }
}

@Composable
private fun IdeaCard(idea: Idea, onClick: (Idea) -> Unit) {
    // A real Material card: elevated surface, rounded corners, clear padding —
    // the previous version was a bare clickable row with no container.
    Card(onClick = { onClick(idea) }, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(idea.title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (idea.kind) {
                    "repo" -> AssistChip(
                        onClick = {},
                        label = { Text(idea.repoFullName ?: "repo", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                    else -> {
                        AssistChip(
                            onClick = {},
                            label = { Text(idea.projectName ?: "project", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                        Text(
                            "not a repo yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    if (idea.notes.size == 1) "1 note" else "${idea.notes.size} notes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                idea.body,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Updated ${formatTimestamp(idea.updatedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}