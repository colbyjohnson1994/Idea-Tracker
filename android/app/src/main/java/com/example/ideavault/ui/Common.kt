package com.example.ideavault.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private val ShortDate = DateTimeFormatter.ofPattern("MMM d, yyyy")

/** Format an RFC3339 timestamp from the server into a short local-friendly label. */
fun formatTimestamp(raw: String): String {
    return try {
        OffsetDateTime.parse(raw).format(ShortDate)
    } catch (_: Exception) {
        raw // not parseable — show the raw string rather than crash
    }
}

@Composable
fun LoadingIndicator(modifier: Modifier = Modifier) {
    CircularProgressIndicator(modifier = modifier)
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Text(
        text = message,
        modifier = modifier,
        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
    )
}