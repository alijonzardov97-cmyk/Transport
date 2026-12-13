package com.transport.app.data

import kotlinx.serialization.Serializable

enum class Role { SENDER, DRIVER }

/** Единица цены: за кг или за место. Должна совпадать с price_unit в БД. */
enum class PriceUnit { KG, PLACE }

enum class OrderStatus { PUBLISHED, ASSIGNED, IN_TRANSIT, DELIVERED, CANCELLED }

/** Этапы рейса. Порядок важен: переход только вперёд. */
enum class TripStage(val titleRes: Int) {
    ASSIGNED(com.transport.app.R.string.stage_assigned),
    LOADED(com.transport.app.R.string.stage_loaded),
    BORDER_RU_KZ(com.transport.app.R.string.stage_border_ru_kz),
    BORDER_KZ_UZ(com.transport.app.R.string.stage_border_kz_uz),
    BORDER_UZ_TJ(com.transport.app.R.string.stage_border_uz_tj),
    ARRIVED(com.transport.app.R.string.stage_arrived),
    DELIVERED(com.transport.app.R.string.stage_delivered)
}

@Serializable
data class Order(
    val id: String,
    val from: String,
    val to: String,
    val cargo: String,
    val quantity: Double,
    val priceUnit: PriceUnit,
    val price: Double,
    val deliverBy: String,
    val status: OrderStatus = OrderStatus.PUBLISHED,
    val mine: Boolean = false
) {
    val total: Double get() = quantity * price
}

@Serializable
data class Bid(
    val id: String,
    val orderId: String,
    val carrierName: String,
    val isCompany: Boolean,
    val rating: Double,
    val price: Double,
    val days: Int,
    val chosen: Boolean = false
)

@Serializable
data class NewOrder(
    val from: String,
    val to: String,
    val cargo: String,
    val quantity: Double,
    val priceUnit: PriceUnit,
    val price: Double,
    val deliverBy: String,
    /** Все пункты чек-листа запрещённых грузов отмечены. Сервер проверяет это повторно. */
    val forbiddenAck: Boolean
)

@Serializable
data class InventoryPhoto(
    val id: String,
    val label: String,
    val localPath: String,
    val sha256: String,
    val takenAtMillis: Long
)

@Serializable
data class ChatMessage(
    val id: String,
    val orderId: String,
    val fromMe: Boolean,
    val text: String? = null,
    val voicePath: String? = null,
    val voiceSeconds: Int? = null
)

@Serializable
data class GpsPoint(val lat: Double, val lon: Double, val accuracy: Float, val timeMillis: Long)

enum class DocType { PASSPORT, LICENSE, VEHICLE, INTL_PERMIT }
enum class DocStatus { NONE, REVIEW, VERIFIED, REJECTED }
