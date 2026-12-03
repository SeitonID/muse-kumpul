package id.seiton.musehub.data

import id.seiton.musehub.model.CookieItem
import id.seiton.musehub.model.DiscussionChannel
import id.seiton.musehub.model.DiscussionMessage
import id.seiton.musehub.model.GatewaySettings
import id.seiton.musehub.model.HubDefaults
import id.seiton.musehub.model.MuseAccount
import id.seiton.musehub.model.ParsedCookieImport
import id.seiton.musehub.model.TokenInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object CookieJsonParser {
    /**
     * Parses both:
     * 1) seiton_suite sessions/<email>.json: {"email": "...", "tipe_akun": "1B", "cookies": [...]}
     * 2) Raw Playwright/EditThisCookie JSON array: [{"name": "...", "value": "...", "domain": "..."}]
     */
    fun parse(rawJson: String): ParsedCookieImport {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return ParsedCookieImport()

        var email = ""
        var tier = ""
        val arr: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val obj = JSONObject(trimmed)
            email = obj.optString("email", "").trim()
            tier = obj.optString("tipe_akun", obj.optString("tier", "")).trim()
            obj.optJSONArray("cookies") ?: JSONArray()
        }

        val list = mutableListOf<CookieItem>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val name = c.optString("name", "").trim()
            if (name.isEmpty()) continue
            val value = c.optString("value", "")
            val domain = c.optString("domain", ".muse.ai").ifBlank { ".muse.ai" }
            val path = c.optString("path", "/").ifBlank { "/" }
            val secure = if (c.has("secure")) c.optBoolean("secure", true) else true
            val httpOnly = c.optBoolean("httpOnly", false)
            val exp = if (c.has("expires") && !c.isNull("expires")) {
                val v = c.optDouble("expires", -1.0)
                if (v > 0) v else null
            } else null
            list.add(CookieItem(name, value, domain, path, secure, httpOnly, exp))
        }
        return ParsedCookieImport(email = email, tier = tier, cookies = list)
    }

    fun toJsonArray(cookies: List<CookieItem>): JSONArray {
        val arr = JSONArray()
        for (c in cookies) {
            arr.put(
                JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("domain", c.domain)
                    put("path", c.path)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                    if (c.expires != null) put("expires", c.expires)
                }
            )
        }
        return arr
    }
}

class HubRepository(private val baseDir: File) {
    private val lock = Any()
    private val accountsFile = File(baseDir, "accounts.json")
    private val channelsFile = File(baseDir, "channels.json")
    private val settingsFile = File(baseDir, "settings.json")
    private val cookiesDir = File(baseDir, "cookies")

    init {
        baseDir.mkdirs()
        cookiesDir.mkdirs()
    }

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())

    private fun todayDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun writeAtomic(file: File, content: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    // ---------------- Accounts ----------------

    fun loadAccounts(): List<MuseAccount> = synchronized(lock) {
        if (!accountsFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(accountsFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val tokObj = o.optJSONObject("token")
                    val token = tokObj?.let {
                        TokenInfo(
                            tier = it.optString("tier", "Free (0B)"),
                            plan = it.optString("plan", ""),
                            remainingPct = if (it.has("remainingPct") && !it.isNull("remainingPct")) it.optInt("remainingPct") else null,
                            usedPct = if (it.has("usedPct") && !it.isNull("usedPct")) it.optInt("usedPct") else null,
                            resetText = it.optString("resetText", ""),
                            additionalText = it.optString("additionalText", ""),
                            unlimited = it.optBoolean("unlimited", false),
                            updatedAt = it.optString("updatedAt", ""),
                        )
                    }
                    add(
                        MuseAccount(
                            id = o.optString("id"),
                            name = o.optString("name", "Muse"),
                            role = o.optString("role", "General Assistant"),
                            email = o.optString("email", ""),
                            tier = o.optString("tier", "Free (0B)"),
                            colorArgb = o.optLong("colorArgb", HubDefaults.AVATAR_COLORS.first()),
                            inGroup = o.optBoolean("inGroup", true),
                            muted = o.optBoolean("muted", false),
                            loggedIn = o.optBoolean("loggedIn", false),
                            cookieCount = o.optInt("cookieCount", 0),
                            repliesToday = o.optInt("repliesToday", 0),
                            repliesDate = o.optString("repliesDate", todayDate()),
                            token = token,
                            createdAt = o.optString("createdAt", ""),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAccountsLocked(list: List<MuseAccount>) {
        val arr = JSONArray()
        for (a in list) {
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("role", a.role)
                    put("email", a.email)
                    put("tier", a.tier)
                    put("colorArgb", a.colorArgb)
                    put("inGroup", a.inGroup)
                    put("muted", a.muted)
                    put("loggedIn", a.loggedIn)
                    put("cookieCount", a.cookieCount)
                    put("repliesToday", a.repliesToday)
                    put("repliesDate", a.repliesDate)
                    put("createdAt", a.createdAt)
                    if (a.token != null) {
                        put(
                            "token",
                            JSONObject().apply {
                                put("tier", a.token.tier)
                                put("plan", a.token.plan)
                                if (a.token.remainingPct != null) put("remainingPct", a.token.remainingPct)
                                if (a.token.usedPct != null) put("usedPct", a.token.usedPct)
                                put("resetText", a.token.resetText)
                                put("additionalText", a.token.additionalText)
                                put("unlimited", a.token.unlimited)
                                put("updatedAt", a.token.updatedAt)
                            }
                        )
                    }
                }
            )
        }
        writeAtomic(accountsFile, arr.toString(2))
    }

    fun addAccount(name: String, role: String = "General Assistant", email: String = ""): MuseAccount = synchronized(lock) {
        val current = loadAccounts().toMutableList()
        val id = "acc-" + UUID.randomUUID().toString().replace("-", "").take(8)
        val color = HubDefaults.AVATAR_COLORS[current.size % HubDefaults.AVATAR_COLORS.size]
        val acc = MuseAccount(
            id = id,
            name = name.trim().ifEmpty { "Muse ${current.size + 1}" },
            role = role.trim().ifEmpty { "General Assistant" },
            email = email.trim(),
            tier = "Free (0B)",
            colorArgb = color,
            repliesDate = todayDate(),
            createdAt = nowIso(),
        )
        current.add(acc)
        saveAccountsLocked(current)
        acc
    }

    fun updateAccount(id: String, transform: (MuseAccount) -> MuseAccount): MuseAccount? = synchronized(lock) {
        val current = loadAccounts().toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val updated = transform(current[idx])
        current[idx] = updated
        saveAccountsLocked(current)
        updated
    }

    fun deleteAccount(id: String): Boolean = synchronized(lock) {
        val current = loadAccounts().filterNot { it.id == id }
        saveAccountsLocked(current)
        File(cookiesDir, "$id.json").delete()
        true
    }

    fun recordReply(id: String): MuseAccount? = updateAccount(id) { acc ->
        val today = todayDate()
        val cnt = if (acc.repliesDate == today) acc.repliesToday + 1 else 1
        acc.copy(repliesDate = today, repliesToday = cnt)
    }

    fun updateAccountToken(id: String, token: TokenInfo): MuseAccount? = updateAccount(id) { acc ->
        acc.copy(token = token.copy(updatedAt = token.updatedAt.ifBlank { nowIso() }))
    }

    /**
     * Bulk imports multiple session JSON files (e.g. from seiton_suite sessions folder).
     * Matches existing account by email if present; otherwise creates a new account slot automatically.
     * Returns Pair(createdCount, updatedCount).
     */
    fun bulkImportCookieJsons(items: List<Pair<String, String>>): Pair<Int, Int> = synchronized(lock) {
        var created = 0
        var updated = 0
        for ((fallbackName, rawJson) in items) {
            val parsed = try {
                CookieJsonParser.parse(rawJson)
            } catch (_: Exception) {
                continue
            }
            if (parsed.cookies.isEmpty()) continue
            val existing = if (parsed.email.isNotBlank()) {
                loadAccounts().firstOrNull { it.email.equals(parsed.email, ignoreCase = true) }
            } else null

            val targetAcc = if (existing != null) {
                updated++
                existing
            } else {
                val cleanName = parsed.email.substringBefore("@").ifBlank {
                    fallbackName.substringBeforeLast(".").ifBlank { "Muse" }
                }.take(24)
                created++
                addAccount(name = cleanName, role = "General Assistant", email = parsed.email)
            }
            importCookieJson(targetAcc.id, rawJson)
        }
        Pair(created, updated)
    }

    // ---------------- Per-Account Cookie Vault ----------------

    fun saveAccountCookies(accountId: String, cookies: List<CookieItem>) = synchronized(lock) {
        val f = File(cookiesDir, "$accountId.json")
        writeAtomic(f, CookieJsonParser.toJsonArray(cookies).toString())
        updateAccount(accountId) { it.copy(cookieCount = cookies.size) }
    }

    fun loadAccountCookies(accountId: String): List<CookieItem> = synchronized(lock) {
        val f = File(cookiesDir, "$accountId.json")
        if (!f.exists()) return emptyList()
        return try {
            CookieJsonParser.parse(f.readText(Charsets.UTF_8)).cookies
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun importCookieJson(accountId: String, rawJson: String): Result<ParsedCookieImport> = synchronized(lock) {
        return try {
            val parsed = CookieJsonParser.parse(rawJson)
            if (parsed.cookies.isEmpty()) {
                return Result.failure(IllegalArgumentException("JSON tidak berisi daftar cookie."))
            }
            saveAccountCookies(accountId, parsed.cookies)
            updateAccount(accountId) { acc ->
                acc.copy(
                    email = parsed.email.ifBlank { acc.email },
                    tier = parsed.tier.ifBlank { acc.tier },
                    cookieCount = parsed.cookies.size,
                )
            }
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ---------------- Channels & Messages ----------------

    fun loadChannels(): List<DiscussionChannel> = synchronized(lock) {
        if (!channelsFile.exists()) {
            val init = listOf(DiscussionChannel("umum", "#umum", "Ruang diskusi bersama seluruh akun Muse"))
            saveChannelsLocked(init)
            return init
        }
        return try {
            val arr = JSONArray(channelsFile.readText(Charsets.UTF_8))
            val out = mutableListOf<DiscussionChannel>()
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val msgsArr = c.optJSONArray("messages") ?: JSONArray()
                val msgs = mutableListOf<DiscussionMessage>()
                for (j in 0 until msgsArr.length()) {
                    val m = msgsArr.optJSONObject(j) ?: continue
                    msgs.add(
                        DiscussionMessage(
                            id = m.optString("id"),
                            senderId = m.optString("senderId", "owner"),
                            senderName = m.optString("senderName", "Owner"),
                            senderRole = m.optString("senderRole", ""),
                            senderColorArgb = m.optLong("senderColorArgb", 0xFF38BDF8L),
                            round = m.optInt("round", 0),
                            content = m.optString("content", ""),
                            status = m.optString("status", "ok"),
                            createdAt = m.optString("createdAt", ""),
                        )
                    )
                }
                out.add(
                    DiscussionChannel(
                        id = c.optString("id", "umum"),
                        name = c.optString("name", "#umum"),
                        description = c.optString("description", ""),
                        messages = msgs,
                    )
                )
            }
            out.ifEmpty { listOf(DiscussionChannel("umum", "#umum", "Ruang diskusi bersama seluruh akun Muse")) }
        } catch (_: Exception) {
            listOf(DiscussionChannel("umum", "#umum", "Ruang diskusi bersama seluruh akun Muse"))
        }
    }

    private fun saveChannelsLocked(channels: List<DiscussionChannel>) {
        val arr = JSONArray()
        for (ch in channels) {
            val msgsArr = JSONArray()
            for (m in ch.messages.takeLast(300)) {
                msgsArr.put(
                    JSONObject().apply {
                        put("id", m.id)
                        put("senderId", m.senderId)
                        put("senderName", m.senderName)
                        put("senderRole", m.senderRole)
                        put("senderColorArgb", m.senderColorArgb)
                        put("round", m.round)
                        put("content", m.content)
                        put("status", m.status)
                        put("createdAt", m.createdAt)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("name", ch.name)
                    put("description", ch.description)
                    put("messages", msgsArr)
                }
            )
        }
        writeAtomic(channelsFile, arr.toString(2))
    }

    fun createChannel(name: String, desc: String = ""): DiscussionChannel? = synchronized(lock) {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val list = loadChannels().toMutableList()
        val ch = DiscussionChannel(
            id = "ch-" + UUID.randomUUID().toString().replace("-", "").take(6),
            name = if (clean.startsWith("#")) clean else "#$clean",
            description = desc.trim(),
        )
        list.add(ch)
        saveChannelsLocked(list)
        ch
    }

    fun appendMessage(channelId: String, msg: DiscussionMessage): DiscussionMessage = synchronized(lock) {
        val list = loadChannels().toMutableList()
        val idx = list.indexOfFirst { it.id == channelId }.let { if (it < 0) 0 else it }
        val entry = msg.copy(
            id = msg.id.ifBlank { "m-" + UUID.randomUUID().toString().replace("-", "").take(8) },
            createdAt = msg.createdAt.ifBlank { nowIso() },
        )
        val ch = list[idx]
        list[idx] = ch.copy(messages = (ch.messages + entry).takeLast(300))
        saveChannelsLocked(list)
        entry
    }

    fun clearChannel(channelId: String) = synchronized(lock) {
        val list = loadChannels().map { if (it.id == channelId) it.copy(messages = emptyList()) else it }
        saveChannelsLocked(list)
    }

    fun deleteChannel(channelId: String): Boolean = synchronized(lock) {
        if (channelId == "umum") return false
        val list = loadChannels().filterNot { it.id == channelId }
        saveChannelsLocked(list.ifEmpty { listOf(DiscussionChannel("umum", "#umum", "Ruang diskusi bersama seluruh akun Muse")) })
        true
    }

    // ---------------- Gateway Settings ----------------

    fun loadSettings(): GatewaySettings = synchronized(lock) {
        if (!settingsFile.exists()) return GatewaySettings()
        return try {
            val o = JSONObject(settingsFile.readText(Charsets.UTF_8))
            GatewaySettings(
                gatewayUrl = o.optString("gatewayUrl", "http://127.0.0.1:8765"),
                gatewayUserKey = o.optString("gatewayUserKey", ""),
                gatewayWorkerKey = o.optString("gatewayWorkerKey", ""),
                gatewaySyncEnabled = o.optBoolean("gatewaySyncEnabled", false),
                useGatewayForDiscussion = o.optBoolean("useGatewayForDiscussion", false),
            )
        } catch (_: Exception) {
            GatewaySettings()
        }
    }

    fun saveSettings(s: GatewaySettings) = synchronized(lock) {
        val o = JSONObject().apply {
            put("gatewayUrl", s.gatewayUrl.trim())
            put("gatewayUserKey", s.gatewayUserKey.trim())
            put("gatewayWorkerKey", s.gatewayWorkerKey.trim())
            put("gatewaySyncEnabled", s.gatewaySyncEnabled)
            put("useGatewayForDiscussion", s.useGatewayForDiscussion)
        }
        writeAtomic(settingsFile, o.toString(2))
    }
}
