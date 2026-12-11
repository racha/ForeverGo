package app.gamenative.wow

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LayoutBackupTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val wtf by lazy { temp.newFolder("WTF") }
    private val store by lazy { File(temp.root, "store") }
    private val layouts get() = File(wtf, "Account/ACC1/edit-mode-cache-account.txt")
    private val charBinds get() = File(wtf, "Account/ACC1/Realm/Hero/bindings-cache.wtf")

    private fun write(file: File, text: String) = file.apply { parentFile!!.mkdirs() }.writeText(text)

    private fun seed() {
        write(layouts, "layouts v1")
        write(File(wtf, "Account/ACC1/bindings-cache.wtf"), "account binds")
        write(charBinds, "hero binds")
        write(File(wtf, "Account/ACC2/Realm/Alt/bindings-cache.wtf"), "alt binds")
        write(File(wtf, "Account/ACC1/SavedVariables/ForeverGo.lua"), "not backed up")
    }

    @Test
    fun copiesLayoutsAndEveryAccountAndCharacterBindings() {
        seed()
        val backup = LayoutBackup.backup(store, wtf, now = 0L)!!
        val files = backup.walkTopDown().filter { it.isFile }.map { it.relativeTo(backup).path }.sorted().toList()
        assertEquals(
            listOf(
                "Account/ACC1/Realm/Hero/bindings-cache.wtf",
                "Account/ACC1/bindings-cache.wtf",
                "Account/ACC1/edit-mode-cache-account.txt",
                "Account/ACC2/Realm/Alt/bindings-cache.wtf",
            ),
            files,
        )
    }

    @Test
    fun skipsWhenNothingChanged() {
        seed()
        assertNotNull(LayoutBackup.backup(store, wtf, now = 0L))
        assertNull(LayoutBackup.backup(store, wtf, now = 60_000L))
        assertEquals(1, LayoutBackup.list(store).size)

        write(charBinds, "hero binds v2")
        assertNotNull(LayoutBackup.backup(store, wtf, now = 120_000L))
        assertEquals(2, LayoutBackup.list(store).size)
    }

    @Test
    fun nothingToBackUp() = assertNull(LayoutBackup.backup(store, wtf))

    @Test
    fun keepsTheLastTen() {
        seed()
        repeat(13) { i ->
            write(layouts, "layouts v$i")
            LayoutBackup.backup(store, wtf, now = i * 60_000L)
        }
        val names = LayoutBackup.list(store)
        assertEquals(LayoutBackup.KEEP, names.size)
        assertEquals("layouts v12", File(store, "${names.first()}/Account/ACC1/edit-mode-cache-account.txt").readText())
        assertEquals("layouts v3", File(store, "${names.last()}/Account/ACC1/edit-mode-cache-account.txt").readText())
    }

    @Test
    fun restorePutsTheFilesBack() {
        seed()
        val backup = LayoutBackup.backup(store, wtf, now = 0L)!!
        write(layouts, "broken by an addon")
        write(charBinds, "")

        assertEquals(LayoutBackup.Restore.DONE, LayoutBackup.restore(backup, wtf) { false })
        assertEquals("layouts v1", layouts.readText())
        assertEquals("hero binds", charBinds.readText())
    }

    @Test
    fun refusesWhileTheGameRuns() {
        seed()
        val backup = LayoutBackup.backup(store, wtf, now = 0L)!!
        write(layouts, "broken by an addon")

        assertEquals(LayoutBackup.Restore.GAME_RUNNING, LayoutBackup.restore(backup, wtf) { true })
        assertEquals("broken by an addon", layouts.readText())
    }

    @Test
    fun missingBackup() = assertEquals(LayoutBackup.Restore.MISSING, LayoutBackup.restore(File(store, "20260101-000000"), wtf) { false })

    @Test
    fun labelReadsTheFolderName() {
        assertEquals("2026-12-10 14:03", LayoutBackup.label("20261210-140312"))
        assertTrue(LayoutBackup.list(store).isEmpty())
    }
}
