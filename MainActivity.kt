package com.marvel.khata

import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private data class KhataEntry(val id: Long, val party: String, val amount: String, val note: String, val kind: String, val createdAt: Long)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MarvelApp() }
    }

    fun loadEntries(): List<KhataEntry> {
        val raw = getSharedPreferences("marvel", MODE_PRIVATE).getString("entries", "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                KhataEntry(o.optLong("id"), o.optString("party"), o.optString("amount"), o.optString("note"), o.optString("kind", "UDHAR"), o.optLong("createdAt"))
            }
        }.getOrDefault(emptyList())
    }

    fun saveEntries(entries: List<KhataEntry>) {
        val arr = JSONArray()
        entries.forEach { e -> arr.put(JSONObject().put("id", e.id).put("party", e.party).put("amount", e.amount).put("note", e.note).put("kind", e.kind).put("createdAt", e.createdAt)) }
        getSharedPreferences("marvel", MODE_PRIVATE).edit().putString("entries", arr.toString()).apply()
    }

    fun createBillPdf(entries: List<KhataEntry>, fontName: String): ByteArray {
        val doc = PdfDocument()
        val typeface = when (fontName) {
            "Serif" -> Typeface.create("serif", Typeface.NORMAL)
            "Monospace" -> Typeface.create("monospace", Typeface.NORMAL)
            "Cursive" -> Typeface.create("cursive", Typeface.NORMAL)
            else -> Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(20, 55, 75); textSize = 26f; this.typeface = Typeface.create(typeface, Typeface.BOLD) }
        val normal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 12f; this.typeface = typeface }
        val bold = Paint(normal).apply { textSize = 13f; this.typeface = Typeface.create(typeface, Typeface.BOLD) }
        val date = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        var pageNumber = 0
        var y = 171f
        var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        var canvas = page.canvas
        fun header() {
            canvas.drawText("MARVEL", 42f, 55f, title)
            canvas.drawText("KHATA / BILL STATEMENT", 42f, 78f, bold)
            canvas.drawText("Generated: $date", 42f, 101f, normal)
            canvas.drawLine(42f, 118f, 553f, 118f, normal)
            canvas.drawText("Customer", 42f, 145f, bold); canvas.drawText("Type", 280f, 145f, bold); canvas.drawText("Amount", 450f, 145f, bold)
        }
        header()
        entries.forEach { e ->
            val needed = if (e.note.isNotBlank()) 42f else 25f
            if (y + needed > 770f) {
                doc.finishPage(page)
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
                canvas = page.canvas
                y = 171f
                header()
            }
            canvas.drawText(e.party.take(30), 42f, y, normal)
            canvas.drawText(e.kind, 280f, y, normal)
            canvas.drawText("Rs. ${e.amount}", 450f, y, normal)
            if (e.note.isNotBlank()) { y += 17f; canvas.drawText(e.note.take(75), 58f, y, normal) }
            y += 25f
        }
        canvas.drawLine(42f, y + 4f, 553f, y + 4f, normal)
        canvas.drawText("Total entries: ${entries.size}", 42f, y + 27f, bold)
        doc.finishPage(page)
        val out = java.io.ByteArrayOutputStream(); doc.writeTo(out); doc.close()
        return out.toByteArray()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarvelApp() {
    val activity = androidx.compose.ui.platform.LocalContext.current as MainActivity
    val entries = remember { mutableStateListOf<KhataEntry>().apply { addAll(activity.loadEntries()) } }
    var party by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("UDHAR") }
    var selectedFont by remember { mutableStateOf(activity.getSharedPreferences("marvel", 0).getString("font", "Default") ?: "Default") }
    var showFonts by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Your entries are saved on this phone") }
    var pendingPdf by remember { mutableStateOf<ByteArray?>(null) }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val bytes = pendingPdf
        if (uri != null && bytes != null) runCatching {
            activity.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            message = "PDF bill saved successfully"
        }.onFailure { message = "Could not save PDF: ${it.message}" }
        pendingPdf = null
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) note = spoken
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF63D6B0), secondary = Color(0xFF91A7FF), background = Color(0xFF101827), surface = Color(0xFF1B2638), onPrimary = Color(0xFF08251D), onBackground = Color.White, onSurface = Color.White)) {
        Scaffold(containerColor = Color(0xFF101827), topBar = {
            CenterAlignedTopAppBar(title = { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("MARVEL", fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("PERSONAL KHATA", fontSize = 10.sp, color = Color(0xFF9EABC0), letterSpacing = 2.sp)
            } }, colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF101827), titleContentColor = Color.White))
        }) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2638)), shape = RoundedCornerShape(22.dp)) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text("Your business at a glance", color = Color(0xFFB8C5D8), fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp)); Text("${entries.size} entries", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text("No fixed 30-entry cap", color = Color(0xFF63D6B0), fontSize = 12.sp)
                        }
                    }
                }
                item { Text("ADD KHATA ENTRY", color = Color(0xFF9EABC0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp) }
                item { OutlinedTextField(value = party, onValueChange = { party = it }, label = { Text("Customer / party name") }, modifier = Modifier.fillMaxWidth(), singleLine = true) }
                item { OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = kind == "UDHAR", onClick = { kind = "UDHAR" }, label = { Text("Udhar / Due") })
                        FilterChip(selected = kind == "JAMA", onClick = { kind = "JAMA" }, label = { Text("Jama / Paid") })
                    }
                }
                item {
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Details / voice note") }, modifier = Modifier.fillMaxWidth(), minLines = 2, trailingIcon = {
                        IconButton(onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your khata details")
                            }
                            runCatching { voiceLauncher.launch(intent) }.onFailure { message = "Speech recognition is not available on this device" }
                        }) { Icon(Icons.Default.Mic, contentDescription = "Voice entry", tint = Color(0xFF63D6B0)) }
                    })
                    Text("No timer is set by MARVEL. Voice duration can still depend on your phone's speech service.", color = Color(0xFF9EABC0), fontSize = 11.sp)
                }
                item {
                    Button(onClick = {
                        val parsed = amount.toDoubleOrNull()
                        if (party.isNotBlank() && parsed != null && parsed > 0) {
                            entries.add(0, KhataEntry(System.currentTimeMillis(), party.trim(), String.format(java.util.Locale.US, "%.2f", parsed), note.trim(), kind, System.currentTimeMillis()))
                            activity.saveEntries(entries.toList())
                            party = ""; amount = ""; note = ""; message = "Entry saved on this phone"
                        } else message = "Enter a party name and valid amount"
                    }, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("SAVE ENTRY", fontWeight = FontWeight.Bold)
                    }
                }
                item { Text(message, color = Color(0xFF63D6B0), fontSize = 12.sp) }
                item {
                    OutlinedTextField(value = searchText, onValueChange = { searchText = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search customer or details") }, leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) })
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("RECENT ENTRIES", color = Color(0xFF9EABC0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        Text("${entries.size} total", color = Color(0xFF63D6B0), fontSize = 12.sp)
                    }
                }
                if (entries.isEmpty()) item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2638))) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.ReceiptLong, null, tint = Color(0xFF91A7FF), modifier = Modifier.size(34.dp)); Spacer(Modifier.height(8.dp))
                            Text("No entries yet", fontWeight = FontWeight.SemiBold); Text("Your saved entries will appear here.", color = Color(0xFF9EABC0), fontSize = 12.sp)
                        }
                    }
                }
                items(entries.filter { it.party.contains(searchText, true) || it.note.contains(searchText, true) }, key = { it.id }) { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2638)), shape = RoundedCornerShape(16.dp)) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) { Text(entry.party, fontWeight = FontWeight.Bold); Text(entry.kind + if (entry.note.isNotBlank()) " • ${entry.note}" else "", color = Color(0xFF9EABC0), fontSize = 12.sp) }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("₹${entry.amount}", color = Color(0xFF63D6B0), fontWeight = FontWeight.Bold)
                                IconButton(onClick = { entries.remove(entry); activity.saveEntries(entries.toList()); message = "Entry deleted" }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Delete, contentDescription = "Delete entry", tint = Color(0xFFFF8D8D), modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2638)), shape = RoundedCornerShape(18.dp)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("PRINT / PDF BILL", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Spacer(Modifier.height(6.dp)); Text("Choose a font and export your entries as a PDF statement.", color = Color(0xFF9EABC0), fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp)); OutlinedButton(onClick = { showFonts = true }) { Text("Bill font: $selectedFont") }
                            Text("Preview: MARVEL • Invoice • ₹1,250", fontFamily = when(selectedFont) { "Serif" -> FontFamily.Serif; "Monospace" -> FontFamily.Monospace; "Cursive" -> FontFamily.Cursive; else -> FontFamily.SansSerif }, fontSize = 18.sp)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = {
                                if (entries.isEmpty()) message = "Add an entry before exporting a bill"
                                else { pendingPdf = activity.createBillPdf(entries.toList(), selectedFont); pdfLauncher.launch("MARVEL-bill.pdf") }
                            }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text("EXPORT PDF BILL") }
                        }
                    }
                }
                item { Text("Data is currently stored on this phone only. OTP login and cloud sync need your own Firebase project setup.", color = Color(0xFFFFD18A), fontSize = 11.sp); Spacer(Modifier.height(18.dp)) }
            }
        }
        if (showFonts) AlertDialog(onDismissRequest = { showFonts = false }, title = { Text("Choose bill font") }, text = {
            Column { listOf("Default", "Serif", "Monospace", "Cursive").forEach { font -> TextButton(onClick = { selectedFont = font; activity.getSharedPreferences("marvel", 0).edit().putString("font", font).apply(); showFonts = false }) { Text(font) } } }
        }, confirmButton = { TextButton(onClick = { showFonts = false }) { Text("Close") } })
    }
}
