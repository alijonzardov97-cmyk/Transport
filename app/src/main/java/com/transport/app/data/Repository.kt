package com.transport.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Единая точка доступа к данным. Сейчас есть только FakeRepository, сетевую реализацию нужно дописать. */
interface Repository {
    val orders: StateFlow<List<Order>>
    val bids: StateFlow<List<Bid>>
    val messages: StateFlow<List<ChatMessage>>
    val stage: StateFlow<TripStage>
    val photos: StateFlow<List<InventoryPhoto>>
    val senderConfirmed: StateFlow<Boolean>
    val driverConfirmed: StateFlow<Boolean>
    val docs: StateFlow<Map<DocType, DocStatus>>

    fun publish(order: NewOrder)
    fun placeBid(orderId: String, price: Double, days: Int)
    fun choose(bidId: String)
    fun addPhoto(photo: InventoryPhoto)
    fun confirmInventory(role: Role)
    fun advanceStage()
    fun sendText(orderId: String, text: String)
    fun sendVoice(orderId: String, path: String, seconds: Int)
    fun uploadDoc(type: DocType)
}

class FakeRepository : Repository {
    private val _orders = MutableStateFlow(
        listOf(
            Order("1", "Душанбе", "Москва", "Текстиль", 18000.0, PriceUnit.KG, 9.4, "24 дек", mine = true),
            Order("2", "Худжанд", "Екатеринбург", "Сухофрукты", 5000.0, PriceUnit.KG, 18.0, "28 дек", mine = true),
            Order("3", "Москва", "Душанбе", "Оборудование", 3000.0, PriceUnit.KG, 40.0, "30 дек")
        )
    )
    private val _bids = MutableStateFlow(
        listOf(
            Bid("b1", "1", "ООО «Памир Транс»", true, 4.8, 10.1, 9),
            Bid("b2", "1", "Рустам К.", false, 4.6, 9.2, 11),
            Bid("b3", "1", "Согд Логистик", true, 4.9, 10.8, 8)
        )
    )
    private val _messages = MutableStateFlow(
        listOf(ChatMessage("m1", "1", false, text = "Здравствуйте! Могу забрать груз 20 декабря."))
    )
    private val _stage = MutableStateFlow(TripStage.ASSIGNED)
    private val _photos = MutableStateFlow<List<InventoryPhoto>>(emptyList())
    private val _s = MutableStateFlow(false)
    private val _d = MutableStateFlow(false)
    private val _docs = MutableStateFlow(
        mapOf(
            DocType.PASSPORT to DocStatus.VERIFIED, DocType.LICENSE to DocStatus.VERIFIED,
            DocType.VEHICLE to DocStatus.VERIFIED, DocType.INTL_PERMIT to DocStatus.NONE
        )
    )

    override val orders = _orders.asStateFlow()
    override val bids = _bids.asStateFlow()
    override val messages = _messages.asStateFlow()
    override val stage = _stage.asStateFlow()
    override val photos = _photos.asStateFlow()
    override val senderConfirmed = _s.asStateFlow()
    override val driverConfirmed = _d.asStateFlow()
    override val docs = _docs.asStateFlow()

    override fun publish(order: NewOrder) {
        require(order.forbiddenAck) { "Нужно отметить чек-лист запрещённых грузов" }
        _orders.update {
            it + Order(
                (it.size + 1).toString(), order.from, order.to, order.cargo, order.quantity,
                order.priceUnit, order.price, order.deliverBy, mine = true
            )
        }
    }

    override fun placeBid(orderId: String, price: Double, days: Int) {
        _bids.update { it + Bid("b${it.size + 1}", orderId, "Вы", false, 4.6, price, days) }
    }

    override fun choose(bidId: String) {
        _bids.update { list -> list.map { it.copy(chosen = it.id == bidId) } }
        _stage.value = TripStage.ASSIGNED
        _photos.value = emptyList(); _s.value = false; _d.value = false
    }

    override fun addPhoto(photo: InventoryPhoto) {
        // Сервер запретит менять опись после подтверждения обеими сторонами.
        if (!(_s.value && _d.value)) _photos.update { it + photo }
    }

    override fun confirmInventory(role: Role) {
        if (_photos.value.size < MIN_PHOTOS) return
        if (role == Role.SENDER) _s.value = true else _d.value = true
        if (_s.value && _d.value && _stage.value == TripStage.ASSIGNED) _stage.value = TripStage.LOADED
    }

    override fun advanceStage() {
        val next = TripStage.entries.getOrNull(_stage.value.ordinal + 1) ?: return
        // Этапы после «Груз принят» разрешены только при подтверждённой описи.
        if (next.ordinal > TripStage.LOADED.ordinal && !(_s.value && _d.value)) return
        _stage.value = next
    }

    override fun sendText(orderId: String, text: String) {
        _messages.update { it + ChatMessage("m${it.size + 1}", orderId, true, text = text) }
    }

    override fun sendVoice(orderId: String, path: String, seconds: Int) {
        _messages.update { it + ChatMessage("m${it.size + 1}", orderId, true, voicePath = path, voiceSeconds = seconds) }
    }

    override fun uploadDoc(type: DocType) {
        _docs.update { it + (type to DocStatus.REVIEW) }
    }

    companion object { const val MIN_PHOTOS = 3 }
}
