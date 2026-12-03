package com.kaylakautai.inkle.ui.session.catchup

import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.UnsupportedUserLocationException
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirebaseRecapGeneratorTest {

    private val generator = FirebaseRecapGenerator()

    @Test
    fun isRetryable_highDemandServerException_returnsTrue() {
        val e = mockk<ServerException> {
            every { message } returns "This model is currently experiencing high demand. Spikes in demand are usually temporary. Please try again later."
        }
        assertTrue(generator.isRetryable(e))
    }

    @Test
    fun isRetryable_transientServerErrors_returnsTrue() {
        val messages = listOf(
            "503 Service Unavailable",
            "500 Internal Server Error",
            "502 Bad Gateway",
            "504 Gateway Timeout",
            "429 Too Many Requests",
            "The service is temporarily overloaded. Please try again later.",
            "Resource exhausted, rate limit hit"
        )

        for (msg in messages) {
            val e = mockk<ServerException> {
                every { message } returns msg
            }
            assertTrue("Expected '$msg' to be retryable", generator.isRetryable(e))
        }
    }

    @Test
    fun isRetryable_requestTimeoutException_returnsTrue() {
        val e = mockk<RequestTimeoutException>()
        assertTrue(generator.isRetryable(e))
    }

    @Test
    fun isRetryable_nonTransientServerErrors_returnsFalse() {
        val messages = listOf(
            "AppCheck token failed: 403 Forbidden",
            "App Check verification failed",
            "Quota exceeded for project",
            "API key not valid",
            "Permission denied for resource",
            "403 Forbidden",
            "401 Unauthorized",
            "404 Not Found: URL not found",
            "400 Bad Request: Invalid argument"
        )

        for (msg in messages) {
            val e = mockk<ServerException> {
                every { message } returns msg
            }
            assertFalse("Expected '$msg' NOT to be retryable", generator.isRetryable(e))
        }
    }

    @Test
    fun isRetryable_otherFirebaseAIErrors_returnsFalse() {
        assertFalse(generator.isRetryable(mockk<QuotaExceededException>()))
        assertFalse(generator.isRetryable(mockk<InvalidAPIKeyException>()))
        assertFalse(generator.isRetryable(mockk<PromptBlockedException>()))
        assertFalse(generator.isRetryable(mockk<UnsupportedUserLocationException>()))
        assertFalse(generator.isRetryable(mockk<APINotConfiguredException>()))
        assertFalse(generator.isRetryable(mockk<ServiceDisabledException>()))
    }

    @Test
    fun isRetryable_generalExceptions_returnsFalse() {
        assertFalse(generator.isRetryable(IllegalStateException("Something went wrong")))
        assertFalse(generator.isRetryable(NullPointerException()))
    }
}
