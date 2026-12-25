package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.example.data.local.entity.VaultItemType
import com.example.data.repository.SaveResult
import com.example.share.ShareIntentParser
import com.example.share.SharedPayload
import com.example.ui.FolioApp
import com.example.ui.theme.FolioTheme
import com.example.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val appContainer: AppContainer
        get() = (application as FolioApplication).appContainer

    private val vaultViewModel: VaultViewModel by viewModels {
        VaultViewModel.Factory(appContainer)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        if (savedInstanceState == null) {
            handleIncomingShareIntent(intent)
        }

        setContent {
            FolioTheme(darkTheme = true) {
                FolioApp(viewModel = vaultViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(incomingIntent: Intent?) {
        val action = incomingIntent?.action
        val isShareAction = action == Intent.ACTION_SEND || action == Intent.ACTION_SEND_MULTIPLE
        if (!isShareAction) return

        val payload = ShareIntentParser.parse(incomingIntent)

        // Clear intent action immediately so configuration changes never re-ingest the same share
        incomingIntent.action = null

        if (payload == null) {
            appContainer.emitToast("Unsupported or empty shared content", isError = true)
            return
        }

        lifecycleScope.launch {
            val result = when (payload) {
                is SharedPayload.Text -> {
                    appContainer.vaultRepository.ingestSharedText(
                        rawText = payload.text,
                        subject = payload.subject
                    )
                }

                is SharedPayload.Images -> {
                    appContainer.vaultRepository.ingestSharedImages(
                        uris = payload.uris,
                        captionText = payload.caption
                    )
                }
            }

            when (result) {
                is SaveResult.Success -> {
                    vaultViewModel.refreshStorageStats()
                    val feedback = when (result.primaryType) {
                        VaultItemType.IMAGE -> if (result.savedCount == 1) {
                            "Shared image saved to Unsorted"
                        } else {
                            "${result.savedCount} shared images saved to Unsorted"
                        }
                        VaultItemType.LINK -> "Shared link saved to Unsorted"
                        VaultItemType.TEXT -> "Shared note saved to Unsorted"
                    }
                    appContainer.emitToast(feedback)
                }

                is SaveResult.Error -> {
                    appContainer.emitToast(result.message, isError = true)
                }
            }
        }
    }
}
