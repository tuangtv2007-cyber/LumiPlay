package com.personal.vsmovtv.data.api

import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializer
import com.personal.vsmovtv.data.model.MovieDetailResponse
import com.personal.vsmovtv.data.model.MovieListResponse
import com.personal.vsmovtv.data.model.TaxonomyListResponse
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface VsmovApi {

    @GET("api/danh-sach/{slug}")
    suspend fun getMovieList(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1
    ): MovieListResponse

    @GET("api/the-loai")
    suspend fun getCategories(): TaxonomyListResponse

    @GET("api/the-loai/{slug}")
    suspend fun getMoviesByCategory(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1
    ): MovieListResponse

    @GET("api/quoc-gia")
    suspend fun getCountries(): TaxonomyListResponse

    @GET("api/quoc-gia/{slug}")
    suspend fun getMoviesByCountry(
        @Path("slug") slug: String,
        @Query("page") page: Int = 1
    ): MovieListResponse

    @GET("api/tim-kiem")
    suspend fun searchMovies(
        @Query("keyword") keyword: String,
        @Query("page") page: Int = 1
    ): MovieListResponse

    @GET("api/phim/{slug}")
    suspend fun getMovieDetail(
        @Path("slug") slug: String
    ): MovieDetailResponse

    companion object {
        @Volatile
        var BASE_URL: String = "https://vsmov.com/"
            private set

        @Volatile
        var dohEnabled: Boolean = true

        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

        private val dohDns: DnsOverHttps by lazy {
            val bootstrapClient = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(4, TimeUnit.SECONDS)
                .build()
            DnsOverHttps.Builder()
                .client(bootstrapClient)
                .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("1.0.0.1"),
                    InetAddress.getByName("8.8.8.8"),
                    InetAddress.getByName("8.8.4.4")
                )
                .build()
        }

        val okHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        if (dohEnabled) {
                            try {
                                val resolved = dohDns.lookup(hostname)
                                if (resolved.isNotEmpty()) return resolved
                            } catch (_: Exception) {
                                // Fallback to system DNS
                            }
                        }
                        return Dns.SYSTEM.lookup(hostname)
                    }
                })
                .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val req = chain.request().newBuilder()
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/json, text/plain, */*")
                        .build()
                    chain.proceed(req)
                }
                .build()
        }

        @Volatile
        private var cachedApi: VsmovApi? = null

        val instance: VsmovApi
            get() = cachedApi ?: synchronized(this) {
                cachedApi ?: buildApi(BASE_URL).also { cachedApi = it }
            }

        fun updateBaseUrl(newUrl: String) {
            synchronized(this) {
                BASE_URL = newUrl
                cachedApi = buildApi(newUrl)
            }
        }

        private val lenientGson by lazy {
            GsonBuilder()
                .registerTypeAdapter(
                    String::class.java,
                    JsonDeserializer { json, _, _ ->
                        if (json != null && json.isJsonPrimitive) json.asString else ""
                    }
                )
                .create()
        }

        private fun buildApi(url: String): VsmovApi {
            return Retrofit.Builder()
                .baseUrl(url)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(lenientGson))
                .build()
                .create(VsmovApi::class.java)
        }
    }
}
