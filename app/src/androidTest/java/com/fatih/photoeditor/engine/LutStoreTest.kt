package com.fatih.photoeditor.engine

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fatih.photoeditor.data.LutImportResult
import com.fatih.photoeditor.data.LutStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Importing, loading and deleting `.cube` files in the app's private storage. */
@RunWith(AndroidJUnit4::class)
class LutStoreTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var store: LutStore
    private val scratch = mutableListOf<File>()

    private val identity2 = """
        TITLE "Test look"
        LUT_3D_SIZE 2
        0 0 0
        1 0 0
        0 1 0
        1 1 0
        0 0 1
        1 0 1
        0 1 1
        1 1 1
    """.trimIndent()

    @Before
    fun clean() {
        File(context.filesDir, "luts").deleteRecursively()
        context.getSharedPreferences("lut_names", Context.MODE_PRIVATE).edit().clear().commit()
        store = LutStore(context)
    }

    @After
    fun removeScratchFiles() {
        scratch.forEach { it.delete() }
        File(context.filesDir, "luts").deleteRecursively()
        context.getSharedPreferences("lut_names", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun fileWith(text: String, name: String = "look.cube"): Uri = fileWith(text.toByteArray(), name)

    private fun fileWith(bytes: ByteArray, name: String): Uri {
        val file = File(context.cacheDir, name)
        file.writeBytes(bytes)
        scratch += file
        return Uri.fromFile(file)
    }

    private fun import(uri: Uri): LutImportResult = runBlocking { store.import(uri) }

    private fun imported(uri: Uri) = (import(uri) as LutImportResult.Imported).info

    @Test
    fun anImportedFileIsListedAndLoadable() {
        val info = imported(fileWith(identity2))
        assertEquals("Test look", info.name)
        assertFalse(info.builtIn)
        assertTrue(info.id.startsWith("u-"))

        assertEquals(listOf(info), store.imported())
        val lut = store.load(info.id)
        assertNotNull(lut)
        assertEquals(2, lut!!.size)
    }

    @Test
    fun theNameFallsBackToTheFileNameWithoutTheExtension() {
        val text = identity2.lines().filterNot { it.startsWith("TITLE") }.joinToString("\n")
        val info = imported(fileWith(text, "Moody Teal.cube"))
        assertEquals("Moody Teal", info.name)
    }

    @Test
    fun theSameFileTwiceKeepsOneCopy() {
        val first = imported(fileWith(identity2, "a.cube"))
        val second = imported(fileWith(identity2, "b.cube"))
        assertEquals(first.id, second.id)
        assertEquals(1, store.imported().size)
    }

    @Test
    fun aFileThatIsNotACubeTableIsInvalidAndNothingIsStored() {
        val result = import(fileWith("this is not a look-up table"))
        assertTrue(result is LutImportResult.Invalid)
        assertTrue(store.imported().isEmpty())
    }

    @Test
    fun aFileThatDoesNotExistIsUnreadable() {
        val missing = Uri.fromFile(File(context.cacheDir, "nothing-here.cube"))
        assertEquals(LutImportResult.Unreadable, import(missing))
        assertTrue(store.imported().isEmpty())
    }

    @Test
    fun aFileOverTheLimitIsTooLarge() {
        val big = fileWith(ByteArray(24 * 1024 * 1024 + 1) { '\n'.code.toByte() }, "big.cube")
        assertEquals(LutImportResult.TooLarge, import(big))
        assertTrue(store.imported().isEmpty())
    }

    @Test
    fun removingForgetsTheFileAndTheName() {
        val info = imported(fileWith(identity2))
        store.remove(info.id)
        assertTrue(store.imported().isEmpty())
        assertNull(store.load(info.id))
    }

    @Test
    fun builtInLooksLoadAndCannotBeRemoved() {
        assertNotNull(store.load("builtin:cinematic"))
        store.remove("builtin:cinematic")
        assertNotNull(store.load("builtin:cinematic"))
    }

    @Test
    fun unknownOrUnsafeIdsLoadNothing() {
        assertNull(store.load("u-doesnotexist"))
        assertNull(store.load("../../shared_prefs/lut_names"))
        assertNull(store.load(""))
    }

    @Test
    fun aDamagedStoredFileLoadsAsNothing() {
        val info = imported(fileWith(identity2))
        File(File(context.filesDir, "luts"), "${info.id}.cube").writeText("garbage")
        // A new store has an empty cache, so the damaged file is really read.
        assertNull(LutStore(context).load(info.id))
    }

    @Test
    fun importsSurviveANewStoreInstance() {
        val info = imported(fileWith(identity2))
        val again = LutStore(context)
        assertEquals(listOf(info), again.imported())
        assertNotNull(again.load(info.id))
    }
}
