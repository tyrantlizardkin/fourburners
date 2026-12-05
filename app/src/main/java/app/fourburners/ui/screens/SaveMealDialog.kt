package app.fourburners.ui.screens

import app.fourburners.ui.motion.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SaveMealDialog(sessionStart: Long, defaultName: String, error: String?,
    onSave: (String, String) -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable(sessionStart) { mutableStateOf(defaultName) }
    var note by rememberSaveable(sessionStart) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Keep this meal?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Save these recipes, servings and cook times to use again, or discard this cook.")
                OutlinedTextField(value = name, onValueChange = { name = it },
                    label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it },
                    label = { Text("Note (optional)") }, placeholder = { Text("What worked? What would you change?") },
                    minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { MotionTextButton(onClick = { onSave(name, note) }, modifier = Modifier.heightIn(min = 44.dp)) { Text("Save meal") } },
        dismissButton = { MotionTextButton(onClick = onDiscard, modifier = Modifier.heightIn(min = 44.dp)) { Text("Discard") } },
    )
}
