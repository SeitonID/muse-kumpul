package id.seiton.musehub.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.seiton.musehub.BuildConfig
import id.seiton.musehub.model.GatewaySettings
import id.seiton.musehub.model.HubDefaults
import id.seiton.musehub.model.MuseAccount

private val DarkBg = Color(0xFF0B101B)
private val DarkCard = Color(0xFF121A2B)
private val AccentCyan = Color(0xFF22D3EE)
private val OkGreen = Color(0xFF34D399)
private val ErrRed = Color(0xFFF87171)

private val MuseColorScheme = darkColorScheme(
    primary = AccentCyan,
    background = DarkBg,
    surface = DarkCard,
    onPrimary = Color(0xFF04131A),
    onBackground = Color(0xFFE6EDF7),
    onSurface = Color(0xFFE6EDF7),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MuseHubApp(vm: MuseHubViewModel) {
    val state by vm.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = MuseColorScheme) {
        Scaffold(
            containerColor = DarkBg,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Muse Hub v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = AccentCyan)
                            Text("Single-WebView Engine • Auto-Update Ready", fontSize = 11.sp, color = Color(0xFF8FA3BF))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkCard),
                )
            },
            bottomBar = {
                NavigationBar(containerColor = DarkCard) {
                    NavigationBarItem(
                        selected = state.selectedTab == 0,
                        onClick = { vm.selectTab(0) },
                        icon = { Icon(Icons.Default.People, contentDescription = "Akun") },
                        label = { Text("Akun") },
                    )
                    NavigationBarItem(
                        selected = state.selectedTab == 1,
                        onClick = { vm.selectTab(1) },
                        icon = { Icon(Icons.Default.Forum, contentDescription = "Diskusi") },
                        label = { Text("Diskusi") },
                    )
                    NavigationBarItem(
                        selected = state.selectedTab == 2,
                        onClick = { vm.selectTab(2) },
                        icon = { Icon(Icons.Default.Language, contentDescription = "Muse") },
                        label = { Text("Muse") },
                    )
                    NavigationBarItem(
                        selected = state.selectedTab == 3,
                        onClick = { vm.selectTab(3) },
                        icon = { Icon(Icons.Default.Hub, contentDescription = "Gateway") },
                        label = { Text("Gateway") },
                    )
                }
            },
            floatingActionButton = {
                if (state.selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showAddDialog = true },
                        containerColor = AccentCyan,
                        contentColor = Color(0xFF04131A),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Akun")
                    }
                }
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (state.statusBanner.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF162742))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            state.statusBanner,
                            modifier = Modifier.weight(1f),
                            fontSize = 12.sp,
                            color = AccentCyan,
                        )
                        TextButton(onClick = { vm.clearBanner() }) {
                            Text("Tutup", fontSize = 11.sp)
                        }
                    }
                }

                when (state.selectedTab) {
                    0 -> AccountsScreen(state, vm)
                    1 -> DiscussionScreen(state, vm)
                    2 -> SingleWebViewScreen(state, vm)
                    3 -> GatewayScreen(state, vm)
                }
            }
        }

        if (showAddDialog) {
            AddAccountDialog(
                onDismiss = { showAddDialog = false },
                onCreate = { name, role, email ->
                    vm.addAccount(name, role, email)
                    showAddDialog = false
                },
            )
        }

        val upd = state.updateInfo
        if (upd != null && upd.available) {
            AlertDialog(
                onDismissRequest = { if (!state.updateDownloading) vm.dismissUpdateDialog() },
                title = { Text("Update Tersedia: ${upd.latestVersion}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Versi terpasang: v${upd.currentVersion} -> Terbaru: ${upd.latestVersion}",
                            fontSize = 12.sp,
                            color = AccentCyan,
                        )
                        if (upd.changelog.isNotBlank()) {
                            Text(upd.changelog.take(400), fontSize = 12.sp, color = Color(0xFFCBD5E1))
                        }
                        if (state.updateDownloading) {
                            LinearProgressIndicator(
                                progress = { state.updateProgressPct / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text("Mengunduh APK... ${state.updateProgressPct}%", fontSize = 12.sp)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { vm.downloadAndInstallUpdate() },
                        enabled = !state.updateDownloading,
                    ) {
                        Text(if (state.updateDownloading) "Mengunduh..." else "Update Sekarang")
                    }
                },
                dismissButton = {
                    if (!state.updateDownloading) {
                        TextButton(onClick = { vm.dismissUpdateDialog() }) { Text("Nanti") }
                    }
                },
            )
        }
    }
}

@Composable
private fun AccountsScreen(state: HubUiState, vm: MuseHubViewModel) {
    val context = LocalContext.current
    var pendingImportAccountId by remember { mutableStateOf<String?>(null) }
    var editingAccount by remember { mutableStateOf<MuseAccount?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val accId = pendingImportAccountId
        pendingImportAccountId = null
        if (uri != null && accId != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!text.isNullOrBlank()) vm.importCookieJson(accId, text)
            } catch (_: Exception) {}
        }
    }

    val bulkFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val loaded = uris.mapNotNull { uri ->
                try {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    val name = uri.lastPathSegment?.substringAfterLast("/") ?: "muse.json"
                    if (!text.isNullOrBlank()) Pair(name, text) else null
                } catch (_: Exception) {
                    null
                }
            }
            if (loaded.isNotEmpty()) vm.bulkImportCookieJsons(loaded)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KpiCard("Total Akun", "${state.accounts.size}", Modifier.weight(1f))
                KpiCard("Siap Cookie", "${state.accounts.count { it.cookieCount > 0 }}", Modifier.weight(1f))
                KpiCard("Balasan", "${state.accounts.sumOf { it.repliesToday }}", Modifier.weight(1f))
            }
        }

        item {
            OutlinedButton(
                onClick = { bulkFilePicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Bulk Impor Banyak JSON (sessions/*.json)")
            }
        }

        if (state.accounts.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = DarkCard)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Belum ada akun Muse.", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Tekan tombol (+) untuk menambah slot akun, atau gunakan Bulk Impor Banyak JSON untuk langsung memuat semua sesi dari seitonmuse.",
                            fontSize = 12.sp,
                            color = Color(0xFF8FA3BF),
                        )
                    }
                }
            }
        }

        items(state.accounts, key = { it.id }) { acc ->
            AccountCard(
                acc = acc,
                isActive = acc.id == state.activeWebAccountId,
                onOpen = { vm.openAccountInSingleWebView(acc.id) },
                onCheckToken = { vm.checkAccountToken(acc.id) },
                onImportCookie = {
                    pendingImportAccountId = acc.id
                    filePicker.launch(arrayOf("application/json", "text/plain", "*/*"))
                },
                onEdit = { editingAccount = acc },
                onDelete = { vm.deleteAccount(acc.id) },
            )
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    val editTarget = editingAccount
    if (editTarget != null) {
        EditAccountDialog(
            account = editTarget,
            onDismiss = { editingAccount = null },
            onSave = { name, role, email ->
                vm.editAccount(editTarget.id, name, role, email)
                editingAccount = null
            },
        )
    }
}

@Composable
private fun KpiCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = DarkCard)) {
        Column(Modifier.padding(12.dp)) {
            Text(label, fontSize = 11.sp, color = Color(0xFF8FA3BF))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AccentCyan)
        }
    }
}

@Composable
private fun AccountCard(
    acc: MuseAccount,
    isActive: Boolean,
    onOpen: () -> Unit,
    onCheckToken: () -> Unit,
    onImportCookie: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = DarkCard)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(acc.colorArgb)),
                )
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(acc.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "${acc.role} • ${acc.tier} • ${acc.cookieCount} cookie",
                        fontSize = 12.sp,
                        color = Color(0xFF8FA3BF),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isActive) {
                    Text("AKTIF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = OkGreen)
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }
            if (acc.email.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(acc.email, fontSize = 12.sp, color = Color(0xFFCBD5E1))
            }

            // Token Quota Bar (v1.1.0)
            val tok = acc.token
            if (tok != null && (tok.unlimited || tok.remainingPct != null)) {
                val rem = if (tok.unlimited) 100 else (tok.remainingPct ?: 0).coerceIn(0, 100)
                val barColor = when {
                    rem >= 50 -> OkGreen
                    rem >= 20 -> Color(0xFFFBBF24)
                    else -> ErrRed
                }
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = if (tok.unlimited) "${tok.plan.ifBlank { "Plan" }} • Unlimited" else "${tok.plan.ifBlank { "Kuota" }} • Sisa $rem%",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = barColor,
                    )
                    if (tok.resetText.isNotBlank()) {
                        Text(tok.resetText, fontSize = 11.sp, color = Color(0xFF8FA3BF))
                    }
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { rem / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = barColor,
                    trackColor = Color(0xFF1E293B),
                )
                if (tok.additionalText.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(tok.additionalText, fontSize = 11.sp, color = Color(0xFF94A3B8), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = Color(0xFF04131A)),
                ) {
                    Text(if (isActive) "Buka" else "Aktifkan", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onCheckToken) {
                    Icon(Icons.Default.DataUsage, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Token", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onImportCookie) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("JSON", fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus", tint = ErrRed, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun DiscussionScreen(state: HubUiState, vm: MuseHubViewModel) {
    val activeChannel = state.channels.firstOrNull { it.id == state.activeChannelId } ?: state.channels.firstOrNull()
    var promptText by remember { mutableStateOf("") }
    var rounds by remember { mutableIntStateOf(1) }
    var showNewChannelDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
    ) {
        // Channel + Rounds bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.channels.forEach { ch ->
                FilterChip(
                    selected = ch.id == state.activeChannelId,
                    onClick = { vm.selectChannel(ch.id) },
                    label = { Text(ch.name) },
                )
            }
            FilterChip(
                selected = false,
                onClick = { showNewChannelDialog = true },
                label = { Text("+ Channel") },
            )
            FilterChip(
                selected = false,
                onClick = { rounds = (rounds % 3) + 1 },
                label = { Text("$rounds Ronde") },
            )
            TextButton(onClick = { vm.clearActiveChannel() }) {
                Text("Bersihkan", color = ErrRed, fontSize = 12.sp)
            }
            if (state.activeChannelId != "umum") {
                TextButton(onClick = { vm.deleteActiveChannel() }) {
                    Text("Hapus Ch", color = ErrRed, fontSize = 12.sp)
                }
            }
        }

        // Participant & @Semua chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = false,
                onClick = {
                    if (!promptText.contains("@Semua", ignoreCase = true)) {
                        promptText = "@Semua " + promptText.trimStart()
                    }
                },
                label = { Text("@Semua", fontSize = 12.sp, color = AccentCyan) },
            )
            state.accounts.forEach { acc ->
                FilterChip(
                    selected = acc.id in state.selectedParticipantIds,
                    onClick = { vm.toggleParticipant(acc.id) },
                    label = { Text("@${acc.name}", fontSize = 12.sp) },
                )
            }
        }

        if (state.discussionProgress.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    state.discussionProgress,
                    fontSize = 12.sp,
                    color = AccentCyan,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.cancelDiscussion() }) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop", tint = ErrRed, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", color = ErrRed, fontSize = 12.sp)
                }
            }
        }

        // Messages list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(activeChannel?.messages ?: emptyList(), key = { it.id }) { msg ->
                val isOwner = msg.senderId == "owner"
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isOwner) Color(0xFF173B66) else DarkCard,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            "${msg.senderName} (${msg.senderRole})" + if (msg.round > 0) " • Ronde ${msg.round}" else "",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(msg.senderColorArgb),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            msg.content,
                            fontSize = 13.sp,
                            color = if (msg.status == "error") ErrRed else Color(0xFFE6EDF7),
                        )
                    }
                }
            }
        }

        // Composer row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = promptText,
                onValueChange = { promptText = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Perintah grup (@Semua / @NamaAkun)...", fontSize = 12.sp) },
                singleLine = true,
            )
            Button(
                onClick = {
                    val toSend = promptText.trim()
                    if (toSend.isNotEmpty()) {
                        promptText = ""
                        vm.runDiscussion(toSend, rounds)
                    }
                },
                enabled = state.discussionProgress.isEmpty(),
            ) {
                Icon(Icons.Default.Send, contentDescription = "Kirim")
            }
        }
    }

    if (showNewChannelDialog) {
        var chName by remember { mutableStateOf("") }
        var chDesc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewChannelDialog = false },
            title = { Text("Buat Channel Diskusi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = chName,
                        onValueChange = { chName = it },
                        label = { Text("Nama channel (mis. proyek-a)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = chDesc,
                        onValueChange = { chDesc = it },
                        label = { Text("Deskripsi (opsional)") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (chName.isNotBlank()) {
                        vm.createChannel(chName, chDesc)
                        showNewChannelDialog = false
                    }
                }) {
                    Text("Buat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewChannelDialog = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun SingleWebViewScreen(state: HubUiState, vm: MuseHubViewModel) {
    Column(Modifier.fillMaxSize()) {
        // Quick Account Switcher + Mini Browser Controls (Back, Reload, Cek Token)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkCard)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { vm.webViewHost.goBack() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { vm.webViewHost.reload() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
            }
            val activeId = state.activeWebAccountId
            if (activeId != null) {
                IconButton(onClick = { vm.checkAccountToken(activeId) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.DataUsage, contentDescription = "Cek Token", tint = AccentCyan, modifier = Modifier.size(18.dp))
                }
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.accounts.isEmpty()) {
                    Text("Tambah akun di tab Akun terlebih dahulu.", fontSize = 12.sp, color = Color(0xFF8FA3BF))
                } else {
                    state.accounts.forEach { acc ->
                        FilterChip(
                            selected = acc.id == state.activeWebAccountId,
                            onClick = { vm.openAccountInSingleWebView(acc.id) },
                            label = { Text("${acc.name} (${acc.tier})", fontSize = 12.sp) },
                        )
                    }
                }
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = {
                vm.webViewHost.getOrCreateWebView().apply {
                    (parent as? ViewGroup)?.removeView(this)
                }
            },
        )
    }
}

@Composable
private fun GatewayScreen(state: HubUiState, vm: MuseHubViewModel) {
    var url by remember(state.settings) { mutableStateOf(state.settings.gatewayUrl) }
    var userKey by remember(state.settings) { mutableStateOf(state.settings.gatewayUserKey) }
    var workerKey by remember(state.settings) { mutableStateOf(state.settings.gatewayWorkerKey) }
    var syncEnabled by remember(state.settings) { mutableStateOf(state.settings.gatewaySyncEnabled) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Gateway Connector (muse-bridge opsional)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(
            "Aplikasi berjalan 100% independen di Android dengan 1 WebView terintegrasi. Hubungkan ke muse-bridge hanya jika ingin sinkronisasi PC/VPS.",
            fontSize = 12.sp,
            color = Color(0xFF8FA3BF),
        )
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text("URL muse-bridge") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = userKey,
            onValueChange = { userKey = it },
            label = { Text("User API Key (Bearer)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = workerKey,
            onValueChange = { workerKey = it },
            label = { Text("Worker Telemetry Key (Bearer)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Aktifkan Sync Telemetri Gateway", modifier = Modifier.weight(1f))
            Switch(checked = syncEnabled, onCheckedChange = { syncEnabled = it })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    vm.saveGatewaySettings(
                        GatewaySettings(
                            gatewayUrl = url,
                            gatewayUserKey = userKey,
                            gatewayWorkerKey = workerKey,
                            gatewaySyncEnabled = syncEnabled,
                        )
                    )
                },
            ) {
                Text("Simpan")
            }
            OutlinedButton(onClick = { vm.testGatewayHealth() }) {
                Text("Tes /health")
            }
        }
        Spacer(Modifier.height(10.dp))
        Card(colors = CardDefaults.cardColors(containerColor = DarkCard)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Auto-Update Aplikasi (GitHub Releases)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Versi saat ini: v${BuildConfig.VERSION_NAME} • Repo: ${BuildConfig.GITHUB_REPO}",
                    fontSize = 12.sp,
                    color = Color(0xFF8FA3BF),
                )
                Button(onClick = { vm.checkForUpdate(silent = false) }) {
                    Text("Cek Update Sekarang")
                }
            }
        }
    }
}

@Composable
private fun AddAccountDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, role: String, email: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(HubDefaults.ROLE_PRESETS.first().label) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Muse") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Slot (mis. Admin Ops)") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email (opsional, otomatis terisi saat impor JSON)") },
                    singleLine = true,
                )
                Text("Pilih Peran:", fontSize = 12.sp, color = Color(0xFF8FA3BF))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HubDefaults.ROLE_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedRole == preset.label,
                            onClick = { selectedRole = preset.label },
                            label = { Text(preset.label, fontSize = 11.sp) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(name, selectedRole, email) }) {
                Text("Tambah")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}

@Composable
private fun EditAccountDialog(
    account: MuseAccount,
    onDismiss: () -> Unit,
    onSave: (name: String, role: String, email: String) -> Unit,
) {
    var name by remember { mutableStateOf(account.name) }
    var email by remember { mutableStateOf(account.email) }
    var selectedRole by remember { mutableStateOf(account.role) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profil Akun") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Slot") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                )
                Text("Pilih Peran:", fontSize = 12.sp, color = Color(0xFF8FA3BF))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HubDefaults.ROLE_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = selectedRole == preset.label,
                            onClick = { selectedRole = preset.label },
                            label = { Text(preset.label, fontSize = 11.sp) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, selectedRole, email) }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}
