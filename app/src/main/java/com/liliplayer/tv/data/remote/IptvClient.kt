package com.liliplayer.tv.data.remote

import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Streaming
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

interface IptvApi {
    @GET
    suspend fun json(@Url url: String): Any

    @Streaming
    @GET
    suspend fun file(@Url url: String): ResponseBody
}

class IptvClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", "LiLiPlayer/0.2").build())
        }
        .build()

    val api: IptvApi = Retrofit.Builder()
        .baseUrl("http://localhost/")
        .client(http)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(IptvApi::class.java)
}
