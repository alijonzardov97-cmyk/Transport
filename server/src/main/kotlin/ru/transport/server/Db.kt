package ru.transport.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.UUID

/** Подмножество схемы из раздела 8.1 документа MVP: пользователи, заявки, отклики, рейсы, этапы, опись. */
object Users : Table("users") {
    val id = uuid("id").clientDefault { UUID.randomUUID() }
    val phone = varchar("phone", 20).uniqueIndex()
    val role = varchar("role", 10).nullable()          // SENDER | DRIVER
    val name = varchar("name", 100).default("")
    val lang = varchar("lang", 2).default("ru")
    override val primaryKey = PrimaryKey(id)
}

object Orders : Table("orders") {
    val id = uuid("id").clientDefault { UUID.randomUUID() }
    val senderId = uuid("sender_id").references(Users.id)
    val fromCity = varchar("from_city", 100)
    val toCity = varchar("to_city", 100)
    val cargo = varchar("cargo", 200)
    val quantity = double("quantity")
    val priceUnit = varchar("price_unit", 10)          // KG | PLACE
    val price = double("price")
    val deliverBy = varchar("deliver_by", 40)
    val status = varchar("status", 20).default("PUBLISHED")
    val forbiddenAck = bool("forbidden_ack")
    override val primaryKey = PrimaryKey(id)
}

object Bids : Table("bids") {
    val id = uuid("id").clientDefault { UUID.randomUUID() }
    val orderId = uuid("order_id").references(Orders.id)
    val carrierId = uuid("carrier_id").references(Users.id)
    val price = double("price")
    val days = integer("days")
    val chosen = bool("chosen").default(false)
    override val primaryKey = PrimaryKey(id)
    init { uniqueIndex(orderId, carrierId) }
}

object Shipments : Table("shipments") {
    val orderId = uuid("order_id").references(Orders.id)
    val bidId = uuid("bid_id").references(Bids.id)
    val stage = varchar("stage", 20).default("ASSIGNED")
    val senderConfirmed = bool("sender_confirmed").default(false)
    val driverConfirmed = bool("driver_confirmed").default(false)
    override val primaryKey = PrimaryKey(orderId)
}

object InventoryPhotos : Table("inventory_photos") {
    val id = uuid("id").clientDefault { UUID.randomUUID() }
    val orderId = uuid("order_id").references(Orders.id)
    val label = varchar("label", 100)
    val sha256 = varchar("sha256", 64)
    val takenAt = long("taken_at")
    override val primaryKey = PrimaryKey(id)
}

object GpsPoints : Table("gps_points") {
    val id = long("id").autoIncrement()
    val orderId = uuid("order_id").references(Orders.id)
    val lat = double("lat")
    val lon = double("lon")
    val takenAt = long("taken_at")
    override val primaryKey = PrimaryKey(id)
}

fun initDb() {
    val cfg = HikariConfig().apply {
        jdbcUrl = System.getenv("DB_URL") ?: "jdbc:postgresql://localhost:5432/transport"
        username = System.getenv("DB_USER") ?: "transport"
        password = System.getenv("DB_PASSWORD") ?: "transport"
        maximumPoolSize = 8
    }
    Database.connect(HikariDataSource(cfg))
    // Для MVP достаточно createMissingTablesAndColumns; потом перейти на миграции (Flyway).
    transaction { SchemaUtils.createMissingTablesAndColumns(Users, Orders, Bids, Shipments, InventoryPhotos, GpsPoints) }
}
