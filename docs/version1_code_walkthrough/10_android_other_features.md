# Part 10. Android: home, onboarding, routine, settings and about screens

## Purpose

- **Role:** the screens around the scan feature of Part 9: first-run introduction, home dashboard, skin-care routine,
  settings and the "about" page.
- **Content:** almost all of it is **fixed text from `res/values/strings.xml`**.
- **Not connected:** none of them reads a scan result, the backend or the medicine tables.
- **This part:** shows what each screen draws and flags every place where the text promises more than the code does.

```
App start → OnboardingActivity (LAUNCHER)
              ├─ onboarding already done → MainActivity
              └─ otherwise 3 pages (Scan, Transparency, Disclaimer) → Start → MainActivity
MainActivity bottom bar (Part 8)
  HOME → HomeScreen   (WelcomeHeader, ScanHeroCard, LastScanSection, QuickRoutineSection, HydrationTipCard, DisclaimerPill)
  SKIN → RoutineScreen (tabs, ingredients, StepCard ×4, ReminderCard, log button)
  settings icon → SettingsActivity (TrustedProcessorCard, AppearanceCard, privacy card, permissions card)
                      └─ About row → AboutActivity (logo, MedicalDisclaimerCard, team grid)
```

- **Paths:** under `android/DermaXRAI/app/src/main/java/com/codenytra/amme/dermaxrai/features/` (shortened to `…/`).
- **Shared pieces:** `Panel`, `IconCircle`, `Dot`, `dermaType` and the colour set `MaterialTheme.derma` are explained
  in Part 8 (`ui/DermaComponents.kt`, `ui/theme/Theme.kt`).
- **Compose terms:** in Part 8's table.

**Two patterns repeat across these files:**

- **`isLight = derma.border == Color.Transparent`.** The light colour set has no card borders, so a transparent
  border means the light theme is active. Several components read the theme this way instead of asking for it.
- **Callbacks passed in from outside (state hoisting).**
  - A screen takes `onXClick` parameters instead of deciding itself what a click does.
  - `MainActivity` passes empty lambdas `{ }` for almost all of them (Part 8), so most buttons on these screens do
    nothing yet.

---

# Home

## File: `…/home/HomeScreen.kt`

**Purpose:** The home tab. It stacks six sections in a scrolling column.

### 1. Lines 1–14 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.features.home.components.*
```


- **Explanation:** Layout and Compose imports, plus a wildcard import of all the `home.components` composables
  (`import …home.components.*`).

### 2. Line 16 — `RoutineType`

```kotlin
enum class RoutineType { MORNING, EVENING }
```


- **Explanation:** Morning or evening. It is passed back by the two routine cards so the caller knows which one was
  tapped.

### 3. Lines 18–47 — `HomeScreen`

```kotlin
// ───────────────────────── Screen ─────────────────────────

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onScanClick: () -> Unit = {},
    onDetailsClick: () -> Unit = {},
    onRoutineClick: (RoutineType) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(),
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = contentPadding.calculateBottomPadding() + 12.dp,)
    ) {
        WelcomeHeader()
        Spacer(Modifier.height(24.dp))
        ScanHeroCard(onScanClick = onScanClick)
        Spacer(Modifier.height(26.dp))
        LastScanSection(onDetailsClick = onDetailsClick)
        Spacer(Modifier.height(26.dp))
        QuickRoutineSection(onRoutineClick = onRoutineClick)
        Spacer(Modifier.height(24.dp))
        HydrationTipCard()
        Spacer(Modifier.height(24.dp))
        DisclaimerPill()
    }
}
```


- **Explanation:**
  - Three callbacks (scan, details, routine) and `contentPadding`.
  - The column scrolls and has 16 dp side margins.
  - At the bottom it adds the bottom bar's height plus 12 dp, so the last card is not hidden behind the floating bar.
- **Interaction:**
  - `MainActivity` shows it for `AppDestinations.HOME` and passes `{ }` for all three callbacks.
  - So the big "Scan your skin now" button, "View full details" and both routine cards do nothing.
  - Scanning is only reachable through the centre button of the bottom bar.

## File: `…/home/components/WelcomeHeader.kt`

**Purpose:** The greeting at the top of the home tab.

### 1. Lines 1–26 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 28–32 — Start and theme check

```kotlin
@Composable
fun WelcomeHeader() {
    val derma = MaterialTheme.derma
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val isLight = derma.border == Color.Transparent
```


- **Explanation:** Reads the colour set and works out whether the light theme is active (see the pattern above).

### 3. Lines 34–53 — Badge

```kotlin
    Column {
        Panel(shape = CircleShape, color = derma.chipStrong) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Rounded.Spa,
                    contentDescription = null,
                    tint = derma.iconTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.home_badge_personalized_care),
                    style = dermaType(12, 16),
                    color = if (isLight) derma.bodyText else derma.accentText
                )
            }
        }
```


- **Explanation:** A pill with a leaf icon and "Personalized smart care". Its text colour depends on the theme so it
  stays readable on both backgrounds.

### 4. Lines 55–66 — Title

```kotlin
        Spacer(Modifier.height(4.dp))

        Text(
            text = stringResource(R.string.home_welcome_title),
            style = dermaType(32, 40, FontWeight.Bold),
            color = derma.heading
        )
        Text(
            text = stringResource(R.string.app_name),
            style = dermaType(32, 40, FontWeight.Bold),
            color = derma.heading
        )
```


- **Explanation:** "Welcome today to" and the app name, each in 32 sp bold.

### 5. Lines 68–76 — Subtitle

```kotlin
        Spacer(Modifier.height(2.dp))

        Text(
            text = stringResource(R.string.home_welcome_subtitle),
            style = dermaType(14, 23),
            color = onSurfaceVariant
        )
    }
}
```


- **Explanation:** One descriptive sentence in the muted text colour.

## File: `…/home/components/ScanHeroCard.kt`

**Purpose:** The large gradient card with the "Scan your skin now" button.

### 1. Lines 1–36 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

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
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 38–42 — Start and theme check

```kotlin
@Composable
fun ScanHeroCard(onScanClick: () -> Unit) {
    val derma = MaterialTheme.derma
    val onSurface = MaterialTheme.colorScheme.onSurface
    val isLight = derma.border == Color.Transparent
```


### 3. Lines 44–53 — Gradient card

```kotlin
    Panel(
        shape = RoundedCornerShape(32.dp),
        color = Color.Transparent,
        withShadow = true
    ) {
        Box(
            modifier = Modifier
                .background(Brush.linearGradient(derma.heroGradient))
                .padding(24.dp)
        ) {
```


- **How it works:** The `Panel` is transparent and only provides the rounded shape and shadow; the `Box` inside paints
  `derma.heroGradient` as a diagonal linear gradient.

### 4. Lines 54–89 — Header row

```kotlin
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    IconCircle(
                        icon = Icons.Rounded.FaceRetouchingNatural,
                        size = 44.dp,
                        container = derma.circleStrong,
                        tint = derma.iconTint
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_scan_title),
                            style = dermaType(18, 24, FontWeight.Medium),
                            color = onSurface
                        )
                        Text(
                            text = stringResource(R.string.home_scan_subtitle),
                            style = dermaType(12, 16),
                            color = derma.bodyText
                        )
                    }
                    Panel(
                        shape = CircleShape,
                        color = if (isLight) MaterialTheme.colorScheme.background else derma.chipStrong
                    ) {
                        Text(
                            text = stringResource(R.string.home_scan_badge),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            style = dermaType(11, 14),
                            color = derma.accentText
                        )
                    }
                }
```


- **Explanation:** A face icon in a circle, the title "Accurate, instant scan", the subtitle "XRAI heat-map
  interpretation technology" and an "Updated" badge.
- **Note:** XRAI is an attribution method that marks which image regions drove a prediction. Neither the backend
  nor the app computes it (Parts 1, 3 and 9); the result screen shows a placeholder.

### 5. Lines 91–130 — Scan button

```kotlin
                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(derma.buttonStart, derma.buttonEnd)))
                        .clickable(role = Role.Button, onClick = onScanClick)
                        .padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FaceRetouchingNatural,
                            contentDescription = stringResource(R.string.home_cd_scan),
                            tint = derma.buttonText,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = stringResource(R.string.home_scan_button),
                            style = dermaType(15, 22, FontWeight.SemiBold),
                            color = derma.buttonText
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = derma.buttonText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
```


- **Explanation:**
  - A 52 dp pill with a horizontal gradient, an icon, the label and an arrow.
  - `clickable(role = Role.Button)` tells accessibility services it is a button.
  - The icon has a content description ("Scan") for screen readers.
- **Interaction:** Calls `onScanClick`, which is `{ }` from `MainActivity`, so the button does nothing. Making it
  open `CameraActivity`, as the bottom bar does, would be a one-line change in `MainActivity`.

## File: `…/home/components/SectionHeader.kt`

**Purpose:** A reusable row of icon, title and something on the right.

### 1. Lines 1–19 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 21–50 — `SectionHeader`

```kotlin
@Composable
fun SectionHeader(
    @StringRes title: Int,
    icon: ImageVector,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.derma.iconTint,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = stringResource(title),
                style = dermaType(22, 28, FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        trailing()
    }
}
```


- **How it works:** The `trailing` parameter is a composable lambda (a *slot*). Each caller decides what goes on the
  right: a time chip in `LastScanSection`, a text label in `QuickRoutineSection`.
- **Note:** `SettingsActivity` has its own private `SectionHeader` with the same name but no trailing slot.

## File: `…/home/components/LastScanSection.kt`

**Purpose:** The "Your last skin scan" card. **Every value on it is fixed**: there is no stored scan history, so the
card always shows the same sample.

### 1. Lines 1–39 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 42–48 — `IndicatorStyle` and `SkinIndicator`

```kotlin
enum class IndicatorStyle { ACNE, PIGMENT, DRYNESS }

data class SkinIndicator(
    @StringRes val name: Int,
    val percent: Int,
    val style: IndicatorStyle
)
```


- **Explanation:** One indicator is a name, a percentage and a style that selects its colours.

### 3. Lines 50–54 — `sampleIndicators`

```kotlin
val sampleIndicators = listOf(
    SkinIndicator(R.string.home_indicator_acne, 78, IndicatorStyle.ACNE),
    SkinIndicator(R.string.home_indicator_pigmentation, 52, IndicatorStyle.PIGMENT),
    SkinIndicator(R.string.home_indicator_dryness, 34, IndicatorStyle.DRYNESS)
)
```


- **Explanation:** Acne 78%, pigmentation 52%, localized dryness 34%.
- **Note:** These are not model outputs. The model has no "pigmentation" or "dryness" class (Part 4 lists the 20
  classes), and its probabilities are per disease, not severity scores.

### 4. Lines 56–75 — Section header with time

```kotlin
@Composable
fun LastScanSection(onDetailsClick: () -> Unit) {
    val derma = MaterialTheme.derma
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        SectionHeader(
            title = R.string.home_last_scan_title,
            icon = Icons.Rounded.BarChart
        ) {
            Panel(shape = CircleShape, color = derma.chipSoft) {
                Text(
                    text = stringResource(R.string.home_last_scan_time),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = dermaType(11, 16),
                    color = onSurfaceVariant
                )
            }
        }
```


- **Explanation:** The header with a bar-chart icon and a chip reading "Yesterday, 10:30 AM" (fixed string).

### 5. Lines 77–117 — Skin type and status

```kotlin
        Spacer(Modifier.height(10.dp))

        Panel(
            shape = RoundedCornerShape(32.dp),
            color = derma.card,
            withShadow = true
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                // النمط التشخيصي + الحالة
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_skin_type_label),
                            style = dermaType(12, 16),
                            color = onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.home_skin_type_value),
                            style = dermaType(22, 30, FontWeight.Bold),
                            color = derma.heading
                        )
                    }
                    Panel(shape = CircleShape, color = derma.chipStrong) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Dot(color = derma.accentText)
                            Text(
                                text = stringResource(R.string.home_skin_status),
                                style = dermaType(12, 16, FontWeight.Medium),
                                color = derma.heading
                            )
                        }
                    }
                }
```


- **Explanation:** "Diagnostic type: Combination skin" and a "Stable and balanced" chip. The Arabic comment means
  "diagnostic pattern + status".
- **Note:** The model does not predict skin type; this is the same fixed text as on the result screen (Part 9).

### 6. Lines 119–131 — Zones box and indicators

```kotlin
                Spacer(Modifier.height(18.dp))
                ActiveZonesBox()
                Spacer(Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.home_indicators_title),
                    style = dermaType(14, 20, FontWeight.Medium),
                    color = onSurface
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sampleIndicators.forEach { IndicatorRow(it) }
                }
```


- **Explanation:** The `ActiveZonesBox` below, then one `IndicatorRow` per sample indicator, 8 dp apart.

### 7. Lines 133–158 — "View full details" row

```kotlin
                Spacer(Modifier.height(28.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onDetailsClick),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.home_view_details),
                        style = dermaType(15, 22, FontWeight.Bold),
                        color = derma.heading
                    )
                    IconCircle(
                        icon = Icons.AutoMirrored.Rounded.ArrowForward,
                        size = 32.dp,
                        container = derma.circleSoft,
                        tint = derma.heading,
                        iconSize = 18.dp
                    )
                }
            }
        }
    }
}
```


- **Explanation:** A clickable row that calls `onDetailsClick`, which `MainActivity` leaves empty.

### 8. Lines 160–211 — `ActiveZonesBox`

```kotlin
@Composable
fun ActiveZonesBox() {
    val derma = MaterialTheme.derma
    val onSurface = MaterialTheme.colorScheme.onSurface

    Panel(
        shape = RoundedCornerShape(2.dp),
        color = derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconCircle(
                icon = Icons.Rounded.Face,
                size = 44.dp,
                container = derma.circleStrong,
                tint = derma.iconTint
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_zones_title),
                    style = dermaType(14, 20, FontWeight.Medium),
                    color = onSurface
                )
                Text(
                    text = stringResource(R.string.home_zones_subtitle),
                    style = dermaType(12, 17),
                    color = derma.bodyText
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_zones_map),
                    style = dermaType(11, 14, FontWeight.Medium),
                    color = derma.iconTint
                )
                Icon(
                    imageVector = Icons.Rounded.Grain,
                    contentDescription = null,
                    tint = derma.iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
```


- **Explanation:** A face icon, "Active zones distribution", "Highest concentration in the T-Zone" and an "XRAI map"
  label. All fixed text; nothing produces a zone map.

### 9. Lines 213–238 — `IndicatorRow`: colours

```kotlin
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
```


- **How it works:** A `when` on the style picks a gradient brush for the bar and a colour for the dot. Dryness uses
  the same colour at both ends, so its bar is flat.

### 10. Lines 240–262 — `IndicatorRow`: label row

```kotlin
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
                    text = stringResource(indicator.name),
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
```


- **Explanation:** The dot and name on one side, the percentage on the other (`home_indicator_percent` is `"%1$d%%"`;
  `%%` prints a literal `%`).

### 11. Lines 264–283 — `IndicatorRow`: progress bar

```kotlin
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
```


- **How it works:**
  - A 9 dp grey track with a coloured bar inside, `fillMaxWidth(percent / 100f)` wide.
  - The Arabic comment means "the bar fills from the start of the layout direction (the right, in Arabic)
    automatically".
  - Compose mirrors `Row` and `Box` layouts in right-to-left languages.
- **Example:** At 78%, the bar covers 78% of the track width.

## File: `…/home/components/QuickRoutineSection.kt`

**Purpose:** Two side-by-side cards for the morning and evening routines.

### 1. Lines 1–38 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.home.RoutineType
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 40–79 — `QuickRoutineSection`

```kotlin
@Composable
fun QuickRoutineSection(onRoutineClick: (RoutineType) -> Unit) {
    val derma = MaterialTheme.derma

    Column {
        SectionHeader(
            title = R.string.home_routine_title,
            icon = Icons.Rounded.CalendarToday
        ) {
            Text(
                text = stringResource(R.string.home_routine_today),
                style = dermaType(11, 16),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoutineCard(
                title = R.string.home_routine_morning_title,
                subtitle = R.string.home_routine_morning_subtitle,
                icon = Icons.Rounded.WbSunny,
                statusIcon = Icons.Rounded.Check,
                statusTint = derma.iconTint,
                chipText = stringResource(R.string.home_routine_morning_steps, 3),
                onClick = { onRoutineClick(RoutineType.MORNING) }
            )
            RoutineCard(
                title = R.string.home_routine_evening_title,
                subtitle = R.string.home_routine_evening_subtitle,
                icon = Icons.Rounded.NightsStay,
                statusIcon = Icons.Rounded.Schedule,
                statusTint = derma.iconMuted,
                chipText = stringResource(R.string.home_routine_pending),
                onClick = { onRoutineClick(RoutineType.EVENING) }
            )
        }
    }
}
```


- **Explanation:** A header ("Quick care routine", "Today's steps") and a row of two cards. The morning card shows a
  check icon and "3 steps"; the evening card shows a clock and "Pending".
- **Note:** The number 3 is hard-coded, but the routine tab lists **4** morning steps.

### 3. Lines 81–110 — `RoutineCard`: start and icons

```kotlin
@Composable
fun RowScope.RoutineCard(
    @StringRes title: Int,
    @StringRes subtitle: Int,
    icon: ImageVector,
    statusIcon: ImageVector,
    statusTint: Color,
    chipText: String,
    onClick: () -> Unit
) {
    val derma = MaterialTheme.derma

    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.card,
        withShadow = true,
        onClick = onClick,
        modifier = Modifier
            .weight(1f)
            .height(160.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconCircle(icon, 32.dp, derma.circleStrong, derma.iconTint, iconSize = 18.dp)
                IconCircle(statusIcon, 24.dp, derma.circleSoft, statusTint, iconSize = 14.dp)
            }
```


- **How it works:**
  - `RowScope.RoutineCard` is an *extension* on `RowScope`. That gives it `Modifier.weight(1f)`, which exists only
    inside a `Row`, so the two cards split the width equally.
  - Each card is 160 dp tall.
  - The top row holds the routine icon and a smaller status icon.

### 4. Lines 112–149 — `RoutineCard`: text and chip

```kotlin
            Spacer(Modifier.height(10.dp))

            Text(
                text = stringResource(title),
                style = dermaType(20, 28, FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(subtitle),
                style = dermaType(13, 18),
                color = derma.bodyText
            )

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Panel(shape = CircleShape, color = derma.chipSoft) {
                    Text(
                        text = chipText,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                        style = dermaType(12, 16),
                        color = derma.accentText
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = derma.chevron,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
```


- **How it works:** `Spacer(Modifier.weight(1f))` takes up the free vertical space, which pushes the chip and the
  arrow to the bottom of the card.

## File: `…/home/components/HydrationTipCard.kt`

**Purpose:** A daily tip card and the short disclaimer at the bottom of the home tab.

### 1. Lines 1–29 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.home.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 31–65 — `HydrationTipCard`

```kotlin
@Composable
fun HydrationTipCard() {
    val derma = MaterialTheme.derma

    Panel(
        shape = RoundedCornerShape(2.dp),
        color = derma.tipCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconCircle(
                icon = Icons.Rounded.Lightbulb,
                size = 40.dp,
                container = derma.circleSoft,
                tint = derma.accentText
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_tip_title),
                    style = dermaType(14, 20, FontWeight.SemiBold),
                    color = derma.heading
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.home_tip_body),
                    style = dermaType(12, 20),
                    color = derma.bodyText
                )
            }
        }
    }
}
```


- **Explanation:** A light-bulb icon, "Today's hydration tip" and a fixed tip about applying moisturiser to damp skin.
- **Note:** The tip states a figure ("up to 40%") with no source in the project. It never changes from day to day.

### 3. Lines 67–94 — `DisclaimerPill`

```kotlin
@Composable
fun DisclaimerPill() {
    val derma = MaterialTheme.derma

    Panel(
        shape = CircleShape,
        color = derma.disclaimer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = derma.iconMuted,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.home_disclaimer),
                style = dermaType(12, 16),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
```


- **Explanation:** "This app helps with skin care and is not a medical diagnosis." This is the only disclaimer the
  home tab shows.

---

# Onboarding

## File: `…/onboarding/OnoardingScreen.kt`

**Purpose:** The first screen of the app (the `LAUNCHER` activity in the manifest, Part 11) and the three-page
introduction. The file name is misspelt ("Onoarding"); the class names are spelt correctly.

### 1. Lines 1–62 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.onboarding

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.DermaXRAIApp
import com.codenytra.amme.dermaxrai.MainActivity
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.utils.isOnboardingDone
import com.codenytra.amme.dermaxrai.core.utils.markOnboardingDone
import com.codenytra.amme.dermaxrai.features.onboarding.components.BottomControls
import com.codenytra.amme.dermaxrai.features.onboarding.components.DisclaimerPage
import com.codenytra.amme.dermaxrai.features.onboarding.components.ScanPage
import com.codenytra.amme.dermaxrai.features.onboarding.components.SkipPill
import com.codenytra.amme.dermaxrai.features.onboarding.components.TransparencyPage
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
import com.codenytra.amme.dermaxrai.ui.theme.derma
import kotlinx.coroutines.launch
```


- **Note:** `FontStyle`, `FontWeight` and `DermaXRAIApp` are imported but not used. (`getValue` and `setValue` look
  unused but are needed by the `by` delegation on line 110.)

### 2. Line 64 — `PAGE_COUNT`

```kotlin
const val PAGE_COUNT = 3
```


- **Explanation:** Three pages. `PagerDots` (in `Shared.kt`) reads the same constant.

### 3. Lines 66–89 — `OnboardingActivity`

```kotlin
class OnboardingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (isOnboardingDone(this)) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }

        setContent {
            DermaXRAITheme {
                OnboardingScreen(
                    onFinish = {
                        markOnboardingDone(this)
                        startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    },
                )
            }
        }
    }
}
```


- **How it works:**
  - **Returning users:** if `isOnboardingDone` (Part 8, `OnboardingUtiles.kt`, a SharedPreferences flag) is true, it
    opens `MainActivity` and closes itself straight away, so they never see the pages.
  - **First run:** shows `OnboardingScreen`.
  - **Finishing:** saves the flag, opens `MainActivity` and closes the onboarding, so Back does not return to it.
- **Example:** First launch → pages; every later launch → home tab directly.

### 4. Lines 90–100 — Section comment and KDoc

```kotlin
// ═══════════════════════════ Entry ═══════════════════════════

/**
 * شاشة الـ Onboarding (3 صفحات).
 *
 * @param onFinish بيتنادى لما المستخدم يضغط "ابدأ الآن" (بعد الإقرار في الصفحة الأخيرة).
 * @param onSkip بيتنادى عند "تخطي".
 * @param logo أيقونة التطبيق (اختياري، وإلا بيظهر حرف D مؤقتاً).
 * @param wordmark صورة اللوجو النصي DERMA-X-R{AI} في الصفحة الأولى (اختياري).
 * @param scanImage الصورة اللي في منتصف هيرو الصفحة الأولى (اختياري).
 */
```


- **Explanation (translated):** "The onboarding screen (3 pages)."
  - `onFinish`: called when the user presses "Start now" (after the acknowledgement on the last page).
  - `onSkip`: called on "Skip".
  - `logo`: the app icon (optional, otherwise a temporary letter D).
  - `wordmark`: the DERMA-X-R{AI} logo image on the first page (optional).
  - `scanImage`: the picture in the middle of the first page's hero (optional).
- **Note:** The function has no `logo` or `wordmark` parameters; the KDoc describes an earlier version.

### 5. Lines 101–115 — `OnboardingScreen`: parameters and state

```kotlin
@Composable
fun OnboardingScreen(
    onFinish:  () -> Unit,
    modifier: Modifier = Modifier,
    onSkip: () -> Unit = onFinish,
    scanImage: Painter? = null
) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    var acknowledged by rememberSaveable { mutableStateOf(false) }

    val page = pagerState.currentPage
    val horizontal = if (page == 0) 16.dp else 20.dp
    val derma = MaterialTheme.derma

```


- **Explanation:**
  - `rememberPagerState` holds the current page.
  - `rememberCoroutineScope` gives a scope for the page animation.
  - `acknowledged` (the checkbox on page 3) uses `rememberSaveable`, so it survives a screen rotation.
  - Page 0 has 16 dp side margins; the others 20 dp.
- **Note:**
  - `onSkip` defaults to `onFinish`, and the activity does not pass `onSkip`. So **Skip completes onboarding without
    the disclaimer acknowledgement** that the Start button requires.
  - `scanImage` is never passed either, so page 1 always shows the fallback icon.

### 6. Lines 117–140 — Top bar: logo

```kotlin
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row {
                Image(
                    painter = painterResource(R.drawable.icon),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.size(36.dp)
                )
                Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(R.drawable.banner),
                    contentDescription = stringResource(R.string.app_name),
                    modifier = Modifier.height(28.dp)
                )
            }
```


- **Explanation:** The full-screen column respects the status and navigation bars (`systemBarsPadding`). The top row
  shows the app icon (`R.drawable.icon`) and the wordmark (`R.drawable.banner`).

### 7. Lines 141–163 — Top bar: "Ready" chip or Skip

```kotlin
            if (page == 3) {
                Panel(shape = CircleShape, color = derma.chipStrong) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = derma.peach,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.onboarding_ready),
                            style = dermaType(12, 16),
                            color = derma.peach
                        )
                    }
                }
            } else
                SkipPill(onSkip)
        }
```


- **Note:** Pages are numbered 0, 1 and 2, so `page == 3` is never true. The "Ready to use" chip is dead code and
  Skip shows on every page, including the last.

### 8. Lines 164–176 — The pager

```kotlin
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f)
        ) { index ->
            when (index) {
                0 -> ScanPage(scanImage = scanImage)
                1 -> TransparencyPage()
                else -> DisclaimerPage(
                    acknowledged = acknowledged,
                    onAcknowledgedChange = { acknowledged = it }
                )
            }
        }
```


- **How it works:** `HorizontalPager` lets the user swipe between pages; `weight(1f)` gives it all the height left
  after the top bar and the bottom controls. Page 2 receives the acknowledgement state and a callback to change it.
- **Note:** Swiping works as well as the buttons, so the order of the pages is not enforced.

### 9. Lines 178–187 — Bottom controls

```kotlin
        BottomControls(
            page = page,
            horizontal = horizontal,
            canFinish = acknowledged,
            onNext = { scope.launch { pagerState.animateScrollToPage(page + 1) } },
            onPrevious = { scope.launch { pagerState.animateScrollToPage(page - 1) } },
            onFinish = onFinish
        )
    }
}
```


- **How it works:** Next and Previous launch `animateScrollToPage` in the coroutine scope (scrolling is a suspend
  function because it animates over time). The Start button is enabled only when `acknowledged` is true.

### 10. Lines 189–204 — `PageColumn`

```kotlin
// ═══════════════════════════ Pages ═══════════════════════════

@Composable
fun PageColumn(
    horizontal: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = horizontal)
            .padding(top = 0.dp, bottom = 12.dp),
        content = content
    )
}
```


- **Explanation:** The scrolling column every page is drawn in, so a long page still fits on a short phone. The
  content is a `ColumnScope` lambda, so pages can use column-only modifiers.

### 11. Lines 208–220 — Previews

```kotlin
// ═══════════════════════════ Preview ═══════════════════════════

@Preview(showBackground = true, widthDp = 390, heightDp = 800, locale = "ar")
@Composable
private fun OnboardingLightPreview() {
    DermaXRAITheme(darkTheme = false) { OnboardingScreen(onFinish = {}) }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 800, locale = "ar")
@Composable
private fun OnboardingDarkPreview() {
    DermaXRAITheme(darkTheme = true) { OnboardingScreen(onFinish = {}) }
}
```


- **Explanation:**
  - Light and dark previews at 390 × 800 dp with `locale = "ar"`.
  - The project has no Arabic strings, so the previews show a right-to-left layout with English text.
  - Both previews look the same, because `DermaXRAITheme` ignores its `darkTheme` argument (Part 8).

## File: `…/onboarding/components/Shared.kt`

**Purpose:** Pieces used by more than one onboarding page: illustration scaling, the Skip pill, titles, the bottom
buttons and the page dots.

### 1. Lines 1–52 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.onboarding.components

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.onboarding.PAGE_COUNT
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 54–77 — `ScaledIllustration`

```kotlin
/** بيرسم الـ illustration على مقاس التصميم (350dp) وبيصغّره/يكبّره حسب عرض الشاشة. */
@Composable
fun ScaledIllustration(
    designWidth: Dp,
    designHeight: Dp,
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val scale = maxWidth / designWidth
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(designHeight * scale),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(designWidth, designHeight)
                    .graphicsLayer(scaleX = scale, scaleY = scale),
                content = content
            )
        }
    }
}
```


- **Explanation (comment translated):** "Draws the illustration at the design size (350 dp) and shrinks or enlarges it
  to the screen width."
- **How it works:**
  - `BoxWithConstraints` reports the available width; `scale = maxWidth / designWidth`.
  - The outer box reserves `designHeight × scale` of height.
  - The inner box is forced to the exact design size (`requiredSize`) and then visually scaled with `graphicsLayer`.
  - So the hand-placed coordinates in the canvases stay valid on any screen.
- **Example:** On a 320 dp wide column, scale = 320 / 350 ≈ 0.914, and a 262 dp illustration takes ≈ 240 dp.

### 3. Lines 79–93 — `SkipPill`

```kotlin
@Composable
fun SkipPill(onClick: () -> Unit) {
    Panel(
        shape = CircleShape,
        color = MaterialTheme.derma.activeBadge,
        onClick = onClick
    ) {
        Text(
            text = stringResource(R.string.onboarding_skip),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            style = dermaType(14, 20),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
```


### 4. Lines 95–114 — `LogoTile`

```kotlin
@Composable
fun LogoTile(logo: Painter?, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF7A3E2B)),
        contentAlignment = Alignment.Center
    ) {
        if (logo != null) {
            Image(painter = logo, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = "D",
                style = dermaType(20, 24, FontWeight.Bold),
                color = Color(0xFFFFF8F6)
            )
        }
    }
}
```


- **Explanation:** A brown square with the logo, or the letter "D" when there is none.
- **Note:** Nothing calls `LogoTile`; the top bar uses the image resources directly.

### 5. Lines 117–133 — `PageTitle` and `PageBody`

```kotlin
@Composable
fun PageTitle(@StringRes text: Int, size: Int, lineHeight: Int) {
    Text(
        text = stringResource(text),
        style = dermaType(size, lineHeight, FontWeight.Bold),
        color = MaterialTheme.derma.heading
    )
}

@Composable
fun PageBody(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = dermaType(14, 23),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
```


- **Explanation:** A bold heading with a size chosen by each page, and body text in the muted colour.

### 6. Lines 135–157 — `BottomControls`: start

```kotlin
// ═══════════════════════════ Bottom controls ═══════════════════════════

@Composable
fun BottomControls(
    page: Int,
    horizontal: Dp,
    canFinish: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onFinish: () -> Unit
) {
    val derma = MaterialTheme.derma

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontal)
            .padding(top = 4.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PagerDots(current = page)
        Spacer(Modifier.height(16.dp))

```


- **Explanation:** The dots, then a different set of buttons for each page.

### 7. Lines 158–170 — Page 0: Next

```kotlin
        when (page) {
            0 -> CtaButton(
                modifier = Modifier.fillMaxWidth().height(52.dp),
                onClick = onNext
            ) {
                Text(
                    text = stringResource(R.string.onboarding_next),
                    style = dermaType(16, 22, FontWeight.Medium),
                    color = derma.buttonText
                )
                Spacer(Modifier.width(10.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = derma.buttonText, modifier = Modifier.size(20.dp))
            }
```


### 8. Lines 172–208 — Page 1: Previous and Next

```kotlin
            1 -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Panel(
                    shape = CircleShape,
                    color = derma.card,
                    withShadow = true,
                    onClick = onPrevious,
                    modifier = Modifier
                        .width(117.dp)
                        .height(52.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = derma.heading, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.onboarding_previous),
                            style = dermaType(15, 22, FontWeight.Medium),
                            color = derma.heading
                        )
                    }
                }
                CtaButton(
                    modifier = Modifier.weight(1f).height(52.dp),
                    onClick = onNext
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_next),
                        style = dermaType(16, 22, FontWeight.Medium),
                        color = derma.buttonText
                    )
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = derma.buttonText, modifier = Modifier.size(20.dp))
                }
            }
```


- **Explanation:** A 117 dp "Previous" pill and a "Next" button that takes the remaining width.

### 9. Lines 210–263 — Last page: Start and Back

```kotlin
            else -> {
                CtaButton(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .alpha(if (canFinish) 1f else 0.5f),
                    enabled = canFinish,
                    onClick = onFinish,
                    spaced = true
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = derma.buttonText, modifier = Modifier.size(22.dp))
                        Text(
                            text = stringResource(R.string.onboarding_start),
                            style = dermaType(16, 22, FontWeight.Bold),
                            color = derma.buttonText
                        )
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = derma.buttonText, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(16.dp))
                Panel(
                    shape = CircleShape,
                    color = derma.outlinePill,
                    onClick = onPrevious,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack, null,
                            tint = derma.brandText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.onboarding_back),
                            style = dermaType(14, 20, FontWeight.Medium),
                            color = derma.brandText
                        )
                    }
                }
            }
        }
    }
}
```


- **How it works:** The Start button is half-transparent and disabled (`enabled = canFinish`) until the checkbox on
  page 3 is ticked. Below it, a Back pill returns to page 1.
- **Example:** Unticked → tapping Start does nothing; ticked → `onFinish` runs.

### 10. Lines 265–287 — `CtaButton`

```kotlin
@Composable
fun CtaButton(
    modifier: Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
    spaced: Boolean = false,
    content: @Composable () -> Unit
) {
    val derma = MaterialTheme.derma

    Row(
        modifier = modifier
            .shadow(14.dp, CircleShape, ambientColor = derma.buttonGlow, spotColor = derma.buttonGlow)
            .clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(derma.ctaStart, derma.ctaEnd)))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (spaced) 40.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (spaced) Arrangement.SpaceBetween else Arrangement.Center
    ) {
        content()
    }
}
```


- **Explanation:** the gradient call-to-action button:
  - a coloured glow shadow, a pill shape, a horizontal gradient;
  - a click handler that respects `enabled`;
  - with `spaced = true` the content spreads to both ends (used by Start, which has an icon and text on one side and
    an arrow on the other).

### 11. Lines 289–309 — `PagerDots`

```kotlin
@Composable
fun PagerDots(current: Int) {
    val derma = MaterialTheme.derma

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(PAGE_COUNT) { index ->
            val active = index == current
            val width by animateDpAsState(if (active) 36.dp else 10.dp, label = "dot")
            Box(
                modifier = Modifier
                    .width(width)
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(if (active) derma.emphasis else derma.pagerInactive)
            )
        }
    }
}
```


- **How it works:** One dot per page. `animateDpAsState` smoothly changes the active dot's width from 10 dp to 36 dp
  when the page changes, so the current page shows as a stretched pill.

## File: `…/onboarding/components/ScanPage.kt`

**Purpose:** Page 1, "Scan, analyze, and understand your skin precisely".

### 1. Lines 1–44 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.onboarding.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.onboarding.PageColumn
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 46–50 — `ScanPage`

```kotlin
@Composable
fun ScanPage(scanImage: Painter?) {
    val derma = MaterialTheme.derma

    PageColumn(horizontal = 20.dp) {
```


### 3. Lines 52–64 — Hero panel

```kotlin
        // Hero
        Panel(
            shape = RoundedCornerShape(32.dp),
            color = derma.heroBase,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(derma.heroGlow, derma.heroBase), radius = 520f))
            ) {
```


- **Explanation:** A 200 dp rounded panel with a radial glow.

### 4. Lines 65–90 — Image or fallback icon

```kotlin
                if (scanImage != null) {
                    Image(
                        painter = scanImage,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(129.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(88.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(derma.heroTile),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FaceRetouchingNatural,
                            contentDescription = null,
                            tint = derma.iconTint,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
```


- **Explanation:** Shows `scanImage` if given; otherwise a rounded tile with a face icon. Because the activity never
  passes an image, the icon is what users see.

### 5. Lines 92–118 — "Smart biometric scanning" chip

```kotlin
                Panel(
                    shape = CircleShape,
                    color = derma.heroTile,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = derma.peach,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.onboarding_p1_chip),
                            style = dermaType(11, 16, FontWeight.SemiBold),
                            color = derma.peach
                        )
                    }
                }
            }
        }
```


- **Explanation:** A chip pinned to the bottom-end corner of the hero (`Alignment.BottomEnd`, which flips to the left
  in right-to-left layouts).

### 6. Lines 120–131 — Title, body and features

```kotlin
        Spacer(Modifier.height(14.dp))
        PageTitle(R.string.onboarding_p1_title, size = 32, lineHeight = 42)
        Spacer(Modifier.height(8.dp))
        PageBody(R.string.onboarding_p1_body)
        Spacer(Modifier.height(15.dp))

        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            FeatureRow(Icons.Rounded.Timer, R.string.onboarding_p1_feature1)
            FeatureRow(Icons.Rounded.GppGood, R.string.onboarding_p1_feature2)
        }
    }
}
```


- **Explanation:** The body says the app analyses the face "without ever storing your photos"; the two feature rows
  say "Instant scan within seconds" and "Full protection with photos that can't be saved".
- **Note:** The phone keeps every captured photo in its cache folder and never deletes it (Part 9), so the claim is
  not true of the app as written. The backend does not save uploads (Part 1).

### 7. Lines 133–161 — `FeatureRow`

```kotlin
@Composable
private fun FeatureRow(icon: ImageVector, @StringRes text: Int) {
    val derma = MaterialTheme.derma

    Panel(
        shape = RoundedCornerShape(2.dp),
        color = derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconCircle(
                icon = icon,
                size = 36.dp,
                container = derma.chipStrong,
                tint = derma.peach,
                iconSize = 20.dp
            )
            Text(
                text = stringResource(text),
                style = dermaType(12, 18),
                color = derma.heading
            )
        }
    }
}
```


- **Explanation:** An icon in a circle next to one line of text, on a tinted strip.

## File: `…/onboarding/components/TransparencyPage.kt`

**Purpose:** Page 2, "Full transparency: how does AI explain its decisions?", with a hand-drawn illustration of a
heat map on a face.

### 1. Lines 1–45 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.onboarding.components

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.onboarding.PageColumn
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


- **Note:** `Insights`, `QrCodeScanner` and `Painter` are imported but not used.

### 2. Lines 47–68 — `TransparencyPage`

```kotlin
@Composable
fun TransparencyPage() {
    val derma = MaterialTheme.derma

    PageColumn(horizontal = 20.dp) {
        Spacer(Modifier.height(20.dp))
        AttributionHero()
        Spacer(Modifier.height(22.dp))
        PageTitle(R.string.onboarding_p2_title, size = 28, lineHeight = 34)
        Spacer(Modifier.height(8.dp))
        PageBody(R.string.onboarding_p2_body)
        Spacer(Modifier.height(12.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.Start
        ) {
            FeatureChip(Icons.Rounded.LocalFireDepartment, R.string.onboarding_p2_feature1, derma.heading)
            FeatureChip(Icons.Rounded.Psychology, R.string.onboarding_p2_feature2, derma.peach)
        }
    }
}
```


- **Explanation:** The illustration, the title, the body and two feature chips: "Clear interactive heat maps" and
  "The reasons behind every recommendation".
- **Note:** The body promises that "neural attribution maps show you exactly where indicators were detected". No
  attribution map is computed anywhere in the project; the result screen shows a placeholder (Part 9).

### 3. Lines 70–86 — `FeatureChip`

```kotlin
@Composable
private fun FeatureChip(icon: ImageVector, @StringRes text: Int, color: Color) {
    Panel(shape = RoundedCornerShape(22.dp), color = MaterialTheme.derma.zoneBox) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(
                text = stringResource(text),
                style = dermaType(13, 20, FontWeight.Medium),
                color = color
            )
        }
    }
}
```


### 4. Lines 88–99 — `AttributionHero`: colours

```kotlin
/** هيرو الصفحة التانية: وجه + بؤر حرارية + بطاقات توضيحية (رسم يدوي). */
@Composable
private fun AttributionHero() {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme
    val heat = colors.error
    val faceFill = derma.chipSoft
    val line = derma.peach.copy(alpha = 0.55f)
    val glow = derma.heroGlow
    val blob = colors.outline.copy(alpha = 0.22f)
    val bracket = derma.pagerInactive

```


- **Explanation (comment translated):** "The second page's hero: a face + heat spots + explanatory cards (hand
  drawn)." The colours come from the theme: the error colour for "heat", a soft chip colour for the face.

### 5. Lines 100–110 — Card and canvas

```kotlin
    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.card,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        ScaledIllustration(designWidth = 350.dp, designHeight = 262.dp) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height

```


- **How it works:** A `Canvas` draws with low-level calls (circles, arcs, paths) inside `ScaledIllustration`, so all
  coordinates are in the 350 × 262 dp design space.

### 6. Lines 111–119 — Soft background glows

```kotlin
                // خلفيات ناعمة
                drawCircle(
                    brush = Brush.radialGradient(listOf(glow.copy(alpha = 0.9f), Color.Transparent), Offset(w - 20.dp.toPx(), 30.dp.toPx()), 120.dp.toPx()),
                    radius = 120.dp.toPx(), center = Offset(w - 20.dp.toPx(), 30.dp.toPx())
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(blob, Color.Transparent), Offset(45.dp.toPx(), h - 45.dp.toPx()), 105.dp.toPx()),
                    radius = 105.dp.toPx(), center = Offset(45.dp.toPx(), h - 45.dp.toPx())
                )
```


- **Explanation:** Comment: "soft backgrounds". Two radial gradients fading to transparent, at the top-right and
  bottom-left corners.

### 7. Lines 121–128 — Corner brackets

```kotlin
                // أقواس الزوايا
                val arc = 24.dp.toPx()
                val inset = 13.dp.toPx()
                val st = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                drawArc(bracket, 180f, 90f, false, Offset(inset, inset), Size(arc, arc), style = st)
                drawArc(bracket, 270f, 90f, false, Offset(w - inset - arc, inset), Size(arc, arc), style = st)
                drawArc(bracket, 0f, 90f, false, Offset(w - inset - arc, h - inset - arc), Size(arc, arc), style = st)
                drawArc(bracket, 90f, 90f, false, Offset(inset, h - inset - arc), Size(arc, arc), style = st)
```


- **Explanation:** Comment: "corner arcs". Four quarter-circle arcs, like a camera viewfinder. `drawArc` angles start
  at 3 o'clock and run clockwise, so 180° + 90° is the top-left corner.

### 8. Lines 130–147 — Face profile

```kotlin
                // الوجه (بروفايل)
                val d = 1.dp.toPx()
                val face = Path().apply {
                    moveTo(168 * d, 70 * d)
                    cubicTo(185 * d, 52 * d, 232 * d, 54 * d, 250 * d, 96 * d)
                    cubicTo(262 * d, 130 * d, 252 * d, 170 * d, 236 * d, 196 * d)
                    lineTo(244 * d, h)
                    lineTo(176 * d, h)
                    lineTo(180 * d, 208 * d)
                    cubicTo(166 * d, 204 * d, 152 * d, 196 * d, 150 * d, 186 * d)
                    cubicTo(142 * d, 184 * d, 140 * d, 176 * d, 144 * d, 170 * d)
                    lineTo(130 * d, 162 * d)
                    cubicTo(126 * d, 158 * d, 128 * d, 152 * d, 134 * d, 150 * d)
                    cubicTo(138 * d, 140 * d, 142 * d, 128 * d, 146 * d, 118 * d)
                    cubicTo(150 * d, 100 * d, 156 * d, 84 * d, 168 * d, 70 * d)
                    close()
                }
                drawPath(face, faceFill)
```


- **Explanation:** Comment: "the face (profile)". `d` is one dp in pixels, so `168 * d` means "168 dp". The path
  traces forehead, nose, lips, chin and neck with cubic Bézier curves (`cubicTo`) and straight lines, then fills it.

### 9. Lines 149–158 — Eye and brow

```kotlin
                // خطوط العين والحاجب
                val thin = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                val brow = Path().apply {
                    moveTo(150 * d, 112 * d); quadraticTo(164 * d, 104 * d, 178 * d, 110 * d)
                }
                val eye = Path().apply {
                    moveTo(152 * d, 134 * d); quadraticTo(165 * d, 128 * d, 176 * d, 136 * d)
                }
                drawPath(brow, line, style = thin)
                drawPath(eye, line, style = thin)
```


- **Explanation:** Comment: "eye and eyebrow lines". Two thin quadratic curves.

### 10. Lines 160–169 — Heat spots

```kotlin
                // بؤر الحرارة
                fun spot(cx: Float, cy: Float, r: Float, a: Float) = drawCircle(
                    brush = Brush.radialGradient(listOf(heat.copy(alpha = a), Color.Transparent), Offset(cx * d, cy * d), r * d),
                    radius = r * d, center = Offset(cx * d, cy * d)
                )
                spot(186f, 80f, 17f, 0.45f)
                spot(184f, 122f, 28f, 0.55f)
                spot(172f, 166f, 15f, 0.35f)
                drawCircle(heat, 4.dp.toPx(), Offset(184 * d, 122 * d))
                drawCircle(heat.copy(alpha = 0.6f), 8.dp.toPx(), Offset(184 * d, 122 * d), style = Stroke(1.dp.toPx()))
```


- **Explanation:** Comment: "heat foci". A local function `spot` draws a radial gradient from the heat colour to
  transparent. Three spots of different size and strength, plus a solid dot and a ring on the strongest one.

### 11. Lines 171–181 — Dashed leader line

```kotlin
                // خط التوصيل المنقط
                val leader = Path().apply {
                    moveTo(192 * d, 122 * d)
                    quadraticTo(250 * d, 112 * d, 298 * d, 168 * d)
                }
                drawPath(
                    leader, line,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * d, 4f * d)))
                )
                drawCircle(derma.emphasis, 3.dp.toPx(), Offset(298 * d, 168 * d))
            }
```


- **Explanation:** Comment: "the dotted connecting line". A dashed curve (`dashPathEffect` with 4 dp on, 4 dp off)
  from the strongest spot to a dot near one of the cards.

### 12. Lines 183–188 — "Neural attribution analysis" chip

```kotlin
            AttributionChip(
                modifier = Modifier.absoluteOffset(x = 13.dp, y = 14.dp),
                text = R.string.onboarding_p2_chip_neural,
                dot = derma.emphasis,
                bold = false
            )
```


- **How it works:** `absoluteOffset` places it at a fixed position from the left, even in right-to-left layouts, so it
  stays aligned with the drawing.

### 13. Lines 190–207 — Label cards

```kotlin
            // البطاقات
            AttributionCard(
                modifier = Modifier.absoluteOffset(x = 40.dp, y = 73.dp),
                dot = colors.tertiary,
                title = stringResource(R.string.onboarding_p2_label_spot),
                subtitle = stringResource(R.string.onboarding_p2_label_spot_sub, 94),
                titleColor = derma.heading
            )
            AttributionCard(
                modifier = Modifier.absoluteOffset(x = 160.dp, y = 170.dp),
                dot = heat,
                title = stringResource(R.string.onboarding_p2_label_oily),
                subtitle = stringResource(R.string.onboarding_p2_label_oily_sub, 89),
                titleColor = heat
            )
        }
    }
}
```


- **Explanation:** Comment: "the cards". "Surface pigmentation spot — Match accuracy 94%" and "Active oily congestion
  — Neural attribution 89%".
- **Note:** 94 and 89 are fixed numbers for the illustration, not model results. Neither label is a class of the model.

### 14. Lines 209–241 — `AttributionChip`

```kotlin
@Composable
private fun AttributionChip(
    modifier: Modifier,
    @StringRes text: Int,
    icon: ImageVector? = null,
    dot: Color? = null,
    bold: Boolean
) {
    val derma = MaterialTheme.derma

    Panel(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        withShadow = true,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = derma.iconTint, modifier = Modifier.size(16.dp))
            }
            if (dot != null) Dot(color = dot, size = 7.dp)
            Text(
                text = stringResource(text),
                style = dermaType(if (bold) 12 else 11, 16, if (bold) FontWeight.SemiBold else FontWeight.Normal),
                color = if (bold) derma.heading else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
```


- **Explanation:** A small pill with an optional icon, an optional dot and text, in normal or bold style. Only the dot
  form is used.

### 15. Lines 243–277 — `AttributionCard`

```kotlin
@Composable
private fun AttributionCard(
    modifier: Modifier,
    dot: Color,
    title: String,
    subtitle: String,
    titleColor: Color
) {
    Panel(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        withShadow = true,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Dot(color = dot, size = 9.dp)
            Column {
                Text(
                    text = title,
                    style = dermaType(12, 16, FontWeight.Bold),
                    color = titleColor
                )
                Text(
                    text = subtitle,
                    style = dermaType(11, 15),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
```


- **Explanation:** A floating card with a coloured dot, a bold title and a subtitle.

## File: `…/onboarding/components/DisclaimerPage.kt`

**Purpose:** Page 3, "Your smart care companion.. not a substitute for your doctor", with the acknowledgement
checkbox that unlocks the Start button.

### 1. Lines 1–49 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.onboarding.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.onboarding.PageColumn
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 51–71 — `DisclaimerPage`

```kotlin
@Composable
fun DisclaimerPage(
    acknowledged: Boolean,
    onAcknowledgedChange: (Boolean) -> Unit
) {

    PageColumn(horizontal = 20.dp) {

        Spacer(Modifier.height(26.dp))
        CertifiedHero()
        Spacer(Modifier.height(21.dp))
        PageTitle(R.string.onboarding_p3_title, size = 20, lineHeight = 28)
        Spacer(Modifier.height(8.dp))
        PageBody(R.string.onboarding_p3_body)
        Spacer(Modifier.height(12.dp))

        NoticeCard(checked = acknowledged, onCheckedChange = onAcknowledgedChange)
//        Spacer(Modifier.height(14.dp))
//        ConsentCard(checked = acknowledged, onCheckedChange = onAcknowledgedChange)
    }
}
```


- **Explanation:** The hero, the title, the body and the `NoticeCard`. A second card (`ConsentCard`) is commented
  out, so the consent checkbox now lives inside the notice card.

### 3. Lines 73–83 — `NoticeCard`: start

```kotlin
@Composable
private fun NoticeCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(20.dp),
        color = derma.noticeCard,
        borderColor = derma.noticeBorder,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
    ) {
```


- **How it works:** The whole card is clickable with `Role.Checkbox`, so tapping anywhere on it ticks or unticks the
  box, and screen readers announce it as a checkbox.

### 4. Lines 84–110 — Notice title and text

```kotlin
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconCircle(
                    icon = Icons.Rounded.MedicalServices,
                    size = 32.dp,
                    container = derma.noticeCircle,
                    tint = derma.noticeTitle,
                    iconSize = 18.dp,
                    borderColor = derma.noticeBorder
                )
                Text(
                    text = stringResource(R.string.onboarding_p3_notice_title),
                    style = dermaType(14, 20, FontWeight.Bold),
                    color = derma.noticeTitle
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.onboarding_p3_notice_body),
                modifier = Modifier.padding(start = 40.dp),
                style = dermaType(12, 20),
                color = derma.noticeBody
            )
```


- **Explanation:** "Transparency & medical responsibility notice" and a paragraph asking users with acute
  conditions, chronic inflammation or changing moles to see a dermatologist promptly.

### 5. Lines 111–140 — Checkbox row

```kotlin
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (checked) derma.emphasis else derma.pagerInactive.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (checked) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                    Text(
                        text = stringResource(R.string.onboarding_p3_consent_title),
                        style = dermaType(16, 22, FontWeight.Medium),
                        color = colors.onSurface
                    )
            }
        }
    }
}
```


- **Explanation:** A round box that turns into a filled circle with a tick when `checked`, and the sentence "I
  acknowledge that I understand the app is for guidance only".
- **Interaction:** `checked` comes from `acknowledged` in `OnboardingScreen`; ticking it enables Start.

### 6. Lines 142–189 — `ConsentCard` (unused)

```kotlin
@Composable
private fun ConsentCard(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(20.dp),
        color = derma.consentCard,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (checked) derma.emphasis else derma.pagerInactive.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.onboarding_p3_consent_title),
                    style = dermaType(16, 22, FontWeight.Medium),
                    color = colors.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.onboarding_p3_consent_desc),
                    style = dermaType(12, 18),
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}
```


- **Explanation:** A separate checkbox card with a title and a description. Its only call is commented out.

### 7. Lines 191–203 — `CertifiedHero`: start

```kotlin
/** هيرو الصفحة التالتة: مدارات + بطاقة "معتمد إرشادياً". */
@Composable
private fun CertifiedHero() {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme
    val orbit = colors.tertiary
    val blob = colors.outline.copy(alpha = 0.22f)

    Panel(
        shape = RoundedCornerShape(32.dp),
        color = derma.heroBase,
        modifier = Modifier.fillMaxWidth()
    ) {
```


- **Explanation (comment translated):** "The third page's hero: orbits + a 'guidance certified' card."

### 8. Lines 204–218 — Canvas glows

```kotlin
        ScaledIllustration(designWidth = 350.dp, designHeight = 270.dp) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val d = 1.dp.toPx()

                drawCircle(
                    brush = Brush.radialGradient(listOf(derma.heroGlow, Color.Transparent), Offset(w - 30 * d, 40 * d), 150 * d),
                    radius = 150 * d, center = Offset(w - 30 * d, 40 * d)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(blob, Color.Transparent), Offset(50 * d, h - 40 * d), 120 * d),
                    radius = 120 * d, center = Offset(50 * d, h - 40 * d)
                )

```


### 9. Lines 219–229 — Orbits

```kotlin
                val c = Offset(w / 2f, 111 * d)
                drawCircle(
                    orbit.copy(alpha = 0.5f), 81 * d, c,
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * d, 6f * d)))
                )
                drawCircle(orbit.copy(alpha = 0.35f), 68 * d, c, style = Stroke(2.dp.toPx()))
                listOf(
                    Offset(c.x, c.y - 68 * d), Offset(c.x + 68 * d, c.y),
                    Offset(c.x, c.y + 68 * d), Offset(c.x - 68 * d, c.y)
                ).forEach { drawCircle(orbit, 4 * d, it) }
            }
```


- **Explanation:** A dashed circle of radius 81 dp, a solid circle of 68 dp and four small dots at the top, right,
  bottom and left of the inner circle.

### 10. Lines 231–280 — Central card

```kotlin
            // البطاقة المركزية
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .absoluteOffset(y = 48.dp)
                    .size(width = 110.dp, height = 127.dp)
                    .shadow(14.dp, RoundedCornerShape(28.dp), ambientColor = derma.shadow, spotColor = derma.shadow)
                    .clip(RoundedCornerShape(28.dp))
                    .background(derma.heroTile)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 20.dp)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(derma.heroTileCircle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Eco,
                        contentDescription = null,
                        tint = derma.peach,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .absoluteOffset(x = 20.dp, y = 62.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(derma.emphasis),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.onboarding_p3_hero_badge),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                    style = dermaType(12, 16, FontWeight.Bold),
                    color = derma.heading
                )
            }
```


- **Explanation:** Comment: "the central card". A 110 × 127 dp tile with a leaf icon, a small tick badge and the text
  "Guidance certified".
- **Note:** No certification exists; the badge is decoration.

### 11. Lines 282–300 — Orbit decorations

```kotlin
            // زخارف المدار
            Icon(
                Icons.Rounded.AutoAwesome, null, tint = derma.peach,
                modifier = Modifier
                    .absoluteOffset(x = 230.dp, y = 36.dp)
                    .size(20.dp)
            )
            Icon(
                Icons.Rounded.Spa, null, tint = derma.peach,
                modifier = Modifier
                    .absoluteOffset(x = 100.dp, y = 58.dp)
                    .size(16.dp)
            )
            Icon(
                Icons.Rounded.Verified, null, tint = derma.green,
                modifier = Modifier
                    .absoluteOffset(x = 222.dp, y = 162.dp)
                    .size(20.dp)
            )
```


- **Explanation:** Comment: "orbit decorations". Three small icons placed at fixed positions.

### 12. Lines 302–325 — Bottom chip

```kotlin
            // الشريحة السفلية
            Panel(
                shape = CircleShape,
                color = derma.heroTile,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Dot(color = derma.peach)
                    Text(
                        text = stringResource(R.string.onboarding_p3_hero_chip),
                        style = dermaType(11, 16),
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}
```


- **Explanation:** Comment: "the bottom strip". "Interpretive algorithms (XRAI) are meant for preventive support."

---

# Routine

## File: `…/routine/RoutineScreen.kt`

**Purpose:** The "skin" tab: a fixed morning routine of four steps, recommended ingredients, a reminder card and a
"log as done" button. **It is not personalised**: the steps, ingredients and percentages are the same for everyone
and do not depend on any scan.

### 1. Lines 1–79 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.routine

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleanHands
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.model.RoutineStep
import com.codenytra.amme.dermaxrai.core.data.model.StepMeta
import com.codenytra.amme.dermaxrai.features.routine.components.EveningPlaceholder
import com.codenytra.amme.dermaxrai.features.routine.components.ReminderCard
import com.codenytra.amme.dermaxrai.features.routine.components.StepCard
import com.codenytra.amme.dermaxrai.features.routine.components.StepsHeader
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


- **Note:** `Alarm`, `KeyboardArrowDown`, `NotificationsActive`, `HorizontalDivider`, `Switch`, `SwitchDefaults` and
  `IconCircle` are unused here; they moved to `ReminderCard.kt` and `StepCard.kt` when the file was split.

### 2. Line 81 — `RoutineTab`

```kotlin
private enum class RoutineTab { MORNING, EVENING }
```


- **Explanation:** A private copy of morning/evening for the tab selector (separate from home's `RoutineType`).

### 3. Lines 83–131 — `morningSteps`

```kotlin
// ───────────────────────── Data ─────────────────────────

private val morningSteps = listOf(
    RoutineStep(
        number = 1,
        category = R.string.routine_category_cleansing,
        title = R.string.routine_step1_title,
        description = R.string.routine_step1_desc,
        icon = Icons.Rounded.CleanHands,
        meta = StepMeta.Label(Icons.Rounded.Timer, R.string.routine_step1_meta),
        footerIcon = Icons.Rounded.CheckCircle,
        footerText = R.string.routine_step1_footer,
        footerPositive = true,
        action = R.string.routine_step1_action
    ),
    RoutineStep(
        number = 2,
        category = R.string.routine_category_treatment,
        title = R.string.routine_step2_title,
        description = R.string.routine_step2_desc,
        icon = Icons.Rounded.WaterDrop,
        meta = StepMeta.Label(Icons.Rounded.TrendingUp, R.string.routine_step2_meta, positive = true),
        footerIcon = Icons.Rounded.Grain,
        footerText = R.string.routine_step2_footer,
        action = R.string.routine_step2_action
    ),
    RoutineStep(
        number = 3,
        category = R.string.routine_category_hydration,
        title = R.string.routine_step3_title,
        description = R.string.routine_step3_desc,
        icon = Icons.Rounded.MonitorHeart,
        meta = StepMeta.Label(Icons.Rounded.Shield, R.string.routine_step3_meta),
        footerIcon = Icons.Rounded.AutoAwesome,
        footerText = R.string.routine_step3_footer,
        action = R.string.routine_step3_action
    ),
    RoutineStep(
        number = 4,
        category = R.string.routine_category_sun,
        title = R.string.routine_step4_title,
        description = R.string.routine_step4_desc,
        icon = Icons.Rounded.WbSunny,
        meta = StepMeta.Tag(R.string.routine_tag_spf),
        footerIcon = Icons.Rounded.Schedule,
        footerText = R.string.routine_step4_footer,
        action = R.string.routine_step4_action
    )
)
```


- **Explanation:** Four `RoutineStep` objects (the model class from Part 8). Each has a number, a category, a title, a
  description, an icon, a *meta* item, a footer and an action label, all string resource IDs:

  | # | Category | Title | Meta | Footer |
  |---|---|---|---|---|
  | 1 | Cleansing | Gentle foaming cleanser | ⏱ 1 min | Balanced pH (5.5), shown in green |
  | 2 | Targeted treatment | Repairing niacinamide serum | "Excellent response", green | Apply 3–4 drops by patting |
  | 3 | Hydration & support | Lightweight gel moisturizer with ceramides | Protective barrier | Fast-absorbing |
  | 4 | Morning protection | Broad-spectrum sunscreen | tag "SPF 50+" | Reapply every 2 hours |

- **How it works:** `StepMeta` is a *sealed* type with two forms: `Label` (icon + text, optionally green) and `Tag`
  (an outlined badge). `StepCard` draws each form differently.
- **Note:** Step 2's description mentions "the oil secretion recorded in your heat-map analysis", but no such
  analysis exists.

### 4. Lines 133–139 — Ingredients

```kotlin
private data class Ingredient(val icon: ImageVector, @StringRes val name: Int)

private val ingredients = listOf(
    Ingredient(Icons.Rounded.Eco, R.string.routine_ingredient_niacinamide),
    Ingredient(Icons.Rounded.WaterDrop, R.string.routine_ingredient_hyaluronic),
    Ingredient(Icons.Rounded.Spa, R.string.routine_ingredient_green_tea)
)
```


- **Explanation:** Niacinamide 4%, hyaluronic acid and green tea extract, each with an icon.

### 5. Lines 141–160 — `RoutineScreen`: parameters and state

```kotlin
// ───────────────────────── Screen ─────────────────────────

@Composable
fun RoutineScreen(
    modifier: Modifier = Modifier,
    onStepActionClick: (stepNumber: Int) -> Unit = {},
    onTimeClick: () -> Unit = {},
    onLogRoutineClick: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues()
) {
    var tab by rememberSaveable { mutableStateOf(RoutineTab.MORNING) }
    var reminderEnabled by rememberSaveable { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = contentPadding.calculateBottomPadding() + 12.dp,)
    ) {
```


- **Explanation:** Three callbacks and the bottom padding. Two pieces of state survive rotation: the selected tab and
  whether the reminder is on.
- **Interaction:** `MainActivity` shows this for `AppDestinations.SKIN` and passes `{}` for all three callbacks.

### 6. Lines 161–180 — Header, tabs and steps

```kotlin
        StatusRow()
        Spacer(Modifier.height(6.dp))
        TitleBlock()
        Spacer(Modifier.height(24.dp))
        RoutineTabs(selected = tab, onSelect = { tab = it })
        Spacer(Modifier.height(24.dp))

        if (tab == RoutineTab.MORNING) {
            IngredientsCard()
            Spacer(Modifier.height(24.dp))
            StepsHeader(count = morningSteps.size)
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                morningSteps.forEach { step ->
                    StepCard(step = step, onActionClick = { onStepActionClick(step.number) })
                }
            }
        } else {
            EveningPlaceholder()
        }
```


- **How it works:** The morning tab shows the ingredients card, a "4 sequential steps" header and one `StepCard` per
  step; the evening tab shows only `EveningPlaceholder` ("Your evening routine will appear here.").

### 7. Lines 182–202 — Reminder, log button and note

```kotlin
        Spacer(Modifier.height(24.dp))
        ReminderCard(
            enabled = reminderEnabled,
            onEnabledChange = { reminderEnabled = it },
            onTimeClick = onTimeClick
        )
        Spacer(Modifier.height(24.dp))
        LogButton(
            text = if (tab == RoutineTab.MORNING) R.string.routine_log_morning else R.string.routine_log_evening,
            onClick = onLogRoutineClick
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.routine_consistency_note),
            modifier = Modifier.fillMaxWidth(),
            style = dermaType(11, 16),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
```


- **Explanation:** The reminder card, a button whose label matches the tab ("Log morning routine as done"), and a
  centred note: "Consistent use improves skin response by 42% over 28 days".
- **Note:**
  - The reminder switch only changes the `reminderEnabled` state. The app has no notification, alarm or WorkManager
    code, and the manifest does not request the notification permission.
  - The log button calls an empty callback, so nothing is recorded.
  - The 42% figure has no source.

### 8. Lines 204–240 — `StatusRow`

```kotlin
// ───────────────────────── Header ─────────────────────────

@Composable
private fun StatusRow() {
    val derma = MaterialTheme.derma

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Panel(shape = CircleShape, color = derma.zoneBox) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = null,
                    tint = derma.peach,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(R.string.routine_updated),
                    style = dermaType(11, 16),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = stringResource(R.string.routine_accuracy, 96),
            style = dermaType(11, 16),
            color = derma.peach
        )
    }
}
```


- **Explanation:** "Analysis updated: today 9:30 AM" in a pill and "Match accuracy 96%" on the other side. Both are
  fixed; 96 is a literal argument on line 235.

### 9. Lines 242–256 — `TitleBlock`

```kotlin
@Composable
private fun TitleBlock() {
    Column {
        Text(
            text = stringResource(R.string.routine_title),
            style = dermaType(28, 36, FontWeight.Bold),
            color = MaterialTheme.derma.heading
        )
        Text(
            text = stringResource(R.string.routine_subtitle),
            style = dermaType(14, 22),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
```


- **Explanation:** "Your personalized daily routine" and "Based on your latest XRAI skin analysis and natural
  protective barrier." (The routine is not based on any analysis.)

### 10. Lines 258–288 — `RoutineTabs`

```kotlin
// ───────────────────────── Tabs ─────────────────────────

@Composable
private fun RoutineTabs(selected: RoutineTab, onSelect: (RoutineTab) -> Unit) {
    Panel(
        shape = CircleShape,
        color = MaterialTheme.derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp)
        ) {
            TabItem(
                text = R.string.routine_tab_morning,
                icon = Icons.Rounded.WbSunny,
                selected = selected == RoutineTab.MORNING,
                onClick = { onSelect(RoutineTab.MORNING) },
                modifier = Modifier.weight(1f)
            )
            TabItem(
                text = R.string.routine_tab_evening,
                icon = Icons.Rounded.NightsStay,
                selected = selected == RoutineTab.EVENING,
                onClick = { onSelect(RoutineTab.EVENING) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
```


- **Explanation:** A pill-shaped segmented control with two equal halves (`weight(1f)` each).

### 11. Lines 290–323 — `TabItem`

```kotlin
@Composable
private fun TabItem(
    @StringRes text: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (selected) colors.onPrimary else colors.onSurfaceVariant

    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = stringResource(text),
            style = dermaType(14, 20, FontWeight.Medium),
            color = contentColor
        )
    }
}
```


- **How it works:** The selected tab gets the primary colour as its background and `onPrimary` for its icon and text;
  the other is transparent with muted text. `Role.Tab` tells screen readers it is a tab.

### 12. Lines 325–400 — `IngredientsCard`

```kotlin
// ───────────────────────── Ingredients ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IngredientsCard() {
    val derma = MaterialTheme.derma

    Panel(
        shape = RoundedCornerShape(16.dp),
        color = derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = derma.peach,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.routine_ingredients_title),
                        style = dermaType(14, 18, FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.routine_ingredients_match),
                    style = dermaType(11, 16),
                    color = derma.green
                )
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ingredients.forEach { ingredient ->
                    Panel(
                        shape = CircleShape,
                        color = derma.greenSurface,
                        borderColor = derma.greenBorder
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = ingredient.icon,
                                contentDescription = null,
                                tint = derma.green,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(ingredient.name),
                                style = dermaType(12, 18),
                                color = derma.green
                            )
                        }
                    }
                }
            }
        }
    }
}
```


- **How it works:**
  - A header row: "Recommended active ingredients" and "High match" in green.
  - A `FlowRow` of green chips: it puts chips side by side and wraps to a new line when the row is full.
  - `FlowRow` is an experimental layout, hence `@OptIn(ExperimentalLayoutApi::class)`.

### 13. Lines 403–438 — `LogButton`

```kotlin
// ───────────────────────── CTA ─────────────────────────

@Composable
private fun LogButton(@StringRes text: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val glow = MaterialTheme.derma.buttonGlow

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .shadow(14.dp, CircleShape, ambientColor = glow, spotColor = glow),
        shape = CircleShape,
        color = colors.primary
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(text),
                style = dermaType(16, 22, FontWeight.Medium),
                color = colors.onPrimary
            )
            Spacer(Modifier.size(8.dp))
            Icon(
                imageVector = Icons.Rounded.TaskAlt,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
```


- **Explanation:** A full-width 52 dp pill with a glow shadow, the label and a check icon. `Surface(onClick = …)` makes
  the whole surface clickable with the Material ripple.

### 14. Lines 440–456 — Previews

```kotlin
// ───────────────────────── Preview ─────────────────────────

@Preview(showBackground = true, widthDp = 390, heightDp = 1500, locale = "ar")
@Composable
private fun RoutineScreenDarkPreview() {
    DermaXRAITheme(darkTheme = true) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) { RoutineScreen() }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1500, locale = "ar")
@Composable
private fun RoutineScreenLightPreview() {
    DermaXRAITheme(darkTheme = false) {
        Box(Modifier.background(MaterialTheme.colorScheme.background)) { RoutineScreen() }
    }
}
```


- **Explanation:** Dark and light previews, 390 × 1500 dp, Arabic locale (same caveats as the onboarding previews).

## File: `…/routine/components/ReminderCard.kt`

**Purpose:** The "Daily routine reminder" card with an on/off switch and a time.

### 1. Lines 1–33 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.routine.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 36–44 — `ReminderCard`: parameters

```kotlin
@Composable
fun ReminderCard(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onTimeClick: () -> Unit
) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

```


- **Explanation:** The switch state and its callback come from the caller (state hoisting), so the card itself keeps no
  state.

### 3. Lines 45–88 — Title row and switch

```kotlin
    Panel(
        shape = RoundedCornerShape(20.dp),
        color = derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconCircle(
                    icon = Icons.Rounded.NotificationsActive,
                    size = 40.dp,
                    container = colors.primary,
                    tint = colors.onPrimary,
                    iconSize = 20.dp,
                    borderColor = Color.Transparent
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.routine_reminder_title),
                        style = dermaType(18, 24, FontWeight.Medium),
                        color = colors.onSurface
                    )
                    Text(
                        text = stringResource(R.string.routine_reminder_subtitle),
                        style = dermaType(12, 16),
                        color = colors.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onPrimary,
                        checkedTrackColor = colors.primary,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = colors.onSurfaceVariant,
                        uncheckedTrackColor = derma.card,
                        uncheckedBorderColor = colors.outlineVariant
                    )
                )
            }
```


- **Explanation:** A bell icon in a filled circle, the title and subtitle, and a Material 3 `Switch` with colours
  matched to the theme.

### 4. Lines 90–156 — Time row

```kotlin
            Spacer(Modifier.height(18.dp))

            Panel(
                shape = CircleShape,
                color = derma.card,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            tint = derma.peach,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.routine_reminder_time_label),
                            style = dermaType(14, 20),
                            color = colors.onSurfaceVariant
                        )
                    }

                    Panel(
                        shape = CircleShape,
                        color = derma.zoneBox,
                        onClick = onTimeClick
                    ) {
                        Row(
                            modifier = Modifier
                                .height(42.dp)
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.routine_reminder_time),
                                style = dermaType(16, 22, FontWeight.Medium),
                                color = colors.onSurface
                            )
                            Text(
                                text = stringResource(R.string.routine_reminder_am),
                                style = dermaType(12, 16),
                                color = colors.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
```


- **Explanation:** "Preferred reminder time" with a clickable pill reading "08:00 AM ▾".
- **Note:** The time is a fixed string and the pill calls `onTimeClick`, which is empty. There is no time picker.

## File: `…/routine/components/StepCard.kt`

**Purpose:** One routine step, plus the steps header, the meta view and the evening placeholder.

### 1. Lines 1–32 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.routine.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.model.RoutineStep
import com.codenytra.amme.dermaxrai.core.data.model.StepMeta
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 34–44 — `StepCard`: start

```kotlin
@Composable
fun StepCard(step: RoutineStep, onActionClick: () -> Unit) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(20.dp),
        color = derma.card,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()
    ) {
```


- **Explanation:** A rounded card with a shadow.

### 3. Lines 45–97 — Icon, label, title and description

```kotlin
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconCircle(
                    icon = step.icon,
                    size = 48.dp,
                    container = derma.zoneBox,
                    tint = derma.peach,
                    iconSize = 24.dp,
                    borderColor = colors.outlineVariant
                )
                Spacer(Modifier.size(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    // الخطوة + الـ meta
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Panel(
                            shape = RoundedCornerShape(6.dp),
                            color = derma.zoneBox,
                            borderColor = Color.Transparent
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.routine_step_label,
                                    step.number,
                                    stringResource(step.category)
                                ),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                style = dermaType(11, 15),
                                color = derma.peach
                            )
                        }
                        StepMetaView(step.meta)
                    }

                    Spacer(Modifier.height(5.dp))

                    Text(
                        text = stringResource(step.title),
                        style = dermaType(20, 28, FontWeight.Medium),
                        color = colors.onSurface
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(step.description),
                        style = dermaType(12, 18),
                        color = colors.onSurfaceVariant
                    )
                }
            }
```


- **How it works:**
  - The label uses a format string with two arguments, `"Step %1$d • %2$s"`, filled with the number and the
    translated category, for example "Step 2 • Targeted treatment".
  - The Arabic comment means "the step + the meta"; the meta item sits at the other end of the same row.

### 4. Lines 99–133 — Divider and footer

```kotlin
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = colors.outlineVariant)
            Spacer(Modifier.height(11.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = step.footerIcon,
                        contentDescription = null,
                        tint = if (step.footerPositive) derma.green else colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(step.footerText),
                        style = dermaType(12, 16),
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    text = stringResource(step.action),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onActionClick),
                    style = dermaType(12, 16, FontWeight.Medium),
                    color = derma.peach
                )
            }
        }
    }
}
```


- **Explanation:**
  - A divider, then the footer icon and text (green icon when `footerPositive`).
  - The action text ("Usage details", "AI note", "Compatibility check", "Morning only") is clickable and calls
    `onActionClick(step.number)`.
  - Those callbacks are empty, so the actions do nothing.

### 5. Lines 137–155 — `StepsHeader`

```kotlin
@Composable
fun StepsHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.routine_steps_title),
            style = dermaType(22, 28, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.routine_steps_count, count),
            style = dermaType(11, 16),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
```


- **Example:** With 4 steps: "Application steps … 4 sequential steps".

### 6. Lines 157–195 — `StepMetaView`

```kotlin
@Composable
fun StepMetaView(meta: StepMeta) {
    val derma = MaterialTheme.derma

    when (meta) {
        is StepMeta.Label -> {
            val tint = if (meta.positive) derma.green else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = meta.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = stringResource(meta.text),
                    style = dermaType(11, 16),
                    color = tint
                )
            }
        }

        is StepMeta.Tag -> Panel(
            shape = RoundedCornerShape(6.dp),
            color = Color.Transparent,
            borderColor = derma.tagBorder
        ) {
            Text(
                text = stringResource(meta.text),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                style = dermaType(10, 14, FontWeight.Bold),
                color = derma.heading
            )
        }
    }
}
```


- **How it works:**
  - A `when` over the sealed `StepMeta`. Because the type is sealed, the compiler knows these are the only two cases,
    so no `else` branch is needed.
  - `Label` draws an icon and text; `Tag` draws bold text in an outlined box.

### 7. Lines 197–214 — `EveningPlaceholder`

```kotlin
@Composable
fun EveningPlaceholder() {
    Panel(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.derma.zoneBox,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(R.string.routine_evening_placeholder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            style = dermaType(14, 20),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
```


- **Explanation:** A centred message in a tinted box. The evening routine has no content yet.

---

# Settings and About

## File: `…/settings/SettingsActivity.kt`

**Purpose:** The settings screen, opened from the gear icon in `MainActivity`'s top bar. It changes the theme, opens
the system's app settings for the camera permission and links to the About page. (`ThemeViewModel.kt` in the same
folder is covered in Part 8.)

### 1. Lines 1–69 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.DermaApp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.utils.ThemeMode
import com.codenytra.amme.dermaxrai.core.utils.isCameraPermissionGranted
import com.codenytra.amme.dermaxrai.features.settings.components.AppearanceCard
import com.codenytra.amme.dermaxrai.features.settings.components.Chevron
import com.codenytra.amme.dermaxrai.features.settings.components.SettingRow
import com.codenytra.amme.dermaxrai.features.settings.components.TrustedProcessorCard
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 71–82 — Activity start

```kotlin
class SettingsActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {

            val vm = DermaApp.instance.themeViewModel
            val context = LocalContext.current
            val isCameraPermissionGranted = remember(context) {
                isCameraPermissionGranted(context)
            }
```


- **How it works:**
  - Takes the app-wide `ThemeViewModel` from `DermaApp.instance` (Part 8), so a theme change here also changes
    `MainActivity`.
  - Checks the camera permission once; `remember(context)` keeps the answer while the screen is shown.
- **Note:** Because the check is remembered, the switch does not update after the user changes the permission in the
  system settings and comes back; the activity has to be reopened.

### 3. Lines 83–113 — Top bar

```kotlin
            DermaXRAITheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Column (modifier = Modifier.padding(4.dp)) {
                                    Image(
                                        painter = painterResource(R.drawable.banner),
                                        contentDescription = "DermaXRAI",
                                        modifier = Modifier.height(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_title),
                                        style = dermaType(12, 12, FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = {
                                    finish()
                                }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                                        contentDescription = "Settings"
                                    )
                                }
                            }
                        )
                    },
                    modifier = Modifier.fillMaxSize()
```


- **Explanation:** The banner image above "Settings & data management", and a back arrow that closes the activity.
  `AutoMirrored` icons flip automatically in right-to-left layouts.
- **Note:** The back button's content description is "Settings" rather than "Back", and both descriptions are
  hard-coded English.

### 4. Lines 114–135 — `SettingsScreen` call

```kotlin
                ) { innerPadding ->
                    SettingsScreen(
                        modifier = Modifier.padding(innerPadding),
                        themeMode = vm.themeMode,
                        onThemeModeChange = { vm.updateThemeMode(it) },
                        language = AppLanguage.EN,
                        onLanguageChange = {},
                        cameraPermissionEnabled = isCameraPermissionGranted,
                        onCameraPermissionChange = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}
```


- **Explanation:**
  - **Theme:** passes the current theme and `vm.updateThemeMode`, which saves the choice (Part 8, `ThemePreferences`).
  - **Language:** fixed to English; its callback is empty.
  - **Camera switch:** opens the system's app-details page (`ACTION_APPLICATION_DETAILS_SETTINGS` for this package),
    because an app cannot grant or revoke its own permissions.

### 5. Line 140 — `AppLanguage`

```kotlin
enum class AppLanguage { AR, EN }
```


### 6. Lines 142–147 — KDoc

```kotlin
// ───────────────────────── Screen ─────────────────────────

/**
 * كل الحالات (state) جاية من برّه (hoisted): الـ theme واللغة والكاميرا،
 * فالـ ViewModel أو الـ DataStore بتاعك هو اللي يحفظ الاختيار.
 */
```


- **Explanation (translated):** "All the state is hoisted from outside: the theme, the language and the camera, so your
  ViewModel or DataStore is what saves the choice."

### 7. Lines 148–158 — `SettingsScreen`: parameters

```kotlin
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    cameraPermissionEnabled: Boolean,
    onCameraPermissionChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onPrivacyPolicyClick: () -> Unit = {},
) {
```


- **Note:** `onPrivacyPolicyClick` defaults to `{}` and the activity does not pass it, so the privacy-policy row does
  nothing. The project has no privacy policy document.

### 8. Lines 159–197 — `SettingsScreen`: layout

```kotlin

    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 24.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        TrustedProcessorCard()

        Spacer(Modifier.height(26.dp))
        SectionHeader(R.string.settings_section_appearance, Icons.Rounded.Palette)
        Spacer(Modifier.height(14.dp))
        AppearanceCard(
            themeMode = themeMode,
            onThemeModeChange = onThemeModeChange,
            language = language,
            onLanguageChange = onLanguageChange
        )

        Spacer(Modifier.height(26.dp))
        SectionHeader(R.string.settings_section_privacy, Icons.Rounded.Security)
        Spacer(Modifier.height(14.dp))
        PrivacyGuaranteeCard()
        Spacer(Modifier.height(8.dp))
        PermissionsCard(
            cameraEnabled = cameraPermissionEnabled,
            onCameraChange = onCameraPermissionChange,
            onPrivacyPolicyClick = onPrivacyPolicyClick,
            onAboutClick = {
                context.startActivity(Intent(context, AboutActivity::class.java))
            }
        )

        Spacer(Modifier.height(12.dp))
    }
}
```


- **Explanation:** The trusted-processor banner, the Appearance section and the "Privacy & image security" section
  (the guarantee card and the permissions card). The About row starts `AboutActivity` with an explicit `Intent`.

### 9. Lines 199–218 — `SectionHeader` (settings version)

```kotlin
@Composable
private fun SectionHeader(@StringRes title: Int, icon: ImageVector) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.derma.accentText,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = stringResource(title),
            style = dermaType(18, 24, FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
```


### 10. Lines 220–232 — `PrivacyGuaranteeCard`: start

```kotlin
// ───────────────────────── Privacy ─────────────────────────

@Composable
private fun PrivacyGuaranteeCard() {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.privacyCard,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()
    ) {
```


### 11. Lines 233–285 — Lock icon, title, badge and text

```kotlin
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                // مربع القفل
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(derma.tile),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = derma.iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.settings_guarantee_title),
                            modifier = Modifier.weight(1f),
                            style = dermaType(20, 28, FontWeight.Medium),
                            color = derma.heading
                        )
                        Spacer(Modifier.width(8.dp))
                        Panel(
                            shape = RoundedCornerShape(18.dp),
                            color = derma.privacyBadge,
                            modifier = Modifier.width(59.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_guarantee_badge),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = dermaType(11, 15, FontWeight.SemiBold),
                                color = derma.accentText,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.settings_guarantee_body),
                        style = dermaType(13, 20),
                        color = colors.onSurfaceVariant
                    )
                }
            }
```


- **Explanation:** comment: "the lock square". The card shows:
  - "Absolute privacy guarantee" and a "No storage" badge;
  - the face image "is sent encrypted for cloud analysis and deleted immediately … Only the mathematical
    interpretation maps (XRAI Vectors) are kept locally on your phone."
- **Note:** these claims go beyond the code.
  - **Encryption** depends entirely on `API_BASE_URL`. The default is `http://10.0.2.2:8000`, which debug builds allow
    and release builds refuse (`network_security_config.xml`, Part 11).
  - So a release build works only with an `https://` address, and then TLS encrypts the photo, not the app.
  - **Storage:** the backend does not store the photo, but the phone keeps it in its cache.
  - **XRAI vectors:** none exist or are stored.

### 12. Lines 287–317 — E2EE strip

```kotlin
            Spacer(Modifier.height(24.dp))

            Panel(
                shape = RoundedCornerShape(2.dp),
                color = derma.deepInset,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Dot(color = derma.accentText)
                        Text(
                            text = stringResource(R.string.settings_e2ee_label),
                            style = dermaType(12, 16),
                            color = colors.onSurface
                        )
                    }
                }
            }
        }
    }
}
```


- **Explanation:** A dot and "Biometric channel encryption (E2EE 256-bit)".
- **Note:** There is no end-to-end encryption in the app or the backend. The string `settings_e2ee_status`
  ("Automatically active") exists but is not shown.

### 13. Lines 319–335 — `PermissionsCard`: start

```kotlin
@Composable
private fun PermissionsCard(
    cameraEnabled: Boolean,
    onCameraChange: (Boolean) -> Unit,
    onPrivacyPolicyClick: () -> Unit,
    onAboutClick: () -> Unit
) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.card,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
```


### 14. Lines 336–354 — Camera permission row

```kotlin
            SettingRow(
                icon = Icons.Rounded.PhotoCamera,
                title = stringResource(R.string.settings_camera_title),
                subtitle = stringResource(R.string.settings_camera_subtitle),
                onClick = { onCameraChange(!cameraEnabled) }
            ) {
                Switch(
                    checked = cameraEnabled,
                    onCheckedChange = onCameraChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onPrimary,
                        checkedTrackColor = colors.primary,
                        checkedBorderColor = Color.Transparent,
                        uncheckedThumbColor = colors.onSurfaceVariant,
                        uncheckedTrackColor = derma.zoneBox,
                        uncheckedBorderColor = colors.outlineVariant
                    )
                )
            }
```


- **How it works:** Both a tap on the row and a tap on the switch call `onCameraChange`, which opens the system
  settings. The switch shows the real permission state at the time the screen opened.

### 15. Lines 355–369 — Privacy policy and About rows

```kotlin
            SettingRow(
                icon = Icons.Rounded.PrivacyTip,
                title = stringResource(R.string.settings_policy_title),
                subtitle = stringResource(R.string.settings_policy_subtitle),
                onClick = onPrivacyPolicyClick
            ) { Chevron() }
            SettingRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.about),
                subtitle = stringResource(R.string.about_subtitle),
                onClick = onAboutClick
            ) { Chevron() }
        }
    }
}
```


- **Explanation:** Two `SettingRow`s with a chevron. Only About does something.

## File: `…/settings/AboutActivity.kt`

**Purpose:** The About page: logo, version, disclaimer and a "Meet the Team" grid.

### 1. Lines 1–50 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.features.settings.components.MedicalDisclaimerCard
import com.codenytra.amme.dermaxrai.ui.Dot
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 52–63 — `TeamMember`

```kotlin
/**
 * Team member. All three links are optional: pass null (or leave blank)
 * and the matching button is simply not shown.
 */
data class TeamMember(
    val name: String,
    val role: String,
    @DrawableRes val photo: Int? = null,
    val linkedIn: String? = null,
    val github: String? = null,
    val portfolio: String? = null,
)
```


- **Explanation:** Name, role, an optional photo resource and three optional links. A missing or blank link hides its
  button.

### 3. Lines 65–100 — `teamMembers` (placeholders)

```kotlin
// TODO: replace with the real names, roles and links.
private val teamMembers = listOf(
    TeamMember(
        name = "Member 1",
        role = "Role",
        linkedIn = "https://www.linkedin.com/in/username",
        github = "https://github.com/username",
        portfolio = "https://example.com",
    ),
    TeamMember(
        name = "Member 2",
        role = "Role",
        linkedIn = "https://www.linkedin.com/in/username",
        github = "https://github.com/username",
    ),
    TeamMember(
        name = "Member 3",
        role = "Role",
        github = "https://github.com/username",
        portfolio = "https://example.com",
    ),
    TeamMember(
        name = "Member 4",
        role = "Role",
        linkedIn = "https://www.linkedin.com/in/username",
    ),
    TeamMember(
        name = "Member 5",
        role = "Role",
        portfolio = "https://example.com",
    ),
    TeamMember(
        name = "Member 6",
        role = "Role",
    ),
)
```


- **Explanation:**
  - Six entries named "Member 1" … "Member 6" with role "Role".
  - Example links: `linkedin.com/in/username`, `github.com/username`, `example.com`.
  - The `TODO` says to replace them with the real team.
- **Note:** As shipped, the About page shows placeholder people whose buttons open placeholder sites.

### 4. Lines 102–116 — `AboutActivity`

```kotlin
class AboutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DermaXRAITheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    AboutScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}
```


- **Explanation:** A plain activity with a `Scaffold` and the About screen. There is no top bar or back arrow; the
  system Back gesture closes it.

### 5. Lines 118–129 — `AboutScreen`: start

```kotlin
@Composable
fun AboutScreen(modifier: Modifier = Modifier) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
```


### 6. Lines 130–173 — Header

```kotlin
        // ---- Header ----
        Panel(
            shape = RoundedCornerShape(20.dp),
            color = derma.card,
            withShadow = true
        ) {
            Box(
                modifier = Modifier.size(88.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.icon),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = dermaType(16, 22, FontWeight.Bold),
            color = derma.heading
        )
        Text(
            text = stringResource(R.string.settings_about_version, "1.0.0", 123),
            style = dermaType(11, 16),
            color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Dot(color = derma.accentText, size = 7.dp)
            Text(
                text = stringResource(R.string.settings_about_engine),
                style = dermaType(11, 16),
                color = derma.accentText
            )
        }
```


- **Explanation:** The app icon in a card, the app name, "Version v1.0.0 (Build 123)" and "Layered analysis engine
  enhanced with smart interpretability".
- **Note:** "1.0.0" and 123 are literals here. `app/build.gradle.kts` sets `versionName = "1.0"` and `versionCode = 1`
  (Part 11), so the About page does not show the real version. `BuildConfig.VERSION_NAME` would.

### 7. Lines 175–177 — Disclaimer

```kotlin
        // ---- Disclaimer ----
        Spacer(Modifier.height(20.dp))
        MedicalDisclaimerCard()
```


- **Explanation:** `MedicalDisclaimerCard` (below).

### 8. Lines 179–215 — Team grid

```kotlin
        // ---- Team ----
        Spacer(Modifier.height(24.dp))
        Text(
            text = "Meet the Team",
            style = dermaType(14, 20, FontWeight.Bold),
            color = derma.heading,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        // Grid of 2 columns. LazyVerticalGrid can't be nested inside verticalScroll,
        // so the grid is built from chunked Rows with equal-weight cells.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            teamMembers.chunked(2).forEach { rowMembers ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowMembers.forEach { member ->
                        TeamMemberCard(
                            member = member,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    // Keep the last card half-width when the count is odd.
                    if (rowMembers.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
```


- **How it works:**
  - **Why not `LazyVerticalGrid`:** a lazy grid cannot sit inside a `verticalScroll` column (as the comment explains).
  - `chunked(2)` splits the list into pairs; each pair becomes a `Row` of two equal-weight cards.
  - `height(IntrinsicSize.Min)` plus `fillMaxHeight()` makes both cards in a row as tall as the taller one.
  - With an odd count, a `Spacer` keeps the last card at half width.
- **Example:** 6 members → 3 rows of 2; 5 members → 2 rows of 2 and a last row of 1 card plus a spacer.

### 9. Lines 217–231 — Footer

```kotlin
        // ---- Footer ----
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(
                R.string.settings_copyright,
                stringResource(R.string.app_name),
                "2026"
            ),
            style = dermaType(11, 16),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
    }
}
```


- **Explanation:** "© 2026 DermaXRAI integrated system. All rights reserved." The format string swaps the argument
  order (`%2$s %1$s`), so the year, passed second, prints first.

### 10. Lines 233–251 — `TeamMemberCard`: start

```kotlin
@Composable
private fun TeamMemberCard(member: TeamMember, modifier: Modifier = Modifier) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    // Surface (instead of Panel) so the card reliably fills its grid cell.
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = derma.card,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
```


- **Explanation:** The comment says a `Surface` is used instead of `Panel` so the card fills its grid cell reliably.

### 11. Lines 252–267 — Avatar, name and role

```kotlin
            MemberAvatar(member)

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = member.name,
                    style = dermaType(13, 18, FontWeight.Bold),
                    color = derma.heading,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = member.role,
                    style = dermaType(11, 16),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
```


### 12. Lines 269–287 — Link buttons

```kotlin
            val links = listOfNotNull(
                member.linkedIn?.takeIf { it.isNotBlank() }?.let { "LinkedIn" to it },
                member.github?.takeIf { it.isNotBlank() }?.let { "GitHub" to it },
                member.portfolio?.takeIf { it.isNotBlank() }?.let { "Portfolio" to it },
            )

            if (links.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    links.forEach { (label, url) ->
                        LinkChip(label = label, url = url)
                    }
                }
            }
        }
    }
}
```


- **How it works:** `listOfNotNull` builds a list of `(label, url)` pairs, skipping links that are null or blank. The
  chips go in a centred `FlowRow`.
- **Example:** Member 4 has only LinkedIn, so their card shows one chip.

### 13. Lines 289–317 — `MemberAvatar`

```kotlin
@Composable
private fun MemberAvatar(member: TeamMember) {
    val derma = MaterialTheme.derma

    if (member.photo != null) {
        Image(
            painter = painterResource(member.photo),
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(derma.accentText.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = member.name.trim().firstOrNull()?.uppercase() ?: "?",
                style = dermaType(16, 22, FontWeight.Bold),
                color = derma.accentText
            )
        }
    }
}
```


- **Explanation:** The photo cropped to a circle if there is one; otherwise the first letter of the name on a tinted
  circle, or "?" for an empty name.

### 14. Lines 319–338 — `LinkChip`

```kotlin
@Composable
private fun LinkChip(label: String, url: String) {
    val derma = MaterialTheme.derma
    val uriHandler = LocalUriHandler.current
    val shape = RoundedCornerShape(50)

    Text(
        text = label,
        style = dermaType(11, 16, FontWeight.Medium),
        color = derma.accentText,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, derma.accentText.copy(alpha = 0.5f), shape)
            .clickable {
                // Guard against malformed links so a bad URL never crashes the app.
                runCatching { uriHandler.openUri(url) }
            }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}
```


- **How it works:** `LocalUriHandler.openUri` opens the link in the browser. `runCatching` catches the exception a
  malformed address or a phone without a browser would throw, so the app does not crash.

## File: `…/settings/components/AppearanceCard.kt`

**Purpose:** The theme selector (light, dark, automatic). A language selector is written but commented out.

### 1. Lines 1–40 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness4
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.utils.ThemeMode
import com.codenytra.amme.dermaxrai.features.settings.AppLanguage
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 43–62 — Parameters, label and icon

```kotlin
@Composable
fun AppearanceCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit
) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    val activeLabel = when (themeMode) {
        ThemeMode.LIGHT -> R.string.settings_theme_active_light
        ThemeMode.DARK -> R.string.settings_theme_active_dark
        ThemeMode.SYSTEM -> R.string.settings_theme_active_auto
    }
    val headerIcon = when (themeMode) {
        ThemeMode.LIGHT -> Icons.Rounded.LightMode
        ThemeMode.DARK -> Icons.Rounded.DarkMode
        ThemeMode.SYSTEM -> Icons.Rounded.Brightness4
    }
```


- **Explanation:** Chooses a header icon for the current mode (sun, moon, or half-and-half for "system").
- **Note:** `activeLabel` ("Light active" and so on) is computed but never displayed.

### 3. Lines 64–100 — Header

```kotlin
    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.card,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = headerIcon,
                        contentDescription = null,
                        tint = derma.iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.settings_theme_title),
                            style = dermaType(16, 22, FontWeight.Medium),
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_theme_subtitle),
                            style = dermaType(12, 16),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
```


- **Explanation:** "Interface theme — Choose the visual style that suits your eyes".

### 4. Lines 102–133 — Theme options

```kotlin
            Spacer(Modifier.height(16.dp))

            // اختيار الـ theme
            Panel(
                shape = CircleShape,
                color = derma.zoneBox,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(6.dp)) {
                    ThemeOption(
                        label = R.string.settings_theme_light,
                        icon = Icons.Rounded.LightMode,
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOption(
                        label = R.string.settings_theme_dark,
                        icon = Icons.Rounded.DarkMode,
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { onThemeModeChange(ThemeMode.DARK) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOption(
                        label = R.string.settings_theme_auto,
                        icon = Icons.Rounded.Brightness4,
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
```


- **Explanation:** Comment: "theme choice". Three equal options in a pill. Tapping one calls `onThemeModeChange`,
  which `SettingsActivity` connects to `ThemeViewModel.updateThemeMode`.
- **Example:** Tap "Dark" → `ThemeMode.DARK` is saved and every open screen redraws in the dark colours.

### 5. Lines 135–172 — Language row (commented out)

```kotlin
            Spacer(Modifier.height(20.dp))

            /*// لغة التطبيق
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = derma.iconTint,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_language_title),
                            style = dermaType(16, 22, FontWeight.Medium),
                            color = colors.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_language_subtitle),
                            style = dermaType(12, 18),
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                LanguageSwitch(selected = language, onSelect = onLanguageChange)
            }*/
        }
    }
}
```


- **Explanation:** Comment: "app language". The row with a translate icon and `LanguageSwitch` is inside `/* … */`,
  so it is not compiled. The project has no Arabic strings, so switching would change nothing yet.

### 6. Lines 174–207 — `ThemeOption`

```kotlin
@Composable
private fun ThemeOption(
    @StringRes label: Int,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.onPrimary else colors.onSurfaceVariant

    Row(
        modifier = modifier
            .height(26.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(label),
            style = dermaType(13, 18, FontWeight.Medium),
            color = content
        )
    }
}
```


- **Explanation:** Like `TabItem` in the routine screen, but with `Role.RadioButton` because exactly one option is
  selected.

### 7. Lines 209–225 — `LanguageSwitch` (unused)

```kotlin
@Composable
private fun LanguageSwitch(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    Panel(shape = CircleShape, color = MaterialTheme.derma.zoneBox) {
        Row(modifier = Modifier.padding(4.dp)) {
            LanguageOption(
                label = R.string.settings_language_arabic,
                selected = selected == AppLanguage.AR,
                onClick = { onSelect(AppLanguage.AR) }
            )
            LanguageOption(
                label = R.string.settings_language_english,
                selected = selected == AppLanguage.EN,
                onClick = { onSelect(AppLanguage.EN) }
            )
        }
    }
}
```


### 8. Lines 227–246 — `LanguageOption` (unused)

```kotlin
@Composable
private fun LanguageOption(@StringRes label: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .height(24.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(label),
            style = dermaType(13, 18, FontWeight.Medium),
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant
        )
    }
}
```


- **Explanation:** "العربية" and "English" options. They are compiled but only called from the commented-out row.

## File: `…/settings/components/MedicalDisclaimerCard.kt`

### 1. Lines 1–26 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 28–63 — `MedicalDisclaimerCard`

```kotlin
@Composable
fun MedicalDisclaimerCard() {
    val derma = MaterialTheme.derma

    Panel(
        shape = RoundedCornerShape(28.dp),
        color = derma.tipCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = null,
                    tint = derma.accentText,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.settings_disclaimer_title),
                    style = dermaType(14, 20, FontWeight.Bold),
                    color = derma.heading
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_disclaimer_body),
                modifier = Modifier.padding(start = 28.dp),
                style = dermaType(11, 20),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
```


- **Explanation:** "Explicit medical disclaimer":
  - DermaXRAI "is a smart skin-care assistant, not a licensed medical diagnosis tool";
  - the information is for education and self-care tracking only.
  - The text is indented 28 dp to line up with the title after the icon.
- **Interaction:** Shown only on the About page.

## File: `…/settings/components/SettingRow.kt`

### 1. Lines 1–28 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


- **Note:** `MutableInteractionSource` and `remember` are imported for the commented-out arguments below.

### 2. Lines 30–75 — `SettingRow`

```kotlin
@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(
                role = Role.Button, onClick = onClick,
                /*indication =  null,
                interactionSource = remember { MutableInteractionSource() }*/
            )
            .clip(RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconCircle(
            icon = icon,
            size = 40.dp,
            container = derma.rowCircle,
            tint = derma.iconTint,
            iconSize = 20.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = dermaType(15, 22, FontWeight.Medium),
                color = colors.onSurface
            )
            Text(
                text = subtitle,
                style = dermaType(11, 16),
                color = colors.onSurfaceVariant
            )
        }
        trailing()
    }
}
```


- **Explanation:** A 56 dp clickable row: an icon in a circle, a title and subtitle, and a `trailing` slot (a switch or
  a chevron).
- **Note:** `clip` comes after `clickable`, so the ripple is drawn before the clip and is not rounded. The commented
  arguments would have removed the ripple altogether.

### 3. Lines 77–85 — `Chevron`

```kotlin
@Composable
fun Chevron() {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.derma.chevron,
        modifier = Modifier.size(20.dp)
    )
}
```


- **Explanation:** A right arrow that flips in right-to-left layouts (`AutoMirrored`).

## File: `…/settings/components/TrustedProcessorCard.kt`

### 1. Lines 1–28 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 30–71 — `TrustedProcessorCard`

```kotlin
@Composable
fun TrustedProcessorCard() {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme

    Panel(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        withShadow = true,
        modifier = Modifier.fillMaxWidth()

    ) {
        Row(
            modifier = Modifier
                .background(Brush.horizontalGradient(derma.trustGradient))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            IconCircle(
                icon = Icons.Rounded.VerifiedUser,
                size = 48.dp,
                container = derma.emphasis,
                tint = colors.onPrimary,
                borderColor = Color.Transparent
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_trusted_title),
                    style = dermaType(16, 22, FontWeight.Medium),
                    color = derma.heading
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_trusted_desc),
                    style = dermaType(12, 19),
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}
```


- **Explanation:** A gradient banner with a shield icon: "Trusted cloud processor — An instant-encryption protocol that
  follows advanced security standards …".
- **Note:** As with the privacy card, the app itself encrypts nothing; protection comes from HTTPS, which release
  builds require and debug builds (with the default `http://` address) do not use.

---

## Summary of findings in Part 10

| Area | What the screen says or offers | What the code does |
|---|---|---|
| Home hero button, "View details", routine cards | Scan, open details, open a routine | Empty callbacks in `MainActivity` |
| Last scan card | Combination skin, acne 78 %, pigmentation 52 %, dryness 34 %, "Yesterday, 10:30 AM" | Fixed sample values; no scan history is stored |
| Onboarding Skip | Skip the intro | Completes onboarding without the disclaimer acknowledgement |
| Onboarding "Ready" chip | Shown on the last page | Never shown (`page == 3` with pages 0–2) |
| Onboarding and settings privacy text | Photos never stored; encrypted; E2EE 256-bit; XRAI vectors kept locally | Plain HTTP in debug builds (HTTPS required in release, TLS only, no E2EE); photo kept in the phone's cache; no XRAI |
| Transparency page | Neural attribution heat maps | No attribution computed anywhere |
| Routine | "Personalized", "Match accuracy 96 %", "Based on your latest XRAI analysis" | One fixed routine for everyone |
| Reminder | Daily notification at 08:00 | Switch changes local state only; no notification code |
| Settings privacy policy row | Opens the policy | Does nothing; no policy exists |
| About page | Team and version | Placeholder members; hard-coded "1.0.0 (Build 123)" |
| Language | Arabic/English switch | Commented out; no Arabic translations |
