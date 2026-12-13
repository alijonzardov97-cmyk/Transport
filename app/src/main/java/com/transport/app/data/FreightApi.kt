package com.transport.app.data

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable data class SmsRequest(val phone: String)
@Serializable data class SmsVerify(val phone: String, val code: String)
@Serializable data class TokenResponse(val token: String)
@Serializable data class BidRequest(val price: Double, val days: Int)
@Serializable data class StageRequest(val stage: TripStage)
@Serializable data class GpsBatch(val points: List<GpsPoint>)

/** Эндпоинты по разделу 8.3 документа MVP. Пути и тела могут измениться вместе с сервером. */
interface FreightApi {
    @POST("auth/sms") suspend fun requestCode(@Body body: SmsRequest)
    @POST("auth/verify") suspend fun verify(@Body body: SmsVerify): TokenResponse

    @GET("orders") suspend fun feed(@Query("from") from: String? = null, @Query("to") to: String? = null): List<Order>
    @GET("orders/mine") suspend fun myOrders(): List<Order>
    @POST("orders") suspend fun createOrder(@Body body: NewOrder): Order

    @GET("orders/{id}/bids") suspend fun bids(@Path("id") orderId: String): List<Bid>
    @POST("orders/{id}/bids") suspend fun placeBid(@Path("id") orderId: String, @Body body: BidRequest): Bid
    @POST("bids/{id}/choose") suspend fun chooseBid(@Path("id") bidId: String)

    @POST("shipments/{id}/stage") suspend fun setStage(@Path("id") orderId: String, @Body body: StageRequest)
    @POST("shipments/{id}/track") suspend fun uploadTrack(@Path("id") orderId: String, @Body body: GpsBatch)
}
