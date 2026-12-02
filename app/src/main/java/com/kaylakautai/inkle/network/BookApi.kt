package com.kaylakautai.inkle.network

import com.kaylakautai.inkle.network.dto.Book
import com.kaylakautai.inkle.network.dto.Item
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import javax.inject.Singleton

@Singleton
interface BookApi {
    @GET("volumes")
    suspend fun getBooksByQuery(@Query("q") query: String): Book

    @GET("volumes/{bookId}")
    suspend fun getBookById(@Path("bookId") bookId: String): Item

}