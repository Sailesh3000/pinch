package com.expensetracker.ui.rewards

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expensetracker.ads.RewardFeature
import com.expensetracker.ui.theme.PinchTeal

/**
 * Returns an "open" action for [feature]: every open asks the user to watch
 * one rewarded ad first, then runs [onOpen].
 */
@Composable
fun rememberRewardGate(
    feature: RewardFeature,
    onOpen: () -> Unit,
    viewModel: RewardsViewModel = hiltViewModel(),
): () -> Unit {
    val context = LocalContext.current
    val loading by viewModel.loadingFeature.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.preload() }

    if (showDialog) {
        val isLoading = loading == feature
        AlertDialog(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { if (!isLoading) showDialog = false },
            title = { Text(feature.title) },
            text = {
                Text("${feature.pitch}\n\nWatch one short ad to open it.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val activity = context.findActivity() ?: return@Button
                        viewModel.watchAdToOpen(activity, feature) {
                            showDialog = false
                            onOpen()
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = PinchTeal, contentColor = Color.White),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier18,
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier18)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (isLoading) "Loading ad..." else "Watch ad")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }, enabled = !isLoading) { Text("Not now") }
            },
        )
    }

    return {
        showDialog = true
    }
}

private val Modifier18 = Modifier.size(18.dp)

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
