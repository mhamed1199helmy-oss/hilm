package com.hilm.adhan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.GeomagneticField
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Surface
import android.view.WindowManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.core.app.NotificationManagerCompat
import android.app.NotificationManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    private val tick = mutableIntStateOf(0)

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        tick.intValue = tick.intValue + 1
    }

    private val locationPerm =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { it }) detectPlace() else tick.intValue = tick.intValue + 1
        }

    private val pickAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: Exception) {
            }
            Prefs.setCustomUri(this, uri.toString())
            Prefs.setMuezzin(this, "custom")
            tick.intValue = tick.intValue + 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()
        if (!Prefs.hasPlace(this)) askLocation()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HilmTheme {
                    val version = tick.intValue
                    AppRoot(
                        onPickAudio = { pickAudio.launch(arrayOf("audio/*")) },
                        onChanged = { tick.intValue = tick.intValue + 1 },
                        onAskNotifications = { askNotificationPermission() },
                        onUseMyLocation = { askLocation() },
                        version = version
                    )
                }
            }
        }
    }

    /** Asks for the location permission, or goes straight to a fix when it is already granted. */
    private fun askLocation() {
        if (Place.hasPermission(this)) {
            detectPlace()
            return
        }
        try {
            locationPerm.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } catch (e: Exception) {
            tick.intValue = tick.intValue + 1
        }
    }

    /** One fix, saved as the current place, then the whole app re-reads its times. */
    private fun detectPlace() {
        Place.detect(this) { city ->
            if (city != null) {
                Prefs.setPlace(this, city.name, city.gov, city.lat, city.lon, true)
                PrayerAlarmScheduler.scheduleAll(this)
            }
            tick.intValue = tick.intValue + 1
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun AppRoot(
    onPickAudio: () -> Unit,
    onChanged: () -> Unit,
    onAskNotifications: () -> Unit,
    onUseMyLocation: () -> Unit,
    version: Int
) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var showCities by remember { mutableStateOf(false) }

    // targetSdk 35 draws edge-to-edge: keep the content clear of the status bar and
    // let the bottom bar pad itself for the system navigation bar.
    Column(
        Modifier.fillMaxSize().background(HilmBg).windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            // The photo sits behind every tab; long text gets a heavier scrim than the times.
            val scrim = when {
                showCities -> floatArrayOf(0.86f, 0.84f, 0.90f, 0.96f)
                tab == 1 -> floatArrayOf(0.62f, 0.48f, 0.58f, 0.92f)
                tab == 2 -> floatArrayOf(0.82f, 0.80f, 0.86f, 0.95f)
                tab == 3 -> floatArrayOf(0.86f, 0.84f, 0.90f, 0.96f)
                tab == 4 -> floatArrayOf(0.84f, 0.82f, 0.88f, 0.96f)
                else -> floatArrayOf(0.50f, 0.34f, 0.46f, 0.88f)
            }
            HilmBackground(scrim[0], scrim[1], scrim[2], scrim[3]) {
            if (showCities) {
                CityPicker(
                    onBack = { showCities = false },
                    onPicked = { city ->
                        Prefs.setCity(ctx, city.name, city.gov, city.lat, city.lon)
                        PrayerAlarmScheduler.scheduleAll(ctx)
                        showCities = false
                        onChanged()
                    }
                )
            } else if (tab == 0) {
                HomeScreen(
                    version = version,
                    onOpenCities = { showCities = true },
                    onUseMyLocation = onUseMyLocation,
                    onChanged = onChanged
                )
            } else if (tab == 1) {
                QiblaScreen()
            } else if (tab == 2) {
                AdhkarScreen()
            } else if (tab == 3) {
                StoriesScreen()
            } else {
                SettingsScreen(
                    version = version,
                    onPickAudio = onPickAudio,
                    onChanged = onChanged,
                    onAskNotifications = onAskNotifications
                )
            }
            }
        }
        BottomBar(tab) { index ->
            tab = index
            showCities = false
        }
    }
}

@Composable
private fun StoriesScreen() {
    var open by remember { mutableStateOf(-1) }
    val story = Stories.all.firstOrNull { it.id == open }
    if (story == null) {
        StoriesList(onOpen = { open = it })
    } else {
        StoryReader(story = story, onBack = { open = -1 })
    }
}

/** "دقيقة" / "دقيقتان" / "٣ دقائق" without a library. */
private fun readingTime(minutes: Int): String = when {
    minutes <= 1 -> "دقيقة واحدة"
    minutes == 2 -> "دقيقتان"
    minutes <= 10 -> minutes.toString() + " دقائق"
    else -> minutes.toString() + " دقيقة"
}

@Composable
private fun StoriesList(onOpen: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("قصص", color = HilmText, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(
            "قصص من القرآن والسيرة، كل قصة بمصدرها.",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(14.dp))
        StoryGroup("قصص الأنبياء", Stories.byGroup(Stories.PROPHETS), onOpen)
        Spacer(Modifier.height(18.dp))
        StoryGroup("قصص الصحابة والسيرة", Stories.byGroup(Stories.COMPANIONS), onOpen)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StoryGroup(title: String, stories: List<Story>, onOpen: (Int) -> Unit) {
    Text(title, color = HilmGold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    for (story in stories) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(HilmGreen)
                .clickable { onOpen(story.id) }
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(story.title, color = HilmText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("قراءة " + readingTime(story.minutes), color = HilmMint, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StoryReader(story: Story, onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 34.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = HilmGold)
            }
            Spacer(Modifier.width(4.dp))
            Text(
                if (story.group == Stories.PROPHETS) "قصص الأنبياء" else "قصص الصحابة والسيرة",
                color = HilmMint.copy(alpha = 0.8f),
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(story.title, color = HilmGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        for (paragraph in story.body.split("\n\n")) {
            Text(
                paragraph,
                color = HilmText,
                fontSize = 17.sp,
                lineHeight = 30.sp,
                textAlign = TextAlign.Justify
            )
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(6.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(HilmGreen)
                .padding(14.dp)
        ) {
            Text("العبرة", color = HilmGold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                story.lesson,
                color = HilmText,
                fontSize = 16.sp,
                lineHeight = 28.sp,
                textAlign = TextAlign.Justify
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "المصدر: " + story.source,
            color = HilmText.copy(alpha = 0.55f),
            fontSize = 12.sp,
            lineHeight = 20.sp
        )
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit) {
    val labels = listOf("الرئيسية", "القبلة", "الأذكار", "قصص", "الإعدادات")
    Row(
        Modifier
            .fillMaxWidth()
            .background(HilmGreen)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            Text(
                label,
                color = if (index == tab) HilmGold else HilmText.copy(alpha = 0.6f),
                fontSize = 14.sp,
                fontWeight = if (index == tab) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .padding(horizontal = 5.dp, vertical = 10.dp)
                    .clickable { onTab(index) }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    version: Int,
    onOpenCities: () -> Unit,
    onUseMyLocation: () -> Unit,
    onChanged: () -> Unit
) {
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
    }
    val times = remember(version, now / 30000L) { Today.times(ctx) }
    val cal = Calendar.getInstance()
    val hijri = remember(version, now / 60000L) {
        Hijri.format(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            Prefs.hijriAdjust(ctx)
        )
    }
    val hour24 = Prefs.hour24(ctx)

    val notificationsOn = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    val exactOn = PrayerAlarmScheduler.canScheduleExact(ctx)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    Prefs.cityName(ctx),
                    color = HilmText,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(Prefs.cityGov(ctx), color = HilmMint, fontSize = 14.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = onUseMyLocation) {
                    Text("موقعي", color = HilmGold, fontSize = 14.sp)
                }
                TextButton(onClick = onOpenCities) {
                    Text("المدينة", color = HilmGold, fontSize = 14.sp)
                }
            }
        }
        if (Prefs.autoPlace(ctx)) {
            Text("الموقع التلقائي من الهاتف", color = HilmMint.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(hijri, color = HilmGold, fontSize = 15.sp)
        Spacer(Modifier.height(16.dp))
        NextPrayerCard(times = times, now = now, hour24 = hour24)
        Spacer(Modifier.height(18.dp))
        for (key in PrayerEngine.PRAYER_KEYS) {
            PrayerRow(key = key, minutes = times.byKey(key), hour24 = hour24, onChanged = onChanged)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "الشروق " + Today.hhmm(times.sunrise, hour24) + " (ليس وقت صلاة)",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 13.sp
        )
        if (!notificationsOn || !exactOn) {
            Spacer(Modifier.height(16.dp))
            Text(
                "الأذان مش هيشتغل غير لما تسمح بالإشعارات والمنبهات الدقيقة من الإعدادات",
                color = HilmGold,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun NextPrayerCard(times: PrayerEngine.Times, now: Long, hour24: Boolean) {
    val next = Today.nextPrayer(times)
    Card(
        colors = CardDefaults.cardColors(containerColor = HilmGreen),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("الصلاة القادمة", color = HilmMint, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            if (next == null) {
                Text("انتهت صلوات اليوم", color = HilmGold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "الفجر " + Today.hhmm(times.fajr, hour24) + " غدًا",
                    color = HilmText,
                    fontSize = 17.sp
                )
            } else {
                Text(
                    Today.prayerName(next),
                    color = HilmGold,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(Today.hhmm(times.byKey(next), hour24), color = HilmText, fontSize = 22.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "بعد " + Today.countdown(Today.millisUntil(times.byKey(next))),
                    color = HilmMint,
                    fontSize = 17.sp
                )
            }
        }
    }
}

@Composable
private fun PrayerRow(key: String, minutes: Int, hour24: Boolean, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember(key) { mutableStateOf(Prefs.enabled(ctx, key)) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Today.prayerName(key), color = HilmText, fontSize = 18.sp, modifier = Modifier.weight(1f))
        Text(Today.hhmm(minutes, hour24), color = HilmMint, fontSize = 18.sp)
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = on,
            onCheckedChange = { value ->
                on = value
                Prefs.setEnabled(ctx, key, value)
                PrayerAlarmScheduler.schedule(ctx, key)
                onChanged()
            }
        )
    }
}


private fun openFullScreenIntentSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        try {
            val i = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
            i.data = Uri.parse("package:" + ctx.packageName)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (e2: Exception) {
            }
        }
    }
}

private fun openExactAlarmSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
            i.data = Uri.parse("package:" + ctx.packageName)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
        } catch (e: Exception) {
        }
    }
}

private const val SENSOR_WORKING = 0
private const val SENSOR_MISSING = 1
private const val SENSOR_FALLBACK = 2

/** Low-pass filter so the compass needle does not jitter. */
private fun lowPass(current: FloatArray?, input: FloatArray): FloatArray {
    if (current == null) return input.clone()
    val out = FloatArray(3)
    for (i in 0 until 3) out[i] = current[i] + 0.15f * (input[i] - current[i])
    return out
}

@Composable
private fun QiblaScreen() {
    val ctx = LocalContext.current
    val lat = Prefs.lat(ctx)
    val lon = Prefs.lon(ctx)
    val qibla = PrayerEngine.qibla(lat, lon).toFloat()
    // The qibla bearing is measured from true north while the sensors report magnetic
    // north, so the phone's heading has to be corrected by the local declination.
    val declination = remember(lat, lon) {
        try {
            GeomagneticField(lat.toFloat(), lon.toFloat(), 0f, System.currentTimeMillis()).declination
        } catch (e: Exception) {
            0f
        }
    }

    var heading by remember { mutableFloatStateOf(Float.NaN) }
    var accuracy by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    var sensorState by remember { mutableIntStateOf(SENSOR_WORKING) }

    DisposableEffect(Unit) {
        val manager = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationSensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magSensor = manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val usable = rotationSensor != null || (accelSensor != null && magSensor != null)

        if (manager == null || !usable) {
            sensorState = SENSOR_MISSING
            onDispose { }
        } else {
            val rotationMatrix = FloatArray(9)
            val remapped = FloatArray(9)
            val orientation = FloatArray(3)
            var gravity: FloatArray? = null
            var geomagnetic: FloatArray? = null
            var smoothed = Float.NaN

            fun screenRotation(): Int = try {
                (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
            } catch (e: Exception) {
                Surface.ROTATION_0
            }

            fun remapToScreen() {
                when (screenRotation()) {
                    Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, remapped
                    )
                    Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, remapped
                    )
                    Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                        rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, remapped
                    )
                    else -> System.arraycopy(rotationMatrix, 0, remapped, 0, 9)
                }
            }

            fun publishHeading() {
                SensorManager.getOrientation(remapped, orientation)
                val magnetic = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f
                val trueNorth = (magnetic + declination + 360f) % 360f
                smoothed = if (smoothed.isNaN()) trueNorth else {
                    var delta = trueNorth - smoothed
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    (smoothed + delta * 0.25f + 360f) % 360f
                }
                heading = smoothed
            }

            fun fromAccelAndMag() {
                val g = gravity
                val m = geomagnetic
                if (g != null && m != null &&
                    SensorManager.getRotationMatrix(rotationMatrix, null, g, m)
                ) {
                    remapToScreen()
                    publishHeading()
                }
            }

            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                            remapToScreen()
                            publishHeading()
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            gravity = lowPass(gravity, event.values)
                            if (rotationSensor == null) fromAccelAndMag()
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            geomagnetic = event.values.clone()
                            if (rotationSensor == null) fromAccelAndMag()
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, status: Int) {
                    if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD ||
                        sensor?.type == Sensor.TYPE_ROTATION_VECTOR
                    ) {
                        accuracy = status
                    }
                }
            }

            if (rotationSensor != null) {
                manager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
                sensorState = SENSOR_WORKING
            } else {
                if (accelSensor != null) {
                    manager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_GAME)
                }
                if (magSensor != null) {
                    manager.registerListener(listener, magSensor, SensorManager.SENSOR_DELAY_GAME)
                }
                sensorState = SENSOR_FALLBACK
            }

            onDispose {
                manager.unregisterListener(listener)
            }
        }
    }

    val unreliable = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("القبلة", color = HilmText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "اتجاه الكعبة من " + Prefs.cityName(ctx) + ": " + qibla.roundToInt() +
                "° من الشمال الحقيقي",
            color = HilmMint,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))

        if (sensorState == SENSOR_MISSING) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HilmGreen),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(
                        "الهاتف ده مافيهوش بوصلة اتجاه",
                        color = HilmGold,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "السهم مش هيتحرك. استخدم الزاوية اللي فوق مع بوصلة عادية، أو قف في مكانك وافتح خرائط جوجل.",
                        color = HilmText,
                        fontSize = 14.sp
                    )
                }
            }
        } else if (heading.isNaN()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = HilmGreen),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp)) {
                    Text(
                        "بندوّر على البوصلة... حرّك الهاتف شوية.",
                        color = HilmText,
                        fontSize = 15.sp
                    )
                }
            }
        } else {
            Canvas(Modifier.size(280.dp)) {
                val c = center
                val radius = size.minDimension / 2f
                drawCircle(color = HilmGreen, radius = radius, center = c)
                drawCircle(
                    color = HilmMint.copy(alpha = 0.3f),
                    radius = radius,
                    center = c,
                    style = Stroke(width = 4f)
                )
                for (tick in 0 until 36) {
                    val degrees = tick * 10f - heading - 90f
                    val radians = degrees * Math.PI.toFloat() / 180f
                    val major = tick % 9 == 0
                    val inner = radius * if (major) 0.82f else 0.9f
                    drawLine(
                        color = if (major) HilmText.copy(alpha = 0.8f) else HilmMint.copy(alpha = 0.35f),
                        start = Offset(c.x + inner * cos(radians), c.y + inner * sin(radians)),
                        end = Offset(c.x + radius * 0.97f * cos(radians), c.y + radius * 0.97f * sin(radians)),
                        strokeWidth = if (major) 4f else 2f
                    )
                }
                val north = ((0f - heading) - 90f) * Math.PI.toFloat() / 180f
                drawLine(
                    color = HilmText.copy(alpha = 0.75f),
                    start = c,
                    end = Offset(c.x + radius * 0.45f * cos(north), c.y + radius * 0.45f * sin(north)),
                    strokeWidth = 5f
                )
                val toQibla = ((qibla - heading) - 90f) * Math.PI.toFloat() / 180f
                val tip = Offset(
                    c.x + radius * 0.78f * cos(toQibla),
                    c.y + radius * 0.78f * sin(toQibla)
                )
                drawLine(color = HilmGold, start = c, end = tip, strokeWidth = 11f)
                drawCircle(color = HilmGold, radius = 15f, center = tip)
                drawCircle(color = HilmBg, radius = 9f, center = c)
                drawCircle(color = HilmGold.copy(alpha = 0.6f), radius = 5f, center = c)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "اتجاه الهاتف: " + heading.roundToInt() + "°",
                color = HilmText,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (unreliable) {
                    "البوصلة مش معايرة. حرّك الهاتف على شكل رقم 8 كام مرة."
                } else {
                    "السهم الذهبي بيشاور على القبلة. لما يجي لفوق، الهاتف بيبقى في اتجاه الكعبة."
                },
                color = if (unreliable) HilmGold else HilmText.copy(alpha = 0.7f),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            if (sensorState == SENSOR_FALLBACK) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "البوصلة شغالة من حساسات التسارع والمجال المغناطيسي.",
                    color = HilmText.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun AdhkarScreen() {
    var mode by remember { mutableStateOf("") }
    if (mode.isEmpty()) {
        AdhkarChooser(onPick = { mode = it })
    } else {
        AdhkarList(mode = mode, onBack = { mode = "" })
    }
}

@Composable
private fun AdhkarChooser(onPick: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
    ) {
        Text("الأذكار", color = HilmText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(
            "اختار أذكار الصباح أو أذكار المساء",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 14.sp
        )
        Spacer(Modifier.height(18.dp))
        AdhkarEntry(
            title = "أذكار الصباح",
            subtitle = "من بعد الفجر لحد الضحى",
            morning = true
        ) { onPick("morning") }
        Spacer(Modifier.height(12.dp))
        AdhkarEntry(
            title = "أذكار المساء",
            subtitle = "من بعد العصر لحد المغرب",
            morning = false
        ) { onPick("evening") }
    }
}

@Composable
private fun AdhkarEntry(
    title: String,
    subtitle: String,
    morning: Boolean,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = HilmGreen),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Canvas(Modifier.size(54.dp)) {
                val r = size.minDimension / 2f
                if (morning) {
                    drawCircle(color = HilmGold, radius = r * 0.42f)
                    for (i in 0 until 8) {
                        val a = (i * 45f) * Math.PI.toFloat() / 180f
                        drawLine(
                            color = HilmGold,
                            start = Offset(center.x + r * 0.6f * cos(a), center.y + r * 0.6f * sin(a)),
                            end = Offset(center.x + r * 0.95f * cos(a), center.y + r * 0.95f * sin(a)),
                            strokeWidth = 3f
                        )
                    }
                } else {
                    drawCircle(
                        color = HilmGold,
                        radius = r * 0.8f,
                        center = Offset(center.x - r * 0.1f, center.y)
                    )
                    drawCircle(
                        color = HilmGreen,
                        radius = r * 0.7f,
                        center = Offset(center.x + r * 0.3f, center.y - r * 0.15f)
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = HilmGold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = HilmMint, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun AdhkarList(mode: String, onBack: () -> Unit) {
    val morning = mode == "morning"
    val list = Adhkar.byMode(morning)
    val counts = remember(mode) { mutableStateMapOf<Int, Int>() }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = HilmGold)
            }
            Spacer(Modifier.width(6.dp))
            Text(
                if (morning) "أذكار الصباح" else "أذكار المساء",
                color = HilmText,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(list) { index, dhikr ->
                val done = counts[index] ?: 0
                Card(
                    colors = CardDefaults.cardColors(containerColor = HilmGreen),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                counts[index] = if (done + 1 >= dhikr.count) dhikr.count else done + 1
                            }
                            .padding(14.dp)
                    ) {
                        Text(dhikr.text, color = HilmText, fontSize = 17.sp, lineHeight = 28.sp)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            done.toString() + " / " + dhikr.count,
                            color = if (done >= dhikr.count) HilmGold else HilmMint,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    version: Int,
    onPickAudio: () -> Unit,
    onChanged: () -> Unit,
    onAskNotifications: () -> Unit
) {
    val ctx = LocalContext.current
    val muezzin = Prefs.muezzin(ctx)
    var hour24 by remember(version) { mutableStateOf(Prefs.hour24(ctx)) }
    var vibrate by remember(version) { mutableStateOf(Prefs.vibrate(ctx)) }
    var adjust by remember(version) { mutableIntStateOf(Prefs.hijriAdjust(ctx)) }
    var playing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(playing) {
        if (playing != null) {
            delay(20_000L)
            playing = null
        }
    }

    fun selectVoice(value: String) {
        Prefs.setMuezzin(ctx, value)
        onChanged()
    }

    fun toggleVoice(value: String) {
        if (playing == value) {
            AdhanService.stop(ctx)
            playing = null
        } else {
            Prefs.setMuezzin(ctx, value)
            AdhanService.preview(ctx)
            playing = value
            onChanged()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("صوت الأذان", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "دوس على اسم الصوت تسمعه، ودوس تاني توقفه.",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        MuezzinRow(
            "أذان Andrewler", Prefs.VOICE_ANDREWLER, muezzin,
            playing == Prefs.VOICE_ANDREWLER,
            onSelect = { selectVoice(Prefs.VOICE_ANDREWLER) },
            onTap = { toggleVoice(Prefs.VOICE_ANDREWLER) }
        )
        MuezzinRow(
            "أذان المسجد النبوي، المدينة", Prefs.VOICE_MEDINA, muezzin,
            playing == Prefs.VOICE_MEDINA,
            onSelect = { selectVoice(Prefs.VOICE_MEDINA) },
            onTap = { toggleVoice(Prefs.VOICE_MEDINA) }
        )
        MuezzinRow(
            "ملف صوتي من هاتفك", "custom", muezzin, playing == "custom",
            onSelect = { selectVoice("custom") },
            onTap = { toggleVoice("custom") }
        )
        if (muezzin == "custom") {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onPickAudio, modifier = Modifier.fillMaxWidth()) {
                Text("اختيار ملف صوتي", color = HilmText)
            }
        }
        Spacer(Modifier.height(20.dp))

        Text("صوت كل صلاة", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "كل صلاة تاخد الصوت الافتراضي، أو صوت تاني، أو من غير أذان خالص.",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(4.dp))
        for (key in PrayerEngine.PRAYER_KEYS) {
            PrayerVoiceRow(key = key, onChanged = onChanged)
        }
        Spacer(Modifier.height(20.dp))

        Text("التنبيهات", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("اهتزاز مع الأذان", color = HilmText, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = vibrate,
                onCheckedChange = { value ->
                    vibrate = value
                    Prefs.setVibrate(ctx, value)
                }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("نظام 24 ساعة", color = HilmText, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = hour24,
                onCheckedChange = { value ->
                    hour24 = value
                    Prefs.setHour24(ctx, value)
                    onChanged()
                }
            )
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onAskNotifications, modifier = Modifier.fillMaxWidth()) {
            Text("السماح بإشعارات الأذان", color = HilmText)
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = {
                try {
                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    i.data = Uri.parse("package:" + ctx.packageName)
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(i)
                } catch (e: Exception) {
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("إيقاف تحسين البطارية لهذا التطبيق", color = HilmText)
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = { openExactAlarmSettings(ctx) }, modifier = Modifier.fillMaxWidth()) {
            Text("إعدادات المنبهات الدقيقة", color = HilmText)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val fsiOn = nm?.canUseFullScreenIntent() ?: true
            Spacer(Modifier.height(10.dp))
            Text(
                if (fsiOn) "شاشة الأذان كاملة: مفعّلة" else "شاشة الأذان كاملة: مقفولة",
                color = if (fsiOn) HilmMint else HilmGold,
                fontSize = 15.sp
            )
            if (!fsiOn) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { openFullScreenIntentSettings(ctx) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("السماح بشاشة الأذان كاملة", color = HilmText)
                }
            }
        }
        Spacer(Modifier.height(20.dp))

        Text("التاريخ الهجري", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text("تقويم أم القرى؛ قد يفرق يومًا عن رؤية دار الإفتاء المصرية", color = HilmText.copy(alpha = 0.6f), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { adjust = adjust - 1; Prefs.setHijriAdjust(ctx, adjust); onChanged() }) {
                Text("-1", color = HilmText)
            }
            Text(
                "التعديل: " + adjust,
                color = HilmMint,
                fontSize = 16.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
            OutlinedButton(onClick = { adjust = adjust + 1; Prefs.setHijriAdjust(ctx, adjust); onChanged() }) {
                Text("+1", color = HilmText)
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "طريقة الحساب: الهيئة المصرية العامة للمساحة (الفجر 19.5°، العشاء 17.5°، مذهب الشافعي).",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "صوت الأذان: Andrewler (Azan.ogg)، ويكيميديا كومنز، رخصة CC BY-SA 4.0.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "صوت الأذان: تسجيل ejaz215 من المسجد النبوي، ويكيميديا كومنز (أصله freesound.org/s/33937)، رخصة CC BY 3.0.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "صورة الغلاف: قاعة الصلاة والمحراب في مدرسة بوعنانية، فاس، للمصور Timothy A. Gonsalves، ويكيميديا كومنز، رخصة CC BY-SA 4.0.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "نص القرآن: مشروع تنزيل، tanzil.net، رخصة CC BY 3.0. متون الأحاديث من الصحيحين والسنن، وهي ملك عام.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "خط الواجهة: Noto Kufi Arabic، رخصة SIL Open Font License 1.1.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Text("حلم، الإصدار 1.3", color = HilmText.copy(alpha = 0.5f), fontSize = 13.sp)
    }
}

@Composable
private fun MuezzinRow(
    label: String,
    value: String,
    current: String,
    isPlaying: Boolean,
    onSelect: () -> Unit,
    onTap: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = current == value, onClick = onSelect)
        Text(
            label,
            color = if (isPlaying) HilmGold else HilmText,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f).clickable { onTap() }.padding(vertical = 8.dp)
        )
        if (isPlaying) {
            Text(
                "إيقاف",
                color = HilmGold,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onTap() }.padding(6.dp)
            )
        }
    }
}

/** One prayer's own voice: the app default, either bundled voice, or no adhan at all. */
@Composable
private fun PrayerVoiceRow(key: String, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember(key) { mutableStateOf(false) }
    val current = if (!Prefs.enabled(ctx, key)) "silent" else Prefs.prayerVoice(ctx, key)
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(Today.prayerName(key), color = HilmText, fontSize = 17.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = { open = true }) {
            Text(prayerVoiceLabel(ctx, current), color = HilmGold, fontSize = 15.sp)
        }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = HilmGreen,
            title = { Text("أذان " + Today.prayerName(key), color = HilmText, fontSize = 18.sp) },
            text = {
                Column {
                    PrayerVoiceChoice(
                        label = "الصوت الافتراضي (" + voiceName(ctx, Prefs.muezzin(ctx)) + ")",
                        value = Prefs.VOICE_DEFAULT,
                        current = current
                    ) { applyPrayerVoice(ctx, key, Prefs.VOICE_DEFAULT); open = false; onChanged() }
                    PrayerVoiceChoice(
                        label = "أذان Andrewler",
                        value = Prefs.VOICE_ANDREWLER,
                        current = current
                    ) { applyPrayerVoice(ctx, key, Prefs.VOICE_ANDREWLER); open = false; onChanged() }
                    PrayerVoiceChoice(
                        label = "أذان المسجد النبوي، المدينة",
                        value = Prefs.VOICE_MEDINA,
                        current = current
                    ) { applyPrayerVoice(ctx, key, Prefs.VOICE_MEDINA); open = false; onChanged() }
                    PrayerVoiceChoice(
                        label = "من غير أذان",
                        value = "silent",
                        current = current
                    ) { applyPrayerVoice(ctx, key, "silent"); open = false; onChanged() }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text("إغلاق", color = HilmGold) }
            }
        )
    }
}

@Composable
private fun PrayerVoiceChoice(
    label: String,
    value: String,
    current: String,
    onPick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onPick() }.padding(vertical = 2.dp)
    ) {
        RadioButton(selected = current == value, onClick = onPick)
        Text(label, color = HilmText, fontSize = 15.sp)
    }
}

private fun applyPrayerVoice(ctx: Context, key: String, voice: String) {
    if (voice == "silent") {
        Prefs.setEnabled(ctx, key, false)
    } else {
        Prefs.setPrayerVoice(ctx, key, voice)
        Prefs.setEnabled(ctx, key, true)
    }
    PrayerAlarmScheduler.schedule(ctx, key)
}

private fun prayerVoiceLabel(ctx: Context, current: String): String = when (current) {
    "silent" -> "من غير أذان"
    Prefs.VOICE_ANDREWLER -> "Andrewler"
    Prefs.VOICE_MEDINA -> "المدينة"
    else -> "افتراضي"
}

private fun voiceName(ctx: Context, voice: String): String = when (voice) {
    Prefs.VOICE_MEDINA -> "المدينة"
    "tone" -> "نغمة المنبّه"
    "custom" -> "ملفك الصوتي"
    else -> "Andrewler"
}

@Composable
private fun CityPicker(onBack: () -> Unit, onPicked: (City) -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) {
                Text("رجوع", color = HilmGold)
            }
            Spacer(Modifier.width(6.dp))
            Text("اختر المدينة", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(Cities.all) { city ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPicked(city) }
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(city.name, color = HilmText, fontSize = 18.sp)
                    Text(city.gov, color = HilmMint, fontSize = 13.sp)
                }
            }
        }
    }
}
