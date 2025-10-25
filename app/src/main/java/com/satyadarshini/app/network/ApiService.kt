package com.satyadarshini.app.network

import retrofit2.Response
import retrofit2.http.*

/**
 * API Service interface for backend communication
 */
interface ApiService {
    
    @POST("check")
    @FormUrlEncoded
    suspend fun checkUrl(
        @Field("url") url: String
    ): Response<UrlCheckResponse>
    
    // Direct URL status check using HTTPStatus.io API
    @GET("https://httpstatus.io/api/v1/status")
    suspend fun checkUrlStatus(
        @Query("url") url: String
    ): Response<HttpStatusResponse>
    
    @POST("verify_news")
    @FormUrlEncoded
    suspend fun verifyNews(
        @Field("news_statement") newsText: String
    ): Response<NewsVerificationResponse>
    
    @POST("verify_ad")
    @FormUrlEncoded
    suspend fun verifyAdvertisement(
        @Field("ad_text") adText: String
    ): Response<AdVerificationResponse>
    
    @POST("verify_company")
    @FormUrlEncoded
    suspend fun verifyCompany(
        @Field("company_name") companyName: String
    ): Response<CompanyVerificationResponse>
    
    @POST("process_screenshot")
    suspend fun processScreenshot(
        @Body request: OcrRequest
    ): Response<OcrResponse>
}

// Response data classes
data class UrlCheckResponse(
    val status: String,
    val ui_status: String,
    val message: String,
    val details: String,
    val recommendation: String,
    val check_id: Int? = null,
    val db_warning: String? = null
)

data class NewsVerificationResponse(
    val status: String = "success",
    val message: String,
    val result: NewsVerificationResult,
    val source: String
)

data class NewsVerificationResult(
    val id: Int? = null,
    val is_real: Boolean?,
    val original_query: String,
    val normalized_query: String? = null,
    val keywords: List<String>? = null,
    val response: String,
    val source: String,
    val verification_date: String,
    val cached_hit: Int? = null
)

data class AdVerificationResponse(
    val status: String,
    val message: String,
    val result: AdVerificationResult,
    val source: String
)

data class AdVerificationResult(
    val id: Int? = null,
    val original_ad: String,
    val normalized_ad: String? = null,
    val keywords: List<String>? = null,
    val response: String,
    val is_trustworthy: Boolean?,
    val verification_date: String? = null,
    val source: String? = null,
    val cached_hit: Int? = null,
    val mentioned_company: String? = null
)

data class CompanyVerificationResponse(
    val status: String,
    val message: String,
    val result: CompanyVerificationResult,
    val source: String
)

data class CompanyVerificationResult(
    val id: Int? = null,
    val company_name: String,
    val normalized_name: String? = null,
    val keywords: List<String>? = null,
    val response: String,
    val is_registered: Boolean?,
    val claims_verified: Boolean?,
    val verification_date: String? = null,
    val source: String? = null,
    val cached_hit: Int? = null
)

data class OcrRequest(
    val image: String,
    val type: String,
    val timestamp: Long = System.currentTimeMillis() // Cache busting
)

data class OcrResponse(
    val status: String,
    val extracted_text: String? = null,
    val verification_result: BackendVerificationResponse? = null,
    val message: String? = null
)

// Type-specific OCR responses for better type safety
data class NewsOcrResponse(
    val status: String,
    val extracted_text: String? = null,
    val verification_result: NewsBackendVerificationResponse? = null,
    val message: String? = null
)

data class AdOcrResponse(
    val status: String,
    val extracted_text: String? = null,
    val verification_result: AdBackendVerificationResponse? = null,
    val message: String? = null
)

data class CompanyOcrResponse(
    val status: String,
    val extracted_text: String? = null,
    val verification_result: CompanyBackendVerificationResponse? = null,
    val message: String? = null
)

// Backend verification response wrapper - generic for all verification types
data class BackendVerificationResponse(
    val result: Any, // Can be NewsVerificationResult, AdVerificationResult, or CompanyVerificationResult
    val source: String,
    val message: String
)

// Specific wrappers for type safety
data class NewsBackendVerificationResponse(
    val result: NewsVerificationResult,
    val source: String,
    val message: String
)

data class AdBackendVerificationResponse(
    val result: AdVerificationResult,
    val source: String,
    val message: String
)

data class CompanyBackendVerificationResponse(
    val result: CompanyVerificationResult,
    val source: String,
    val message: String
)

// HTTPStatus.io API response
data class HttpStatusResponse(
    val url: String,
    val status_code: Int,
    val response_time: Int,
    val content_type: String?,
    val content_length: Int?,
    val redirect_url: String?,
    val ssl_valid: Boolean?,
    val ssl_expires: String?,
    val title: String?,
    val description: String?,
    val error: String?
)