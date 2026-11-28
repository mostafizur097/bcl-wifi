package com.nrsuite.pro.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalNrAccents
import com.nrsuite.pro.data.local.db.SshProfileEntity
import com.nrsuite.pro.ui.components.CyberCard
import com.nrsuite.pro.ui.components.MonoTag
import com.nrsuite.pro.ui.components.SectionHeader
import com.nrsuite.pro.ui.components.StatusPill

@Composable
fun TerminalScreen(viewModel: TerminalViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = LocalNrAccents.current
    val clipboard = LocalClipboardManager.current

    var showNewProfileDialog by remember { mutableStateOf(false) }
    var connectPromptProfile by remember { mutableStateOf<SshProfileEntity?>(null) }
    var secretInput by remember { mutableStateOf("") }
    var commandInput by remember { mutableStateOf("") }
    var historyIndex by remember { mutableIntStateOf(-1) }

    state.pendingHostPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { viewModel.respondToHostKeyPrompt(false) },
            title = { Text("Verify SSH Host Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("First connection to ${prompt.host}:${prompt.port}. Verify the server's ${prompt.keyType} fingerprint before trusting:")
                    Text(
                        text = prompt.fingerprintSha256,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.cyan
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.respondToHostKeyPrompt(true) }) {
                    Text("Trust Host Key")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.respondToHostKeyPrompt(false) }) {
                    Text("Abort")
                }
            }
        )
    }

    if (showNewProfileDialog) {
        NewSshProfileDialog(
            onDismiss = { showNewProfileDialog = false },
            onSave = { name, host, port, user, authType, pem ->
                viewModel.saveProfile(name, host, port, user, authType, pem)
                showNewProfileDialog = false
            }
        )
    }

    connectPromptProfile?.let { prof ->
        AlertDialog(
            onDismissRequest = {
                connectPromptProfile = null
                secretInput = ""
            },
            title = { Text("Connect: ${prof.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${prof.username}@${prof.host}:${prof.port} (${prof.authType})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = secretInput,
                        onValueChange = { secretInput = it },
                        label = { Text(if (prof.authType == "PASSWORD_PROMPT") "SSH Password" else "Key Passphrase (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val sec = secretInput
                    secretInput = ""
                    connectPromptProfile = null
                    viewModel.openSession(prof, sec)
                }) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = {
                    connectPromptProfile = null
                    secretInput = ""
                }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().testTag("terminal_screen")) {
        state.banner?.let { msg ->
            CyberCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), accentBorder = accents.cyan) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { viewModel.dismissBanner() }) { Text("OK") }
                }
            }
        }

        if (state.sessions.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.sessions, key = { it.sessionId }) { tab ->
                    FilterChip(
                        selected = state.activeSessionId == tab.sessionId,
                        onClick = { viewModel.selectSession(tab.sessionId) },
                        label = { Text(tab.profile.name) },
                        trailingIcon = {
                            IconButton(
                                onClick = { viewModel.closeSession(tab.sessionId) },
                                modifier = Modifier.width(24.dp).height(24.dp)
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close session")
                            }
                        }
                    )
                }
            }
        }

        val activeTab = state.sessions.find { it.sessionId == state.activeSessionId }
        if (activeTab != null) {
            Column(modifier = Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(
                        label = "${activeTab.status.name} • ${activeTab.profile.host}",
                        color = when (activeTab.status) {
                            SshConnectionState.CONNECTED -> accents.lime
                            SshConnectionState.CONNECTING -> accents.cyan
                            SshConnectionState.ERROR -> accents.danger
                            SshConnectionState.DISCONNECTED -> accents.orange
                        }
                    )
                    Row {
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(activeTab.scrollback.joinToString("\n")))
                        }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy scrollback", tint = accents.cyan)
                        }
                        IconButton(onClick = {
                            if (activeTab.commandHistory.isNotEmpty()) {
                                val nextIdx = (historyIndex + 1).coerceAtMost(activeTab.commandHistory.lastIndex)
                                historyIndex = nextIdx
                                commandInput = activeTab.commandHistory.reversed()[nextIdx]
                            }
                        }) {
                            Icon(Icons.Filled.History, contentDescription = "Previous command", tint = accents.blue)
                        }
                        IconButton(onClick = { connectPromptProfile = activeTab.profile }) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Reconnect", tint = accents.teal)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(activeTab.scrollback) { line ->
                        Text(
                            text = line,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = state.fontSizeSp.sp,
                            lineHeight = (state.fontSizeSp + 4).sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        modifier = Modifier.weight(1f).testTag("ssh_command_input"),
                        placeholder = { Text("Enter shell command...") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                viewModel.sendCommand(activeTab.sessionId, commandInput)
                                commandInput = ""
                                historyIndex = -1
                            }
                        },
                        enabled = activeTab.status == SshConnectionState.CONNECTED
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = "Send command")
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(if (activeTab != null) 0.55f else 1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SectionHeader(
                    title = "SSH Profiles & Keystore Vault",
                    subtitle = "Strict host-key verification always enforced",
                    accent = accents.magenta,
                    trailing = {
                        Button(
                            onClick = { showNewProfileDialog = true },
                            modifier = Modifier.testTag("add_ssh_profile_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Profile")
                        }
                    }
                )
            }

            if (state.profiles.isEmpty()) {
                item {
                    CyberCard {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("No SSH Profiles Saved", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Create a profile with Ed25519, RSA, or interactive password auth. Private keys are encrypted with AES-256-GCM inside AndroidKeyStore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(state.profiles, key = { it.id }) { prof ->
                    CyberCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(prof.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${prof.username}@${prof.host}:${prof.port}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accents.cyan
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    MonoTag(prof.authType, accents.magenta)
                                    if (prof.knownHostFingerprint != null) {
                                        StatusPill("Host Verified", accents.lime)
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { connectPromptProfile = prof }) {
                                    Icon(Icons.Filled.Key, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Open")
                                }
                                IconButton(onClick = { viewModel.deleteProfile(prof.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete profile", tint = accents.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewSshProfileDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var username by remember { mutableStateOf("") }
    var authType by remember { mutableStateOf("ED25519_KEYSTORE") }
    var privateKeyPem by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Verified SSH Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Profile Name") }, singleLine = true)
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / IP") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, modifier = Modifier.weight(0.4f), singleLine = true)
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, modifier = Modifier.weight(0.6f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ED25519_KEYSTORE", "RSA_KEYSTORE", "PASSWORD_PROMPT").forEach { t ->
                        FilterChip(
                            selected = authType == t,
                            onClick = { authType = t },
                            label = { Text(t.substringBefore("_")) }
                        )
                    }
                }
                if (authType != "PASSWORD_PROMPT") {
                    OutlinedTextField(
                        value = privateKeyPem,
                        onValueChange = { privateKeyPem = it },
                        label = { Text("Private Key PEM (Encrypted in Keystore)") },
                        maxLines = 4
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name,
                    host,
                    port.toIntOrNull() ?: 22,
                    username,
                    authType,
                    privateKeyPem.takeIf { authType != "PASSWORD_PROMPT" }
                )
            }) {
                Icon(Icons.Filled.VerifiedUser, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
