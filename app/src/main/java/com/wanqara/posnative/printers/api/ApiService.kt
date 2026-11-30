package com.wanqara.posnative.printers.api

import com.wanqara.posnative.printers.api.accounts.PaymentAccountService
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import okhttp3.OkHttpClient
import okhttp3.Request
import com.wanqara.posnative.printers.data.AppStorage
import android.content.Context
import android.net.Uri
import com.wanqara.posnative.printers.api.sales.SalesService
import com.wanqara.posnative.printers.api.baseinfo.BaseInfoService
import com.wanqara.posnative.printers.api.cashRegister.CashRegisterService
import com.wanqara.posnative.printers.api.order.OrderService
import com.wanqara.posnative.printers.api.quotes.QuotesService
import com.wanqara.posnative.printers.api.orderPrint.OrderPrintService
import com.wanqara.posnative.BuildConfig
import java.util.concurrent.TimeUnit

// ══════════════════════════════════════════════════════════════
// Data classes
// ══════════════════════════════════════════════════════════════

data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val data: UserData)
data class UserData(val token: String, val user: UserDetails, val setting: Setting)
data class UserDetails(val id: String, val name: String, val email: String, val full_image_path: String)

data class Setting(
    val accounting_force: Boolean, val active: Boolean, val address: String,
    val artisan_resolution: String, val business_name: String, val checkouts: Int,
    val currency: String, val decimals: Int, val default_payment_method_id: String,
    val email: String, val emission_type: String, val environment: String,
    val expiration_date: String, val goods_transportation: Boolean,
    val has_digital_scales: Boolean, val has_product_rates: Boolean,
    val has_subsidy_products: Boolean, val has_various_businesses: Boolean,
    val identity_code_id: String, val integer_weight: Int, val moves_inventory: Boolean,
    val phone: String, val printers: Printers, val receipts: Int, val regime: String,
    val ruc: String, val sell_without_inventory: Boolean, val special_taxpayer: String,
    val subscriptions_type: String, val subsidiaries: Int, val use_edocument: Boolean,
    val users: Int, val uses_banners: Boolean, val uses_color_size_product: Boolean,
    val uses_detailed_payment: Boolean, val uses_kds: Boolean,
    val uses_lote_product: Boolean, val uses_payment_accounts: Boolean,
    val uses_restaurant: Boolean, val uses_serie_product: Boolean,
    val warehouses: Int, val weight: Int, val withholding_resolution: String,
)

data class Printers(
    val invoice: PrinterDetails, val order: PrinterDetails,
    val preticket: PrinterDetails, val receipt: PrinterDetails,
    val cash_register: CashRegisterDetails,
)

data class CashRegisterDetails(
    val payment_methods: Boolean? = null, val movements: Boolean? = null,
    val logbook: Boolean? = null, val sales_by_product: Boolean? = null,
    val sales_resume: Boolean? = null, val font: String? = null,
    val logo: Boolean? = null, val user: Boolean? = null,
    val line_breaks: Int? = null, val line_spacing: Boolean? = null,
    val copies: Int? = null, val tip: Boolean? = null,
)

data class PrinterDetails(
    val copies: Int? = null, val font: String? = null, val header: Boolean? = null,
    val line_breaks: Int? = null, val line_spacing: Boolean? = null,
    val logo: Boolean? = null, val observation: Boolean? = null,
    val taxes: Boolean? = null, val user: Boolean? = null, val tip: Boolean? = null,
)

data class ResetPasswordRequest(val email: String)
data class ResetPasswordResponse(val message: String)
data class VerifyRucResponse(val data: RucData, val message: String)
data class RucData(val id: String, val ruc: String, val name: String)

data class PrintRequest(
    val address: String,
    val data: com.google.gson.JsonObject,
    val type: String,
    val openDrawer: Boolean? = null
)
data class ServerPrintRequest(
    val data: com.google.gson.JsonObject? = null,
    val printType: String? = null, val openDrawer: Boolean? = null
)

// ══════════════════════════════════════════════════════════════
// Retrofit interfaces
// ══════════════════════════════════════════════════════════════

interface ApiService {
    @POST("apps/printers/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse
    @POST("general/forgot-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): ResetPasswordResponse
    @GET("tenants/verify-ruc")
    suspend fun verifyRuc(@Query("ruc") ruc: String): VerifyRucResponse
}

interface DynamicPrinterService {
    @POST("api/print/discrimination")
    suspend fun print(@Body request: PrintRequest): okhttp3.ResponseBody
}

interface ServerPrinterService {
    @POST("receiptPrinter/invoice-ticket")
    suspend fun printInvoiceTicket(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/ticket-a")
    suspend fun printTicketA(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/ticket-b")
    suspend fun printTicketB(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/ticket-c")
    suspend fun printTicketC(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/preticket")
    suspend fun printPreticket(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/quote")
    suspend fun printQuote(@Body request: ServerPrintRequest): okhttp3.ResponseBody
    @POST("receiptPrinter/cashregister")
    suspend fun printCashRegister(@Body request: ServerPrintRequest): okhttp3.ResponseBody
}

// ══════════════════════════════════════════════════════════════
// ApiClient
//
// The RUC (X-tenant) and token are set ONCE at login and never
// change until logout. The interceptor captures them from
// AppStorage on first use, then reuses the cached OkHttpClient
// for all subsequent requests — zero SharedPreferences reads
// per request after the first one.
//
// Call invalidateSession() on login, logout, or 401 to refresh.
// ══════════════════════════════════════════════════════════════

object ApiClient {
    private const val TAG = "ApiClient"
    private const val DEFAULT_API_PATH = "/api/v1/"

    // ── Cached session credentials (read from storage ONCE) ──
    @Volatile private var sessionRuc: String? = null
    @Volatile private var sessionToken: String? = null
    @Volatile private var cachedClient: OkHttpClient? = null
    @Volatile private var cachedRetrofit: Retrofit? = null
    @Volatile private var cachedBaseUrl: String? = null

    private fun getBaseUrl(context: Context): String {
        // POS: same host as the cashier's session (https://<host>/api/v1/).
        val configuredHost = AppStorage.getApiHost(context)
        return "https://$configuredHost$DEFAULT_API_PATH"
    }

    /**
     * Loads credentials from storage ONE time, then caches them.
     * Subsequent calls return immediately without touching SharedPreferences.
     */
    private fun ensureSession(context: Context) {
        if (sessionRuc != null && sessionToken != null) return
        synchronized(this) {
            if (sessionRuc != null && sessionToken != null) return
            sessionRuc = AppStorage.getRuc(context)?.takeIf { it.isNotBlank() }
            sessionToken = AppStorage.getToken(context)?.takeIf { it.isNotBlank() }
        }
    }

    private fun getClient(context: Context): OkHttpClient {
        cachedClient?.let { return it }
        return synchronized(this) {
            cachedClient ?: run {
                ensureSession(context)
                val builder = OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .addInterceptor { chain ->
                        val requestBuilder = chain.request().newBuilder()
                            .addHeader("Accept", "application/json")

                        // Use cached session values — no SharedPreferences read per request
                        sessionRuc?.let { requestBuilder.addHeader("X-tenant", it) }
                        sessionToken?.let { requestBuilder.addHeader("Authorization", "Bearer $it") }

                        val request = requestBuilder.build()
                        android.util.Log.d(TAG, "HTTP_REQUEST ${request.method} ${request.url}")
                        val response = chain.proceed(request)
                        android.util.Log.d(TAG, "HTTP_RESPONSE code=${response.code} ${request.method} ${request.url}")
                        if (response.code == 401) {
                            android.util.Log.w(TAG, "API returned 401 — session expired")
                            AppStorage.handleSessionExpiry(context)
                            invalidateSession()
                        }
                        response
                    }

                // Full request/response body logging in debug builds only
                if (BuildConfig.DEBUG) {
                    val logging = okhttp3.logging.HttpLoggingInterceptor { msg ->
                        android.util.Log.d("HTTP", msg)
                    }
                    logging.level = okhttp3.logging.HttpLoggingInterceptor.Level.BODY
                    builder.addInterceptor(logging)
                }

                builder.build().also { cachedClient = it }
            }
        }
    }

    private fun getRetrofit(context: Context): Retrofit {
        val baseUrl = getBaseUrl(context)
        cachedRetrofit?.takeIf { cachedBaseUrl == baseUrl }?.let { return it }
        return synchronized(this) {
            cachedRetrofit?.takeIf { cachedBaseUrl == baseUrl } ?: Retrofit.Builder()
                .baseUrl(baseUrl)
                .addConverterFactory(GsonConverterFactory.create())
                .client(getClient(context))
                .build()
                .also {
                    cachedBaseUrl = baseUrl
                    cachedRetrofit = it
                }
        }
    }

    private fun buildServerClient(): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder().header("Content-Type", "application/json").build()
                android.util.Log.d(TAG, "SERVER_HTTP_REQUEST ${request.method} ${request.url}")
                val response = chain.proceed(request)
                android.util.Log.d(TAG, "SERVER_HTTP_RESPONSE code=${response.code} ${request.method} ${request.url}")
                response
            }
            .build()
    }

    /**
     * Call after login or logout to force re-reading credentials from storage.
     * The next API call will pick up the new RUC/token automatically.
     */
    fun invalidateSession() {
        synchronized(this) {
            sessionRuc = null
            sessionToken = null
            cachedClient = null
            cachedRetrofit = null
            cachedBaseUrl = null
        }
    }

    // ── Service factories — all share ONE client, ONE Retrofit ──

    fun createApiService(context: Context, withTenant: Boolean = true): ApiService =
        getRetrofit(context).create(ApiService::class.java)
    fun createBaseInfoService(context: Context): BaseInfoService =
        getRetrofit(context).create(BaseInfoService::class.java)
    fun createSalesService(context: Context): SalesService =
        getRetrofit(context).create(SalesService::class.java)
    fun createQuotesService(context: Context): QuotesService =
        getRetrofit(context).create(QuotesService::class.java)
    fun createOrderService(context: Context): OrderService =
        getRetrofit(context).create(OrderService::class.java)
    fun createCashRegisterService(context: Context): CashRegisterService =
        getRetrofit(context).create(CashRegisterService::class.java)
    fun createOrderPrintService(context: Context): OrderPrintService =
        getRetrofit(context).create(OrderPrintService::class.java)
    fun createPaymentAccountService(context: Context): PaymentAccountService =
        getRetrofit(context).create(PaymentAccountService::class.java)

    /** Same base URL the app uses, with /v1/ swapped for /v2/ (web: apiV2 adapter in api/axios.ts). */
    fun posV2Url(context: Context, endpoint: String): String {
        val v1 = getBaseUrl(context)
        val root = v1.replace(Regex("/v\\d+/?$"), "/")
        return root + "v2/" + endpoint.trimStart('/')
    }
    fun createDynamicPrinterService(context: Context, baseUrl: String): DynamicPrinterService =
        Retrofit.Builder().baseUrl(baseUrl).addConverterFactory(GsonConverterFactory.create())
            .client(getClient(context)).build().create(DynamicPrinterService::class.java)
    fun createServerPrinterService(context: Context, baseUrl: String): ServerPrinterService =
        Retrofit.Builder().baseUrl(baseUrl).addConverterFactory(GsonConverterFactory.create())
            .client(buildServerClient()).build().create(ServerPrinterService::class.java)
}
