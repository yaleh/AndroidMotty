package com.example.androidmotty.feature.projects

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

interface ProjectDataSource {
    suspend fun fetchProjects(baseUrl: String): List<ProjectSummary>
}

data class ProjectSummary(
    val id: String,
    val name: String,
    val chip: String,
    val family: String? = null,
    val erase: String,
    val baudRate: Int,
    val revision: String? = null,
    val flashConfig: ProjectFlashConfigSummary? = null,
    val packageInfo: ProjectPackageSummary,
    val isFlashReady: Boolean,
    val firmware: List<ProjectFirmwareSummary>,
    val firmwareCount: Int
)

data class ProjectPackageSummary(
    val available: Boolean,
    val filename: String,
    val reason: String
)

data class ProjectFlashConfigSummary(
    val flashSize: String? = null,
    val flashMode: String? = null,
    val flashFreq: String? = null
)

data class ProjectFirmwareSummary(
    val name: String,
    val file: String,
    val downloadFile: String? = null,
    val addr: String?,
    val sizeBytes: Long? = null,
    val modifiedAt: String? = null,
    val sha256: String? = null
)

data class ProjectListUiState(
    val isLoading: Boolean = true,
    val projects: List<ProjectSummary> = emptyList(),
    val errorMessage: String? = null
)

class ProjectListPresenter(
    private val repository: ProjectDataSource
) {
    suspend fun load(baseUrl: String): ProjectListUiState {
        return runCatching {
            ProjectListUiState(
                isLoading = false,
                projects = repository.fetchProjects(baseUrl)
            )
        }.getOrElse { error ->
            println("ProjectListPresenter Failed to load projects from $baseUrl: ${error.stackTraceToString()}")
            ProjectListUiState(
                isLoading = false,
                errorMessage = error.message ?: "Failed to load projects"
            )
        }
    }
}

@Composable
fun ProjectListScreen(
    baseUrl: String,
    repository: ProjectDataSource,
    onOpenMonitor: () -> Unit,
    onEditBaseUrl: () -> Unit
) {
    val presenter = remember(repository) { ProjectListPresenter(repository) }
    val state by produceState(initialValue = ProjectListUiState(), key1 = baseUrl) {
        value = presenter.load(baseUrl)
    }

    ProjectListContent(
        baseUrl = baseUrl,
        state = state,
        onOpenMonitor = onOpenMonitor,
        onEditBaseUrl = onEditBaseUrl
    )
}

@Composable
fun ProjectListContent(
    baseUrl: String,
    state: ProjectListUiState,
    onOpenMonitor: () -> Unit,
    onEditBaseUrl: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = "Projects", style = MaterialTheme.typography.headlineSmall)
        Text(text = "Configured service: $baseUrl", style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onOpenMonitor, modifier = Modifier.fillMaxWidth()) {
            Text("Open USB monitor")
        }
        Button(onClick = onEditBaseUrl, modifier = Modifier.fillMaxWidth()) {
            Text("Edit service URL")
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = true)
        ) {
            when {
                state.isLoading -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .wrapContentSize(Alignment.Center)
                ) {
                    CircularProgressIndicator()
                }
                state.errorMessage != null -> Text(
                    text = state.errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.projects, key = { it.id }) { project ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = project.name, style = MaterialTheme.typography.titleMedium)
                                Text(text = "Chip: ${project.chip}")
                                Text(text = "Erase: ${project.erase}")
                                Text(text = "Baud: ${project.baudRate}")
                                Text(text = "Artifacts: ${project.firmwareCount}")
                            }
                        }
                    }
                }
            }
        }
    }
}
