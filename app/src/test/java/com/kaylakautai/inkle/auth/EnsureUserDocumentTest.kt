package com.kaylakautai.inkle.auth

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * [AuthRepository.ensureUserDocument] is the interface's default method, exercised through
 * [FakeAuthRepository], which only overrides the Firestore calls it depends on.
 */
class EnsureUserDocumentTest {

    private val repository = FakeAuthRepository()
    private val newUser = AuthUser(uid = "uid-new", displayName = "Jane Austen", email = "jane@example.com")

    @Test
    fun missingProfile_isCreatedWithTheAccountsDisplayName() = runTest {
        val created = repository.ensureUserDocument(newUser)

        assertTrue(created)
        assertEquals(listOf("uid-new" to "Jane Austen"), repository.createdUserDocuments)
    }

    @Test
    fun existingProfile_isLeftAlone() = runTest {
        repository.existingUserDocuments += "uid-new"

        val created = repository.ensureUserDocument(newUser)

        assertFalse(created)
        assertTrue(repository.createdUserDocuments.isEmpty())
    }

    @Test
    fun failedCreate_throws_andASecondCallRepairsIt() = runTest {
        repository.createDocumentError = IOException("offline")
        val failure = runCatching { repository.ensureUserDocument(newUser) }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue(repository.createdUserDocuments.isEmpty())

        repository.createDocumentError = null
        assertTrue(repository.ensureUserDocument(newUser))

        assertEquals(listOf("uid-new" to "Jane Austen"), repository.createdUserDocuments)
    }
}
