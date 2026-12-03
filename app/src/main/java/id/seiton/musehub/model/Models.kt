package id.seiton.musehub.model

data class RolePreset(
    val id: String,
    val label: String,
    val desc: String,
)

object HubDefaults {
    val AVATAR_COLORS = listOf(
        0xFF38BDF8L,
        0xFF34D399L,
        0xFFFBBF24L,
        0xFFF472B6L,
        0xFFA78BFAL,
        0xFFFB923CL,
        0xFF2DD4BFL,
        0xFF818CF8L,
    )

    val ROLE_PRESETS = listOf(
        RolePreset("general", "General Assistant", "Asisten serbaguna untuk koordinasi & riset"),
        RolePreset("admin", "Admin & Ops", "Cek status tugas, jadwal, dan laporan tim"),
        RolePreset("editor", "Content Editor", "Naskah, skrip, caption, dan QC konten"),
        RolePreset("research", "Researcher", "Riset tren, ide, dan validasi data"),
        RolePreset("coder", "Tech / Automation", "Otomasi, skrip, debugging, dan integrasi"),
    )
}

data class CookieItem(
    val name: String,
    val value: String,
    val domain: String = ".muse.ai",
    val path: String = "/",
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val expires: Double? = null,
)

data class TokenInfo(
    val tier: String = "Free (0B)",
    val plan: String = "",
    val remainingPct: Int? = null,
    val usedPct: Int? = null,
    val resetText: String = "",
    val additionalText: String = "",
    val unlimited: Boolean = false,
    val updatedAt: String = "",
)

data class MuseAccount(
    val id: String,
    val name: String,
    val role: String = "General Assistant",
    val email: String = "",
    val tier: String = "Free (0B)",
    val colorArgb: Long = 0xFF38BDF8L,
    val inGroup: Boolean = true,
    val muted: Boolean = false,
    val loggedIn: Boolean = false,
    val cookieCount: Int = 0,
    val repliesToday: Int = 0,
    val repliesDate: String = "",
    val token: TokenInfo? = null,
    val createdAt: String = "",
)

data class DiscussionMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderRole: String,
    val senderColorArgb: Long,
    val round: Int,
    val content: String,
    val status: String = "ok",
    val createdAt: String = "",
)

data class DiscussionChannel(
    val id: String,
    val name: String,
    val description: String = "",
    val messages: List<DiscussionMessage> = emptyList(),
)

data class GatewaySettings(
    val gatewayUrl: String = "http://127.0.0.1:8765",
    val gatewayUserKey: String = "",
    val gatewayWorkerKey: String = "",
    val gatewaySyncEnabled: Boolean = false,
    val useGatewayForDiscussion: Boolean = false,
)

data class ParsedCookieImport(
    val email: String = "",
    val tier: String = "",
    val cookies: List<CookieItem> = emptyList(),
)
