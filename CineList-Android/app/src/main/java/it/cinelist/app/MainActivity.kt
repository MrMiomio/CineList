package it.cinelist.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

private val Gold = Color(0xFFD8B15B)
private val Bg = Color(0xFF101116)
private val Panel = Color(0xFF1C1E27)
private val Muted = Color(0xFFB7B8C0)
private val client = OkHttpClient()

data class Film(val id: Int, val title: String, val year: String, val plot: String, val poster: String)
data class Source(val name: String, val type: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("cinelist", MODE_PRIVATE)
        setContent {
            var key by remember { mutableStateOf(prefs.getString("watchmode_key", "") ?: "") }
            var query by remember { mutableStateOf("") }
            var films by remember { mutableStateOf(listOf<Film>()) }
            var watched by remember { mutableStateOf(prefs.getStringSet("watched", emptySet())?.toSet() ?: emptySet()) }
            var todo by remember { mutableStateOf(prefs.getStringSet("todo", emptySet())?.toSet() ?: emptySet()) }
            var ratings by remember { mutableStateOf(prefs.getString("ratings", "") ?: "") }
            var tab by remember { mutableIntStateOf(0) }
            var settings by remember { mutableStateOf(key.isBlank()) }
            var status by remember { mutableStateOf("Cerca un film per iniziare.") }
            var busy by remember { mutableStateOf(false) }
            var sourcesFilm by remember { mutableIntStateOf(-1) }
            var sources by remember { mutableStateOf(listOf<Source>()) }
            var sourceStatus by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()

            fun saveLocal() {
                prefs.edit().putStringSet("watched", watched).putStringSet("todo", todo)
                    .putString("ratings", ratings).apply()
            }

            MaterialTheme(colorScheme = darkColorScheme(primary = Gold, secondary = Gold, background = Bg, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Bg) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        Text("CineList", color = Gold, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text("Il tuo cinema personale", color = Muted)
                        Spacer(Modifier.height(12.dp))
                        TabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Gold) {
                            listOf("Cerca", "Da vedere", "Già visti").forEachIndexed { i, label ->
                                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (tab == 0) {
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Titolo del film") }, singleLine = true)
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = {
                                if (key.isBlank()) settings = true
                                else if (query.trim().length < 2) status = "Scrivi almeno due caratteri."
                                else scope.launch {
                                    busy = true
                                    status = "Ricerca in corso…"
                                    try {
                                        val found = withContext(Dispatchers.IO) {
                                            val url = "https://api.watchmode.com/v1/search/?apiKey=${enc(key)}&search_field=name&search_value=${enc(query.trim())}&types=movie"
                                            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                                                val body = response.body?.string().orEmpty()
                                                if (!response.isSuccessful) error("Watchmode ${response.code}: controlla chiave e piano.")
                                                val arr = JSONObject(body).optJSONArray("title_results") ?: JSONArray()
                                                (0 until arr.length()).mapNotNull { n ->
                                                    val o = arr.optJSONObject(n) ?: return@mapNotNull null
                                                    Film(o.optInt("id"), o.optString("name", "Film"), o.optString("year", ""), o.optString("plot_overview", "Trama non disponibile"), o.optString("image_url", ""))
                                                }
                                            }
                                        }
                                        films = found
                                        status = if (found.isEmpty()) "Nessun risultato." else "${found.size} risultati trovati."
                                    } catch (e: Exception) { status = "Errore: ${e.message}" }
                                    finally { busy = false }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Cerca") }
                            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(status, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                        } else {
                            Text(if (tab == 1) "La tua lista Da vedere" else "I film Già visti", color = Gold)
                        }

                        val visible = when (tab) {
                            1 -> films.filter { it.id.toString() in todo }
                            2 -> films.filter { it.id.toString() in watched }
                            else -> films
                        }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(visible, key = { it.id }) { film ->
                                Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                                    Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (film.poster.isNotBlank()) AsyncImage(film.poster, "Locandina ${film.title}", Modifier.width(88.dp).height(132.dp))
                                        else Box(Modifier.width(88.dp).height(132.dp).background(Color.DarkGray), contentAlignment = Alignment.Center) { Text("No poster", color = Muted) }
                                        Column(Modifier.weight(1f)) {
                                            Text(film.title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                            Text(film.year, color = Muted, fontSize = 12.sp)
                                            Text(film.plot, color = Color.White, fontSize = 12.sp, maxLines = 4)
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Button(onClick = { watched = watched + film.id.toString(); todo = todo - film.id.toString(); saveLocal() }) { Text(if (film.id.toString() in watched) "Visto ✓" else "Già visto") }
                                                OutlinedButton(onClick = { todo = todo + film.id.toString(); watched = watched - film.id.toString(); saveLocal() }) { Text(if (film.id.toString() in todo) "In lista ✓" else "Da vedere") }
                                            }
                                            val rating = ratings.split("|").firstOrNull { it.startsWith("${film.id}:") }?.substringAfter(":")?.toIntOrNull() ?: 0
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("Voto", color = Muted, fontSize = 12.sp)
                                                (1..5).forEach { n -> TextButton(onClick = {
                                                    ratings = ratings.split("|").filterNot { it.startsWith("${film.id}:") || it.isBlank() }.plus("${film.id}:$n").joinToString("|")
                                                    saveLocal()
                                                }, contentPadding = PaddingValues(0.dp)) { Text(if (n <= rating) "★" else "☆", color = Gold) } }
                                            }
                                            TextButton(onClick = {
                                                scope.launch {
                                                    sourcesFilm = film.id
                                                    sourceStatus = "Cerco le piattaforme in Italia…"
                                                    sources = emptyList()
                                                    try {
                                                        val list = withContext(Dispatchers.IO) {
                                                            val url = "https://api.watchmode.com/v1/title/${film.id}/sources/?apiKey=${enc(key)}&regions=IT"
                                                            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                                                                val body = response.body?.string().orEmpty()
                                                                if (!response.isSuccessful) error("Risposta ${response.code}")
                                                                val arr = JSONArray(body)
                                                                (0 until arr.length()).mapNotNull { n ->
                                                                    val o = arr.optJSONObject(n) ?: return@mapNotNull null
                                                                    Source(o.optString("name", "Streaming"), o.optString("type", ""))
                                                                }.distinctBy { it.name + it.type }
                                                            }
                                                        }
                                                        sources = list
                                                        sourceStatus = if (list.isEmpty()) "Nessuna disponibilità trovata." else "Disponibile su:"
                                                    } catch (e: Exception) { sourceStatus = "Errore: ${e.message}" }
                                                }
                                            }, contentPadding = PaddingValues(0.dp)) { Text("Streaming Italia", color = Gold, fontSize = 12.sp) }
                                        }
                                    }
                                }
                                if (sourcesFilm == film.id) {
                                    Text(sourceStatus, color = Gold)
                                    sources.forEach { Text("• ${it.name} ${it.type}", color = Color.White, fontSize = 12.sp) }
                                }
                            }
                        }
                        TextButton(onClick = { settings = true }) { Text("Impostazioni Watchmode", color = Gold) }
                    }
                }
            }

            if (settings) AlertDialog(
                onDismissRequest = { settings = false },
                title = { Text("Collega Watchmode") },
                text = { Column {
                    Text("Inserisci la tua chiave API. Sarà salvata solo nelle preferenze locali dell'app.")
                    OutlinedTextField(key, { key = it }, label = { Text("Chiave API") }, singleLine = true)
                } },
                confirmButton = { TextButton(onClick = { prefs.edit().putString("watchmode_key", key.trim()).apply(); settings = false }) { Text("Salva") } },
                dismissButton = { TextButton(onClick = { settings = false }) { Text("Annulla") } }
            )
        }
    }
}

private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
