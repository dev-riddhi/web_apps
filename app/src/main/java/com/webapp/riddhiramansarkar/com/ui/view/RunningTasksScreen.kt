package com.webapp.riddhiramansarkar.com.ui.view

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.webapp.riddhiramansarkar.com.model.SiteIconMemoryCache
import com.webapp.riddhiramansarkar.com.ui.components.CloseCrossIcon
import com.webapp.riddhiramansarkar.com.ui.components.PageTopBar
import com.webapp.riddhiramansarkar.com.ui.components.RunningTaskCard
import com.webapp.riddhiramansarkar.com.viewmodel.common.BiometricAuthViewModel
import com.webapp.riddhiramansarkar.com.viewmodel.tasks.RunningTasksViewModel

@Composable
fun RunningTasksScreen(
    viewModel: RunningTasksViewModel,
    biometricAuthViewModel: BiometricAuthViewModel,
    onOpenTask: (siteId: String) -> Unit,
    onBackToHome: () -> Unit
) {
    BackHandler(onBack = onBackToHome)
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val uiState by viewModel.uiState.collectAsState()
    val tasks = uiState.tasks

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "Running Tasks")

            if (tasks.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No running websites in background",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Open websites from your home grid to run tasks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                val pagerState = rememberPagerState(pageCount = { tasks.size })

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = 32.dp),
                        pageSpacing = 16.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val task = tasks.getOrNull(page)
                        if (task != null) {
                            val iconBitmap = remember(task.siteId, task.iconBytes) {
                                SiteIconMemoryCache.getOrDecode(task.siteId, task.iconBytes)
                            }
                            RunningTaskCard(
                                siteId = task.siteId,
                                siteName = task.siteName,
                                iconBitmap = iconBitmap,
                                onOpen = {
                                    val requiresAuth = (task.lockSite || task.hideSite) &&
                                        !biometricAuthViewModel.isTaskUnlocked(task.siteId)
                                    if (requiresAuth) {
                                        biometricAuthViewModel.authenticate(
                                            activity = activity,
                                            title = "Unlock ${task.siteName}",
                                            subtitle = "Re-authenticate to open locked task",
                                            onSuccess = {
                                                biometricAuthViewModel.markTaskUnlocked(task.siteId)
                                                onOpenTask(task.siteId)
                                            },
                                            onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    } else {
                                        onOpenTask(task.siteId)
                                    }
                                },
                                onClose = { viewModel.closeTask(task.siteId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 16.dp)
                            )
                        }
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    Button(
                        onClick = viewModel::closeAllTasks,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CloseCrossIcon(
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            size = 18.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Close All Tabs",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
