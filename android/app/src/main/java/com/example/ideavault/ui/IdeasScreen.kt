package com.example.ideavault.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ideavault.data.Idea
import com.example.ideavault.data.IdeaRepository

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
                            Text("No ideas here yet. Tap + to add one!")
                        }
                    } else {
                        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                            items(list.size) { i ->
                                IdeaCard(list[i]) { idea ->
                                    navController.navigate("ideas/${idea.id}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IdeaCard(idea: Idea, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
    ) {
        Text(idea.title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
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
                "${idea.notes.size} notes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            idea.body,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Updated ${formatTimestamp(idea.updatedAt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}