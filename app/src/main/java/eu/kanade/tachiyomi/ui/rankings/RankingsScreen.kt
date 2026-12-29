package eu.kanade.tachiyomi.ui.rankings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.zacsweers.metrox.viewmodel.metroViewModel

@Composable
fun RankingsScreen() {
    val viewModel = metroViewModel<RankingsViewModel>()
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🏆 Rankings") },
                actions = {
                    TextButton(onClick = viewModel::refresh) {
                        Text("Refresh")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            TabRow(selectedTabIndex = if (state.isGlobal) 1 else 0) {
                Tab(
                    selected = !state.isGlobal,
                    onClick = viewModel::showLocal,
                    text = { Text("Local") },
                )
                Tab(
                    selected = state.isGlobal,
                    onClick = viewModel::showGlobal,
                    text = { Text("Global") },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { viewModel.setSort(RankingsViewModel.SortBy.CHAPTERS) },
                    enabled = state.sortBy != RankingsViewModel.SortBy.CHAPTERS,
                ) {
                    Text("Most chapters")
                }
                Button(
                    onClick = { viewModel.setSort(RankingsViewModel.SortBy.HOURS) },
                    enabled = state.sortBy != RankingsViewModel.SortBy.HOURS,
                ) {
                    Text("Most reading hours")
                }
            }

            if (state.isLoading) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Text("Loading rankings…", modifier = Modifier.padding(12.dp))
                }
            } else if (state.error != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(state.error.orEmpty())
                    if (state.isGlobal && !state.globalConfigured) {
                        Text("Configure SUPABASE_URL and SUPABASE_ANON_KEY in local.properties, then apply both SQL migrations.")
                    }
                    Button(onClick = viewModel::refresh) {
                        Text("Try again")
                    }
                }
            } else if (state.items.isEmpty()) {
                Text(
                    if (state.isGlobal) {
                        "No global statistics have been submitted yet."
                    } else {
                        "Your library has no reading statistics yet."
                    },
                    modifier = Modifier.padding(20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.items) { index, item ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("#${index + 1}")
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title)
                                    Text(
                                        if (state.sortBy == RankingsViewModel.SortBy.CHAPTERS) {
                                            "${item.chapters} chapters read"
                                        } else {
                                            String.format("%.2f hours read", item.hours)
                                        },
                                    )
                                    if (state.isGlobal) {
                                        Text("${item.readers} readers")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
