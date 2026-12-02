package com.kaylakautai.inkle.repo

import android.content.Context
import com.kaylakautai.inkle.common.ErrorType
import com.kaylakautai.inkle.data.RemoteResult
import com.kaylakautai.inkle.model.MBook
import com.kaylakautai.inkle.network.BookApi
import com.kaylakautai.inkle.network.CacheForOfflineInterceptor
import com.kaylakautai.inkle.network.NetworkInterceptor
import com.kaylakautai.inkle.network.booksJson
import com.kaylakautai.inkle.utils.hasInternet
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/**
 * [BookRepository] over a real [BookApi] pointed at a local server. The Retrofit and OkHttp setup
 * mirrors AppModule.provideBookApi, except the API-key interceptor (it needs the app's signing
 * certificate, which a JVM test doesn't have).
 */
class BookRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val context = mockk<Context>()
    private var online = true
    private lateinit var repository: BookRepository

    @Before
    fun setUp() {
        mockkStatic("com.kaylakautai.inkle.utils.ContextExtensionsKt")
        every { context.hasInternet() } answers { online }
        server.start()

        val client = OkHttpClient.Builder()
            .cache(Cache(folder.newFolder("google_books"), 10L * 1024 * 1024))
            .addInterceptor(NetworkInterceptor(context))
            .addNetworkInterceptor(CacheForOfflineInterceptor())
            .build()
        val api: BookApi = Retrofit.Builder()
            .baseUrl(server.url("/books/v1/").toString())
            .addConverterFactory(booksJson.asConverterFactory("application/json".toMediaType()))
            .client(client)
            .build()
            .create()
        repository = BookRepository(api)
    }

    @After
    fun tearDown() {
        server.close()
        unmockkStatic("com.kaylakautai.inkle.utils.ContextExtensionsKt")
    }

    private fun search(query: String): List<RemoteResult<List<MBook>>> =
        runBlocking { repository.getBooksByQuery(query).toList() }

    private fun bookInfo(bookId: String): List<RemoteResult<MBook>> =
        runBlocking { repository.getBookInfo(bookId).toList() }

    private fun json(body: String) = MockResponse.Builder()
        .body(body)
        .addHeader("Content-Type", "application/json")
        .build()

    private fun errorOf(states: List<RemoteResult<*>>): Throwable? =
        (states.last() as RemoteResult.Error).exception

    @Test
    fun search_mapsVolumesToBooks_andAsksTheVolumesEndpoint() {
        server.enqueue(json(SEARCH_SAPIENS))

        val states = search("sapiens")

        assertEquals(RemoteResult.Loading, states.first())
        assertEquals(RemoteResult.Success(listOf(SAPIENS)), states.last())
        assertEquals("/books/v1/volumes?q=sapiens", server.takeRequest().target)
    }

    @Test
    fun search_noMatches_isAnEmptyListNotAnError() {
        server.enqueue(json("""{"kind": "books#volumes", "totalItems": 0}"""))

        assertEquals(RemoteResult.Success(emptyList<MBook>()), search("zzzz").last())
    }

    @Test
    fun search_serverError_emitsServiceException() {
        server.enqueue(MockResponse.Builder().code(500).build())

        assertTrue(errorOf(search("sapiens")) is ErrorType.ServiceException)
    }

    @Test
    fun search_clientError_emitsDataRequestException() {
        server.enqueue(MockResponse.Builder().code(400).build())

        assertTrue(errorOf(search("sapiens")) is ErrorType.DataRequestException)
    }

    @Test
    fun bookInfo_mapsTheVolume_andAsksItsIdEndpoint() {
        server.enqueue(json(SINGLE_EMMA))

        val states = bookInfo("gb-emma")

        assertEquals(RemoteResult.Success(EMMA), states.last())
        assertEquals("/books/v1/volumes/gb-emma", server.takeRequest().target)
    }

    @Test
    fun bookInfo_unknownVolume_emitsDataRequestException() {
        server.enqueue(MockResponse.Builder().code(404).build())

        assertTrue(errorOf(bookInfo("gb-missing")) is ErrorType.DataRequestException)
    }

    @Test
    fun search_offline_forAQueryLoadedBefore_isServedFromTheCache() {
        server.enqueue(json(SEARCH_SAPIENS))
        search("sapiens")

        online = false

        assertEquals(RemoteResult.Success(listOf(SAPIENS)), search("sapiens").last())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun bookInfo_offline_forABookLoadedBefore_isServedFromTheCache() {
        server.enqueue(json(SINGLE_EMMA))
        bookInfo("gb-emma")

        online = false

        assertEquals(RemoteResult.Success(EMMA), bookInfo("gb-emma").last())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun search_offline_forAQueryNeverLoaded_emitsNoInternet() {
        server.enqueue(json(SEARCH_SAPIENS))
        search("sapiens")

        online = false

        assertEquals(ErrorType.NoInternetException, errorOf(search("emma")))
    }

    private companion object {
        val SAPIENS = MBook(
            googleBookId = "gb-sapiens",
            title = "Sapiens",
            authors = listOf("Yuval Noah Harari"),
            imgUrl = "https://books.google.com/books/content?id=gb-sapiens",
            pageCount = 464
        )

        val EMMA = MBook(
            googleBookId = "gb-emma",
            title = "Emma",
            pubDate = "1815",
            genres = listOf("Fiction")
        )

        const val SEARCH_SAPIENS = """
            {
              "kind": "books#volumes",
              "totalItems": 1,
              "items": [
                {
                  "id": "gb-sapiens",
                  "volumeInfo": {
                    "title": "Sapiens",
                    "authors": ["Yuval Noah Harari"],
                    "pageCount": 464,
                    "imageLinks": {"thumbnail": "http://books.google.com/books/content?id=gb-sapiens"}
                  }
                }
              ]
            }
        """

        const val SINGLE_EMMA = """
            {
              "id": "gb-emma",
              "volumeInfo": {"title": "Emma", "publishedDate": "1815", "categories": ["Fiction"]}
            }
        """
    }
}
