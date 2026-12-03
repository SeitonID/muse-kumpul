package id.seiton.musehub.engine

import id.seiton.musehub.data.HubRepository
import id.seiton.musehub.model.DiscussionMessage
import id.seiton.musehub.model.MuseAccount

object MentionRouter {
    /**
     * Resolves which Muse accounts should answer a group prompt:
     * - `@Semua` -> all accounts with `inGroup = true`
     * - `@AccountName` -> matching accounts (case-insensitive)
     * - otherwise -> accounts explicitly selected in [selectedIds]
     */
    fun resolveTargets(
        prompt: String,
        allAccounts: List<MuseAccount>,
        selectedIds: Set<String>,
    ): List<MuseAccount> {
        val low = prompt.lowercase()
        if (Regex("@semua\\b").containsMatchIn(low)) {
            return allAccounts.filter { it.inGroup }
        }
        val mentioned = allAccounts.filter { acc ->
            acc.name.isNotBlank() && low.contains("@${acc.name.lowercase()}")
        }
        if (mentioned.isNotEmpty()) return mentioned
        return allAccounts.filter { it.id in selectedIds }
    }
}

/**
 * Orchestrates 1-3 round multi-agent discussions sequentially over the single embedded WebView,
 * swapping per-account cookies automatically between turns (zero extra browser windows).
 */
class DiscussionOrchestrator(
    private val repository: HubRepository,
    private val webViewHost: SingleWebViewHost,
) {
    suspend fun runDiscussion(
        channelId: String,
        prompt: String,
        selectedIds: Set<String>,
        rounds: Int,
        onStateUpdated: () -> Unit,
        onProgress: (String) -> Unit,
    ): Result<Unit> {
        val clean = prompt.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Pesan kosong."))

        val allAccounts = repository.loadAccounts()
        val targets = MentionRouter.resolveTargets(clean, allAccounts, selectedIds)

        repository.appendMessage(
            channelId,
            DiscussionMessage(
                id = "",
                senderId = "owner",
                senderName = "Owner",
                senderRole = "Coordinator",
                senderColorArgb = 0xFF38BDF8L,
                round = 0,
                content = clean,
            ),
        )
        onStateUpdated()

        if (targets.isEmpty()) {
            return Result.failure(IllegalStateException("Tidak ada akun Muse yang dipilih untuk grup ini."))
        }

        val totalRounds = rounds.coerceIn(1, 3)
        try {
            for (round in 1..totalRounds) {
                for (acc in targets) {
                    onProgress("Ronde $round/$totalRounds — giliran ${acc.name} (${acc.role})...")
                    val ch = repository.loadChannels().firstOrNull { it.id == channelId }
                    val recent = (ch?.messages ?: emptyList()).takeLast(10)
                    val historyText = recent.joinToString("\n") { "${it.senderName}: ${it.content}" }
                    val fullPrompt = buildString {
                        append("[Ruang Diskusi ${ch?.name ?: "#umum"} | Ronde $round/$totalRounds]\n")
                        append("Peranmu: ${acc.name} (${acc.role}).\n")
                        append("Riwayat grup:\n$historyText\n\n")
                        append("Berikan tanggapan singkat, jelas, dan langsung menjawab pesan terakhir sesuai peranmu.")
                    }

                    val res = webViewHost.sendPromptToAccount(acc.id, fullPrompt)
                    if (res.ok) {
                        repository.recordReply(acc.id)
                    }
                    repository.appendMessage(
                        channelId,
                        DiscussionMessage(
                            id = "",
                            senderId = acc.id,
                            senderName = acc.name,
                            senderRole = acc.role,
                            senderColorArgb = acc.colorArgb,
                            round = round,
                            content = if (res.ok) res.content else "[Tidak terjawab: ${res.error}]",
                            status = if (res.ok) "ok" else "error",
                        ),
                    )
                    onStateUpdated()
                }
            }
        } finally {
            onProgress("")
        }
        return Result.success(Unit)
    }
}
