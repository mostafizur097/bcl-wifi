package com.nrsuite.pro.terminal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jcraft.jsch.ChannelShell
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.UserInfo
import com.nrsuite.pro.core.crypto.AndroidKeystoreManager
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.local.db.SshProfileEntity
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.Security
import java.util.Base64

enum class SshConnectionState {
    CONNECTING, CONNECTED, DISCONNECTED, ERROR
}

data class SshSessionTab(
    val sessionId: String,
    val profile: SshProfileEntity,
    val status: SshConnectionState,
    val scrollback: List<String>,
    val commandHistory: List<String>,
    val statusMessage: String = ""
)

data class PendingHostKeyPrompt(
    val profileId: Long,
    val host: String,
    val port: Int,
    val keyType: String,
    val fingerprintSha256: String,
    val isMismatchWarning: Boolean,
    val expectedFingerprint: String?
)

data class TerminalUiState(
    val profiles: List<SshProfileEntity> = emptyList(),
    val sessions: List<SshSessionTab> = emptyList(),
    val activeSessionId: String? = null,
    val fontSizeSp: Int = 13,
    val pendingHostPrompt: PendingHostKeyPrompt? = null,
    val banner: String? = null
)

class TerminalViewModel(private val container: AppContainer) : ViewModel() {

    private class ActiveSshHandle(
        val session: Session,
        val channel: ChannelShell,
        val outputStream: OutputStream,
        val readJob: Job
    )

    private val sessionsMap = linkedMapOf<String, SshSessionTab>()
    private val activeHandles = linkedMapOf<String, ActiveSshHandle>()
    private val sessionsFlow = MutableStateFlow<List<SshSessionTab>>(emptyList())
    private val activeSessionId = MutableStateFlow<String?>(null)
    private val pendingHostPrompt = MutableStateFlow<PendingHostKeyPrompt?>(null)
    private val banner = MutableStateFlow<String?>(null)

    private var pendingHostDecision: CompletableDeferred<Boolean>? = null
    private var sessionCounter = 1

    val uiState: StateFlow<TerminalUiState> = combine(
        container.sshProfileRepository.profiles,
        sessionsFlow,
        activeSessionId,
        container.settingsDataStore.settingsFlow,
        pendingHostPrompt,
        banner
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val profiles = values[0] as List<SshProfileEntity>
        @Suppress("UNCHECKED_CAST")
        val tabs = values[1] as List<SshSessionTab>
        val activeId = values[2] as String?
        val settings = values[3] as com.nrsuite.pro.data.local.prefs.AppSettings
        val prompt = values[4] as PendingHostKeyPrompt?
        val msg = values[5] as String?

        TerminalUiState(
            profiles = profiles,
            sessions = tabs,
            activeSessionId = activeId,
            fontSizeSp = settings.terminalFontSizeSp,
            pendingHostPrompt = prompt,
            banner = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TerminalUiState()
    )

    init {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    fun dismissBanner() { banner.value = null }

    fun selectSession(sessionId: String) {
        activeSessionId.value = sessionId
    }

    fun saveProfile(
        name: String,
        host: String,
        port: Int,
        username: String,
        authType: String,
        rawPrivateKeyPem: String?
    ) {
        if (name.isBlank() || host.isBlank() || username.isBlank()) {
            banner.value = "Name, host, and username are required."
            return
        }
        viewModelScope.launch {
            try {
                var encB64: String? = null
                var ivB64: String? = null
                if (!rawPrivateKeyPem.isNullOrBlank()) {
                    val keyBytes = rawPrivateKeyPem.trim().toByteArray(Charsets.UTF_8)
                    val encrypted = AndroidKeystoreManager.encrypt(keyBytes)
                    encB64 = encrypted.ciphertextBase64
                    ivB64 = encrypted.ivBase64
                    keyBytes.fill(0)
                }
                container.sshProfileRepository.save(
                    SshProfileEntity(
                        name = name.trim(),
                        host = host.trim(),
                        port = port.coerceIn(1, 65535),
                        username = username.trim(),
                        authType = authType,
                        encryptedPrivateKeyBase64 = encB64,
                        ivBase64 = ivB64
                    )
                )
                container.loggingRepository.log(
                    LogCategory.SSH,
                    LogLevel.INFO,
                    "Saved SSH profile '${name.trim()}' (${username.trim()}@${host.trim()}:$port, auth=$authType)"
                )
                banner.value = "Saved SSH profile '${name.trim()}' with Keystore protection."
            } catch (e: Exception) {
                banner.value = "Failed to save profile: ${e.message}"
            }
        }
    }

    fun deleteProfile(id: Long) {
        viewModelScope.launch { container.sshProfileRepository.deleteById(id) }
    }

    fun respondToHostKeyPrompt(accept: Boolean) {
        pendingHostPrompt.value = null
        pendingHostDecision?.complete(accept)
        pendingHostDecision = null
    }

    fun openSession(profile: SshProfileEntity, passwordOrPassphrase: String?) {
        val sid = "ssh-${sessionCounter++}"
        val tab = SshSessionTab(
            sessionId = sid,
            profile = profile,
            status = SshConnectionState.CONNECTING,
            scrollback = listOf(
                "NRSuite PRO Verified SSH Client (StrictHostKeyChecking=YES)",
                "Connecting to ${profile.username}@${profile.host}:${profile.port}..."
            ),
            commandHistory = emptyList(),
            statusMessage = "Handshake in progress..."
        )
        sessionsMap[sid] = tab
        sessionsFlow.value = sessionsMap.values.toList()
        activeSessionId.value = sid
        connectHandle(sid, profile, passwordOrPassphrase)
    }

    fun reconnectSession(sessionId: String, passwordOrPassphrase: String?) {
        val tab = sessionsMap[sessionId] ?: return
        closeHandle(sessionId)
        viewModelScope.launch {
            updateTab(sessionId) {
                it.copy(
                    status = SshConnectionState.CONNECTING,
                    scrollback = it.scrollback + "--- Reconnecting to ${tab.profile.host}:${tab.profile.port} ---",
                    statusMessage = "Reconnecting..."
                )
            }
            connectHandle(sessionId, tab.profile, passwordOrPassphrase)
        }
    }

    private fun connectHandle(sessionId: String, profile: SshProfileEntity, secret: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            var decryptedKey: ByteArray? = null
            try {
                val jsch = JSch()
                if (!profile.encryptedPrivateKeyBase64.isNullOrBlank() && !profile.ivBase64.isNullOrBlank()) {
                    decryptedKey = AndroidKeystoreManager.decrypt(
                        profile.encryptedPrivateKeyBase64,
                        profile.ivBase64
                    )
                    jsch.addIdentity(
                        profile.name,
                        decryptedKey,
                        null,
                        secret?.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
                    )
                }

                // Enforce strict host-key verification — NEVER disable StrictHostKeyChecking!
                jsch.hostKeyRepository = object : HostKeyRepository {
                    override fun check(host: String, key: ByteArray): Int {
                        val sha256 = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(
                            MessageDigest.getInstance("SHA-256").digest(key)
                        )
                        val stored = profile.knownHostFingerprint
                        return when {
                            stored == null -> HostKeyRepository.NOT_INCLUDED
                            stored == sha256 -> HostKeyRepository.OK
                            else -> HostKeyRepository.CHANGED
                        }
                    }

                    override fun add(hostkey: HostKey, ui: UserInfo?) {}
                    override fun remove(host: String?, type: String?) {}
                    override fun remove(host: String?, type: String?, key: ByteArray?) {}
                    override fun getKnownHostsRepositoryID(): String = "nrsuite-room-known-hosts"
                    override fun getHostKey(): Array<HostKey> = emptyArray()
                    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
                }

                val session = jsch.getSession(profile.username, profile.host, profile.port)
                session.setConfig("StrictHostKeyChecking", "yes")
                session.setServerAliveInterval(15_000)
                if (decryptedKey == null && !secret.isNullOrEmpty()) {
                    session.setPassword(secret)
                }

                session.userInfo = object : UserInfo {
                    override fun getPassphrase(): String? = secret
                    override fun getPassword(): String? = secret
                    override fun promptPassword(message: String?): Boolean = !secret.isNullOrEmpty()
                    override fun promptPassphrase(message: String?): Boolean = !secret.isNullOrEmpty()
                    override fun promptYesNo(message: String?): Boolean = false
                    override fun showMessage(message: String?) {}
                }

                // Pre-check host key manually on connect failure/first-seen by inspecting HostKey after handshake attempt
                // Because StrictHostKeyChecking=yes rejects NOT_INCLUDED cleanly, we verify unknown/changed explicitly:
                try {
                    session.connect(12_000)
                } catch (ex: Exception) {
                    val hk = session.hostKey
                    if (hk != null) {
                        val sha256 = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(
                            MessageDigest.getInstance("SHA-256").digest(hk.key.toByteArray(Charsets.UTF_8))
                        )
                        // Note: JSch stores base64 in hk.key, compute raw SHA-256 over decoded key bytes
                        val decodedKeyBytes = try {
                            Base64.getDecoder().decode(hk.key)
                        } catch (_: Exception) {
                            hk.key.toByteArray()
                        }
                        val realFp = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(
                            MessageDigest.getInstance("SHA-256").digest(decodedKeyBytes)
                        )
                        val isMismatch = profile.knownHostFingerprint != null && profile.knownHostFingerprint != realFp
                        if (isMismatch) {
                            throw SecurityException(
                                "HOST KEY CHANGED for ${profile.host}! Expected ${profile.knownHostFingerprint}, got $realFp. Connection aborted."
                            )
                        }
                        if (profile.knownHostFingerprint == null) {
                            val deferred = CompletableDeferred<Boolean>()
                            pendingHostDecision = deferred
                            pendingHostPrompt.value = PendingHostKeyPrompt(
                                profileId = profile.id,
                                host = profile.host,
                                port = profile.port,
                                keyType = hk.type ?: "ssh-key",
                                fingerprintSha256 = realFp,
                                isMismatchWarning = false,
                                expectedFingerprint = null
                            )
                            val trusted = runBlocking { deferred.await() }
                            if (!trusted) {
                                throw SecurityException("User rejected unverified SSH host key ($realFp).")
                            }
                            container.sshProfileRepository.updateKnownHost(profile.id, realFp, hk.type ?: "ssh-key")
                            // Retry once with verified host key
                            val verifiedSession = jsch.getSession(profile.username, profile.host, profile.port)
                            verifiedSession.setConfig("StrictHostKeyChecking", "yes")
                            verifiedSession.hostKeyRepository = object : HostKeyRepository {
                                override fun check(host: String, key: ByteArray): Int {
                                    val checkFp = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(
                                        MessageDigest.getInstance("SHA-256").digest(key)
                                    )
                                    return if (checkFp == realFp) HostKeyRepository.OK else HostKeyRepository.CHANGED
                                }
                                override fun add(hostkey: HostKey, ui: UserInfo?) {}
                                override fun remove(host: String?, type: String?) {}
                                override fun remove(host: String?, type: String?, key: ByteArray?) {}
                                override fun getKnownHostsRepositoryID(): String = "nrsuite-room-known-hosts"
                                override fun getHostKey(): Array<HostKey> = emptyArray()
                                override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
                            }
                            if (decryptedKey == null && !secret.isNullOrEmpty()) verifiedSession.setPassword(secret)
                            verifiedSession.connect(12_000)
                            attachShell(sessionId, profile, verifiedSession)
                            return@launch
                        }
                    }
                    throw ex
                }

                attachShell(sessionId, profile, session)
            } catch (e: Exception) {
                container.loggingRepository.log(
                    LogCategory.SSH,
                    LogLevel.ERROR,
                    "SSH error (${profile.host}:${profile.port}): ${e.message}"
                )
                updateTab(sessionId) {
                    it.copy(
                        status = SshConnectionState.ERROR,
                        scrollback = it.scrollback + "ERROR: ${e.message}",
                        statusMessage = e.message ?: "Connection failed"
                    )
                }
            } finally {
                decryptedKey?.fill(0)
            }
        }
    }

    private suspend fun attachShell(sessionId: String, profile: SshProfileEntity, session: Session) {
        val channel = session.openChannel("shell") as ChannelShell
        channel.setPtyType("vt100")
        val input: InputStream = channel.inputStream
        val output: OutputStream = channel.outputStream
        channel.connect(8_000)

        container.sshProfileRepository.markConnected(profile.id)
        container.loggingRepository.log(LogCategory.SSH, LogLevel.INFO, "SSH session established: ${profile.username}@${profile.host}:${profile.port}")
        container.loggingRepository.recordSession("SSH", "${profile.username}@${profile.host}:${profile.port}", "CONNECTED")

        updateTab(sessionId) {
            it.copy(
                status = SshConnectionState.CONNECTED,
                scrollback = it.scrollback + "Connected. Strict host key verified.",
                statusMessage = "Connected"
            )
        }

        val readJob = viewModelScope.launch(Dispatchers.IO) {
            val buf = ByteArray(2048)
            try {
                while (isActive && channel.isConnected) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) {
                        val chunk = stripAnsi(String(buf, 0, n, Charsets.UTF_8))
                        val newLines = chunk.split('\n').map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
                        if (newLines.isNotEmpty()) {
                            updateTab(sessionId) { tab ->
                                tab.copy(scrollback = (tab.scrollback + newLines).takeLast(500))
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                updateTab(sessionId) {
                    it.copy(status = SshConnectionState.DISCONNECTED, statusMessage = "Session closed")
                }
            }
        }

        activeHandles[sessionId] = ActiveSshHandle(session, channel, output, readJob)
    }

    fun sendCommand(sessionId: String, command: String) {
        val handle = activeHandles[sessionId] ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                handle.outputStream.write((command + "\n").toByteArray(Charsets.UTF_8))
                handle.outputStream.flush()
                updateTab(sessionId) { tab ->
                    tab.copy(commandHistory = (tab.commandHistory + command).takeLast(50))
                }
            } catch (e: Exception) {
                updateTab(sessionId) {
                    it.copy(status = SshConnectionState.ERROR, scrollback = it.scrollback + "Write error: ${e.message}")
                }
            }
        }
    }

    fun closeSession(sessionId: String) {
        closeHandle(sessionId)
        sessionsMap.remove(sessionId)
        val remaining = sessionsMap.values.toList()
        sessionsFlow.value = remaining
        if (activeSessionId.value == sessionId) {
            activeSessionId.value = remaining.firstOrNull()?.sessionId
        }
    }

    private fun closeHandle(sessionId: String) {
        activeHandles.remove(sessionId)?.let { h ->
            h.readJob.cancel()
            try { h.channel.disconnect() } catch (_: Exception) {}
            try { h.session.disconnect() } catch (_: Exception) {}
        }
    }

    private suspend fun updateTab(sessionId: String, transform: (SshSessionTab) -> SshSessionTab) {
        withContext(Dispatchers.Main.immediate) {
            val cur = sessionsMap[sessionId] ?: return@withContext
            sessionsMap[sessionId] = transform(cur)
            sessionsFlow.value = sessionsMap.values.toList()
        }
    }

    private fun stripAnsi(input: String): String {
        return input.replace(Regex("\u001B\\[[;\\d]*[A-Za-z]"), "")
    }

    override fun onCleared() {
        super.onCleared()
        activeHandles.keys.toList().forEach { closeHandle(it) }
    }
}
