package com.readingtogether.reader.data

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import com.readingtogether.reader.reader.parser.LocalBookRepository
import com.readingtogether.reader.reader.parser.SavedBookProgress
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@LooperMode(LooperMode.Mode.PAUSED)
class PrivateShelfImportTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val cover = Base64.getDecoder().decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
    )

    /** Real ContentResolver boundaries: opaque content URI, provider display name and revocable file access. */
    private fun document(file: File, name: String, mime: String): Uri {
        val authority = "shelf.test." + java.util.UUID.randomUUID()
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun getType(uri: Uri): String = mime
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor =
                MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply { addRow(arrayOf(name)) }
            override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
            override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        }
        provider.attachInfo(app, android.content.pm.ProviderInfo().apply { this.authority = authority })
        ShadowContentResolver.registerProviderInternal(authority, provider)
        return Uri.parse("content://$authority/document/23239")
    }

    private fun epub(file: File, text: String = "此为测试正文。") {
        ZipOutputStream(file.outputStream()).use { z ->
            fun entry(name: String, bytes: ByteArray) {
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
            fun xml(name: String, s: String) = entry(name, s.toByteArray())
            xml("mimetype", "application/epub+zip")
            xml("META-INF/container.xml", """<container><rootfiles><rootfile full-path="OEBPS/book.opf"/></rootfiles></container>""")
            xml("OEBPS/book.opf", """
                <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
                <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>纸页之间</dc:title><dc:creator>林七</dc:creator>
                <dc:publisher>纸上出版社</dc:publisher><dc:description>一本测试用书。</dc:description></metadata>
                <manifest><item id="c1" href="one.xhtml" media-type="application/xhtml+xml"/>
                <item id="art" href="jacket.png" media-type="image/png" properties="cover-image"/></manifest>
                <spine><itemref idref="c1"/></spine></package>
            """.trimIndent())
            xml("OEBPS/one.xhtml", "<html><body><h1>第一章</h1><p>$text</p></body></html>")
            entry("OEBPS/jacket.png", cover)
        }
    }

    @Test fun epubUsesEmbeddedMetadataAndAppCopySurvivesRestartAndRenamedDuplicate() = runBlocking {
        val repo = LocalBookRepository(app)
        val original = File(app.cacheDir, "saf-object").also { epub(it) }
        val source = document(original, "unrelated-filename.epub", "application/epub+zip")
        val b = repo.importPrivateFromUri(source, emptyList()).getOrThrow()
        assertTrue(b.isPrivateImport && !b.isRemoteBook && b.inShelf)
        assertEquals("纸页之间", b.title)
        assertEquals("林七", b.author)
        assertEquals("纸上出版社", b.publisher)
        assertEquals("一本测试用书。", b.intro)
        assertArrayEquals(cover, File(b.coverImagePath!!).readBytes())
        val renamed = File(app.cacheDir, "另一个名字.epub")
        original.copyTo(renamed)
        assertTrue(original.delete())
        val progress = SavedBookProgress(0, 5, 42f, "刚刚")
        val advanced = b.copy(inShelf = false, currentCharOffset = 5, progress = 42f)
        repo.saveState(listOf(advanced), mapOf(b.id to progress))
        val reopened = LocalBookRepository(app)
        val saved = reopened.loadState()
        assertEquals(progress, saved.progressMap[b.id])
        val same = reopened.importPrivateFromUri(Uri.fromFile(renamed), saved.localBooks).getOrThrow()
        assertEquals(b.id, same.id)
        assertTrue(same.inShelf)
        assertEquals(b.localFilePath, same.localFilePath)
        assertEquals(5, same.currentCharOffset)
        assertEquals(42f, same.progress, 0f)
        val doc = reopened.loadDocument(same)
        assertEquals(b.title, doc.title)
        assertTrue(doc.chapters.flatMap { it.blocks }
            .filterIsInstance<com.readingtogether.reader.reader.parser.ReaderBlock.Paragraph>()
            .any { it.text.contains("测试正文") })
        assertEquals(1, File(app.filesDir, "dengye_books").listFiles()!!.count { it.isDirectory })
        // Distinct editions are not deduped by title or author.
        epub(renamed, "另一版本的正文。")
        val other = reopened.importPrivateFromUri(Uri.fromFile(renamed), listOf(same)).getOrThrow()
        assertNotEquals(same.id, other.id)
    }

    @Test fun txtAndLegacyPrivateImportsKeepHonestMetadataAndNeverPolluteTheCatalog() = runBlocking {
        val repo = LocalBookRepository(app)
        val txt = File(app.cacheDir, "原来的文件名.txt").apply {
            writeText("书名：花瓶\n作者：阿洛\n第一章\n这是离线测试用的正文。", charset("GB18030"))
        }
        val book = repo.importPrivateFromUri(Uri.fromFile(txt), emptyList()).getOrThrow()
        assertEquals("花瓶", book.title)
        assertEquals("阿洛", book.author)
        assertNull(book.coverImagePath)
        val plain = File(app.cacheDir, "晚钟.txt").apply { writeText("没有标注作者的正文。") }
        val unknown = repo.importPrivateFromUri(Uri.fromFile(plain), listOf(book)).getOrThrow()
        assertEquals("晚钟", unknown.title)
        assertEquals("未知作者", unknown.author)
        // Staging an explicit bookstore publication never reuses or promotes a private copy.
        val public = repo.preparePublishedBook(Uri.fromFile(txt), null, null, null, null,
            "文学", null, null, null, false).getOrThrow()
        assertFalse(public.isPrivateImport)
        assertNotEquals(book.id, public.id)
        val cached = public.copy(id = "bk_1", isRemoteBook = true)
        repo.saveState(listOf(book, cached), emptyMap())
        val index = File(app.filesDir, "dengye_books/index.json")
        val json = JSONObject(index.readText())
        for (i in 0..1) json.getJSONArray("books").getJSONObject(i).apply {
            remove("isPrivateImport"); remove("contentSha256")
        }
        index.writeText(json.toString())
        val legacy = repo.loadState().localBooks
        assertTrue(legacy.first().isPrivateImport)
        assertFalse(legacy.last().isPrivateImport)
        assertEquals(listOf(cached.id), ReaderUiState(books = legacy).catalogBooks.map { it.id })
        val same = repo.importPrivateFromUri(Uri.fromFile(txt), legacy).getOrThrow()
        assertEquals(book.id, same.id)
        assertNotNull(same.contentSha256)
    }

    @Test fun failedImportsLeaveNoBooksOrPartialFiles() = runBlocking {
        val repo = LocalBookRepository(app)
        for ((name, bytes) in listOf(
            "损坏.epub" to "这不是 EPUB".toByteArray(),
            "空白.txt" to "   ".toByteArray(),
            "二进制.txt" to byteArrayOf(0, 1, 0, 5),
            "随笔.pdf" to "%PDF-1.7".toByteArray()
        )) {
            val f = File(app.cacheDir, name).apply { writeBytes(bytes) }
            assertTrue(name, repo.importPrivateFromUri(Uri.fromFile(f), emptyList()).isFailure)
        }
        assertTrue(repo.loadState().localBooks.isEmpty())
        assertEquals(0, File(app.filesDir, "dengye_books").listFiles()!!.size)
    }

    private fun until(condition: () -> Boolean) {
        val main = shadowOf(Looper.getMainLooper())
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15)
        while (System.nanoTime() < deadline) {
            main.idleFor(60, TimeUnit.MILLISECONDS)
            if (condition()) return
            Thread.sleep(8)
        }
        assertTrue("timed out waiting for state / I/O", condition())
    }

    private fun signedOutPreferences() = AppPreferences(app).also { prefs ->
        // The preferencesDataStore singleton may be reused by several tests in one SDK sandbox.
        runBlocking { prefs.clearAuthSession(); check(prefs.setServerBaseUrl("")) }
    }

    @Test
    @Config(sdk = [35])
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun importedFontsSurviveRestartAndDeleteIndependently() {
        val prefs = signedOutPreferences()
        val dir = File(app.filesDir, "dengye_fonts").apply { mkdirs() }
        val old = File(dir, "custom_123.otf")
        val source = File("src/main/assets/fonts/fandol_kai.otf")
        source.copyTo(old, overwrite = true)
        val legacy = StoredPrefs(readerCustomFontPath = old.path, readerCustomFontName = "旧字体")
            .toReaderTypographyConfig()
        assertEquals("旧字体", legacy.importedFonts[old.path])
        runBlocking { prefs.saveReaderTypography(legacy) }
        var vm = ReaderViewModel(app)
        try {
            until { vm.uiState.value.readerTypography.customFontPath == old.path }
            vm.importCustomReaderFonts(listOf(
                document(source, "甲.otf", "font/otf"),
                document(File("src/main/assets/fonts/zhuque_fangsong.ttf"), "乙.ttf", "font/ttf"),
                document(source, "无效.txt", "text/plain")
            ))
            until { vm.uiState.value.readerTypography.importedFonts.size == 3 && !vm.previewLocalWritesPending() }
            vm.viewModelScope.cancel()
            vm = ReaderViewModel(app)
            until { vm.uiState.value.readerTypography.importedFonts.size == 3 }
            // A real process restart releases validation-time font mappings.
            // Windows blocks unlink while Robolectric still has the file mapped.
            if (File.separatorChar == '\\') {
                System.gc()
                System.runFinalization()
                System.gc()
            }
            val restored = vm.uiState.value.readerTypography
            assertEquals("乙", restored.customFontName)
            assertTrue(restored.importedFonts.keys.all { File(it).isFile })
            vm.updateReaderTypography(restored.removeImportedFont(old.path))
            until { !old.exists() }
            val next = vm.uiState.value.readerTypography
            assertEquals("乙", next.customFontName)
            val selected = requireNotNull(next.customFontPath)
            vm.updateReaderTypography(next.removeImportedFont(selected))
            until { !vm.previewLocalWritesPending() && runBlocking { prefs.prefsFlow.first().readerCustomFontPath == null } }
            assertFalse("File still exists: $selected dir=$dir", File(selected).exists())
            val final = runBlocking { prefs.prefsFlow.first().toReaderTypographyConfig() }
            assertNull(final.customFontPath)
            assertEquals("甲", final.importedFonts.values.single())
            assertTrue(source.exists())
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun independentTitlePreferencePersistsWithoutUploadingPaths() {
        val prefs = signedOutPreferences()
        val config = StoredPrefs(readerImportedFonts = mapOf("local-a" to "甲", "local-b" to "乙"))
            .toReaderTypographyConfig().selectImportedFont("local-a").selectImportedFont("local-b", true)
        val restored = runBlocking {
            prefs.saveReaderTypography(config)
            prefs.prefsFlow.first().toReaderTypographyConfig()
        }
        assertEquals("local-b", restored.titleFontPath)
        assertEquals("local-a", restored.customFontPath)
        assertEquals("custom", restored.titleFont.key)
        assertFalse(restored.toJson().toString().contains("local-"))
        val defaults = StoredPrefs().toReaderTypographyConfig()
        assertEquals(defaults.titleFont, configFromJson(restored.toJson(), defaults).titleFont)
        assertEquals("local-b", defaults.withLayoutFrom(restored).titleFontPath)
        runBlocking { prefs.saveReaderTypography(defaults) }
    }

    @Test fun hiddenImportRequiresUnlockEvenAfterRestartAndExternalReopen() {
        val prefs = signedOutPreferences()
        var vm = ReaderViewModel(app)
        try {
            val uri = Uri.fromFile(File(app.cacheDir, "private.epub").also { epub(it) })
            vm.importLocalBookFromUri(uri)
            until { vm.uiState.value.shelfImportedBookId != null }
            val book = vm.uiState.value.books.single()
            vm.openDetail(book.id)
            vm.toggleHideBook(book.id)
            assertNull(vm.uiState.value.detailBook)
            until { runBlocking { book.id in prefs.prefsFlow.first().hiddenBookIds } }
            vm.openReader(book.id)
            assertNull(vm.uiState.value.preparingReaderBookId)
            vm.unlockHiddenShelf()
            vm.openReader(book.id)
            until { vm.uiState.value.activeReaderBook?.id == book.id }
            vm.saveBookProgress(book.id, 0, 6, 40f)
            vm.recordReadingSeconds(book.id, 120)
            vm.onShelfStopped(screenOff = true)
            assertEquals(book.id, vm.uiState.value.activeReaderBookId)
            assertEquals("hidden", vm.uiState.value.shelfFilter)
            vm.onShelfStopped(screenOff = false)
            assertNull(vm.uiState.value.activeReaderBook)
            until { !vm.previewLocalWritesPending() }
            vm.viewModelScope.cancel()
            vm = ReaderViewModel(app)
            until { vm.uiState.value.books.isNotEmpty() }
            assertFalse(vm.uiState.value.canAccess(book.id))
            vm.importLocalBookFromUri(uri, openImmediately = true)
            until { !vm.uiState.value.isImportingBook }
            val locked = vm.uiState.value
            assertNull(locked.activeReaderBook)
            assertTrue(book.id in locked.hiddenBookIds)
            assertEquals(6, locked.books.single().currentCharOffset)
            assertEquals(book.lastRead, locked.books.single().lastRead)
            val repo = AnnotationRepository(app)
            assertEquals(0L, runBlocking { repo.loadProfileStats().localSeconds })
            vm.unlockHiddenShelf()
            vm.selectTab(AppTab.PROFILE)
            assertFalse(vm.uiState.value.canAccess(book.id))
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { prefs.setHiddenBookIds(emptySet()) }
        }
    }

    @Test fun batchImportDeduplicatesContinuesAfterFailureAndPreservesLocalEdits() {
        signedOutPreferences()
        var vm = ReaderViewModel(app)
        try {
            fun textFile(name: String, text: String) = Uri.fromFile(File(app.cacheDir, name).apply { writeText(text) })
            val first = textFile("first.txt", "第一章\n这是一段阅读内容。")
            val bad = textFile("bad.epub", "broken")
            val second = textFile("second.txt", "第二章\n这是第二本书的内容。")
            val duplicate = textFile("duplicate.txt", "第一章\n这是一段阅读内容。")
            vm.importLocalBooks(listOf(first, bad, second, duplicate, first))
            until { !vm.uiState.value.isImportingBook }
            val state = vm.uiState.value
            assertEquals(2, state.books.size)
            assertTrue(state.shelfImportFeedback.orEmpty().contains("已有 1 本"))
            assertTrue(state.shelfImportFeedback.orEmpty().contains("bad.epub"))
            assertTrue(state.catalogBooks.isEmpty())
            val id = state.books.first().id
            vm.openAdminBookManage(id)
            assertEquals(id, vm.uiState.value.manageTargetBookId)
            vm.saveAdminBookChanges(id, "改过的书名", "某作者", "译者", "出版社", "随笔", "本机简介", true)
            until { !vm.uiState.value.isManagingBook }
            vm.viewModelScope.cancel()
            vm = ReaderViewModel(app)
            until { vm.uiState.value.books.size == 2 }
            val edited = vm.uiState.value.books.single { it.id == id }
            assertEquals("改过的书名", edited.title)
            assertEquals("本机简介", edited.intro)
            assertFalse(edited.coread)
            assertTrue(edited.isPrivateImport)
            val owned = edited.copy(isRemoteBook = true, isPrivateImport = false, uploadedBy = "owner")
            val member = ReaderUiState(authToken = "session", serverBaseUrl = "https://example.invalid", currentUserId = "owner")
            assertTrue(member.canEditBook(owned))
            assertFalse(member.canManageBook(owned))
            assertFalse(member.canEditBook(owned.copy(uploadedBy = "someone")))
            assertFalse(member.canEditBook(owned.copy(uploadedBy = null)))
            assertTrue(member.copy(isSuperAdmin = true).canEditBook(owned.copy(uploadedBy = "someone")))
        } finally { vm.viewModelScope.cancel() }
    }

    @Test fun batchPublishRetriesOnlyUnacknowledgedFiles() {
        val requests = CopyOnWriteArrayList<String>()
        val server = LoopbackJsonServer { request ->
            if (request.path == "/api/books" && request.method == "POST") {
                requests.add(request.body.decodeToString())
                val n = requests.size
                if (n == 2) 503 to """{"message":"retry"}"""
                else 201 to """{"book":{"id":"bk_$n","title":"book$n","author":"author","hasFile":true}}"""
            } else 200 to when (request.path) {
                "/api/auth/me" -> """{"user":{"id":"u","username":"u","displayName":"user","isAdmin":true}}"""
                "/api/books" -> """{"books":[]}"""
                "/api/members" -> """{"members":[]}"""
                "/api/stats/profile" -> """{"stats":{}}"""
                "/api/coread/rounds" -> """{"rounds":[]}"""
                else -> "{}"
            }
        }
        val prefs = signedOutPreferences()
        val vm = ReaderViewModel(app)
        try {
            runBlocking {
                check(prefs.setServerBaseUrl(server.url))
                prefs.saveAuthSession("fake-local-test-token", "u", "u", "user", "", "", true)
            }
            until { vm.uiState.value.isCurrentUserAdmin && !vm.uiState.value.isSyncingCloud && vm.uiState.value.cloudShelfOwnerKey != null }
            val files = (1..3).map { index -> Uri.fromFile(File(app.cacheDir, "book$index.txt").apply {
                writeText("第一章\nBatchContent$index")
            }) }
            vm.setShowUploadSheet(true)
            vm.stageUploadFiles(files + files.first())
            until { vm.uiState.value.uploadBatch.size == 3 }
            assertTrue(requests.isEmpty())
            vm.publishUploadedBook("wrong override", "", "文学", "", false)
            until { !vm.uiState.value.isPublishingBook }
            assertEquals(3, requests.size)
            assertEquals(2, vm.uiState.value.catalogBooks.size)
            assertEquals(files[1], vm.uiState.value.uploadBatch.single().uri)
            assertTrue(vm.uiState.value.showUploadSheet)
            vm.publishUploadedBook("", "", "文学", "", false)
            until { !vm.uiState.value.isPublishingBook }
            assertEquals(4, requests.size)
            assertTrue(requests.last().contains("BatchContent2"))
            assertTrue(requests.none { it.contains("wrong override") })
            assertEquals(3, vm.uiState.value.catalogBooks.size)
            assertTrue(vm.uiState.value.catalogBooks.all { it.uploadedBy == "u" && vm.uiState.value.canEditBook(it) })
            assertFalse(vm.uiState.value.showUploadSheet)
        } finally {
            vm.viewModelScope.cancel()
            runBlocking { prefs.clearAuthSession() }
            server.close()
        }
    }

    @Test fun probingAnotherServerIsAnonymousAndNeverMovesTheSavedAccount() {
        val probed = AtomicBoolean(false)
        val suppliedCredentials = AtomicBoolean(false)
        val home = LoopbackJsonServer { request ->
            200 to when (request.path) {
                "/api/auth/me" -> """{"user":{"id":"u","username":"u"}}"""
                "/api/stats/profile" -> """{"stats":{}}"""
                else -> "{}"
            }
        }
        val candidate = LoopbackJsonServer { request ->
            probed.set(request.path == "/api/health")
            suppliedCredentials.set(request.hasAuthorization)
            200 to """{"ok":true,"version":"fixture"}"""
        }
        val base = home.url
        val other = candidate.url
        val prefs = signedOutPreferences()
        val vm = ReaderViewModel(app)
        try {
            runBlocking { prefs.saveAuthSession("test-session", "u", "u", "", "", "", false, serverUrl = base) }
            until { vm.uiState.value.isCloudSignedIn && !vm.uiState.value.isSyncingCloud }
            vm.testServerConnection(other)
            until { vm.uiState.value.serverHealthText?.contains("fixture") == true }
            assertTrue(probed.get()); assertFalse(suppliedCredentials.get())
            assertEquals(base, vm.uiState.value.serverBaseUrl)
            vm.saveServerBaseUrl(other)
            until { vm.uiState.value.authError != null }
            runBlocking {
                assertFalse(prefs.setServerBaseUrl(""))
                assertTrue(prefs.setServerBaseUrl(base + "/"))
                assertEquals(base, prefs.prefsFlow.first().serverBaseUrl)
            }
            vm.logoutFromServer()
            until { !vm.uiState.value.isCloudSignedIn }
            vm.saveServerBaseUrl(other)
            until { vm.uiState.value.serverBaseUrl == other }
            vm.saveServerBaseUrl("")
            until { vm.uiState.value.serverBaseUrl.isEmpty() }
            assertEquals("", runBlocking { prefs.prefsFlow.first().serverBaseUrl })
        } finally {
            vm.viewModelScope.cancel()
            home.close(); candidate.close()
        }
    }

    @Test fun onlyExplicitSharePostsToBookAndReloadsDiscussion() {
        val bytes = File(app.cacheDir, "shared.epub").also { epub(it) }.readBytes()
        val posts = CopyOnWriteArrayList<String>()
        val withdrawn = AtomicBoolean(false)
        val server = LoopbackJsonServer(binaryAnswer = { request ->
            if (request.path == "/api/books/bk_read/file")
                LoopbackJsonServer.BinaryResponse(200, "application/epub+zip", bytes) else null
        }) { request ->
            200 to when (request.path) {
                "/api/books/bk_read/coread/shared" -> {
                    withdrawn.set(request.method == "DELETE")
                    "{}"
                }
                "/api/books/bk_read/coread" -> {
                    if (request.method == "POST" && request.hasAuthorization) posts.add(request.body.decodeToString())
                    if (posts.isEmpty() || withdrawn.get()) """{"items":[]}""" else
                        """{"items":[{"id":"shared","bookId":"bk_read","authorId":"u","quoteText":"春日","thoughtText":"书友可见","startOffset":2,"endOffset":4,"isSpoiler":true}]}"""
                }
                "/api/auth/me" -> """{"user":{"id":"u","username":"u"}}"""
                "/api/books" -> """{"books":[{"id":"bk_read","title":"测试远程书","author":"某作者","format":"EPUB","progress":100,"chapterCount":70,"currentChapter":69,"currentCharOffset":900,"inShelf":true,"hasFile":true,"fileUrl":"/api/books/bk_read/file"}]}"""
                "/api/members" -> """{"members":[]}"""
                "/api/stats/profile" -> """{"stats":{}}"""
                "/api/coread/rounds" -> """{"rounds":[]}"""
                else -> "{}"
            }
        }
        val prefs = signedOutPreferences()
        val vm = ReaderViewModel(app)
        try {
            runBlocking { prefs.saveAuthSession("test-download-token", "u", "u", "", "", "", false, serverUrl = server.url) }
            until { !vm.uiState.value.isSyncingCloud && vm.uiState.value.catalogBooks.any { it.id == "bk_read" } }
            vm.openReader("bk_read")
            until { vm.uiState.value.activeReaderBookId == "bk_read" }
            val note = BookAnnotation("a", "bk_read", 0, "序", 2, 4, "春日", "私人想法")
            vm.upsertAnnotation(note)
            until { vm.uiState.value.activeBookAnnotations.any { it.id == note.id } }
            vm.shareThought(note.copy(bookId = "other"), false)
            vm.shareThought(note.copy(noteText = "书友可见"), true)
            until { vm.uiState.value.activeBookCoReadAnnotations.any { it.id == "shared" && it.isSpoiler } }
            val posted = org.json.JSONObject(posts.single())
            assertEquals("书友可见", posted.getString("thoughtText"))
            assertEquals("春日", posted.getString("quoteText"))
            assertTrue(posted.getBoolean("isSpoiler"))
            assertEquals(2, posted.getInt("startOffset"))
            vm.withdrawThought("bk_read", "shared")
            until { withdrawn.get() && vm.uiState.value.activeBookCoReadAnnotations.isEmpty() }
            assertTrue(vm.uiState.value.activeBookAnnotations.any { it.id == note.id })
        } finally {
            vm.viewModelScope.cancel()
            server.close()
        }
    }

    @Test fun completedRemoteBookValidatesDownloadBeforeReopeningAndCanRecoverLostCache() {
        val fixture = File(app.cacheDir, "remote.epub").also { epub(it, "云端真实测试正文。") }.readBytes()
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val authenticated = AtomicBoolean(false)
        val responseMode = java.util.concurrent.atomic.AtomicInteger(0)
        val server = LoopbackJsonServer(binaryAnswer = { request ->
            if (request.path != "/api/books/bk_read/file") null else {
                attempts.incrementAndGet()
                authenticated.set(request.hasAuthorization)
                when (responseMode.get()) {
                    0 -> LoopbackJsonServer.BinaryResponse(200, "application/epub+zip", fixture.take(20).toByteArray())
                    1 -> LoopbackJsonServer.BinaryResponse(200, "application/epub+zip", byteArrayOf())
                    2 -> LoopbackJsonServer.BinaryResponse(200, "text/html", "<html>login</html>".toByteArray())
                    3 -> LoopbackJsonServer.BinaryResponse(404, "application/json", "{\"message\":\"文件不存在\"}".toByteArray())
                    4 -> LoopbackJsonServer.BinaryResponse(200, "application/epub+zip", fixture)
                    else -> error("unexpected mode")
                }
            }
        }) { request ->
            200 to when (request.path) {
                "/api/auth/me" -> """{"user":{"id":"u","username":"u"}}"""
                "/api/books" -> """{"books":[{"id":"bk_read","title":"测试远程书","author":"某作者","format":"EPUB","progress":100,"chapterCount":70,"currentChapter":69,"currentCharOffset":900,"inShelf":true,"hasFile":true,"fileUrl":"/api/books/bk_read/file"}]}"""
                "/api/members" -> """{"members":[]}"""
                "/api/stats/profile" -> """{"stats":{}}"""
                "/api/coread/rounds" -> """{"rounds":[]}"""
                else -> "{}"
            }
        }
        val prefs = signedOutPreferences()
        val vm = ReaderViewModel(app)
        try {
            runBlocking { prefs.saveAuthSession("test-download-token", "u", "u", "", "", "", false, serverUrl = server.url) }
            until { !vm.uiState.value.isSyncingCloud && vm.uiState.value.catalogBooks.any { it.id == "bk_read" } }
            vm.openDetail("bk_read")
            val directory = File(app.filesDir, "dengye_books/bk_read")
            for (mode in 0..3) {
                responseMode.set(mode)
                vm.openReader("bk_read", 0)
                until { vm.uiState.value.preparingReaderBookId == null && attempts.get() == mode + 1 }
                assertNull(vm.uiState.value.activeReaderBook)
                assertNull(vm.uiState.value.detailBook!!.localFilePath)
                assertEquals(100f, vm.uiState.value.detailBook!!.progress, 0f)
                assertEquals(69, vm.uiState.value.detailBook!!.currentChapter)
                assertTrue(vm.uiState.value.toastMessage.orEmpty().contains("无法打开正文"))
                assertTrue(directory.listFiles().orEmpty().none { it.name.startsWith("download_") || it.name == "book.epub" })
            }
            responseMode.set(4)
            vm.openReader("bk_read", 0)
            until { vm.uiState.value.preparingReaderBookId == null && vm.uiState.value.activeReaderBook != null }
            assertTrue(authenticated.get())
            assertEquals(0, vm.uiState.value.activeReaderChapterIndex)
            val loaded = vm.uiState.value.activeReaderBook!!
            assertTrue(loaded.isRemoteBook && !loaded.isPrivateImport)
            assertEquals(1, loaded.chapterCount)
            assertEquals(100f, loaded.progress, 0f) // only actual reading may change it
            val parsed = runBlocking { vm.bookRepository.loadDocument(loaded) }
            assertTrue(parsed.chapters.flatMap { it.blocks }.filterIsInstance<com.readingtogether.reader.reader.parser.ReaderBlock.Paragraph>()
                .any { it.text.contains("云端真实测试正文") })
            assertArrayEquals(fixture, File(loaded.localFilePath!!).readBytes())
            vm.closeReader()
            vm.openReader("bk_read")
            until { vm.uiState.value.preparingReaderBookId == null && vm.uiState.value.activeReaderBook != null }
            assertEquals(5, attempts.get()) // cached reopening does not download
            vm.closeReader()
            assertTrue(File(loaded.localFilePath!!).delete())
            vm.openReader("bk_read", 0)
            until { vm.uiState.value.preparingReaderBookId == null && vm.uiState.value.activeReaderBook != null && attempts.get() == 6 }
            assertArrayEquals(fixture, File(vm.uiState.value.activeReaderBook!!.localFilePath!!).readBytes())
            assertEquals(listOf("book.epub"), directory.listFiles().orEmpty().map { it.name })
        } finally {
            vm.viewModelScope.cancel()
            server.close()
        }
    }

    @Test fun launchSwitchIsAvailableBeforeTheFirstPreferencesEmission() {
        val first = ReaderViewModel(app)
        val initial = first.uiState.value.launchAnimationEnabled
        first.toggleLaunchAnimation()
        first.viewModelScope.cancel()
        val next = ReaderViewModel(app)
        try {
            assertEquals(!initial, next.uiState.value.launchAnimationEnabled)
        } finally {
            next.toggleLaunchAnimation()
            next.viewModelScope.cancel()
        }
    }

    @Test fun addressStartsBlankAndOnlySuccessfulConnectionsAreMasked() {
        assertEquals("", StoredPrefs().serverBaseUrl)
        assertEquals("", ReaderUiState().serverBaseUrl)
        val prefs = signedOutPreferences()
        runBlocking {
            assertEquals("", prefs.prefsFlow.first().serverBaseUrl)
            assertTrue(prefs.setServerBaseUrl("http://127.0.0.1:55555"))
            assertEquals("http://127.0.0.1:55555", prefs.prefsFlow.first().serverBaseUrl)
            assertFalse(prefs.prefsFlow.first().serverVerified)
            prefs.markServerVerified("https://other.invalid")
            assertFalse(prefs.prefsFlow.first().serverVerified)
            prefs.markServerVerified("http://127.0.0.1:55555")
            assertTrue(prefs.prefsFlow.first().serverVerified)
            assertTrue(prefs.setServerBaseUrl(""))
            assertFalse(prefs.prefsFlow.first().serverVerified)
            assertEquals("", prefs.prefsFlow.first().serverBaseUrl)
        }
    }

    @Test fun signedInReadsAndSameTitleCloudSyncNeverPublishPrivateData() {
        val requests = CopyOnWriteArrayList<String>()
        val acceptUpload = AtomicBoolean(false)
        val server = LoopbackJsonServer { request ->
            val path = request.path
            requests.add("${request.method} $path " + request.body.decodeToString())
            val publishing = path == "/api/books" && request.method == "POST"
            val data = if (publishing) {
                if (acceptUpload.get()) """{"book":{"id":"bk_published","title":"纸页之间","author":"林七","hasFile":true}}"""
                else """{"message":"请重试"}"""
            } else when (path) {
                "/api/auth/me" -> """{"user":{"id":"u","username":"u","displayName":"我","isAdmin":true}}"""
                "/api/books" -> """{"books":[{"id":"bk_remote","title":"纸页之间","author":"林七"}]}"""
                "/api/members" -> """{"members":[]}"""
                "/api/stats/profile" -> """{"stats":{}}"""
                "/api/coread/rounds" -> """{"rounds":[]}"""
                "/api/books/bk_remote/reviews" -> """{"reviews":[],"shortCount":0,"longCount":0,"nextOffset":null}"""
                "/api/books/bk_remote/reading-stats" -> """{"readerSeconds":3600,"wereadSeconds":900}"""
                else -> "{}"
            }
            (if (publishing && !acceptUpload.get()) 503 else 200) to data
        }
        val prefs = signedOutPreferences()
        val model = ReaderViewModel(app)
        try {
            val file = File(app.cacheDir, "private.epub").also { epub(it) }
            model.importLocalBookFromUri(Uri.fromFile(file))
            until { model.uiState.value.shelfImportFeedback != null }
            val book = model.uiState.value.books.single()
            assertFalse(model.uiState.value.shelfImportFailed)
            assertNull(model.uiState.value.activeReaderBook)
            assertTrue(model.uiState.value.catalogBooks.isEmpty())
            runBlocking {
                check(prefs.setServerBaseUrl(server.url))
                prefs.saveAuthSession("fake-local-test-token", "u", "u", "我", "", "", false)
            }
            until { model.uiState.value.catalogBooks.any { it.id == "bk_remote" } }
            assertEquals(2, model.uiState.value.books.size)
            assertTrue(model.uiState.value.books.single { it.id == book.id }.isPrivateImport)
            requests.clear()
            model.openReader(book.id)
            model.saveBookProgress(book.id, 0, 9, 40f)
            model.recordReadingSeconds(book.id, 2)
            model.toggleBookmark(book.id, 0, "第一章", 9, "仅本机测试摘录")
            model.upsertAnnotation(BookAnnotation("ann_local", book.id, 0, "第一章", 2, 9, "仅本机测试摘录"))
            val notes = AnnotationRepository(app)
            until { runBlocking {
                notes.getBookmarksForBook(book.id).isNotEmpty() &&
                    notes.getAnnotationsForBook(book.id).isNotEmpty() &&
                    notes.loadBookReadingStatSummary(book.id).bookLocalSeconds > 0 &&
                    LocalBookRepository(app).loadState().progressMap[book.id]?.charOffset == 9
            } }
            // Exercise actual ViewModel review routing, not just a presentation mock.
            model.closeReader()
            model.openDetail(book.id)
            until { model.detailReviews.value.scope?.local == true && model.detailReviews.value.page != null &&
                model.uiState.value.bookStatsReadyFor(model.uiState.value.detailBook!!) }
            val savedReview = java.util.concurrent.atomic.AtomicReference<Result<Unit>?>()
            model.viewModelScope.launch { savedReview.set(model.saveReview(null, ReviewKind.SHORT, "", "仅本机书评测试")) }
            until { savedReview.get() != null }
            assertTrue(savedReview.get()?.exceptionOrNull()?.message, savedReview.get()!!.isSuccess)
            until { model.detailReviews.value.page?.shortCount == 1 }
            val privateReviews = runBlocking { ReviewRepository(app).listReviews(book) }
            assertEquals("仅本机书评测试", privateReviews.reviews.single().content)
            assertEquals(2L, model.uiState.value.activeBookStatSummary.bookLocalSeconds)
            // Both sources intentionally overlap. Use the max per provenance, never sum them.
            runBlocking {
                val owner = readingStatsOwnerKey(server.url, "u")!!
                notes.recordReadingSeconds("bk_remote", 120, owner)
                notes.upsertWeReadBookStats("bk_remote", 1200, emptyMap(), owner)
            }
            // Positive control: the real cloud client is live and observes scoped shared-book reads.
            model.openDetail("bk_remote")
            until { requests.any { it.startsWith("GET /api/books/bk_remote/coread") } &&
                model.detailReviews.value.scope?.bookId == "bk_remote" && model.detailReviews.value.page != null &&
                model.uiState.value.activeBookStatSourceLabel == "本机及云端记录" }
            assertEquals(0, model.detailReviews.value.page!!.shortCount)
            assertEquals(3600L, model.uiState.value.activeBookStatSummary.bookLocalSeconds)
            assertEquals(1200L, model.uiState.value.activeBookStatSummary.bookWeReadSeconds)
            assertTrue(requests.joinToString("\n"), requests.none {
                it.contains(book.id) || it.contains("仅本机") || it.startsWith("POST ") || it.startsWith("PUT ") || it.startsWith("PATCH ")
            })
            val saved = runBlocking { LocalBookRepository(app).loadState() }
            assertEquals(9, saved.progressMap[book.id]?.charOffset)

            // Choosing the exact same bytes in the explicit public flow can publish a *separate*
            // edition. A failed POST doesn't fabricate a book, remove the draft or expose the private id.
            model.setShowUploadSheet(true)
            model.stageUploadFile(Uri.fromFile(file))
            until { model.uiState.value.stagedUploadMeta != null }
            model.publishUploadedBook("纸页之间", "林七", "文学", "", false)
            until { !model.uiState.value.isPublishingBook && requests.any { it.startsWith("POST /api/books ") } }
            assertEquals(2, model.uiState.value.books.size)
            assertEquals(Uri.fromFile(file), model.uiState.value.stagedUploadUri)
            assertTrue(model.uiState.value.showUploadSheet)
            acceptUpload.set(true)
            model.publishUploadedBook("纸页之间", "林七", "文学", "", false)
            until { model.uiState.value.catalogBooks.any { it.id == "bk_published" } &&
                !model.uiState.value.isPublishingBook }
            assertFalse(model.uiState.value.showUploadSheet)
            assertNull(model.uiState.value.stagedUploadUri)
            assertTrue(model.uiState.value.books.single { it.id == book.id }.isPrivateImport)
            assertTrue(requests.filter { it.startsWith("POST /api/books ") }.all {
                it.contains("filename=\"book.epub\"") && !it.contains(book.id)
            })
        } finally {
            model.viewModelScope.cancel()
            runBlocking { prefs.clearAuthSession() }
            server.close()
        }
    }
}
