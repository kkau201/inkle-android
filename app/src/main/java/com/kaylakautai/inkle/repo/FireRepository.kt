package com.kaylakautai.inkle.repo

import android.util.Log
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.model.MSession
import com.kaylakautai.inkle.model.MUser
import com.kaylakautai.inkle.model.StoredBook
import com.kaylakautai.inkle.model.StoredSession
import com.kaylakautai.inkle.model.invalidStoredBookFields
import com.kaylakautai.inkle.model.newestFirst
import com.kaylakautai.inkle.model.toModel
import com.kaylakautai.inkle.model.toSession
import com.kaylakautai.inkle.model.toStoredDocument
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SnapshotMetadata
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * The profile, for screens that can't work without one. Throws if the read failed, and also if
 * there is no profile document (which [FireRepository.fetchUser] reports as a null success).
 */
fun Result<MUser?>.getProfileOrThrow(): MUser =
    getOrThrow() ?: throw IllegalStateException("No profile document for this user")

/** Where a book's reader has got to, saved alongside a session change. A null [page] removes it. */
data class PageUpdate(val bookId: String, val page: Int?)

class FireRepository @Inject constructor(
    private val queryBook: CollectionReference,
    private val queryUser: CollectionReference,
    private val querySession: CollectionReference,
    /** The signed-in user's uid (from AuthRepository), or null. */
    private val currentUserId: () -> String?,
    /** Whether the device has a connection right now. */
    private val hasConnection: () -> Boolean = { true },
) {

    fun isOnline(): Boolean = hasConnection()

    /**
     * Offline, read straight from the device cache. The default source would first wait
     * several seconds for the server before falling back to it.
     */
    private fun readSource(): Source = if (isOnline()) Source.DEFAULT else Source.CACHE

    companion object {
        const val USERS_COLLECTION = "users"
        const val BOOKS_COLLECTION = "books"
        const val SESSIONS_COLLECTION = "sessions"
        private const val TAG = "FireRepository"

        /** User fields an older version wrote and nothing reads any more. */
        private val UNUSED_USER_FIELDS = listOf("profession", "profile_color")
    }

    val user: StateFlow<MUser?>
        field = MutableStateFlow<MUser?>(null)

    val savedBooks: StateFlow<List<MBook>>
        field = MutableStateFlow<List<MBook>>(emptyList())

    /** The user's reading sessions, newest first. */
    val sessions: StateFlow<List<MSession>>
        field = MutableStateFlow<List<MSession>>(emptyList())

    private var listeningFor: String? = null
    private val listeners = mutableListOf<ListenerRegistration>()

    /**
     * Keeps [user], [savedBooks] and [sessions] up to date as the documents change, including
     * from another device, until [clearUserData]. Calling it again for the same user does nothing.
     */
    fun startListening(userId: String) {
        if (listeningFor == userId) return
        stopListening()
        listeningFor = userId
        listeners += queryUser.document(userId).addSnapshotListener { snapshot, e ->
            if (e != null) onListenerFailed("User", e)
            if (snapshot == null || snapshot.metadata.isIncomplete()) return@addSnapshotListener
            // Only a confirmed missing document clears the profile, as in fetchUser.
            if (!snapshot.exists() && snapshot.metadata.isFromCache) return@addSnapshotListener
            user.value = snapshot.takeIf { it.exists() }?.toModel()
        }
        listeners += queryBook.whereEqualTo(StoredBook.USER_ID, userId).addSnapshotListener { snapshot, e ->
            if (e != null) onListenerFailed("Books", e)
            if (snapshot == null || snapshot.metadata.isIncomplete()) return@addSnapshotListener
            savedBooks.value = snapshot.documents.map { it.toStoredBook() }
        }
        listeners += querySession.whereEqualTo(StoredSession.USER_ID, userId).addSnapshotListener { snapshot, e ->
            if (e != null) onListenerFailed("Sessions", e)
            if (snapshot == null || snapshot.metadata.isIncomplete()) return@addSnapshotListener
            sessions.value = snapshot.documents.map { it.toSession() }.newestFirst()
        }
    }

    /**
     * Online, a snapshot served from the cache before the server answers may hold only the
     * documents this device happened to cache, so wait for the server's. Offline, the cache
     * is all there is.
     */
    private fun SnapshotMetadata.isIncomplete(): Boolean = isFromCache && isOnline()

    /** Firestore stops a listener after an error, so the next [startListening] attaches afresh. */
    private fun onListenerFailed(what: String, e: Exception) {
        Log.w(TAG, "$what listener failed", e)
        listeningFor = null
    }

    private fun stopListening() {
        listeners.forEach { it.remove() }
        listeners.clear()
        listeningFor = null
    }

    /**
     * Drops everything cached for the signed-in user. This repository is a singleton, so call
     * this on sign-out or the next user to sign in on the device would briefly see this data.
     */
    fun clearUserData() {
        stopListening()
        migratedUserId = null
        user.value = null
        savedBooks.value = emptyList()
        sessions.value = emptyList()
    }

    private val migrationLock = Mutex()

    /** The user whose [migrateUserData] has completed, so it doesn't run again for them. */
    private var migratedUserId: String? = null

    /**
     * One-time repair of data saved by older versions of the app: removes the book fields
     * firestore.rules would reject (see [invalidStoredBookFields]) and the user fields the app no
     * longer uses. Waits for each write. Failures are logged and the rest still runs; nothing is
     * shown to the user, and this never throws except for cancellation.
     *
     * Skipped while offline, and not marked done, so it runs after the connection returns. If any
     * part fails it isn't marked done either, so the next call tries again.
     */
    suspend fun migrateUserData(userId: String) {
        migrationLock.withLock {
            if (migratedUserId == userId || !isOnline()) return
            val booksDone = migrateBooks(userId)
            val userDone = migrateUser(userId)
            if (booksDone && userDone) migratedUserId = userId
        }
    }

    /** Returns false if anything failed. */
    private suspend fun migrateBooks(userId: String): Boolean {
        val books = try {
            queryBook.whereEqualTo(StoredBook.USER_ID, userId).get(readSource()).await().documents
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't read books to migrate", e)
            return false
        }
        var allDone = true
        for (book in books) {
            val invalid = invalidStoredBookFields(book.data.orEmpty())
            if (invalid.isEmpty()) continue
            try {
                queryBook.document(book.id)
                    .update(invalid.associateWith { FieldValue.delete() })
                    .awaitWrite(isOnline())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't migrate book ${book.id}", e)
                allDone = false
            }
        }
        return allDone
    }

    /** Returns false if anything failed. */
    private suspend fun migrateUser(userId: String): Boolean = try {
        val document = queryUser.document(userId).get(readSource()).await()
        val unused = UNUSED_USER_FIELDS.filter { document.contains(it) }
        if (unused.isNotEmpty()) {
            queryUser.document(userId)
                .update(unused.associateWith { FieldValue.delete() })
                .awaitWrite(isOnline())
        }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't migrate user $userId", e)
        false
    }

    /*
     * Two ways in, with different jobs. The snapshot listeners ([startListening]) keep [user],
     * [savedBooks] and [sessions] current, and are what shows the result of a write. The
     * fetch* functions below are for a screen's first load: they report a failure to the caller
     * and fill the flows before the server's first snapshot arrives. Don't re-fetch after a
     * write; the listener already delivers it, offline too.
     */

    /** The user's profile, or null if there is none. A failed read is a failure result. */
    suspend fun fetchUser(userId: String?): Result<MUser?> {
        val result = getUserDetailsFromDatabase(userId)

        // A failed read says nothing about the profile, so keep the last one rather than
        // blanking every screen showing it. A missing document (no error) does clear it.
        result.onSuccess { profile -> user.update { profile } }

        return result
    }

    suspend fun fetchSavedBooksByUser(): Result<List<MBook>> {
        val userId = currentUserId() ?: user.value?.userId
        if (userId.isNullOrBlank()) {
            savedBooks.update { emptyList() }
            return Result.success(emptyList())
        }
        return fetchSavedBooksByUser(userId)
    }

    suspend fun fetchSavedBooksByUser(userId: String): Result<List<MBook>> {
        val result = getAllBooksFromDatabase(userId)
            .map { books -> books.filter { it.userId == userId } }
        // A failed read leaves the shelf empty until the listener or a retry fills it.
        savedBooks.update { result.getOrNull().orEmpty() }
        return result
    }

    private suspend fun getAllBooksFromDatabase(userId: String): Result<List<MBook>> {
        return try {
            Result.success(
                queryBook
                    .whereEqualTo(StoredBook.USER_ID, userId)
                    .get(readSource())
                    .await()
                    .documents
                    .map { it.toStoredBook() }
            )
        } catch (e: FirebaseFirestoreException) {
            Result.failure(e)
        }
    }

    private fun DocumentSnapshot.toStoredBook(): MBook {
        val authorList = (get(StoredBook.AUTHORS) as? List<*>)?.filterIsInstance<String>()
        return MBook(
            id = id,
            title = getString(StoredBook.TITLE),
            authors = authorList,
            pageCount = getLong(StoredBook.PAGE_COUNT)?.toInt(),
            currentPage = getLong(StoredBook.CURRENT_PAGE)?.toInt(),
            notes = getString(StoredBook.NOTES),
            rating = getDouble(StoredBook.RATING),
            startedReading = getTimestamp(StoredBook.STARTED_READING),
            finishedReading = getTimestamp(StoredBook.FINISHED_READING),
            finishedOn = getString(StoredBook.FINISHED_ON),
            didNotFinish = getBoolean(StoredBook.DID_NOT_FINISH) == true,
            userId = getString(StoredBook.USER_ID),
            googleBookId = getString(StoredBook.GOOGLE_BOOK_ID)
        )
    }

    private suspend fun getUserDetailsFromDatabase(currentUserId: String?): Result<MUser?> {
        return try {
            // User documents are keyed by the Firebase Auth uid: users/{uid}.
            val userDocument = currentUserId
                ?.let { queryUser.document(it).get(readSource()).await() }
                ?.takeIf { it.exists() }
            Result.success(userDocument?.toModel())
        } catch (e: FirebaseFirestoreException) {
            Result.failure(e)
        }
    }

    suspend fun fetchSessions(userId: String): List<MSession> {
        val fetched = querySession
            .whereEqualTo(StoredSession.USER_ID, userId)
            .get(readSource())
            .await()
            .documents
            .map { it.toSession() }
            .newestFirst()
        sessions.value = fetched
        return fetched
    }

    /**
     * Adds [session] and, in the same batch, moves its book to [page] (see [PageUpdate]). Both
     * are saved or neither is, so the journal and the book's progress can't disagree.
     * Throws if the server rejects it.
     */
    suspend fun logSession(session: MSession, page: PageUpdate?): WriteResult {
        val batch = querySession.firestore.batch()
        batch.set(querySession.document(), session.toStoredDocument())
        page?.let { batch.setPage(it) }
        return batch.commit().awaitWrite(isOnline())
    }

    /**
     * Deletes the session and, in the same batch, moves its book back to [page] if given.
     * Throws if the server rejects it.
     */
    suspend fun deleteSession(sessionId: String, page: PageUpdate? = null): WriteResult {
        val batch = querySession.firestore.batch()
        batch.delete(querySession.document(sessionId))
        page?.let { batch.setPage(it) }
        return batch.commit().awaitWrite(isOnline())
    }

    private fun WriteBatch.setPage(change: PageUpdate) {
        val book = querySession.firestore.collection(BOOKS_COLLECTION).document(change.bookId)
        // Optional fields are removed rather than stored empty (firestore.rules).
        update(book, StoredBook.CURRENT_PAGE, change.page?.takeIf { it > 0 } ?: FieldValue.delete())
    }

    /**
     * Updates fields of a book; a null or blank value removes the field (optional fields must be
     * absent rather than empty). Throws if the server rejects it.
     */
    suspend fun updateBook(bookId: String, bookUpdates: Map<String, Any?>): WriteResult {
        val updates = bookUpdates.mapValues { (_, value) ->
            when (value) {
                null -> FieldValue.delete()
                is String if value.isBlank() -> FieldValue.delete()
                else -> value
            }
        }
        return queryBook.document(bookId).update(updates).awaitWrite(isOnline())
    }

    /** Saves [book] as a new document. Throws if the server rejects it. */
    suspend fun addBook(book: MBook): WriteResult =
        queryBook.add(book.toStoredDocument()).awaitWrite(isOnline())

    /**
     * Deletes every book in [bookIds]. All are attempted even if one fails, then this throws the
     * first failure. Returns [WriteResult.SAVED_OFFLINE] if any delete was only saved locally.
     */
    suspend fun deleteBooks(bookIds: List<String>): WriteResult {
        val online = isOnline()
        val outcomes = coroutineScope {
            bookIds.distinct().map { id ->
                async {
                    try {
                        Result.success(queryBook.document(id).delete().awaitWrite(online))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
        }
        outcomes.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        return if (outcomes.any { it.getOrNull() == WriteResult.SAVED_OFFLINE }) {
            WriteResult.SAVED_OFFLINE
        } else {
            WriteResult.SAVED
        }
    }

    /**
     * Updates fields of users/{userId}; a null value removes the field (as optional fields
     * must be absent rather than null). Throws if the server rejects it.
     */
    suspend fun updateUser(userId: String, userUpdates: Map<String, Any?>): WriteResult {
        val updates = userUpdates.mapValues { (_, value) -> value ?: FieldValue.delete() }
        return queryUser.document(userId).update(updates).awaitWrite(isOnline())
    }
}