package com.amz.weather

import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private val Night = Color(0xFF0B1020)
private val Panel = Color(0xFF151E32)
private val Muted = Color(0xFFAAB6CC)
private val Accent = Color(0xFF7DD3FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WeatherScreen() }
    }
}

@Composable
private fun WeatherScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cityQuery by remember { mutableStateOf("") }
    var weather by remember { mutableStateOf<Weather?>(null) }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun load(place: Place) {
        loading = true
        searching = false
        results = emptyList()
        error = null
        scope.launch {
            try {
                weather = withContext(Dispatchers.IO) { WeatherApi.forecast(place) }
            } catch (e: Exception) {
                error = "Could not load weather. Check your connection and try again."
            } finally { loading = false }
        }
    }

    fun search() {
        if (cityQuery.isBlank()) return
        loading = true
        error = null
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { WeatherApi.searchCity(cityQuery.trim()) }
                results = found
                searching = true
                if (found.isEmpty()) error = "No city found. Try another spelling."
            } catch (e: Exception) {
                error = "City search failed. Please try again."
            } finally { loading = false }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val allowed = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (allowed) {
            val manager = context.getSystemService(LocationManager::class.java)
            val location = try {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
                    manager.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                else manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } catch (_: Exception) { null }
            if (location != null) {
                load(Place("My location", "", location.latitude, location.longitude))
            } else error = "Location is not available yet. Search for a city instead."
        } else error = "Location permission was not granted."
    }

    LaunchedEffect(Unit) { load(Place("Berlin", "Germany", 52.52, 13.405)) }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Night, surface = Panel, primary = Accent, onBackground = Color.White,
        onSurface = Color.White, secondary = Muted
    )) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF182B49), Night, Night)))) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 26.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("AMZ WEATHER", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                            Text("Weather, beautifully clear.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                        IconButton(onClick = {
                            permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                        }) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "Use my location", tint = Accent)
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().background(Color(0xFF202C43), RoundedCornerShape(18.dp)).padding(horizontal = 15.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Search, null, tint = Muted)
                        Spacer(Modifier.width(10.dp))
                        BasicTextField(
                            value = cityQuery, onValueChange = { cityQuery = it },
                            modifier = Modifier.weight(1f), singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { search() }),
                            decorationBox = { inner ->
                                if (cityQuery.isEmpty()) Text("Search a city...", color = Muted)
                                inner()
                            }
                        )
                        TextButton(onClick = { search() }) { Text("Search", color = Accent) }
                    }
                }
                if (searching && results.isNotEmpty()) {
                    item { Text("SEARCH RESULTS", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp) }
                    items(results) { place ->
                        Row(
                            Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.LocationOn, null, tint = Accent)
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text(place.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Text(place.country, color = Muted, fontSize = 12.sp)
                            }
                            TextButton(onClick = { load(place) }) { Text("View", color = Accent) }
                        }
                    }
                }
                if (loading) item {
                    Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                }
                error?.let { message -> item {
                    Text(message, color = Color(0xFFFCA5A5), fontSize = 13.sp)
                } }
                weather?.let { w ->
                    item { CurrentWeather(w) }
                    item { SectionTitle("HOURLY FORECAST", "Next 24 hours") }
                    item { HourlyCard(w.hours) }
                    item { SectionTitle("7-DAY FORECAST", "A look ahead") }
                    item { DailyCard(w.days) }
                    item { SectionTitle("TODAY'S DETAILS", "The little things that matter") }
                    item { DetailsCard(w) }
                    item {
                        Text("Weather data by Open-Meteo", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CurrentWeather(w: Weather) {
    val transition = rememberInfiniteTransition(label = "weather")
    val floatY by transition.animateFloat(
        initialValue = 0f, targetValue = -10f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float"
    )
    val (description, symbol) = weatherLabel(w.code)
    Column(
        Modifier.fillMaxWidth().background(
            Brush.linearGradient(listOf(Color(0xFF29496D), Color(0xFF182B49), Color(0xFF1A2440))),
            RoundedCornerShape(28.dp)
        ).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LocationOn, null, tint = Accent, modifier = Modifier.size(16.dp))
            Text(w.place, color = Color.White, fontWeight = FontWeight.Medium)
        }
        Text(symbol, fontSize = 76.sp, modifier = Modifier.offset(y = floatY.dp))
        Text("${w.temperature}°", color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Light, letterSpacing = (-4).sp)
        Text(description, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Text("Feels like ${w.feelsLike}°", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 5.dp))
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            MiniStat("HUMIDITY", "${w.humidity}%", "💧")
            MiniStat("WIND", "${w.wind} km/h", "🌬")
            MiniStat("UV INDEX", String.format(Locale.getDefault(), "%.1f", w.uv), "☀️")
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, emoji: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 18.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 0.8.sp)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column {
        Text(title, color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
        Text(subtitle, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HourlyCard(hours: List<HourForecast>) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .background(Panel, RoundedCornerShape(20.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(19.dp)
    ) {
        hours.filterIndexed { index, _ -> index % 2 == 0 }.take(12).forEach { hour ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(hour.time, color = Muted, fontSize = 11.sp)
                Text(weatherLabel(hour.code).second, fontSize = 22.sp, modifier = Modifier.padding(vertical = 8.dp))
                Text("${hour.temperature}°", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DailyCard(days: List<DayForecast>) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(16.dp)) {
        days.forEachIndexed { index, day ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (index == 0) "Today" else day.day, color = Color.White, modifier = Modifier.weight(1f), fontSize = 14.sp)
                Text(weatherLabel(day.code).second, fontSize = 20.sp, modifier = Modifier.weight(0.7f))
                Text("${day.low}°", color = Muted, modifier = Modifier.width(42.dp))
                Box(Modifier.weight(1.2f).height(5.dp).background(Color(0xFF33435C), CircleShape)) {
                    Box(Modifier.fillMaxWidth((day.high - day.low).coerceIn(1, 18) / 18f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF60A5FA), Color(0xFFFBBF24))), CircleShape))
                }
                Text("${day.high}°", color = Color.White, modifier = Modifier.width(42.dp), textAlign = androidx.compose.ui.text.style.TextAlign.End)
            }
            if (index != days.lastIndex) HorizontalDivider(color = Color(0x223A4A64))
        }
    }
}

@Composable
private fun DetailsCard(w: Weather) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(16.dp)) {
        DetailRow("Feels like", "${w.feelsLike}°", "🌡")
        DetailRow("Humidity", "${w.humidity}%", "💧")
        DetailRow("Wind speed", "${w.wind} km/h", "🌬")
        DetailRow("UV index", String.format(Locale.getDefault(), "%.1f", w.uv), "☀️")
        DetailRow("Sunrise", w.sunrise, "🌅")
        DetailRow("Sunset", w.sunset, "🌇")
    }
}

@Composable
private fun DetailRow(label: String, value: String, emoji: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 18.sp)
        Text(label, color = Muted, modifier = Modifier.weight(1f).padding(start = 12.dp), fontSize = 14.sp)
        Text(value, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

private fun weatherLabel(code: Int): Pair<String, String> = when (code) {
    0 -> "Clear sky" to "☀️"
    1, 2 -> "Mostly clear" to "🌤️"
    3 -> "Overcast" to "☁️"
    45, 48 -> "Foggy" to "🌫️"
    51, 53, 55, 56, 57 -> "Drizzle" to "🌦️"
    61, 63, 65, 66, 67, 80, 81, 82 -> "Rain" to "🌧️"
    71, 73, 75, 77, 85, 86 -> "Snow" to "❄️"
    95, 96, 99 -> "Thunderstorm" to "⛈️"
    else -> "Weather" to "🌤️"
}
