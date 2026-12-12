package dev.stash.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stash.app.data.DbScrubber
import dev.stash.app.data.ItemRepository
import dev.stash.app.data.secret.SecretVault
import javax.crypto.spec.SecretKeySpec
import dev.stash.app.data.db.ItemEntity
import dev.stash.app.data.db.StashDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Repository wired with a software AES key, so tests don't depend on the Android Keystore. */
internal fun testRepo(db: StashDatabase, ctx: Context) = ItemRepository(
    db.itemDao(), SecretVault { SecretKeySpec(ByteArray(32) { 7 }, "AES") }, DbScrubber(db),
    dev.stash.app.reminder.ReminderScheduler(ctx),
)

@RunWith(AndroidJUnit4::class)
class FtsSearchTest {
    private lateinit var db: StashDatabase
    private lateinit var repo: ItemRepository

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, StashDatabase::class.java).build()
        repo = testRepo(db, ctx)
    }
    @After fun tearDown() = db.close()

    @Test fun findsByContentTagsAndNote() = runBlocking {
        repo.capture("docker run -it ubuntu bash", note = "container trick")
        repo.capture("https://kotlinlang.org/docs")
        assertEquals(1, repo.search("ubun").first().size)
        assertEquals(1, repo.search("trick").first().size)
        assertEquals(1, repo.search("kotlinlang.org").first().size)
        assertEquals(1, repo.search("docker", type = "COMMAND").first().size)
        assertEquals(0, repo.search("docker", type = "URL").first().size)
    }

    @Test fun archivedItemsHidden() = runBlocking {
        db.itemDao().insert(ItemEntity(type = "TEXT", content = "secret sauce", archived = true))
        assertEquals(0, repo.search("sauce").first().size)
    }
}

@RunWith(AndroidJUnit4::class)
class BoardsTest {
    private lateinit var db: StashDatabase
    private lateinit var repo: ItemRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), StashDatabase::class.java).build()
        repo = testRepo(db, ApplicationProvider.getApplicationContext())
    }
    @After fun tearDown() = db.close()

    @Test fun boardFilterAndExport() = runBlocking {
        val board = repo.createBoard("Project X")
        repo.capture("git status", boardId = board)
        repo.capture("unrelated note")
        assertEquals(1, repo.search("", boardId = board).first().size)
        assertEquals(2, repo.search("").first().size)
        val md = repo.exportBoard(board)!!
        org.junit.Assert.assertTrue(md.startsWith("# Project X") && md.contains("git status"))
    }

    @Test fun deleteBoardKeepsItems() = runBlocking {
        val board = repo.createBoard("Tmp")
        repo.capture("keep me", boardId = board)
        repo.deleteBoard(board)
        assertEquals(1, repo.search("keep").first().size)
    }

    @Test fun deleteAndRestoreKeepsSearchWorking() = runBlocking {
        val id = repo.capture("restorable snippet")
        val item = repo.search("restorable").first().single()
        repo.delete(id)
        assertEquals(0, repo.search("restorable").first().size)
        repo.restore(item)
        assertEquals(1, repo.search("restorable").first().size)
    }
}

@RunWith(AndroidJUnit4::class)
class ImageOcrTest {
    private lateinit var db: StashDatabase
    private lateinit var repo: ItemRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), StashDatabase::class.java).build()
        repo = testRepo(db, ApplicationProvider.getApplicationContext())
    }
    @After fun tearDown() = db.close()

    @Test fun ocrTextBecomesSearchable() = runBlocking {
        val id = repo.captureImage("a.jpg")
        assertEquals(0, repo.search("nullpointer").first().size)
        repo.applyOcr(id, "java.lang.NullPointerException at Foo.kt:12")
        val hits = repo.search("nullpointer").first()
        assertEquals(1, hits.size)
        org.junit.Assert.assertTrue("error" in hits[0].tags.split(" "))
        assertEquals("a.jpg", hits[0].imagePath)
    }

    @Test fun blankOcrChangesNothing() = runBlocking {
        val id = repo.captureImage("b.jpg")
        repo.applyOcr(id, "   ")
        assertEquals(1, repo.search("image").first().size) // still findable by its "image" tag
    }
}

@RunWith(AndroidJUnit4::class)
class SecretItemsTest {
    private lateinit var db: StashDatabase
    private lateinit var repo: ItemRepository

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), StashDatabase::class.java).build()
        repo = testRepo(db, ApplicationProvider.getApplicationContext())
    }
    @After fun tearDown() = db.close()

    @Test fun secretContentIsNotStoredOrIndexedInPlaintext() = runBlocking {
        val id = repo.capture("my vault phrase correct horse", note = "bank", secret = true)
        val row = db.itemDao().get(id)!!
        assertEquals("", row.content); assertEquals("", row.note)
        assertEquals("secret", row.tags)
        assertEquals(0, repo.search("horse").first().size)
        assertEquals(0, repo.search("bank").first().size)
        assertEquals(1, repo.search("secret").first().size)
        assertEquals("my vault phrase correct horse", repo.reveal(row)!!.content)
    }

    @Test fun credentialsAreEncryptedAutomatically() = runBlocking {
        val id = repo.capture("password: hunter2!")
        assertEquals(true, db.itemDao().get(id)!!.secret)
    }

    @Test fun makeSecretWipesIndexAndRemoveSecretRestoresIt() = runBlocking {
        val id = repo.capture("docker run -it ubuntu bash")
        assertEquals(1, repo.search("ubuntu").first().size)
        assertEquals(true, repo.makeSecret(id))
        assertEquals(0, repo.search("ubuntu").first().size)
        assertEquals(true, repo.removeSecret(id))
        val row = db.itemDao().get(id)!!
        assertEquals("COMMAND", row.type); assertEquals(false, row.secret)
        assertEquals(1, repo.search("ubuntu").first().size)
    }

    @Test fun notesOnSecretsStayEncrypted() = runBlocking {
        val id = repo.capture("token-material 123", secret = true)
        repo.setNote(id, "plain note?")
        val row = db.itemDao().get(id)!!
        assertEquals("", row.note)
        assertEquals("plain note?", repo.reveal(row)!!.note)
    }

    @Test fun secretsAreNotExportedToMarkdown() = runBlocking {
        val board = repo.createBoard("B")
        repo.capture("visible item", boardId = board)
        repo.capture("hidden item words", boardId = board, secret = true)
        val md = repo.exportBoard(board)!!
        assertEquals(true, md.contains("visible item")); assertEquals(false, md.contains("hidden item"))
    }
}
