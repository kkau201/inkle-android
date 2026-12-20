package com.kaylakautai.inkle.testing

import com.kaylakautai.inkle.model.AVATAR_URL
import com.kaylakautai.inkle.model.DISPLAY_NAME
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.model.StoredSession
import com.kaylakautai.inkle.model.QUOTE
import com.kaylakautai.inkle.model.READING_GOAL
import com.kaylakautai.inkle.model.REWARD
import com.kaylakautai.inkle.model.REWARD_YEAR
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.USER_ID
import com.kaylakautai.inkle.repo.FireRepository
import com.kaylakautai.inkle.repo.WriteResult
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.CompletableDeferred

/**
 * Mocked Firestore collections behind a real [FireRepository], so tests also cover how
 * documents are read and mapped. Change the properties to change what Firestore "holds".
 *
 * Writes are applied to [profile] and [books], so screens see them on their next read.
 */
class FakeFirestore(currentUserId: () -> String? = { TestData.UID }) {

    /**
     * Whether the device has a connection. Offline, writes still apply to [profile] and
     * [books] (Firestore's local cache) but report [WriteResult.SAVED_OFFLINE].
     */
    var online = true

    /** The users/{uid} document; null means it doesn't exist. */
    var profile: MUser? = TestData.profile

    /** Every book document for the user. */
    var books: List<MBook> = TestData.books

    /**
     * Stored fields of a book document that aren't part of [MBook] (e.g. legacy placeholders),
     * by book id. Read back as the snapshot's data. Fields removed by [bookFieldUpdates] are
     * removed here too.
     */
    val bookFields = mutableMapOf<String, Map<String, Any?>>()

    /** Every (bookId, fields) sent by updating a book document directly, in order. */
    val bookFieldUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()

    /** When set, updating a book document directly fails with it. */
    var bookFieldUpdateError: FirebaseFirestoreException? = null

    /** Fields an older version left on users/{uid}; nothing reads them. Removed by updates. */
    val legacyUserFields = mutableSetOf<String>()

    /** Every reading session for the user. */
    var sessions: List<MSession> = emptyList()

    /** When set, reading users fails with it. */
    var userError: FirebaseFirestoreException? = null

    /** When set, reading books fails with it. */
    var booksError: FirebaseFirestoreException? = null

    /** Every users/{uid} update written, in order. Successful ones are applied to [profile]. */
    val userUpdates = mutableListOf<Map<String, Any?>>()

    /** When set, updating users fails with it. */
    var userWriteError: FirebaseFirestoreException? = null

    /** When set, user updates stay in progress until it's completed, to test "while saving". */
    var pendingUserWrite: TaskCompletionSource<Void>? = null

    /** Book documents added through [FireRepository.addBook], in order. */
    val addedBooks = mutableListOf<Map<String, Any>>()

    /** Ids of book documents deleted through [FireRepository.deleteBooks], in order. */
    val deletedBookIds = mutableListOf<String>()

    /** Every (bookId, fields) sent to [FireRepository.updateBook], in order. */
    val bookUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()

    /** When set, [FireRepository.updateBook] fails with it. */
    var bookUpdateError: Exception? = null

    /**
     * When true, book updates stay in progress until [finishHeldBookUpdates], to test
     * "while saving" states.
     */
    var holdBookUpdates = false
    private var heldBookUpdates = CompletableDeferred<Unit>()

    /** Book ids whose delete fails, with the error to fail with. */
    val bookDeleteErrors = mutableMapOf<String, Exception>()

    /** When set, adding a book fails with it. */
    var bookAddError: Exception? = null

    val users = mockk<CollectionReference>()
    private val bookQuery = mockk<CollectionReference>()
    private val sessionQuery = mockk<CollectionReference>()

    private val userListeners = mutableListOf<Pair<String, EventListener<DocumentSnapshot>>>()
    private val bookListeners = mutableListOf<Pair<String, EventListener<QuerySnapshot>>>()

    /** How many snapshot listeners are attached to users and books right now. */
    val activeListeners get() = userListeners.size + bookListeners.size

    /**
     * Sends what Firestore now holds to every listener, as Firestore does when documents
     * change. Writes through this fake do it themselves, so only tests that change [profile] or
     * [books] directly need to call it. [fromCache] marks it as read from the device cache rather than the server.
     */
    fun pushChanges(fromCache: Boolean = false) {
        userListeners.toList().forEach { (uid, listener) ->
            listener.onEvent(
                userSnapshot(uid, profile?.takeIf { it.userId == uid }, legacyUserFields, fromCache),
                null
            )
        }
        bookListeners.toList().forEach { (uid, listener) ->
            listener.onEvent(booksSnapshot(uid, fromCache), null)
        }
    }

    /** Fails every listener with [error]; Firestore then stops them. */
    fun failListeners(error: FirebaseFirestoreException = unavailable()) {
        val failed = userListeners.map { it.second } + bookListeners.map { it.second }
        userListeners.clear()
        bookListeners.clear()
        failed.forEach { it.onEvent(null, error) }
    }

    private fun <T> MutableList<T>.register(entry: T): ListenerRegistration {
        add(entry)
        return mockk<ListenerRegistration>().also { every { it.remove() } answers { remove(entry) } }
    }

    private fun sessionsSnapshot(uid: String): QuerySnapshot =
        mockk<QuerySnapshot>().also { snapshot ->
            every { snapshot.documents } returns sessions.filter { it.userId == uid }.map(::sessionSnapshot)
        }

    private fun sessionSnapshot(session: MSession): DocumentSnapshot =
        mockk<DocumentSnapshot>().also { doc ->
            every { doc.id } returns session.id.orEmpty()
            every { doc.getString(StoredSession.USER_ID) } returns session.userId
            every { doc.getString(StoredSession.GOOGLE_BOOK_ID) } returns session.googleBookId
            every { doc.getString(StoredSession.TITLE) } returns session.title
            every { doc.getLong(StoredSession.PAGES) } returns session.pages?.toLong()
        every { doc.getLong(StoredSession.END_PAGE) } returns session.endPage?.toLong()
            every { doc.getString(StoredSession.NOTE) } returns session.note
            every { doc.getString(StoredSession.READ_ON) } returns session.readOn
            every { doc.getTimestamp(StoredSession.READ_AT) } returns session.readAt
        }

    private fun booksSnapshot(uid: String, fromCache: Boolean = false): QuerySnapshot =
        mockk<QuerySnapshot>().also { snapshot ->
            every { snapshot.documents } returns books.filter { it.userId == uid }
                .map { bookSnapshot(it, bookFields[it.id]) }
            every { snapshot.metadata } returns metadata(fromCache)
        }

    /**
     * The repository under test. A spy only so [FireRepository.updateBook] lands in [books]
     * instead; everything else is real, including adding and deleting books.
     */
    val repository: FireRepository = spyk(
        FireRepository(
            queryBook = bookQuery,
            queryUser = users,
            querySession = sessionQuery,
            currentUserId = currentUserId,
            hasConnection = { online }
        )
    )

    init {
        every { users.document(any()) } answers {
            val uid = firstArg<String>()
            mockk<DocumentReference>().also { ref ->
                every { ref.get(any<Source>()) } answers {
                    userError?.let { Tasks.forException(it) }
                        ?: Tasks.forResult(
                            userSnapshot(uid, profile?.takeIf { it.userId == uid }, legacyUserFields)
                        )
                }
                every { ref.addSnapshotListener(any<EventListener<DocumentSnapshot>>()) } answers {
                    userListeners.register(uid to firstArg())
                }
                every { ref.update(any<Map<String, Any>>()) } answers {
                    val updates = firstArg<Map<String, Any?>>()
                    userUpdates += updates
                    userWriteError?.let { return@answers Tasks.forException<Void>(it) }
                    profile = profile?.withUpdates(updates)
                    legacyUserFields -= updates.keys
                    pushChanges()
                    pendingUserWrite?.task ?: Tasks.forResult<Void>(null)
                }
            }
        }
        coEvery { repository.updateBook(any(), any()) } coAnswers {
            val id = firstArg<String>()
            val updates = secondArg<Map<String, Any?>>()
            bookUpdates += id to updates
            if (!online) {
                // Firestore applies it locally and syncs later.
                books = books.map { if (it.id == id) it.withUpdates(updates) else it }
                pushChanges()
                return@coAnswers WriteResult.SAVED_OFFLINE
            }
            if (holdBookUpdates) heldBookUpdates.await()
            bookUpdateError?.let { throw it }
            books = books.map { if (it.id == id) it.withUpdates(updates) else it }
            pushChanges()
            WriteResult.SAVED
        }
        every { bookQuery.add(any()) } answers {
            @Suppress("UNCHECKED_CAST")
            val doc = firstArg<Any>() as Map<String, Any>
            addedBooks += doc
            bookAddError?.let { return@answers immediateTask<DocumentReference>(error = it) }
            books = books + doc.toBook(id = "added-${addedBooks.size}")
            pushChanges()
            immediateTask(result = mockk<DocumentReference>())
        }
        every { bookQuery.document(any()) } answers {
            val docId = firstArg<String>()
            val ref = mockk<DocumentReference>()
            every { ref.delete() } answers { deleteBook(docId) }
            every { ref.update(any<Map<String, Any>>()) } answers {
                val updates = firstArg<Map<String, Any?>>()
                bookFieldUpdates += docId to updates
                bookFieldUpdateError?.let { return@answers Tasks.forException<Void>(it) }
                bookFields[docId] = bookFields[docId].orEmpty() - updates.keys
                pushChanges()
                Tasks.forResult<Void>(null)
            }
            ref
        }
        every { sessionQuery.whereEqualTo(StoredSession.USER_ID, any()) } answers {
            val uid = secondArg<String>()
            mockk<Query>().also { query ->
                every { query.get(any<Source>()) } answers {
                    Tasks.forResult(sessionsSnapshot(uid))
                }
                every { query.addSnapshotListener(any<EventListener<QuerySnapshot>>()) } returns mockk(relaxed = true)
            }
        }
        every { bookQuery.whereEqualTo(StoredBook.USER_ID, any()) } answers {
            val uid = secondArg<String>()
            mockk<Query>().also { query ->
                every { query.get(any<Source>()) } answers {
                    booksError?.let { Tasks.forException(it) } ?: Tasks.forResult(booksSnapshot(uid))
                }
                every { query.addSnapshotListener(any<EventListener<QuerySnapshot>>()) } answers {
                    bookListeners.register(uid to firstArg())
                }
            }
        }
    }

    /** Lets book updates held by [holdBookUpdates] finish. */
    fun finishHeldBookUpdates() {
        heldBookUpdates.complete(Unit)
        heldBookUpdates = CompletableDeferred()
    }

    private fun deleteBook(docId: String): Task<Void> {
        deletedBookIds += docId
        bookDeleteErrors[docId]?.let { return immediateTask(error = it) }
        books = books.filterNot { it.id == docId }
        pushChanges()
        return immediateTask()
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        private fun Map<String, Any>.toBook(id: String) = MBook(
            id = id,
            title = this[StoredBook.TITLE] as String?,
            authors = this[StoredBook.AUTHORS] as List<String>?,
            pageCount = this[StoredBook.PAGE_COUNT] as Int?,
            currentPage = this[StoredBook.CURRENT_PAGE] as Int?,
            userId = this[StoredBook.USER_ID] as String?,
            googleBookId = this[StoredBook.GOOGLE_BOOK_ID] as String?,
            startedReading = this[StoredBook.STARTED_READING] as Timestamp?,
            finishedReading = this[StoredBook.FINISHED_READING] as Timestamp?,
            finishedOn = this[StoredBook.FINISHED_ON] as String?,
            didNotFinish = this[StoredBook.DID_NOT_FINISH] == true
        )

        /** Applies only the fields sent; like FireRepository.updateBook, null or blank clears. */
        private fun MBook.withUpdates(updates: Map<String, Any?>): MBook {
            fun <T> field(key: String, current: T?): T? {
                if (key !in updates) return current
                @Suppress("UNCHECKED_CAST")
                return (updates[key] as T?)?.takeUnless { it is String && it.isBlank() }
            }
            return copy(
                currentPage = field(StoredBook.CURRENT_PAGE, currentPage),
                notes = field(StoredBook.NOTES, notes),
                rating = field(StoredBook.RATING, rating),
                startedReading = field(StoredBook.STARTED_READING, startedReading),
                finishedReading = field(StoredBook.FINISHED_READING, finishedReading),
                finishedOn = field(StoredBook.FINISHED_ON, finishedOn),
                didNotFinish = if (StoredBook.DID_NOT_FINISH in updates) {
                    updates[StoredBook.DID_NOT_FINISH] == true
                } else {
                    didNotFinish
                }
            )
        }

        /** As Firestore applies it: fields sent are set, and FieldValue.delete() removes one. */
        private fun MUser.withUpdates(updates: Map<String, Any?>) = copy(
            displayName = updates[DISPLAY_NAME] as? String ?: displayName,
            quote = updates[QUOTE] as? String ?: quote,
            avatarUrl = updates[AVATAR_URL] as? String ?: avatarUrl,
            readingGoal = (updates[READING_GOAL] as? Number)?.toInt() ?: readingGoal,
            reward = if (REWARD in updates) updates[REWARD] as? String else reward,
            rewardYear = if (REWARD_YEAR in updates) {
                (updates[REWARD_YEAR] as? Number)?.toInt()
            } else {
                rewardYear
            }
        )

        fun unavailable(message: String = "Firestore unavailable") =
            FirebaseFirestoreException(message, FirebaseFirestoreException.Code.UNAVAILABLE)

        private fun metadata(fromCache: Boolean): SnapshotMetadata =
            mockk<SnapshotMetadata>().also { every { it.isFromCache } returns fromCache }

        private fun userSnapshot(
            uid: String,
            user: MUser?,
            legacyFields: Set<String>,
            fromCache: Boolean = false
        ): DocumentSnapshot =
            mockk<DocumentSnapshot>().also { doc ->
                every { doc.exists() } returns (user != null)
                every { doc.metadata } returns metadata(fromCache)
                if (user == null) return@also
                every { doc.id } returns uid
                every { doc.contains(any<String>()) } answers { firstArg<String>() in legacyFields }
                every { doc.get(USER_ID) } returns user.userId
                every { doc.get(DISPLAY_NAME) } returns user.displayName
                every { doc.get(AVATAR_URL) } returns user.avatarUrl
                every { doc.get(QUOTE) } returns user.quote
                every { doc.get(READING_GOAL) } returns user.readingGoal.toLong()
                every { doc.get(REWARD) } returns user.reward
                every { doc.get(REWARD_YEAR) } returns user.rewardYear?.toLong()
            }

        private fun bookSnapshot(book: MBook, fields: Map<String, Any?>?): DocumentSnapshot =
            mockk<DocumentSnapshot>().also { doc ->
                every { doc.id } returns book.id!!
                every { doc.data } returns fields
                every { doc.get(StoredBook.AUTHORS) } returns book.authors
                every { doc.getString(StoredBook.TITLE) } returns book.title
                every { doc.getString(StoredBook.NOTES) } returns book.notes
                every { doc.getString(StoredBook.FINISHED_ON) } returns book.finishedOn
                every { doc.getString(StoredBook.USER_ID) } returns book.userId
                every { doc.getString(StoredBook.GOOGLE_BOOK_ID) } returns book.googleBookId
                every { doc.getLong(StoredBook.PAGE_COUNT) } returns book.pageCount?.toLong()
                every { doc.getLong(StoredBook.CURRENT_PAGE) } returns book.currentPage?.toLong()
                every { doc.getDouble(StoredBook.RATING) } returns book.rating
                every { doc.getTimestamp(StoredBook.STARTED_READING) } returns book.startedReading
                every { doc.getTimestamp(StoredBook.FINISHED_READING) } returns book.finishedReading
                every { doc.getBoolean(StoredBook.DID_NOT_FINISH) } returns true.takeIf { book.didNotFinish }
            }
    }
}
