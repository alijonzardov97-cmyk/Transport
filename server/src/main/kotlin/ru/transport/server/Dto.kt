package ru.transport.server

import kotlinx.serialization.Serializable

// Формы совпадают с моделями Android-приложения (data/Models.kt, data/FreightApi.kt).
@Serializable data class SmsRequest(val phone: String)
@Serializable data class SmsVerify(val phone: String, val code: String, val role: String? = null)
@Serializable data class TokenResponse(val token: String)
@Serializable data class BidRequest(val price: Double, val days: Int)
@Serializable data class StageRequest(val stage: String)
@Serializable data class PhotoRequest(val label: String, val sha256: String, val takenAtMillis: Long)
@Serializable data class GpsPointDto(val lat: Double, val lon: Double, val accuracy: Float = 0f, val timeMillis: Long)
@Serializable data class GpsBatch(val points: List<GpsPointDto>)

@Serializable
data class NewOrderDto(
    val from: String, val to: String, val cargo: String, val quantity: Double,
    val priceUnit: String, val price: Double, val deliverBy: String, val forbiddenAck: Boolean
)

@Serializable
data class OrderDto(
    val id: String, val from: String, val to: String, val cargo: String, val quantity: Double,
    val priceUnit: String, val price: Double, val deliverBy: String, val status: String, val mine: Boolean
)

@Serializable
data class BidDto(
    val id: String, val orderId: String, val carrierName: String, val isCompany: Boolean,
    val rating: Double, val price: Double, val days: Int, val chosen: Boolean
)

@Serializable data class ErrorDto(val error: String)
