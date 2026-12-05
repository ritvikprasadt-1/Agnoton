package com.agnoton.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun IsolatedDisplayCheck(verify: suspend () -> String) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    Text("Private display check", style = MaterialTheme.typography.titleMedium)
    Text("Verify that Agnoton can render its own content on a separate Android display.")
    OutlinedButton(onClick = {
        scope.launch {
            checking = true
            try {
                result = verify()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                result = "Android did not permit this private display check."
            } finally {
                checking = false
            }
        }
    }, enabled = !checking) { Text(if (checking) "Checking display…" else "Test private display") }
    if (result.isNotBlank()) Text(result)
}
