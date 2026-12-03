package id.seiton.musehub

import id.seiton.musehub.data.CookieJsonParser
import id.seiton.musehub.data.HubRepository
import id.seiton.musehub.engine.MentionRouter
import id.seiton.musehub.engine.SemVerComparator
import id.seiton.musehub.engine.TrackerBlocker
import id.seiton.musehub.model.DiscussionMessage
import id.seiton.musehub.model.TokenInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HubCoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun cookieParserReadsSeitonSuiteSessionFormat() {
        val raw = """
            {
              "email": "test1b@seiton.my.id",
              "tipe_akun": "1B",
              "invite_code": "ABC123",
              "cookies": [
                {"name": "sid", "value": "tok123", "domain": ".muse.ai", "path": "/", "secure": true, "httpOnly": true},
                {"name": "c_user", "value": "999", "domain": ".meta.com", "path": "/"}
              ]
            }
        """.trimIndent()
        val parsed = CookieJsonParser.parse(raw)
        assertEquals("test1b@seiton.my.id", parsed.email)
        assertEquals("1B", parsed.tier)
        assertEquals(2, parsed.cookies.size)
        assertEquals("sid", parsed.cookies[0].name)
        assertTrue(parsed.cookies[0].httpOnly)
    }

    @Test
    fun trackerBlockerBlocksKnownPixelsAndAllowsMuse() {
        assertTrue(TrackerBlocker.shouldBlockUrl("https://12919106.fls.doubleclick.net/activityi;src=1"))
        assertTrue(TrackerBlocker.shouldBlockUrl("https://fx-marketing.fbthirdpartypixel.com/tr?id=1"))
        assertTrue(TrackerBlocker.shouldBlockUrl("https://pixel.tapad.com/idsync/ex/push"))
        assertFalse(TrackerBlocker.shouldBlockUrl("https://muse.ai/api/hatch/invite"))
        assertFalse(TrackerBlocker.shouldBlockUrl("https://accountscenter.meta.com/api/graphql/"))
    }

    @Test
    fun repositoryPersistsAccountsCookiesAndChannels() {
        val repo = HubRepository(tempFolder.newFolder("hub"))
        val acc = repo.addAccount("Admin Ops", "Admin & Ops", "")
        val imp = repo.importCookieJson(
            acc.id,
            """{"email":"ops@seiton.my.id","tipe_akun":"1B","cookies":[{"name":"sid","value":"v1","domain":".muse.ai"}]}"""
        )
        assertTrue(imp.isSuccess)
        val loaded = repo.loadAccounts().first()
        assertEquals("ops@seiton.my.id", loaded.email)
        assertEquals("1B", loaded.tier)
        assertEquals(1, loaded.cookieCount)
        assertEquals(1, repo.loadAccountCookies(acc.id).size)

        repo.appendMessage(
            "umum",
            DiscussionMessage("", "owner", "Owner", "Coordinator", 0xFF38BDF8L, 0, "@Admin Ops halo")
        )
        assertEquals(1, repo.loadChannels().first().messages.size)
    }

    @Test
    fun mentionRouterRoutesAtSemuaAndSpecificNames() {
        val repo = HubRepository(tempFolder.newFolder("hub2"))
        val a1 = repo.addAccount("Admin Ops", "Admin & Ops")
        val a2 = repo.addAccount("Researcher", "Researcher")
        val all = listOf(a1, a2)

        val tSpecific = MentionRouter.resolveTargets("@Admin Ops apakah kamu aktif?", all, setOf(a1.id, a2.id))
        assertEquals(listOf(a1.id), tSpecific.map { it.id })

        val tAll = MentionRouter.resolveTargets("@Semua laporkan status", all, emptySet())
        assertEquals(2, tAll.size)
    }

    @Test
    fun semVerComparatorDetectsNewerReleases() {
        assertTrue(SemVerComparator.isNewer("v1.0.2", "1.0.1"))
        assertTrue(SemVerComparator.isNewer("v1.1.0", "1.0.9"))
        assertFalse(SemVerComparator.isNewer("v1.0.1", "1.0.1"))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0.5"))
    }

    @Test
    fun bulkImportAndTokenQuotaPersistCorrectly() {
        val repo = HubRepository(tempFolder.newFolder("hub3"))
        val (created, updated) = repo.bulkImportCookieJsons(
            listOf(
                "acc1.json" to """{"email":"alpha@example.com","tipe_akun":"1B","cookies":[{"name":"sid","value":"a1","domain":".muse.ai"}]}""",
                "acc2.json" to """{"email":"beta@example.com","tipe_akun":"Free","cookies":[{"name":"sid","value":"b1","domain":".muse.ai"}]}""",
                "acc1_dup.json" to """{"email":"alpha@example.com","tipe_akun":"1B","cookies":[{"name":"sid","value":"a2","domain":".muse.ai"}]}""",
            )
        )
        assertEquals(2, created)
        assertEquals(1, updated)
        val accounts = repo.loadAccounts()
        assertEquals(2, accounts.size)

        val alpha = accounts.first { it.email == "alpha@example.com" }
        repo.updateAccountToken(
            alpha.id,
            TokenInfo(tier = "Free", plan = "Free", remainingPct = 78, usedPct = 22, resetText = "Reset Dec 8", additionalText = "29B tokens left")
        )
        val reloaded = repo.loadAccounts().first { it.id == alpha.id }
        assertEquals(78, reloaded.token?.remainingPct)
        assertEquals("Reset Dec 8", reloaded.token?.resetText)

        val ch = repo.createChannel("proyek-x", "Test")
        assertTrue(ch != null)
        assertFalse(repo.deleteChannel("umum"))
        assertTrue(repo.deleteChannel(ch!!.id))
    }
}
