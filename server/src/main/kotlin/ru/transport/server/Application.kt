package ru.transport.server

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.Date
import java.util.UUID

private val SECRET = System.getenv("JWT_SECRET") ?: "dev-secret-change-me"
private val STAGES = listOf("ASSIGNED", "LOADED", "BORDER_RU_KZ", "BORDER_KZ_UZ", "BORDER_UZ_TJ", "ARRIVED", "DELIVERED")
private const val MIN_PHOTOS = 3

fun main() {
    initDb()
    embeddedServer(Netty, port = (System.getenv("PORT") ?: "8080").toInt(), module = Application::module).start(wait = true)
}

private fun ApplicationCall.userId(): UUID = UUID.fromString(principal<JWTPrincipal>()!!.subject!!)

class ApiError(val status: HttpStatusCode, message: String) : RuntimeException(message)

fun Application.module() {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
    install(StatusPages) {
        exception<ApiError> { call, e -> call.respond(e.status, ErrorDto(e.message ?: "error")) }
        exception<IllegalArgumentException> { call, e -> call.respond(HttpStatusCode.BadRequest, ErrorDto(e.message ?: "bad request")) }
    }
    install(Authentication) {
        jwt("auth") {
            verifier(JWT.require(Algorithm.HMAC256(SECRET)).build())
            validate { c -> if (c.payload.subject != null) JWTPrincipal(c.payload) else null }
        }
    }

    routing {
        route("/v1") {
            // --- Вход по SMS. Пока код всегда 1234; заменить на SMS-провайдера из РФ (открытый вопрос в документе).
            post("/auth/sms") { call.receive<SmsRequest>(); call.respond(HttpStatusCode.NoContent) }
            post("/auth/verify") {
                val r = call.receive<SmsVerify>()
                if (r.code != "1234") throw ApiError(HttpStatusCode.Unauthorized, "bad code")
                val id = transaction {
                    Users.selectAll().where { Users.phone eq r.phone }.singleOrNull()?.get(Users.id)
                        ?: Users.insert { it[phone] = r.phone; it[role] = r.role }[Users.id]
                }
                val token = JWT.create().withSubject(id.toString())
                    .withExpiresAt(Date(System.currentTimeMillis() + 30L * 24 * 3600 * 1000))
                    .sign(Algorithm.HMAC256(SECRET))
                call.respond(TokenResponse(token))
            }

            authenticate("auth") {
                get("/orders") {
                    val me = call.userId()
                    call.respond(transaction {
                        Orders.selectAll().where { Orders.status eq "PUBLISHED" }.map { it.toDto(me) }
                    })
                }
                get("/orders/mine") {
                    val me = call.userId()
                    call.respond(transaction { Orders.selectAll().where { Orders.senderId eq me }.map { it.toDto(me) } })
                }
                post("/orders") {
                    val me = call.userId()
                    val b = call.receive<NewOrderDto>()
                    // Правило сервера: без чек-листа запрещённых грузов заявка не публикуется.
                    if (!b.forbiddenAck) throw ApiError(HttpStatusCode.UnprocessableEntity, "forbidden checklist not confirmed")
                    require(b.priceUnit in listOf("KG", "PLACE")) { "bad price unit" }
                    require(b.quantity > 0 && b.price > 0) { "bad quantity or price" }
                    val row = transaction {
                        val id = Orders.insert {
                            it[senderId] = me; it[fromCity] = b.from; it[toCity] = b.to; it[cargo] = b.cargo
                            it[quantity] = b.quantity; it[priceUnit] = b.priceUnit; it[price] = b.price
                            it[deliverBy] = b.deliverBy; it[forbiddenAck] = true
                        }[Orders.id]
                        Orders.selectAll().where { Orders.id eq id }.single().toDto(me)
                    }
                    call.respond(HttpStatusCode.Created, row)
                }

                get("/orders/{id}/bids") {
                    val oid = UUID.fromString(call.parameters["id"])
                    call.respond(transaction {
                        (Bids innerJoin Users).selectAll().where { Bids.orderId eq oid }.map {
                            BidDto(it[Bids.id].toString(), oid.toString(), it[Users.name].ifBlank { it[Users.phone] },
                                false, 0.0, it[Bids.price], it[Bids.days], it[Bids.chosen])
                        }
                    })
                }
                post("/orders/{id}/bids") {
                    val me = call.userId(); val oid = UUID.fromString(call.parameters["id"])
                    val b = call.receive<BidRequest>()
                    require(b.price > 0 && b.days > 0) { "bad bid" }
                    // TODO: разрешать отклики только водителям с проверенными документами.
                    val id = transaction {
                        val ex = Bids.selectAll().where { (Bids.orderId eq oid) and (Bids.carrierId eq me) }.singleOrNull()
                        if (ex != null) { Bids.update({ Bids.id eq ex[Bids.id] }) { it[price] = b.price; it[days] = b.days }; ex[Bids.id] }
                        else Bids.insert { it[orderId] = oid; it[carrierId] = me; it[price] = b.price; it[days] = b.days }[Bids.id]
                    }
                    call.respond(HttpStatusCode.Created, BidDto(id.toString(), oid.toString(), "", false, 0.0, b.price, b.days, false))
                }
                post("/bids/{id}/choose") {
                    val me = call.userId(); val bid = UUID.fromString(call.parameters["id"])
                    transaction {
                        val b = Bids.selectAll().where { Bids.id eq bid }.singleOrNull() ?: throw ApiError(HttpStatusCode.NotFound, "no bid")
                        val o = Orders.selectAll().where { Orders.id eq b[Bids.orderId] }.single()
                        if (o[Orders.senderId] != me) throw ApiError(HttpStatusCode.Forbidden, "not your order")
                        if (o[Orders.status] != "PUBLISHED") throw ApiError(HttpStatusCode.Conflict, "already assigned")
                        Bids.update({ Bids.id eq bid }) { it[chosen] = true }
                        Orders.update({ Orders.id eq o[Orders.id] }) { it[status] = "ASSIGNED" }
                        Shipments.insert { it[orderId] = o[Orders.id]; it[bidId] = bid }
                    }
                    call.respond(HttpStatusCode.NoContent)
                }

                // --- Рейс: опись и этапы
                post("/shipments/{id}/inventory/photos") {
                    val me = call.userId(); val oid = UUID.fromString(call.parameters["id"])
                    val p = call.receive<PhotoRequest>()
                    transaction {
                        val sh = requireParticipant(oid, me)
                        if (sh[Shipments.senderConfirmed] && sh[Shipments.driverConfirmed]) throw ApiError(HttpStatusCode.Conflict, "inventory locked")
                        InventoryPhotos.insert { it[orderId] = oid; it[label] = p.label; it[sha256] = p.sha256; it[takenAt] = p.takenAtMillis }
                    }
                    call.respond(HttpStatusCode.Created)
                }
                post("/shipments/{id}/inventory/confirm") {
                    val me = call.userId(); val oid = UUID.fromString(call.parameters["id"])
                    transaction {
                        val sh = requireParticipant(oid, me)
                        val photos = InventoryPhotos.selectAll().where { InventoryPhotos.orderId eq oid }.count()
                        if (photos < MIN_PHOTOS) throw ApiError(HttpStatusCode.UnprocessableEntity, "need $MIN_PHOTOS photos")
                        val isSender = Orders.selectAll().where { Orders.id eq oid }.single()[Orders.senderId] == me
                        Shipments.update({ Shipments.orderId eq oid }) {
                            if (isSender) it[senderConfirmed] = true else it[driverConfirmed] = true
                        }
                        val now = Shipments.selectAll().where { Shipments.orderId eq oid }.single()
                        if (now[Shipments.senderConfirmed] && now[Shipments.driverConfirmed] && sh[Shipments.stage] == "ASSIGNED")
                            Shipments.update({ Shipments.orderId eq oid }) { it[stage] = "LOADED" }
                    }
                    call.respond(HttpStatusCode.NoContent)
                }
                post("/shipments/{id}/stage") {
                    val me = call.userId(); val oid = UUID.fromString(call.parameters["id"])
                    val want = call.receive<StageRequest>().stage
                    transaction {
                        val sh = requireParticipant(oid, me)
                        val cur = STAGES.indexOf(sh[Shipments.stage]); val nxt = STAGES.indexOf(want)
                        if (nxt != cur + 1) throw ApiError(HttpStatusCode.Conflict, "stages go forward one by one")
                        if (nxt > 1 && !(sh[Shipments.senderConfirmed] && sh[Shipments.driverConfirmed]))
                            throw ApiError(HttpStatusCode.UnprocessableEntity, "inventory not confirmed")
                        Shipments.update({ Shipments.orderId eq oid }) { it[stage] = want }
                        if (want == "DELIVERED") Orders.update({ Orders.id eq oid }) { it[status] = "DELIVERED" }
                    }
                    call.respond(HttpStatusCode.NoContent)
                }
                post("/shipments/{id}/track") {
                    val me = call.userId(); val oid = UUID.fromString(call.parameters["id"])
                    val batch = call.receive<GpsBatch>()
                    transaction {
                        requireParticipant(oid, me)
                        Shipments.let { GpsPoints.batchInsert(batch.points.take(500)) { p ->
                            this[GpsPoints.orderId] = oid; this[GpsPoints.lat] = p.lat; this[GpsPoints.lon] = p.lon; this[GpsPoints.takenAt] = p.timeMillis
                        } }
                    }
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }
}

private fun ResultRow.toDto(me: UUID) = OrderDto(
    this[Orders.id].toString(), this[Orders.fromCity], this[Orders.toCity], this[Orders.cargo], this[Orders.quantity],
    this[Orders.priceUnit], this[Orders.price], this[Orders.deliverBy], this[Orders.status], this[Orders.senderId] == me
)

/** Только отправитель заявки или выбранный водитель имеют доступ к рейсу. */
private fun requireParticipant(orderId: UUID, me: UUID): ResultRow {
    val sh = Shipments.selectAll().where { Shipments.orderId eq orderId }.singleOrNull() ?: throw ApiError(HttpStatusCode.NotFound, "no shipment")
    val sender = Orders.selectAll().where { Orders.id eq orderId }.single()[Orders.senderId]
    val driver = Bids.selectAll().where { Bids.id eq sh[Shipments.bidId] }.single()[Bids.carrierId]
    if (me != sender && me != driver) throw ApiError(HttpStatusCode.Forbidden, "not a participant")
    return sh
}
