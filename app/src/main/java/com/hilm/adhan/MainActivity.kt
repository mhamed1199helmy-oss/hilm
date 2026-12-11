package com.hilm.adhan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    private val tick = mutableIntStateOf(0)

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        tick.intValue = tick.intValue + 1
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
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                HilmTheme {
                    val version = tick.intValue
                    AppRoot(
                        onPickAudio = { pickAudio.launch(arrayOf("audio/*")) },
                        onTestSound = { AdhanService.preview(this) },
                        onChanged = { tick.intValue = tick.intValue + 1 },
                        onAskNotifications = { askNotificationPermission() },
                        version = version
                    )
                }
            }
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
    onTestSound: () -> Unit,
    onChanged: () -> Unit,
    onAskNotifications: () -> Unit,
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
                HomeScreen(version = version, onOpenCities = { showCities = true }, onChanged = onChanged)
            } else if (tab == 1) {
                QiblaScreen()
            } else if (tab == 2) {
                AdhkarScreen()
            } else {
                SettingsScreen(
                    version = version,
                    onPickAudio = onPickAudio,
                    onTestSound = onTestSound,
                    onChanged = onChanged,
                    onAskNotifications = onAskNotifications
                )
            }
        }
        BottomBar(tab) { index ->
            tab = index
            showCities = false
        }
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit) {
    val labels = listOf("الرئيسية", "القبلة", "الأذكار", "الإعدادات")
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
                fontSize = 15.sp,
                fontWeight = if (index == tab) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .clickable { onTab(index) }
            )
        }
    }
}

@Composable
private fun HomeScreen(version: Int, onOpenCities: () -> Unit, onChanged: () -> Unit) {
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
            TextButton(onClick = onOpenCities) {
                Text("تغيير المدينة", color = HilmGold)
            }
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
        Spacer(Modifier.height(18.dp))
        AlarmStatusCard()
        Spacer(Modifier.height(10.dp))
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

@Composable
private fun AlarmStatusCard() {
    val ctx = LocalContext.current
    val exact = PrayerAlarmScheduler.canScheduleExact(ctx)
    Card(
        colors = CardDefaults.cardColors(containerColor = HilmGreen),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
                if (exact) "المنبهات الدقيقة مفعّلة" else "المنبهات الدقيقة غير مفعّلة: قد يتأخر الأذان",
                color = if (exact) HilmMint else HilmGold,
                fontSize = 14.sp
            )
            if (!exact) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { openExactAlarmSettings(ctx) }) {
                    Text("السماح بالمنبهات الدقيقة", color = HilmText)
                }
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

@Composable
private fun QiblaScreen() {
    val ctx = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(-1f) }

    DisposableEffect(Unit) {
        val manager = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rotation = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rotation, event.values)
                val orientation = FloatArray(3)
                SensorManager.getOrientation(rotation, orientation)
                var degrees = Math.toDegrees(orientation[0].toDouble()).toFloat()
                if (degrees < 0f) degrees += 360f
                azimuth = degrees
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (manager != null && sensor != null) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            if (manager != null) manager.unregisterListener(listener)
        }
    }

    val qibla = PrayerEngine.qibla(Prefs.lat(ctx), Prefs.lon(ctx)).toFloat()
    val hasSensor = azimuth >= 0f
    val needle = qibla - (if (hasSensor) azimuth else 0f)

    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("القبلة", color = HilmText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "اتجاه الكعبة من " + Prefs.cityName(ctx) + ": " + qibla.toInt() + "°",
            color = HilmMint,
            fontSize = 16.sp
        )
        Spacer(Modifier.height(24.dp))
        Canvas(Modifier.size(260.dp)) {
            val c = center
            val radius = size.minDimension / 2f
            drawCircle(color = HilmGreen, radius = radius, center = c)
            drawCircle(color = HilmMint.copy(alpha = 0.35f), radius = radius, center = c, style = Stroke(width = 4f))
            val radians = (needle - 90f) * Math.PI.toFloat() / 180f
            val tip = Offset(
                c.x + radius * 0.8f * cos(radians),
                c.y + radius * 0.8f * sin(radians)
            )
            drawLine(color = HilmGold, start = c, end = tip, strokeWidth = 9f)
            drawCircle(color = HilmGold, radius = 13f, center = tip)
            drawCircle(color = HilmText.copy(alpha = 0.5f), radius = 6f, center = c)
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (hasSensor) "حرّك الهاتف على شكل رقم 8 لمعايرة البوصلة"
            else "لا توجد بوصلة في هذا الهاتف: استخدم الزاوية المكتوبة أعلاه مع بوصلة عادية",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 14.sp
        )
    }
}

@Composable
private fun AdhkarScreen() {
    var morning by remember { mutableStateOf(true) }
    val list = if (morning) Adhkar.morning else Adhkar.evening
    val counts = remember(morning) { mutableStateMapOf<Int, Int>() }

    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { morning = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("أذكار الصباح")
            }
            Button(
                onClick = { morning = false },
                modifier = Modifier.weight(1f)
            ) {
                Text("أذكار المساء")
            }
        }
        Spacer(Modifier.height(12.dp))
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
    onTestSound: () -> Unit,
    onChanged: () -> Unit,
    onAskNotifications: () -> Unit
) {
    val ctx = LocalContext.current
    val muezzin = Prefs.muezzin(ctx)
    var hour24 by remember(version) { mutableStateOf(Prefs.hour24(ctx)) }
    var vibrate by remember(version) { mutableStateOf(Prefs.vibrate(ctx)) }
    var adjust by remember(version) { mutableIntStateOf(Prefs.hijriAdjust(ctx)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("صوت الأذان", color = HilmText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            "الصوت الافتراضي للتطبيق. أي صلاة ممكن يكون لها صوت تاني من تحت.",
            color = HilmText.copy(alpha = 0.6f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(8.dp))
        MuezzinRow("أذان Andrewler", Prefs.VOICE_ANDREWLER, muezzin, onChanged)
        CreditLine("Azan.ogg — Andrewler، ويكيميديا كومنز، رخصة CC BY-SA 4.0")
        MuezzinRow("أذان المسجد النبوي، المدينة", Prefs.VOICE_MEDINA, muezzin, onChanged)
        CreditLine("تسجيل ejaz215 من المسجد النبوي، ويكيميديا كومنز (أصله freesound.org/s/33937)، رخصة CC BY 3.0")
        MuezzinRow("نغمة منبّه الهاتف", "tone", muezzin, onChanged)
        MuezzinRow("ملف صوتي من هاتفك", "custom", muezzin, onChanged)
        if (muezzin == "custom") {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = onPickAudio, modifier = Modifier.fillMaxWidth()) {
                Text("اختيار ملف صوتي", color = HilmText)
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(onClick = onTestSound, modifier = Modifier.fillMaxWidth()) {
            Text("تجربة الصوت", color = HilmText)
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
            "أصوات الأذان: Andrewler (Azan.ogg) عبر ويكيميديا كومنز، رخصة CC BY-SA 4.0؛ وتسجيل ejaz215 من المسجد النبوي عبر ويكيميديا كومنز وأصله freesound.org/s/33937، رخصة CC BY 3.0.",
            color = HilmText.copy(alpha = 0.7f),
            fontSize = 13.sp
        )
        Spacer(Modifier.height(6.dp))
        Text("حلم، الإصدار 1.1", color = HilmText.copy(alpha = 0.5f), fontSize = 13.sp)
    }
}

@Composable
private fun MuezzinRow(label: String, value: String, current: String, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        RadioButton(
            selected = current == value,
            onClick = {
                Prefs.setMuezzin(ctx, value)
                onChanged()
            }
        )
        Text(label, color = HilmText, fontSize = 16.sp)
    }
}

@Composable
private fun CreditLine(text: String) {
    Text(
        text,
        color = HilmText.copy(alpha = 0.55f),
        fontSize = 12.sp,
        modifier = Modifier.padding(start = 44.dp, end = 4.dp, bottom = 6.dp)
    )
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
