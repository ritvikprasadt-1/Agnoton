package com.agnoton.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.agnoton.app.BuildConfig

@Composable
internal fun PowerUpdates() {
    if (BuildConfig.FLAVOR != "power") return
    val context = LocalContext.current
    var status by remember { mutableStateOf("") }
    OutlinedButton(onClick = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, RELEASES.toUri()))
        } catch (_: ActivityNotFoundException) {
            status = "Open Agnoton’s GitHub Releases page in a browser."
        }
    }) { Text("Power release channel") }
    if (status.isNotBlank()) Text(status)
}

private const val RELEASES = "https://github.com/ritvikprasadt-1/Agnoton/releases"
