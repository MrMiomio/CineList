package it.cinelist.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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

data class Film(
    val id: Int,
    val title: String,
    val year: String,
    val plot: String,
    val poster: String
)

data class Source(val name: String, val type: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("cinelist", MODE_PRIVATE)

        setContent {
            var key by remember {
                mutableStateOf(prefs.getString("watchmode_key", "") ?: "")
            }
            var query by remember { mutableStateOf("") }
            var films by remember { mutableStateOf(listOf<Film>()) }
            var watched by remember {
                mutableStateOf(prefs.getStringSet("watched", emptySet())?.toSet() ?: emptySet())
            }
            var todo by remember {
                mutableStateOf(prefs.getStringSet("todo", emptySet())?.toSet() ?: emptySet())
            }
            var ratings by remember {
                mutableStateOf(prefs.getString("ratings", "") ?: "")
            }
            var tab by remember { mutableIntStateOf(0) }
            var settings by remember { mutableStateOf(key.isBlank()) }
            var status by remember { mutableStateOf("Cerca un film per iniziare.") }
            var busy by remember { mutableStateOf(false) }
            var selectedFilm by remember { mutableStateOf<Film?>(null) }
            var detailBusy by remember { mutableStateOf(false) }
            var sources by remember { mutableStateOf(listOf<Source>()) }
            var sourceStatus by remember { mutableStateOf("") }

            val scope = rememberCoroutineScope()

            fun saveLocal() {
                prefs.edit()
                    .putStringSet("watched", watched)
                    .putStringSet("todo", todo)
                    .putString("ratings", ratings)
                    .apply()
            }

            fun setRating(id: Int, value: Int) {
                ratings = ratings.split("|")
                    .filterNot { it.startsWith("$id:") || it.isBlank() }
                    .plus("$id:$value")
                    .joinToString("|")
                saveLocal()
            }

            fun loadDetails(film: Film) {
                selectedFilm = film
                detailBusy = true
                sources = emptyList()
                sourceStatus = ""

                scope.launch {
                    try {
                        val detailed = withContext(Dispatchers.IO) {
                            val url = "https://api.watchmode.com/v1/title/${film.id}/details/?apiKey=${enc(key)}"
                            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                                val body = response.body?.string().orEmpty()
                                if (!response.isSuccessful) {
                                    error("Watchmode ${response.code}: impossibile caricare i dettagli.")
                                }
                                JSONObject(body)
                            }
                        }

                        selectedFilm = film.copy(
                            title = detailed.optString("title").ifBlank { film.title },
                            year = detailed.optString("year").ifBlank { film.year },
                            plot = detailed.optString("plot_overview")
                                .ifBlank { film.plot },
                            poster = detailed.optString("poster")
                                .ifBlank { detailed.optString("image_url") }
                                .ifBlank { film.poster }
                        )
                    } catch (e: Exception) {
                        sourceStatus = "Dettagli non disponibili: ${e.message}"
                    } finally {
                        detailBusy = false
                    }
                }
            }

            fun loadSources(film: Film) {
                sourceStatus = "Cerco le piattaforme in Italia…"
                sources = emptyList()

                scope.launch {
                    try {
                        val list = withContext(Dispatchers.IO) {
                            val url = "https://api.watchmode.com/v1/title/${film.id}/sources/?apiKey=${enc(key)}&regions=IT"
                            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                                val body = response.body?.string().orEmpty()
                                if (!response.isSuccessful) error("Risposta ${response.code}")
                                val arr = JSONArray(body)
                                (0 until arr.length()).mapNotNull { n ->
                                    val o = arr.optJSONObject(n) ?: return@mapNotNull null
                                    Source(
                                        o.optString("name", "Streaming"),
                                        o.optString("type", "")
                                    )
                                }.distinctBy { it.name + it.type }
                            }
                        }
                        sources = list
                        sourceStatus = if (list.isEmpty()) {
                            "Nessuna disponibilità trovata in Italia."
                        } else {
                            "Disponibile su:"
                        }
                    } catch (e: Exception) {
                        sourceStatus = "Errore streaming: ${e.message}"
                    }
                }
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Gold,
                    secondary = Gold,
                    background = Bg,
                    surface = Panel
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Bg) {
                    Column(
                        Modifier.fillMaxSize().padding(16.dp)
                    ) {
                        Text(
                            Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween
) {
    Text(
        "CineList",
        color = Gold,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold
    )
    TextButton(onClick = {
        selectedFilm = null
        tab = 0
    }) {
        Text("⌂ Home", color = Gold, fontWeight = FontWeight.Bold)
    }
}
                        )
                        Text("Il tuo cinema personale", color = Muted)
                        Spacer(Modifier.height(12.dp))

                        if (selectedFilm != null) {
                            val film = selectedFilm!!

                            TextButton(onClick = { selectedFilm = null }) {
                                Text("← Torna ai risultati", color = Gold)
                            }

                            LazyColumn(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    if (film.poster.isNotBlank()) {
                                        AsyncImage(
                                            model = film.poster,
                                            contentDescription = "Locandina ${film.title}",
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(300.dp)
                                        )
                                    } else {
                                        Box(
                                            Modifier.fillMaxWidth()
                                                .height(180.dp)
                                                .background(Panel),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("Locandina non disponibile", color = Muted)
                                        }
                                    }

                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        film.title,
                                        color = Gold,
                                        fontSize = 25.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(film.year, color = Muted)

                                    Spacer(Modifier.height(12.dp))
                                    Text("Trama", color = Gold, fontWeight = FontWeight.Bold)
                                    Text(
                                        film.plot.ifBlank { "Trama non disponibile." },
                                        color = Color.White
                                    )

                                    if (detailBusy) {
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(Modifier.fillMaxWidth())
                                        Text("Caricamento dettagli…", color = Muted)
                                    }

                                    if (film.id.toString() in watched) {
                                        Text("◉ Già visto", color = Gold)
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            watched = watched + film.id.toString()
                                            todo = todo - film.id.toString()
                                            saveLocal()
                                        }) {
                                            Text("◉ Già visto")
                                        }
                                        OutlinedButton(onClick = {
                                            todo = todo + film.id.toString()
                                            watched = watched - film.id.toString()
                                            saveLocal()
                                        }) {
                                            Text("＋ Da vedere")
                                        }
                                    }

                                    val rating = ratings.split("|")
                                        .firstOrNull { it.startsWith("${film.id}:") }
                                        ?.substringAfter(":")?.toIntOrNull() ?: 0

                                    Spacer(Modifier.height(8.dp))
                                    Text("Il tuo voto", color = Gold)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        (1..5).forEach { n ->
                                            TextButton(
                                                onClick = { setRating(film.id, n) },
                                                contentPadding = PaddingValues(2.dp)
                                            ) {
                                                Text(
                                                    if (n <= rating) "★" else "☆",
                                                    color = Gold,
                                                    fontSize = 25.sp
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(8.dp))
                                    Button(
                                        onClick = { loadSources(film) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Controlla streaming in Italia")
                                    }

                                    Text(sourceStatus, color = Gold)
                                    sources.forEach {
                                        Text("• ${it.name} ${it.type}", color = Color.White)
                                    }
                                }
                            }
                        } else {
                            TabRow(
                                selectedTabIndex = tab,
                                containerColor = Bg,
                                contentColor = Gold
                            ) {
                                listOf("Cerca", "Da vedere", "Già visti")
                                    .forEachIndexed { i, label ->
                                        Tab(
                                            selected = tab == i,
                                            onClick = { tab = i },
                                            text = { Text(label) }
                                        )
                                    }
                            }

                            Spacer(Modifier.height(10.dp))

                            if (tab == 0) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Titolo del film") },
                                    singleLine = true
                                )

                                Spacer(Modifier.height(6.dp))

                                Button(
                                    onClick = {
                                        if (key.isBlank()) {
                                            settings = true
                                        } else if (query.trim().length < 2) {
                                            status = "Scrivi almeno due caratteri."
                                        } else {
                                            scope.launch {
                                                busy = true
                                                status = "Ricerca in corso…"
                                                try {
                                                    val found = withContext(Dispatchers.IO) {
                                                        val url = "https://api.watchmode.com/v1/search/?apiKey=${enc(key)}&search_field=name&search_value=${enc(query.trim())}&types=movie"
                                                        client.newCall(Request.Builder().url(url).build())
                                                            .execute().use { response ->
                                                                val body = response.body?.string().orEmpty()
                                                                if (!response.isSuccessful) {
                                                                    error("Watchmode ${response.code}: controlla chiave e piano.")
                                                                }
                                                                val arr = JSONObject(body)
                                                                    .optJSONArray("title_results") ?: JSONArray()

                                                                (0 until arr.length()).mapNotNull { n ->
                                                                    val o = arr.optJSONObject(n)
                                                                        ?: return@mapNotNull null
                                                                    Film(
                                                                        o.optInt("id"),
                                                                        o.optString("name", "Film"),
                                                                        o.optString("year", ""),
                                                                        o.optString("plot_overview", "Apri per caricare la trama."),
                                                                        o.optString("image_url", "")
                                                                    )
                                                                }
                                                            }
                                                    }
                                                    films = found
                                                    status = if (found.isEmpty()) {
                                                        "Nessun risultato."
                                                    } else {
                                                        "${found.size} risultati trovati. Tocca un film per i dettagli."
                                                    }
                                                } catch (e: Exception) {
                                                    status = "Errore: ${e.message}"
                                                } finally {
                                                    busy = false
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Cerca")
                                }

                                if (busy) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                }
                                Text(status, color = Muted, fontSize = 12.sp)
                            }

                            val visible = when (tab) {
                                1 -> films.filter { it.id.toString() in todo }
                                2 -> films.filter { it.id.toString() in watched }
                                else -> films
                            }

                            LazyColumn(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(visible, key = { it.id }) { film ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { loadDetails(film) },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Panel)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (film.poster.isNotBlank()) {
                                                AsyncImage(
                                                    model = film.poster,
                                                    contentDescription = "Locandina ${film.title}",
                                                    modifier = Modifier.width(88.dp).height(132.dp)
                                                )
                                            } else {
                                                Box(
                                                    Modifier.width(88.dp).height(132.dp)
                                                        .background(Color.DarkGray),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text("No poster", color = Muted)
                                                }
                                            }

                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    film.title,
                                                    color = Gold,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 17.sp
                                                )
                                                Text(film.year, color = Muted, fontSize = 12.sp)
                                                Text(
                                                    "Tocca per aprire i dettagli",
                                                    color = Color.White,
                                                    fontSize = 12.sp
                                                )
                                                if (film.id.toString() in watched) {
                                                    Text("◉ Già visto", color = Gold)
                                                }
                                                if (film.id.toString() in todo) {
                                                    Text("＋ Da vedere", color = Gold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        TextButton(onClick = { settings = true }) {
                            Text("Impostazioni Watchmode", color = Gold)
                        }
                    }
                }
            }

            if (settings) {
                AlertDialog(
                    onDismissRequest = { settings = false },
                    title = { Text("Collega Watchmode") },
                    text = {
                        Column {
                            Text("Inserisci la tua chiave API. Sarà salvata solo nelle preferenze locali dell'app.")
                            OutlinedTextField(
                                value = key,
                                onValueChange = { key = it },
                                label = { Text("Chiave API") },
                                singleLine = true
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            prefs.edit().putString("watchmode_key", key.trim()).apply()
                            settings = false
                        }) {
                            Text("Salva")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { settings = false }) {
                            Text("Annulla")
                        }
                    }
                )
            }
        }
    }
}

private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
