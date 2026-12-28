package com.example.ideavault.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * JSON models matching the SPEC.md contract exactly.
 * Field names use @SerialName only where the Kotlin property name differs
 * from the wire format (which it never does here — all spec fields are
 * snake_case, mapped explicitly for clarity).
 */

@Serializable
data class Note(
    val id: Long,
    @SerialName("idea_id") val ideaId: Long,
    val text: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class Idea(
    val id: Long,
    val title: String,
    val body: String,
    val kind: String, // "repo" | "project"
    @SerialName("repo_full_name") val repoFullName: String? = null,
    @SerialName("project_name") val projectName: String? = null,
    val status: String, // "open" | "closed"
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("closed_at") val closedAt: String? = null,
    val notes: List<Note> = emptyList(),
)

@Serializable
data class Repo(
    @SerialName("full_name") val fullName: String,
    val name: String,
    val `private`: Boolean = false,
    val description: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Serializable
data class RepoList(
    val repos: List<Repo>,
)

@Serializable
data class IdeaList(
    val ideas: List<Idea>,
)

@Serializable
data class ErrorBody(
    val error: String,
)

// --- Request bodies ---

@Serializable
data class CreateIdeaRequest(
    val title: String,
    val body: String = "",
    @SerialName("repo_full_name") val repoFullName: String? = null,
    @SerialName("project_name") val projectName: String? = null,
)

@Serializable
data class PatchIdeaRequest(
    val title: String? = null,
    val body: String? = null,
    val status: String? = null,
    @SerialName("repo_full_name") val repoFullName: String? = null,
)

@Serializable
data class AddNoteRequest(
    val text: String,
)