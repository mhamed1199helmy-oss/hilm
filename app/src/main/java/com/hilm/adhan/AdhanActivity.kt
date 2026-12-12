package com.hilm.adhan

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Full-screen adhan screen, shown over the lock screen when a prayer arrives.
 * One job: say which prayer it is, show its time, and stop the adhan in one tap.
 */
class AdhanActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        val label = intent?.getStringExtra("prayer") ?: "حلم"

        setContent {
            HilmTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AdhanScreen(
                        label = label,
                        onClose = {
                            AdhanService.stop(this)
                            finish()
                        }
                    )
                }
            }
        }
    }
}

private val ButtonGreen = Color(0xFF1E8A4C)

@Composable
private fun AdhanScreen(label: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var muted by remember { mutableStateOf(false) }
    val key = PrayerEngine.PRAYER_KEYS.firstOrNull { Today.prayerName(it) == label }
    val timeText = key?.let { Today.hhmm(Today.times(ctx).byKey(it), Prefs.hour24(ctx)) }

    Box(Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(R.drawable.home_bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(
                        HilmBg.copy(alpha = 0.72f),
                        HilmBg.copy(alpha = 0.55f),
                        HilmBg.copy(alpha = 0.62f),
                        HilmBg.copy(alpha = 0.94f)
                    )
                )
            )
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 44.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleButton(onClick = onClose) {
                    Text("✕", color = HilmText, fontSize = 18.sp)
                }
                CircleButton(onClick = {
                    muted = !muted
                    AdhanService.mute(ctx)
                }) {
                    Text(if (muted) "🔇" else "🔊", fontSize = 16.sp)
                }
            }

            Spacer(Modifier.height(96.dp))

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "صلاة " + label,
                    color = HilmGold,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (timeText != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        timeText,
                        color = HilmText,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "حان الآن وقت صلاة " + label,
                    color = HilmMint,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.weight(1f))

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(ButtonGreen)
                    .clickable { onClose() },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(15.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White)
                )
                Spacer(Modifier.size(10.dp))
                Text("إيقاف الأذان", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "سيتوقف الصوت وتُغلق هذه الشاشة",
                color = HilmText.copy(alpha = 0.55f),
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(HilmBg.copy(alpha = 0.45f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
