package com.codenytra.amme.dermaxrai.features.home.components

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.utils.LastScanStore
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma


enum class IndicatorStyle { ACNE, PIGMENT, DRYNESS }

data class SkinIndicator(val name: String, val percent: Int, val style: IndicatorStyle)

@Composable
fun LastScanSection() {
    val context = LocalContext.current
    var lastScan by remember { mutableStateOf(LastScanStore.load(context)) }

    // يقرأ من جديد كل ما ترجع للشاشة
    LifecycleResumeEffect(Unit) {
        lastScan = LastScanStore.load(context)
        onPauseOrDispose { }
    }

    val derma = MaterialTheme.derma
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        SectionHeader(title = R.string.home_last_scan_title, icon = Icons.Rounded.BarChart) {
            lastScan?.let { scan ->
                Panel(shape = CircleShape, color = derma.chipSoft) {
                    Text(
                        text = DateUtils.getRelativeTimeSpanString(scan.time).toString(),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        style = dermaType(11, 16),
                        color = muted
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Panel(shape = RoundedCornerShape(32.dp), color = derma.card, withShadow = true) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val scan = lastScan
                if (scan == null) {
                    Text("No scans yet", style = dermaType(14, 20), color = muted)
                } else {
                    scan.results.forEachIndexed { i, (name, percent) ->
                        val style = IndicatorStyle.entries[i % IndicatorStyle.entries.size]
                        IndicatorRow(SkinIndicator(name, percent, style))
                    }
                }
            }
        }
    }
}

@Composable
fun IndicatorRow(indicator: SkinIndicator) {
    val derma = MaterialTheme.derma
    val onSurface = MaterialTheme.colorScheme.onSurface

    val brush = when (indicator.style) {
        IndicatorStyle.ACNE -> Brush.horizontalGradient(listOf(derma.acneStart, derma.acneEnd))
        IndicatorStyle.PIGMENT -> Brush.horizontalGradient(
            listOf(
                derma.pigmentStart,
                derma.pigmentEnd
            )
        )

        IndicatorStyle.DRYNESS -> Brush.horizontalGradient(
            listOf(
                derma.drynessFill,
                derma.drynessFill
            )
        )
    }
    val dotColor = when (indicator.style) {
        IndicatorStyle.ACNE -> derma.acneDot
        IndicatorStyle.PIGMENT -> derma.pigmentDot
        IndicatorStyle.DRYNESS -> derma.drynessDot
    }

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Dot(color = dotColor)
                Text(
                    text = indicator.name,
                    style = dermaType(14, 20),
                    color = onSurface
                )
            }
            Text(
                text = stringResource(R.string.home_indicator_percent, indicator.percent),
                style = dermaType(14, 20, FontWeight.Bold),
                color = derma.percentText
            )
        }

        Spacer(Modifier.height(3.dp))

        // الشريط بيملأ من بداية الاتجاه (يمين في العربي) تلقائياً
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(CircleShape)
                .background(derma.track)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(indicator.percent / 100f)
                    .height(9.dp)
                    .clip(CircleShape)
                    .background(brush)
            )
        }
    }
}
