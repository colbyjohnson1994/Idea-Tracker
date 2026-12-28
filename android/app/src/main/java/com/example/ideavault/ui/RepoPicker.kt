package com.example.ideavault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ideavault.data.ApiClient
import com.example.ideavault.data.Repo
import androidx.compose.runtime.LaunchedEffect

/**
 * Shared repo picker: fetches GET /api/repos, filters by search text,
 * and lets the user pick one. Used by NewIdeaScreen ("Attach to repo"
 * tab) and by IdeaDetailScreen's "Link to a repo" dialog.
 *
 * `onSelected` is called with the chosen repo. When the client is null
 * (backend not configured) or the fetch fails, a friendly message is
 * shown instead of a spinner.
 */
@Composable
fun RepoPicker(
    client: ApiClient?,
    onSelected: (Repo) -> Unit,
    selectedFullName: String? = null,
    modifier: Modifier = Modifier,
) {
    var repos by remember { mutableStateOf<List<Repo>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(client) {
        if (client != null) {
            try {
                repos = client.fetchRepos().repos
            } catch (e: Exception) {
                error = e.message ?: "Failed to load repos"
            }
        }
    }

    Column(modifier = modifier) {
        when {
            client == null -> Text("Set up your backend and GitHub token in Settings first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            repos == null && error == null -> LoadingIndicator()
            error != null -> ErrorBanner(error!!)
            repos != null -> {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search repos") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val filtered = repos!!.filter { it.fullName.contains(query, ignoreCase = true) }
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(filtered.size) { i ->
                        val repo = filtered[i]
                        val isSelected = repo.fullName == selectedFullName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.secondaryContainer
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .clickable { onSelected(repo) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(repo.fullName, style = MaterialTheme.typography.titleSmall)
                                repo.description?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            // Clear visual feedback that this row is the selection.
                            // (A bold checkmark glyph; Icons.Filled.Check lives in the
                            // heavyweight material-icons-extended package.)
                            if (isSelected) {
                                Text(
                                    "✓",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = MaterialTheme.colorScheme.primary
                                    ),
                                )
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Text("No repos match \"$query\".")
                }
            }
        }
    }
}

/**
 * Same picker, but selection closes over a dialog-friendly callback.
 * Kept as a thin wrapper for readability at call sites.
 */
@Composable
fun RepoPickerInDialog(
    client: ApiClient?,
    onPick: (Repo) -> Unit,
    onDismiss: () -> Unit,
) {
    // The dialog content just embeds RepoPicker; selection is handled by the
    // caller (which owns show/hide state). This wrapper exists so Detail and
    // NewIdea screens share the dialog chrome.
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { },
        title = { Text("Pick a repository") },
        text = {
            RepoPicker(client = client, onSelected = { repo ->
                onPick(repo)
            })
        },
    )
}