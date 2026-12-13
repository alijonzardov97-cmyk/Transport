package com.transport.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.os.LocaleListCompat
import com.transport.app.R
import com.transport.app.data.*
import com.transport.app.location.LocationTrackingService
import com.transport.app.util.sha256
import java.io.File
import java.util.UUID

private val pad = Modifier.padding(16.dp)

private fun Order.unitLabel() = if (priceUnit == PriceUnit.KG) "₽/кг" else "₽/место"
private fun fmt(d: Double) = "%,.0f".format(d).replace(',', ' ')

@Composable
fun LoginScreen(onPicked: (Role) -> Unit) {
    var phone by rememberSaveable { mutableStateOf("+992 ") }
    Column(pad.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ru")) }, Modifier.weight(1f)) { Text("Русский") }
            OutlinedButton(onClick = { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("tg")) }, Modifier.weight(1f)) { Text("Тоҷикӣ") }
        }
        Text(stringResource(R.string.intro))
        // TODO: реальный вход по SMS: requestCode -> verify -> сохранить токен.
        OutlinedTextField(phone, { phone = it }, label = { Text(stringResource(R.string.phone)) }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.i_am), style = MaterialTheme.typography.labelLarge)
        Button(onClick = { onPicked(Role.SENDER) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.role_sender)) }
        Button(onClick = { onPicked(Role.DRIVER) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.role_driver)) }
        Text(stringResource(R.string.trust), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OrderCard(o: Order, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(pad) {
            Text("${o.from} → ${o.to}", style = MaterialTheme.typography.titleMedium)
            Text("${o.cargo}, ${fmt(o.quantity)} · ${o.deliverBy}")
            Text("${o.price} ${o.unitLabel()} · всего ${fmt(o.total)} ₽", style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
fun OrdersScreen(repo: Repository, onNew: () -> Unit, onOpen: (String) -> Unit) {
    val orders by repo.orders.collectAsState()
    LazyColumn(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(orders.filter { it.mine }) { OrderCard(it) { onOpen(it.id) } }
        item { Button(onClick = onNew, Modifier.fillMaxWidth()) { Text(stringResource(R.string.new_order)) } }
    }
}

@Composable
fun NewOrderScreen(repo: Repository, onDone: () -> Unit) {
    var unit by rememberSaveable { mutableStateOf(PriceUnit.KG) }
    var from by rememberSaveable { mutableStateOf("Душанбе") }
    var to by rememberSaveable { mutableStateOf("Казань") }
    var cargo by rememberSaveable { mutableStateOf("Овощи") }
    var qty by rememberSaveable { mutableStateOf("10000") }
    var price by rememberSaveable { mutableStateOf("11") }
    var date by rememberSaveable { mutableStateOf("3 января") }
    val checks = remember { mutableStateListOf(false, false, false, false) }
    val texts = listOf(R.string.chk_forbidden, R.string.chk_dangerous, R.string.chk_permit, R.string.chk_honest)
    LazyColumn(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(unit == PriceUnit.KG, { unit = PriceUnit.KG }, { Text(stringResource(R.string.per_kg)) })
                FilterChip(unit == PriceUnit.PLACE, { unit = PriceUnit.PLACE }, { Text(stringResource(R.string.per_place)) })
            }
        }
        item { OutlinedTextField(from, { from = it }, label = { Text(stringResource(R.string.from)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(to, { to = it }, label = { Text(stringResource(R.string.to)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(cargo, { cargo = it }, label = { Text(stringResource(R.string.cargo)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(qty, { qty = it }, label = { Text(stringResource(if (unit == PriceUnit.KG) R.string.qty_kg else R.string.qty_places)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(price, { price = it }, label = { Text(stringResource(if (unit == PriceUnit.KG) R.string.price_kg else R.string.price_place)) }, modifier = Modifier.fillMaxWidth()) }
        item { OutlinedTextField(date, { date = it }, label = { Text("Доставить до") }, modifier = Modifier.fillMaxWidth()) }
        item { Text(stringResource(R.string.forbidden_title), style = MaterialTheme.typography.labelLarge) }
        items(texts.size) { i ->
            Row(Modifier.fillMaxWidth().clickable { checks[i] = !checks[i] }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checks[i], { checks[i] = it }); Text(stringResource(texts[i]))
            }
        }
        item {
            val ok = checks.all { it } && qty.toDoubleOrNull() != null && price.replace(',', '.').toDoubleOrNull() != null
            Button(enabled = ok, modifier = Modifier.fillMaxWidth(), onClick = {
                repo.publish(NewOrder(from, to, cargo, qty.toDouble(), unit, price.replace(',', '.').toDouble(), date, true))
                onDone()
            }) { Text(stringResource(R.string.publish)) }
        }
    }
}

@Composable
fun OrderDetailScreen(repo: Repository, id: String, role: Role, onShipment: () -> Unit) {
    val orders by repo.orders.collectAsState()
    val bids by repo.bids.collectAsState()
    val o = orders.firstOrNull { it.id == id } ?: return
    val mine = bids.filter { it.orderId == id }
    var price by rememberSaveable { mutableStateOf("") }
    LazyColumn(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { OrderCard(o) {} }
        if (role == Role.SENDER) {
            item { Text(stringResource(R.string.bids_title), style = MaterialTheme.typography.labelLarge) }
            items(mine) { b ->
                Card(Modifier.fillMaxWidth()) {
                    Row(pad, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.carrierName, style = MaterialTheme.typography.titleMedium)
                            Text("${b.price} ${o.unitLabel()} · всего ${fmt(b.price * o.quantity)} ₽ · ${b.days} дн.")
                        }
                        if (b.chosen) Text("✓") else Button(onClick = { repo.choose(b.id) }) { Text(stringResource(R.string.choose)) }
                    }
                }
            }
            if (mine.any { it.chosen }) item { Button(onClick = onShipment, Modifier.fillMaxWidth()) { Text("Рейс") } }
        } else {
            item { OutlinedTextField(price, { price = it }, label = { Text(stringResource(R.string.send_bid)) }, modifier = Modifier.fillMaxWidth()) }
            item {
                Button(enabled = price.replace(',', '.').toDoubleOrNull() != null, modifier = Modifier.fillMaxWidth(),
                    onClick = { repo.placeBid(id, price.replace(',', '.').toDouble(), 10) }) { Text(stringResource(R.string.send_bid)) }
            }
        }
    }
}

@Composable
fun FeedScreen(repo: Repository, onOpen: (String) -> Unit) {
    val orders by repo.orders.collectAsState()
    LazyColumn(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) { items(orders) { OrderCard(it) { onOpen(it.id) } } }
}

@Composable
fun MyBidsScreen(repo: Repository, onOpen: (String) -> Unit) {
    val bids by repo.bids.collectAsState()
    LazyColumn(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(bids.filter { it.carrierName == "Рустам К." || it.carrierName == "Вы" }) { b ->
            Card(Modifier.fillMaxWidth().clickable(enabled = b.chosen) { onOpen(b.orderId) }) {
                Column(pad) { Text("Заявка ${b.orderId}: ${b.price} ₽"); Text(if (b.chosen) "Вас выбрали" else "Ожидает решения") }
            }
        }
    }
}

@Composable
fun ProfileScreen(repo: Repository, role: Role) {
    val docs by repo.docs.collectAsState()
    Column(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (role == Role.DRIVER) {
            Text(stringResource(R.string.verification), style = MaterialTheme.typography.titleMedium)
            val names = mapOf(
                DocType.PASSPORT to R.string.doc_passport, DocType.LICENSE to R.string.doc_license,
                DocType.VEHICLE to R.string.doc_vehicle, DocType.INTL_PERMIT to R.string.doc_permit
            )
            names.forEach { (t, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(label), Modifier.weight(1f))
                    when (docs[t]) {
                        DocStatus.VERIFIED -> Text("✓")
                        DocStatus.REVIEW -> Text(stringResource(R.string.status_review))
                        else -> Button(onClick = { /* TODO: выбор фото документа, загрузка на сервер */ repo.uploadDoc(t) }) { Text(stringResource(R.string.upload)) }
                    }
                }
            }
        } else Text(stringResource(R.string.profile))
    }
}

@Composable
fun ShipmentScreen(repo: Repository, id: String, onInventory: () -> Unit, onChat: () -> Unit) {
    val stage by repo.stage.collectAsState()
    val ctx = LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) ContextCompat.startForegroundService(ctx, Intent(ctx, LocationTrackingService::class.java))
    }
    Column(pad, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TripStage.entries.forEach { s ->
            Text((if (s.ordinal <= stage.ordinal) "● " else "○ ") + stringResource(s.titleRes))
        }
        Button(onClick = onInventory, Modifier.fillMaxWidth()) { Text(stringResource(R.string.inventory)) }
        Button(onClick = onChat, Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat)) }
        Button(enabled = stage != TripStage.DELIVERED, modifier = Modifier.fillMaxWidth(), onClick = { repo.advanceStage() }) { Text("Следующий этап") }
        OutlinedButton(onClick = {
            val p = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) p += Manifest.permission.POST_NOTIFICATIONS
            perm.launch(p.toTypedArray())
        }, Modifier.fillMaxWidth()) { Text("Включить передачу геопозиции") }
        // TODO: карта MapLibre + PMTiles и текущая точка из треков.
    }
}

@Composable
fun InventoryScreen(repo: Repository, id: String, role: Role) {
    val ctx = LocalContext.current
    val photos by repo.photos.collectAsState()
    val s by repo.senderConfirmed.collectAsState()
    val d by repo.driverConfirmed.collectAsState()
    val names = listOf("Общий вид", "Упаковка и маркировка", "Содержимое")
    var pending by remember { mutableStateOf<Pair<File, String>?>(null) }
    val cam = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val p = pending ?: return@rememberLauncherForActivityResult
        if (ok) repo.addPhoto(InventoryPhoto(UUID.randomUUID().toString(), p.second, p.first.path, p.first.sha256(), System.currentTimeMillis()))
        pending = null
    }
    Column(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEachIndexed { i, n ->
            val ph = photos.getOrNull(i)
            if (ph == null) {
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    val dir = File(ctx.filesDir, "inventory").apply { mkdirs() }
                    val f = File(dir, "${UUID.randomUUID()}.jpg")
                    pending = f to n
                    // Только камера приложения, без выбора из галереи.
                    cam.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f))
                }) { Text("${stringResource(R.string.take_photo)}: $n") }
            } else Text("✓ ${ph.label} · SHA-256 ${ph.sha256.take(8)}…")
        }
        Text("Отправитель: ${if (s) "подтвердил" else "ожидается"}")
        Text("Водитель: ${if (d) "подтвердил" else "ожидается"}")
        Button(enabled = photos.size >= FakeRepository.MIN_PHOTOS && !(s && d), modifier = Modifier.fillMaxWidth(),
            onClick = { repo.confirmInventory(role) }) { Text(stringResource(R.string.confirm_inventory)) }
    }
}

@Composable
fun ChatScreen(repo: Repository, id: String) {
    val msgs by repo.messages.collectAsState()
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(msgs) { m ->
                val label = m.text ?: "🎤 ${m.voiceSeconds ?: 0} с"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start) {
                    Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 2.dp) { Text(label, Modifier.padding(10.dp)) }
                }
            }
        }
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.message)) })
            // TODO: запись голоса через MediaRecorder (AAC/Opus), загрузка файла на сервер.
            OutlinedButton(onClick = { repo.sendVoice(id, "", 7) }) { Text(stringResource(R.string.voice)) }
            Button(onClick = { if (text.isNotBlank()) { repo.sendText(id, text.trim()); text = "" } }) { Text(stringResource(R.string.send)) }
        }
    }
}
