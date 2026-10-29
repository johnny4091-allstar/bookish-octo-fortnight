package com.example.cookbook.ui.cooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.model.Step
import com.example.cookbook.domain.util.AmountFormatter
import com.example.cookbook.ui.components.ErrorState
import com.example.cookbook.ui.components.LoadingState
import com.example.cookbook.ui.components.formatTimer
import com.example.cookbook.ui.components.rememberNotificationPermission
import kotlinx.coroutines.launch

@Composable
fun CookingScreen(onClose: () -> Unit, viewModel: CookingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    KeepScreenOn()
    val recipe = state.recipe

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe?.title ?: "Cooking mode", maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Exit cooking mode") }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            when {
                state.isLoading -> LoadingState()
                state.error != null || recipe == null -> ErrorState(state.error ?: "Recipe not found")
                else -> CookingPager(state, recipe.steps, viewModel, onClose)
            }
        }
    }
}

@Composable
private fun CookingPager(state: CookingUiState, steps: List<Step>, viewModel: CookingViewModel, onClose: () -> Unit) {
    // Page 0 is the ingredient overview; pages 1..n are the steps.
    val pageCount = steps.size + 1
    val pager = rememberPagerState(pageCount = { pageCount })
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val requestPermission = rememberNotificationPermission { granted ->
        if (!granted) {
            scope.launch { snackbar.showSnackbar("Notifications are off — timers will only show on screen") }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { (pager.currentPage + 1f) / pageCount },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            if (pager.currentPage == 0) "Ingredients" else "Step ${pager.currentPage} of ${steps.size}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (page == 0) {
                    Text(
                        "You'll need (${state.servings} servings)",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    state.ingredients.forEach {
                        Text(
                            "• " + AmountFormatter.formatIngredient(it.amount, it.unit, it.name),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                } else {
                    val index = page - 1
                    val step = steps[index]
                    Text(step.text, style = MaterialTheme.typography.headlineMedium)
                    if (step.timerSeconds != null) {
                        StepTimerCard(
                            totalSeconds = step.timerSeconds,
                            remaining = state.remainingSeconds(index),
                            onStart = {
                                requestPermission()
                                viewModel.startTimer(index)
                            },
                            onCancel = { viewModel.cancelTimer(index) },
                            onDismiss = { viewModel.dismissFinished(index) },
                        )
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                enabled = pager.currentPage > 0,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                Text("Previous", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            val last = pager.currentPage == pageCount - 1
            Button(
                onClick = {
                    if (last) onClose() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp),
            ) {
                Text(if (last) "Done" else "Next", style = MaterialTheme.typography.titleMedium)
                if (!last) Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.padding(start = 8.dp))
            }
        }
        SnackbarHost(snackbar)
    }
}

@Composable
private fun StepTimerCard(
    totalSeconds: Int,
    remaining: Long?,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val finished = remaining == 0L
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (finished) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Timer, contentDescription = null)
            Text(
                when {
                    finished -> "Time's up!"
                    remaining != null -> formatTimer(remaining)
                    else -> formatTimer(totalSeconds.toLong())
                },
                style = MaterialTheme.typography.displayMedium,
                modifier = Modifier.semantics { if (finished) liveRegion = LiveRegionMode.Assertive },
            )
            when {
                finished -> Button(onClick = onDismiss) { Text("Dismiss") }
                remaining != null -> OutlinedButton(onClick = onCancel) { Text("Cancel timer") }
                else -> Button(onClick = onStart) { Text("Start ${formatTimer(totalSeconds.toLong())} timer") }
            }
        }
    }
}

/** Keeps the display on while cooking mode is visible. */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}
