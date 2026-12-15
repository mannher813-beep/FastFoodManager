package com.fastfood.manager

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFF172033)
private val Brand = Color(0xFF176B5B)
private val Muted = Color(0xFF667085)
private val Bg = Color(0xFFF4F6F8)
private fun money(v: Long) = Finance.formatMoney(v)

data class Product(val id: Long, val name: String, val price: Long, val cost: Long, val stock: Int)
data class Expense(val id: Long, val label: String, val category: String, val amount: Long, val date: String)
data class Summary(val sales: Long, val expenses: Long, val orders: Int, val products: Int, val stockUnits: Int, val cogs: Long = 0L, val stockValue: Long = 0L)

class AppDb(ctx: android.content.Context) : SQLiteOpenHelper(ctx, "fastfood.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE products(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, price INTEGER NOT NULL, cost INTEGER NOT NULL DEFAULT 0, stock INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE TABLE sales(id INTEGER PRIMARY KEY AUTOINCREMENT, total INTEGER NOT NULL, created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE sale_lines(id INTEGER PRIMARY KEY AUTOINCREMENT, sale_id INTEGER NOT NULL, product_id INTEGER NOT NULL, name TEXT NOT NULL, qty INTEGER NOT NULL, unit_price INTEGER NOT NULL, unit_cost INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE expenses(id INTEGER PRIMARY KEY AUTOINCREMENT, label TEXT NOT NULL, category TEXT NOT NULL, amount INTEGER NOT NULL, created_at TEXT NOT NULL)")
        db.execSQL("CREATE TABLE stock_moves(id INTEGER PRIMARY KEY AUTOINCREMENT, product_id INTEGER NOT NULL, delta INTEGER NOT NULL, reason TEXT NOT NULL, created_at TEXT NOT NULL)")
        db.execSQL("INSERT INTO products(name,price,cost,stock) VALUES('Chawarma poulet',1500,850,20),('Burger classique',2000,1100,15),('Frites',700,250,30),('Jus naturel',800,300,18)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    private fun now() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

    fun products(): List<Product> {
        val out = mutableListOf<Product>()
        readableDatabase.rawQuery("SELECT id,name,price,cost,stock FROM products ORDER BY name", null).use {
            while (it.moveToNext()) out += Product(it.getLong(0), it.getString(1), it.getLong(2), it.getLong(3), it.getInt(4))
        }
        return out
    }
    fun addProduct(name: String, price: Long, cost: Long, stock: Int) {
        require(name.isNotBlank() && price > 0 && cost >= 0 && stock >= 0) { "Produit invalide" }
        val cv = ContentValues().apply { put("name", name); put("price", price); put("cost", cost); put("stock", stock) }
        writableDatabase.insertOrThrow("products", null, cv)
    }
    fun updateStock(id: Long, delta: Int, reason: String): Boolean {
        if (delta == 0) return false
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = db.rawQuery("SELECT stock FROM products WHERE id=?", arrayOf(id.toString())).use {
                if (it.moveToFirst()) it.getInt(0) else return false
            }
            val applied = Finance.appliedStockDelta(current, delta)
            if (applied == 0) return false
            db.execSQL("UPDATE products SET stock=stock+? WHERE id=?", arrayOf(applied, id))
            db.execSQL("INSERT INTO stock_moves(product_id,delta,reason,created_at) VALUES(?,?,?,?)", arrayOf(id, applied, reason, now()))
            db.setTransactionSuccessful()
            return true
        } finally { db.endTransaction() }
    }
    fun sell(product: Product, qty: Int): Boolean {
        if (qty <= 0) return false
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Données réelles lues dans la transaction : le prix et le coût ne viennent pas de l'écran.
            val row = db.rawQuery("SELECT name,price,cost,stock FROM products WHERE id=?", arrayOf(product.id.toString())).use {
                if (it.moveToFirst()) arrayOf(it.getString(0), it.getLong(1), it.getLong(2), it.getLong(3)) else return false
            }
            val name = row[0] as String
            val price = row[1] as Long
            val cost = row[2] as Long
            val stock = (row[3] as Long).toInt()
            if (!Finance.canSell(stock, qty)) return false
            val cv = ContentValues().apply { put("total", Finance.lineTotal(price, qty)); put("created_at", now()) }
            val saleId = db.insertOrThrow("sales", null, cv)
            db.execSQL("INSERT INTO sale_lines(sale_id,product_id,name,qty,unit_price,unit_cost) VALUES(?,?,?,?,?,?)",
                arrayOf(saleId, product.id, name, qty, price, cost))
            db.execSQL("UPDATE products SET stock=stock-? WHERE id=?", arrayOf(qty, product.id))
            db.execSQL("INSERT INTO stock_moves(product_id,delta,reason,created_at) VALUES(?,?,?,?)",
                arrayOf(product.id, -qty, "Vente #$saleId", now()))
            db.setTransactionSuccessful()
            return true
        } finally { db.endTransaction() }
    }
    fun addExpense(label: String, category: String, amount: Long) {
        require(label.isNotBlank() && amount > 0) { "Dépense invalide" }
        val cv = ContentValues().apply { put("label", label); put("category", category); put("amount", amount); put("created_at", now()) }
        writableDatabase.insertOrThrow("expenses", null, cv)
    }
    fun expenses(): List<Expense> {
        val out = mutableListOf<Expense>()
        readableDatabase.rawQuery("SELECT id,label,category,amount,created_at FROM expenses ORDER BY id DESC", null).use {
            while (it.moveToNext()) out += Expense(it.getLong(0), it.getString(1), it.getString(2), it.getLong(3), it.getString(4))
        }
        return out
    }
    fun summary(): Summary {
        fun scalar(sql: String): Long = readableDatabase.rawQuery(sql, null).use { if (it.moveToFirst()) it.getLong(0) else 0L }
        return Summary(
            scalar("SELECT COALESCE(SUM(total),0) FROM sales WHERE date(created_at)=date('now','localtime')"),
            scalar("SELECT COALESCE(SUM(amount),0) FROM expenses WHERE date(created_at)=date('now','localtime')"),
            scalar("SELECT COUNT(*) FROM sales WHERE date(created_at)=date('now','localtime')").toInt(),
            scalar("SELECT COUNT(*) FROM products").toInt(),
            scalar("SELECT COALESCE(SUM(stock),0) FROM products").toInt(),
            scalar("SELECT COALESCE(SUM(l.qty*l.unit_cost),0) FROM sale_lines l JOIN sales s ON s.id=l.sale_id WHERE date(s.created_at)=date('now','localtime')"),
            scalar("SELECT COALESCE(SUM(stock*cost),0) FROM products")
        )
    }
    fun todaySalesByProduct(): List<Pair<String, Long>> {
        val out = mutableListOf<Pair<String, Long>>()
        readableDatabase.rawQuery("SELECT name,SUM(qty*unit_price) FROM sale_lines l JOIN sales s ON s.id=l.sale_id WHERE date(s.created_at)=date('now','localtime') GROUP BY name ORDER BY 2 DESC LIMIT 6", null).use {
            while (it.moveToNext()) out += it.getString(0) to it.getLong(1)
        }
        return out
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var db: AppDb
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = AppDb(this)
        setContent { FastFoodApp(db) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FastFoodApp(db: AppDb) {
    var tab by remember { mutableStateOf("Accueil") }
    var refresh by remember { mutableIntStateOf(0) }
    var showAddProduct by remember { mutableStateOf(false) }
    var showExpense by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    val products = remember(refresh) { db.products() }
    val expenses = remember(refresh) { db.expenses() }
    val summary = remember(refresh) { db.summary() }
    val salesBreakdown = remember(refresh) { db.todaySalesByProduct() }

    MaterialTheme(colorScheme = lightColorScheme(primary = Brand, secondary = Color(0xFFE28A35), background = Bg)) {
        Scaffold(
            containerColor = Bg,
            topBar = {
                TopAppBar(
                    title = { Column {
                        Text("FASTFOOD MANAGER", fontSize = 12.sp, color = Muted, fontWeight = FontWeight.Bold)
                        Text(tab, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink)
                    } },
                    actions = { Text("LOCAL", color = Brand, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 16.dp)) }
                )
            },
            bottomBar = {
                NavigationBar {
                    val nav = listOf("Accueil" to Icons.Default.Dashboard, "Ventes" to Icons.Default.PointOfSale,
                        "Produits" to Icons.Default.RestaurantMenu, "Stocks" to Icons.Default.Inventory2, "Plus" to Icons.Default.MoreHoriz)
                    nav.forEach { (name, icon) ->
                        NavigationBarItem(selected = tab == name, onClick = { tab = name }, icon = { Icon(icon, null) }, label = { Text(name) })
                    }
                }
            },
            floatingActionButton = {
                when (tab) {
                    "Produits" -> FloatingActionButton(onClick = { showAddProduct = true }, containerColor = Brand) { Icon(Icons.Default.Add, "Ajouter") }
                    "Plus" -> FloatingActionButton(onClick = { showExpense = true }, containerColor = Brand) { Icon(Icons.Default.Add, "Dépense") }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    "Accueil" -> Dashboard(summary, salesBreakdown, products)
                    "Ventes" -> SalesScreen(products, onSell = { p, q -> val ok = db.sell(p, q); refresh++; ok })
                    "Produits" -> ProductsScreen(products, onStock = { p, d -> db.updateStock(p.id, d, "Ajustement manuel"); refresh++ })
                    "Stocks" -> StockScreen(products, onStock = { p, d -> db.updateStock(p.id, d, "Mouvement de stock"); refresh++ })
                    else -> MoreScreen(expenses, onExpense = { showExpense = true })
                }
            }
        }
        if (showAddProduct) ProductDialog(onDismiss = { showAddProduct = false }, onSave = { n,p,c,s -> db.addProduct(n,p,c,s); showAddProduct = false; refresh++ })
        if (showExpense) ExpenseDialog(onDismiss = { showExpense = false }, onSave = { n,c,a -> db.addExpense(n,c,a); showExpense = false; refresh++ })
    }
}

@Composable
fun Dashboard(s: Summary, breakdown: List<Pair<String, Long>>, products: List<Product>) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Vue d'ensemble • Aujourd'hui", color = Muted, fontSize = 13.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Chiffre d'affaires", money(s.sales), Icons.Default.TrendingUp, Modifier.weight(1f))
                MetricCard("Dépenses", money(s.expenses), Icons.Default.Payments, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Commandes", s.orders.toString(), Icons.Default.ReceiptLong, Modifier.weight(1f))
                MetricCard("Références", s.products.toString(), Icons.Default.Fastfood, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Coût des marchandises vendues", money(s.cogs), Icons.Default.Fastfood, Modifier.weight(1f))
                MetricCard("Marge brute", money(Finance.grossProfit(s.sales, s.cogs)), Icons.Default.TrendingUp, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("Unités en stock", s.stockUnits.toString(), Icons.Default.Inventory, Modifier.weight(1f))
                MetricCard("Valeur du stock (au coût)", money(s.stockValue), Icons.Default.Inventory, Modifier.weight(1f))
            }
        }
        item { SectionTitle("Ventes par produit") }
        item {
            if (breakdown.isEmpty()) EmptyState("Aucune vente aujourd'hui", "Les ventes réelles apparaîtront ici.")
            else SimpleBarChart(breakdown)
        }
        item { SectionTitle("Alertes de stock") }
        val low = products.filter { it.stock <= 5 }
        if (low.isEmpty()) item { EmptyState("Aucune alerte", "Les produits avec 5 unités ou moins apparaîtront ici.") }
        else items(low) { p -> SimpleRow(p.name, "${p.stock} unité(s) restantes", Color(0xFFB54708)) }
        item { Text("Marge brute = chiffre d'affaires − coût des marchandises vendues (coût unitaire enregistré au moment de la vente). Le bénéfice net n'est pas affiché : il nécessite les achats, charges fixes et règles comptables complètes.", color = Muted, fontSize = 11.sp) }
    }
}

@Composable
fun MetricCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = Brand)
            Text(label, color = Muted, fontSize = 12.sp)
            Text(value, color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}

@Composable fun SectionTitle(t: String) { Text(t, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp) }

@Composable
fun SimpleBarChart(data: List<Pair<String, Long>>) {
    val max = (data.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(16.dp)) {
            Canvas(Modifier.fillMaxWidth().height(150.dp)) {
                val gap = size.width / (data.size * 2f + 1f)
                data.forEachIndexed { i, pair ->
                    val h = size.height * (pair.second.toFloat() / max) * .85f
                    val x = gap + i * gap * 2
                    drawRoundRect(Brand, Offset(x, size.height-h), androidx.compose.ui.geometry.Size(gap, h), androidx.compose.ui.geometry.CornerRadius(10f))
                }
            }
            data.forEach { (name, value) -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, fontSize = 12.sp, color = Muted); Text(money(value), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            } }
        }
    }
}

@Composable
fun SalesScreen(products: List<Product>, onSell: (Product, Int) -> Boolean) {
    var qtys by remember { mutableStateOf(mapOf<Long, String>()) }
    var message by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Enregistrer une vente", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink) }
        item { Text("La validation crée la vente et déduit le stock dans une transaction locale.", color = Muted, fontSize = 12.sp) }
        items(products) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold, color = Ink)
                        Text("${money(p.price)} • Stock : ${p.stock}", color = Muted, fontSize = 12.sp)
                    }
                    OutlinedTextField(value = qtys[p.id] ?: "1", onValueChange = { qtys = qtys + (p.id to it.filter(Char::isDigit)) },
                        modifier = Modifier.width(70.dp), label = { Text("Qté") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        val q = (qtys[p.id] ?: "1").toIntOrNull() ?: 0
                        if (q <= 0) message = "Quantité invalide"
                        else if (q > p.stock) message = "Stock insuffisant pour ${p.name}"
                        else if (onSell(p, q)) { message = "Vente enregistrée : ${p.name} × $q"; qtys = qtys + (p.id to "1") }
                        else message = "Vente refusée : stock modifié entre-temps pour ${p.name}"
                    }) { Text("Vendre") }
                }
            }
        }
        if (message.isNotBlank()) item { Text(message, color = Brand, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun ProductsScreen(products: List<Product>, onStock: (Product, Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Catalogue produits", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink) }
        items(products) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(p.name, fontWeight = FontWeight.Bold, color = Ink)
                    Text("Vente ${money(p.price)} • Coût ${money(p.cost)} • Marge brute ${money(p.price-p.cost)}", color = Muted, fontSize = 12.sp)
                    Text("Stock : ${p.stock}", color = Ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onStock(p, 1) }) { Text("+1 stock") }
                        OutlinedButton(onClick = { onStock(p, -1) }, enabled = p.stock > 0) { Text("-1 stock") }
                    }
                }
            }
        }
    }
}

@Composable
fun StockScreen(products: List<Product>, onStock: (Product, Int) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Inventaire rapide", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink) }
        items(products) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(p.name, fontWeight = FontWeight.SemiBold); Text("${p.stock} unités", color = Muted) }
                    IconButton(onClick = { onStock(p, -1) }, enabled = p.stock > 0) { Icon(Icons.Default.Remove, "Retirer") }
                    IconButton(onClick = { onStock(p, 1) }) { Icon(Icons.Default.Add, "Ajouter") }
                }
            }
        }
    }
}

@Composable
fun MoreScreen(expenses: List<Expense>, onExpense: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Dépenses et activité", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink) }
        item { Button(onClick = onExpense, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Nouvelle dépense") } }
        if (expenses.isEmpty()) item { EmptyState("Aucune dépense", "Enregistre une dépense pour commencer le suivi.") }
        items(expenses) { e -> SimpleRow(e.label, "${e.category} • ${money(e.amount)}", Muted) }
    }
}

@Composable fun SimpleRow(title: String, subtitle: String, color: Color) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) { Text(title, fontWeight = FontWeight.SemiBold, color = Ink); Text(subtitle, color = color, fontSize = 12.sp) }
    }
}
@Composable fun EmptyState(title: String, subtitle: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Insights, null, tint = Brand, modifier = Modifier.size(28.dp))
            Text(title, fontWeight = FontWeight.Bold, color = Ink)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
fun ProductDialog(onDismiss: () -> Unit, onSave: (String, Long, Long, Int) -> Unit) {
    var name by remember { mutableStateOf("") }; var price by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }; var stock by remember { mutableStateOf("0") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Nouveau produit") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Nom") }, singleLine = true)
            OutlinedTextField(price, { price = it.filter(Char::isDigit) }, label = { Text("Prix de vente (FCFA)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(cost, { cost = it.filter(Char::isDigit) }, label = { Text("Coût unitaire (FCFA)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(stock, { stock = it.filter(Char::isDigit) }, label = { Text("Stock initial") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
    }, confirmButton = { TextButton(onClick = {
        val p=price.toLongOrNull(); val c=cost.toLongOrNull(); val s=stock.toIntOrNull()
        if (name.isNotBlank() && p != null && p > 0 && c != null && c >= 0 && s != null) onSave(name.trim(),p,c,s)
    }) { Text("Enregistrer") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}

@Composable
fun ExpenseDialog(onDismiss: () -> Unit, onSave: (String, String, Long) -> Unit) {
    var label by remember { mutableStateOf("") }; var category by remember { mutableStateOf("Exploitation") }; var amount by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Nouvelle dépense") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(label, { label = it }, label = { Text("Libellé") })
            OutlinedTextField(category, { category = it }, label = { Text("Catégorie") })
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit) }, label = { Text("Montant FCFA") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
    }, confirmButton = { TextButton(onClick = { val a=amount.toLongOrNull(); if (label.isNotBlank() && a != null && a > 0) onSave(label.trim(),category.trim(),a) }) { Text("Enregistrer") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } })
}
