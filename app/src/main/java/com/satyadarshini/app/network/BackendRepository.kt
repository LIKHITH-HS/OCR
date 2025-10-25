package com.satyadarshini.app.network

import android.util.Log
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit

/**
 * Repository for backend API calls using Retrofit
 */
class BackendRepository {
    
    companion object {
        private const val TAG = "BackendRepository"
        // Actual backend URL
        private const val BASE_URL = "https://backend-gamma-henna-83.vercel.app/"
        
        @Volatile
        private var INSTANCE: BackendRepository? = null
        
        fun getInstance(): BackendRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BackendRepository().also { INSTANCE = it }
            }
        }
        
        // Method to clear cache and create fresh instance
        fun clearCache() {
            synchronized(this) {
                INSTANCE = null
            }
        }
    }
    
    private val apiService: ApiService by lazy {
        createApiService()
    }
    
    private fun createApiService(): ApiService {
        val loggingInterceptor = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        
        val client = OkHttpClient.Builder()
            .addInterceptor(loggingInterceptor)
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)  // Increased for large OnePlus images
            .writeTimeout(60, TimeUnit.SECONDS) // Increased for large uploads
            .build()
        
        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
        
        return retrofit.create(ApiService::class.java)
    }
    
    /**
     * Process screenshot with OCR and verification
     */
    suspend fun processScreenshot(base64Image: String, type: String): Result<OcrResponse> {
        return try {
            Log.d(TAG, "Processing screenshot for type: $type")
            Log.d(TAG, "Image size: ${base64Image.length} bytes, hash: ${base64Image.hashCode()}")
            Log.d("NETWORK_DEBUG", "About to send OCR request to backend")
            Log.d("NETWORK_DEBUG", "Backend URL: $BASE_URL")
            Log.d("NETWORK_DEBUG", "Request type: $type")
            
            // Validate image size to prevent sending tiny/invalid images
            if (base64Image.length < 1000) {
                Log.e(TAG, "Image too small, likely invalid: ${base64Image.length} bytes")
                return Result.failure(Exception("Invalid image data - too small"))
            }
            
            val request = OcrRequest(image = base64Image, type = type)
            Log.d("NETWORK_DEBUG", "Sending request with timestamp: ${request.timestamp}")
            
            val response = apiService.processScreenshot(request)
            Log.d("NETWORK_DEBUG", "Received response code: ${response.code()}")
            Log.d("NETWORK_DEBUG", "Response successful: ${response.isSuccessful}")
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Log.d(TAG, "OCR processing successful: ${body.status}")
                    Result.success(body)
                } else {
                    Log.e(TAG, "OCR response body is null")
                    Result.failure(Exception("Empty response from server"))
                }
            } else {
                Log.e(TAG, "OCR processing failed: ${response.code()} - ${response.message()}")
                Log.e("NETWORK_DEBUG", "Error response body: ${response.errorBody()?.string()}")
                Result.failure(Exception("Server error: ${response.code()} - ${response.message()}"))
            }
        } catch (e: java.net.SocketTimeoutException) {
            Log.e(TAG, "Network timeout - image may be too large", e)
            Log.e("NETWORK_DEBUG", "Timeout error - likely OnePlus large image issue")
            
            // Report timeout error
            com.satyadarshini.app.utils.ErrorReporter.reportOcrFailure(
                context = null, // Will skip context-dependent operations
                error = "Network timeout - image size: ${base64Image.length} chars"
            )
            
            Result.failure(Exception("Network timeout. Try capturing a smaller area or check your connection."))
        } catch (e: java.io.IOException) {
            Log.e(TAG, "Network IO error", e)
            Log.e("NETWORK_DEBUG", "IO error: ${e.message}")
            
            // Report IO error
            com.satyadarshini.app.utils.ErrorReporter.reportOcrFailure(
                context = null,
                error = "Network IO error: ${e.message}"
            )
            
            Result.failure(Exception("Network error: ${e.message}"))
        } catch (e: Exception) {
            Log.e(TAG, "Error processing screenshot", e)
            Log.e("NETWORK_DEBUG", "Unexpected error: ${e.javaClass.simpleName} - ${e.message}")
            
            // Report general error
            com.satyadarshini.app.utils.ErrorReporter.reportOcrFailure(
                context = null,
                error = "Backend error: ${e.javaClass.simpleName} - ${e.message}"
            )
            
            Result.failure(e)
        }
    }
    
    /**
     * Verify news content
     */
    suspend fun verifyNews(newsText: String): Result<NewsVerificationResponse> {
        return try {
            Log.d(TAG, "Verifying news: ${newsText.take(50)}...")
            val response = apiService.verifyNews(newsText)
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Log.d(TAG, "News verification successful: ${body.status}")
                    Result.success(body)
                } else {
                    Log.e(TAG, "News verification response body is null")
                    Result.failure(Exception("Empty response from server"))
                }
            } else {
                Log.e(TAG, "News verification failed: ${response.code()} - ${response.message()}")
                Result.failure(Exception("Server error: ${response.code()} - ${response.message()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error verifying news", e)
            Result.failure(e)
        }
    }
    
    /**
     * Verify advertisement content
     */
    suspend fun verifyAdvertisement(adText: String): Result<AdVerificationResponse> {
        return try {
            Log.d(TAG, "Verifying advertisement: ${adText.take(50)}...")
            val response = apiService.verifyAdvertisement(adText)
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Log.d(TAG, "Ad verification successful: ${body.status}")
                    Result.success(body)
                } else {
                    Log.e(TAG, "Ad verification response body is null")
                    Result.failure(Exception("Empty response from server"))
                }
            } else {
                Log.e(TAG, "Ad verification failed: ${response.code()} - ${response.message()}")
                Result.failure(Exception("Server error: ${response.code()} - ${response.message()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error verifying advertisement", e)
            Result.failure(e)
        }
    }
    
    /**
     * Verify company information
     */
    suspend fun verifyCompany(companyName: String): Result<CompanyVerificationResponse> {
        return try {
            Log.d(TAG, "Verifying company: $companyName")
            val response = apiService.verifyCompany(companyName)
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Log.d(TAG, "Company verification successful: ${body.status}")
                    Result.success(body)
                } else {
                    Log.e(TAG, "Company verification response body is null")
                    Result.failure(Exception("Empty response from server"))
                }
            } else {
                Log.e(TAG, "Company verification failed: ${response.code()} - ${response.message()}")
                Result.failure(Exception("Server error: ${response.code()} - ${response.message()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error verifying company", e)
            Result.failure(e)
        }
    }
    
    /**
     * Check URL safety
     */
    suspend fun checkUrl(url: String): Result<UrlCheckResponse> {
        return try {
            Log.d(TAG, "Checking URL: $url")
            val response = apiService.checkUrl(url)
            
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    Log.d(TAG, "URL check successful: ${body.status}")
                    Result.success(body)
                } else {
                    Log.e(TAG, "URL check response body is null")
                    Result.failure(Exception("Empty response from server"))
                }
            } else {
                Log.e(TAG, "URL check failed: ${response.code()} - ${response.message()}")
                Result.failure(Exception("Server error: ${response.code()} - ${response.message()}"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking URL", e)
            Result.failure(e)
        }
    }
}