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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.example.ideavault.data.Idea
import com.example.ideavault.data.IdeaRepository
import kotlinx.coroutines.launch

/**
 * Detail screen: view/edit title+body (PATCH), notes list + add note (POST),
 * close/reopen (PATCH status), delete with confirmation, and for project
 * ideas a "Link to a repo" dialog that reuses the repo picker (PATCH
 * repo_full_name — the server keeps the project name as history).
 */
@Composable
fun IdeaDetailScreen(navController: NavController, ideaId: Long) {
    val context = LocalContext.current
    val client = remember(context) { IdeaRepository.client(context) }

    var idea by remember { mutableStateOf<Idea?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var noteDraft by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showRepoPicker by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(ideaId) {
        val c = client
        if (c == null) {
            error = "Backend not configured. Open Settings first."
            return@LaunchedEffect
        }
        try {
            val loaded = c.getIdea(ideaId)
            idea = loaded
            editTitle = loaded.title
            editBody = loaded.body
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Failed to load idea"
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(idea?.title ?: "Idea") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete idea")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            when {
                error != null -> ErrorBanner(error!!)
                idea == null -> LoadingIndicator()
                else -> {
                    val current = idea!!

                    SectionHeader("About")
                    when (current.kind) {
                        "repo" -> Text(
                            "Linked to repo: ${current.repoFullName}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> {
                            Text(
                                "Project: ${current.projectName ?: "unnamed"}",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            current.repoFullName?.let {
                                Text(
                                    "Now also linked to repo: $it (project name kept as history)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Text(
                        "Status: ${current.status}" +
                            (current.closedAt?.let { " (closed ${formatTimestamp(it)})" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    SectionHeader("Edit")
                    OutlinedTextField(value = editTitle, onValueChange = { editTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = editBody, onValueChange = { editBody = it }, label = { Text("Body") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val c = client ?: return@Button
                            busy = true
                            actionError = null
                            scope.launch {
                                try {
                                    val updated = c.patchIdea(ideaId, title = editTitle, body = editBody)
                                    idea = updated
                                } catch (e: Exception) {
                                    actionError = e.message ?: "Save failed"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (busy) "Saving..." else "Save changes")
                    }

                    if (actionError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ErrorBanner(actionError!!)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    SectionHeader("Notes (${current.notes.size})")
                    Spacer(modifier = Modifier.height(4.dp))
                    if (current.notes.isEmpty()) {
                        Text(
                            "No notes yet — add a follow-up thought below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        // Each note gets its own tinted card so thoughts read
                        // as distinct entries instead of a wall of text.
                        current.notes.forEach { note ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(note.text, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        formatTimestamp(note.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = noteDraft, onValueChange = { noteDraft = it }, label = { Text("Add a note") }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val c = client ?: return@Button
                            if (noteDraft.isBlank()) return@Button
                            busy = true
                            actionError = null
                            scope.launch {
                                try {
                                    val created = c.addNote(ideaId, noteDraft.trim())
                                    idea = idea?.copy(notes = (idea?.notes ?: emptyList()) + created)
                                    noteDraft = ""
                                } catch (e: Exception) {
                                    actionError = e.message ?: "Add note failed"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy && noteDraft.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Add note")
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Close / Reopen
                    Button(
                        onClick = {
                            val c = client ?: return@Button
                            val nextStatus = if (current.status == "open") "closed" else "open"
                            busy = true
                            actionError = null
                            scope.launch {
                                try {
                                    val updated = c.patchIdea(ideaId, status = nextStatus)
                                    idea = updated
                                } catch (e: Exception) {
                                    actionError = e.message ?: "Status change failed"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (current.status == "open") "Close idea" else "Reopen idea")
                    }

                    // Link to repo (project ideas only)
                    if (current.kind == "project") {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showRepoPicker = true },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Link to a repo")
                        }
                    }
                }
            }
        }
    }

    // --- Delete confirmation ---
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            confirmButton = {
                Button(onClick = {
                    val c = client ?: return@Button
                    showDeleteConfirm = false
                    scope.launch {
                        try {
                            c.deleteIdea(ideaId)
                            navController.navigateUp()
                        } catch (e: Exception) {
                            actionError = e.message ?: "Delete failed"
                        }
                    }
                }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
            text = { Text("Delete this idea and its notes? This cannot be undone.") },
            title = { Text("Delete idea?") },
        )
    }

    // --- Link-to-repo dialog (project ideas) ---
    if (showRepoPicker) {
        RepoPickerInDialog(
            client = client,
            onPick = { repo ->
                val c = client
                if (c != null) {
                    showRepoPicker = false
                    scope.launch {
                        try {
                            val updated = c.patchIdea(ideaId, repoFullName = repo.fullName)
                            idea = updated
                        } catch (e: Exception) {
                            actionError = e.message ?: "Link failed"
                        }
                    }
                }
            },
            onDismiss = { showRepoPicker = false },
        )
    }
}