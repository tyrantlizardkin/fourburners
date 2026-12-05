package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import app.fourburners.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.fourburners.ui.theme.Foreground
import app.fourburners.ui.theme.Muted

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmptyScreen(
    onPastePlan: () -> Unit,
    onLoadSample: () -> Unit,
    onSavedMeals: () -> Unit = {},
    onGallery: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Branding
            Image(painterResource(R.drawable.brand_lockup), contentDescription = "Four Burners",
                modifier = Modifier.width(190.dp).aspectRatio(512f / 616f).then(if (onGallery != null)
                    Modifier.combinedClickable(onClick = {}, onLongClick = onGallery, onLongClickLabel = "Open motion gallery")
                        .semantics { customActions = listOf(CustomAccessibilityAction("Open motion gallery") { onGallery(); true }) }
                    else Modifier))

            // Status
            Text(
                text = "No cook in progress",
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = Muted,
                ),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            // Explanation
            Text(
                text = "This app runs a cook plan for two or three recipes at once.\nIt does not make plans.",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Muted,
                    textAlign = TextAlign.Center,
                ),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            // How-to
            Text(
                text = "1. Ask Claude for a cook plan\n" +
                        "2. On the reply, tap Share and choose Four Burners\n" +
                        "3. Check the plan here and start cooking",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Muted,
                ),
            )

            Spacer(Modifier.height(24.dp))

            // Buttons
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MotionButton(
                    onClick = onPastePlan,
                    modifier = Modifier.width(200.dp),
                ) {
                    Text("Paste plan")
                }

                MotionOutlinedButton(
                    onClick = onLoadSample,
                    modifier = Modifier.width(200.dp),
                ) {
                    Text("Load sample")
                }
                MotionOutlinedButton(onClick = onSavedMeals, modifier = Modifier.width(200.dp).heightIn(min = 44.dp)) {
                    Text("Saved meals")
                }
                if (onGallery != null) MotionTextButton(onClick = onGallery) { Text("Motion gallery") }
            }
        }
    }
}
