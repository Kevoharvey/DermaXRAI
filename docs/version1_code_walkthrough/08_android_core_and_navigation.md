# Part 8. Android: entry point, navigation, theme, shared UI and utilities

## Purpose

- **Role:** these files hold the app together:
  - the `Application` class;
  - the main screen with its two tabs, and the bottom bar with the scan button;
  - the colour theme and shared UI pieces;
  - the small preference helpers and the routine data model.
- **Used by:** the features in Parts 9 and 10.

- **Paths:** under `android/DermaXRAI/app/src/`.
- **Kotlin package:** `com.codenytra.amme.dermaxrai` (`main/java/com/codenytra/amme/dermaxrai/…`, shortened below to
  `…/`).

### Kotlin and Jetpack Compose terms used in Parts 8–10

| Term | Meaning |
|---|---|
| `Activity` | One screen-level entry point that Android starts. This app has `MainActivity`, `OnboardingActivity`, `CameraActivity`, `ScanResultActivity`, `SettingsActivity` and `AboutActivity` |
| `@Composable` function | A function that describes part of the UI. Compose calls it again (*recomposes*) when the state it reads changes |
| `Modifier` | A chain of layout and drawing instructions, such as `.padding(16.dp)`, `.fillMaxWidth()`, `.background(color)` or `.clip(shape)`. Explained here once; later parts group them with their composable |
| `dp`, `sp` | Density-independent pixels for sizes, and scalable pixels for text that follow the user's font-size setting |
| `remember`, `rememberSaveable` | Keep a value across recompositions; the saveable version also survives screen rotation |
| `mutableStateOf` | A value Compose watches: changing it redraws whatever reads it |
| `by` | Kotlin property delegation: `var x by mutableStateOf(0)` reads and writes the state's value directly |
| `LaunchedEffect`, `DisposableEffect` | Run code when a composable appears (and clean up when it leaves) |
| `ViewModel` | Holds screen state outside the UI so it survives configuration changes |
| `lateinit var` | A non-null property assigned later; reading it before assignment throws an exception |
| `companion object` | Members shared by the class, like `static` in Java |
| `Intent` | A message that asks Android to start an activity |
| `@StringRes` | Marks an `Int` as an ID from `res/values/strings.xml`, checked by the linter |
| `Scaffold` | Material layout with slots for a top bar, a bottom bar and the content |

---

## File: `…/DermaApp.kt`

**Purpose:** The app's `Application` subclass. Android creates it once, before any activity, so it holds the theme
state shared by every screen. Registered with `android:name=".DermaApp"` in `AndroidManifest.xml` (Part 11).

### 1. Lines 1–4 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai

import android.app.Application
import com.codenytra.amme.dermaxrai.features.settings.ThemeViewModel
```


- **Explanation:** The package line places the class in `com.codenytra.amme.dermaxrai`; the imports bring in
  `Application` and the app's `ThemeViewModel`.

### 2. Lines 6–10 — The shared theme view model

```kotlin
class DermaApp : Application() {

    // App-wide ThemeViewModel instance, accessible by all Activities
    lateinit var themeViewModel: ThemeViewModel
        private set
```


- **How it works:** `lateinit var … private set` means other classes can read `themeViewModel` but only `DermaApp`
  assigns it.

### 3. Lines 12–17 — `onCreate`

```kotlin
    override fun onCreate() {
        super.onCreate()
        // Initialize the singleton ThemeViewModel with the Application context
        themeViewModel = ThemeViewModel(this)
        instance = this
    }
```


- **Explanation:** Runs when the app process starts. Creates the theme view model (which reads the saved theme) and
  stores this object in `instance`.
- **Note:** `ThemeViewModel` is an `AndroidViewModel`, but here it is created directly with its constructor rather
  than through a `ViewModelProvider`. It then works as an ordinary object that lives as long as the process.

### 4. Lines 19–24 — Global access to the application

```kotlin
    companion object {
        // Global singleton accessor to the Application instance
        lateinit var instance: DermaApp
            private set
    }
}
```


- **Explanation:** `DermaApp.instance` lets any code, including composables without a `Context`, reach the
  application. `DermaXRAITheme` uses it to read the theme mode.

---

## File: `…/MainActivity.kt`

**Purpose:** The main screen after onboarding: a top bar with the logo and a settings button, the Home or Skin
(routine) tab, and the bottom bar with the scan button.

### 1. Lines 1–46 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.core.utils.isOnboardingDone
import com.codenytra.amme.dermaxrai.core.utils.markOnboardingDone
import com.codenytra.amme.dermaxrai.features.home.HomeScreen
import com.codenytra.amme.dermaxrai.features.onboarding.OnboardingScreen
import com.codenytra.amme.dermaxrai.features.routine.RoutineScreen
import com.codenytra.amme.dermaxrai.features.scan.CameraActivity
import com.codenytra.amme.dermaxrai.features.settings.SettingsActivity
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.navigation.CradleBottomBar
import com.codenytra.amme.dermaxrai.ui.navigation.AppDestinations
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
```


- **Explanation:** Android (`Intent`, `Bundle`), activity and Compose libraries (layout, Material 3 components,
  icons, state, resources), and the app's own screens, theme, bottom bar and text style.
- **Note:** `isOnboardingDone`, `markOnboardingDone` and `OnboardingScreen` are imported but not used in this file;
  onboarding is handled by `OnboardingActivity` (Part 10).

### 2. Lines 48–58 — `MainActivity`

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DermaXRAITheme {
                DermaXRAIApp()
            }
        }
    }
}
```


- **How it works:**
  - `ComponentActivity` is the base activity for Compose.
  - `enableEdgeToEdge()` draws the app behind the status and navigation bars; the `Scaffold` padding keeps content
    clear of them.
  - `setContent { … }` replaces XML layouts with a composable tree wrapped in the app theme.

### 3. Lines 60–65 — `DermaXRAIApp`: annotations and state

```kotlin
@OptIn(ExperimentalMaterial3Api::class)
@PreviewScreenSizes
@Composable
fun DermaXRAIApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.HOME) }
    val context = LocalContext.current
```


- **How it works:**
  - `@OptIn(ExperimentalMaterial3Api::class)` allows `TopAppBar`, which Material 3 marks as experimental.
  - `@PreviewScreenSizes` shows the composable in Android Studio on several screen sizes.
  - `currentDestination` is the selected tab, kept across rotation.
  - `LocalContext.current` is the activity, needed to start other activities.

### 4. Lines 67–88 — Top bar: logo and tab name

```kotlin
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column(modifier = Modifier.padding(4.dp)) {
                        Image(
                            painter = painterResource(R.drawable.banner),
                            contentDescription = "DermaXRAI",
                            modifier = Modifier.height(40.dp)
                        )
                        Text(
                            text =
                                when (currentDestination) {
                                    AppDestinations.HOME -> stringResource(R.string.home)
                                    AppDestinations.SKIN -> stringResource(R.string.skin)
                                },
                            style = dermaType(12, 12, FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
```


- **Explanation:** Shows the `banner` image 40 dp high and, under it, "Home" or "Skin" from `strings.xml`.
- **How it works:**
  - `when (currentDestination)` is Kotlin's switch expression. Because `AppDestinations` is an enum, the compiler
    checks that every case is handled.
  - `dermaType(12, 12, FontWeight.Medium)` is the app's text style helper (below).

### 5. Lines 89–105 — Top bar: settings button

```kotlin
                actions = {
                    IconButton(onClick = {
                        context.startActivity(
                            Intent(
                                context,
                                SettingsActivity::class.java
                            )
                        )
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
```


- **Explanation:** An icon button that starts `SettingsActivity` with an explicit `Intent`.

### 6. Lines 106–119 — Bottom bar

```kotlin
        bottomBar = {
            CradleBottomBar(
                currentDestination = currentDestination,
                onDestinationClick = { currentDestination = it },
                onFabClick = {
                    context.startActivity(
                        Intent(
                            context,
                            CameraActivity::class.java
                        )
                    )
                }
            )
        }
```


- **Explanation:** Tapping a tab changes `currentDestination`; the central round button starts `CameraActivity`, the
  beginning of the scan flow (Part 9).

### 7. Lines 120–128 — Content area and padding

```kotlin
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {

            val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())
```


- **How it works:**
  - `Scaffold` passes `innerPadding`, the space taken by the bars.
  - The top part is applied as padding.
  - The bottom part is passed to the screens as `contentPadding`, so their scrolling lists can run under the bar and
    still end above it.

### 8. Lines 130–151 — Showing the selected tab

```kotlin
            when (currentDestination) {
                AppDestinations.HOME -> HomeScreen(
                    onScanClick = { },
                    onDetailsClick = { },
                    onRoutineClick = { },
                    modifier = Modifier.weight(1f),
                    contentPadding = bottomPadding
                )

                AppDestinations.SKIN -> RoutineScreen(
                    modifier = Modifier.weight(1f),
                    contentPadding = bottomPadding,
                    onLogRoutineClick = {},
                    onStepActionClick = {},
                    onTimeClick = {}
                )
            }

        }

    }
}
```


- **Explanation:** `HomeScreen` or `RoutineScreen`, each filling the remaining height (`weight(1f)`).
- **Note:** the callbacks `onScanClick`, `onDetailsClick`, `onRoutineClick`, `onLogRoutineClick`,
  `onStepActionClick` and `onTimeClick` are all empty `{ }`, so those buttons do nothing yet. Only the bottom bar's
  scan button starts a scan.

---

## File: `…/core/data/model/RoutineStep.kt`

**Purpose:** Data types for one step of the skincare routine shown on the Skin tab (Part 10).

### 1. Lines 1–4 — Package and imports

```kotlin
package com.codenytra.amme.dermaxrai.core.data.model

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
```


- **Explanation:** `StringRes` for text IDs and `ImageVector` for Material icons.

### 2. Lines 6–14 — `StepMeta`

```kotlin
sealed interface StepMeta {
    data class Label(
        val icon: ImageVector,
        @StringRes val text: Int,
        val positive: Boolean = false
    ) : StepMeta

    data class Tag(@StringRes val text: Int) : StepMeta
}
```


- **How it works:**
  - A `sealed interface` has a fixed set of implementations known at compile time, so a `when` over it can be
    exhaustive.
  - A step shows either a `Label` (icon, text, optionally styled as positive) or a `Tag` (text in a bordered box, such
    as "SPF 50").
- **Why:** Stores string IDs, not strings, so the text follows the device language.

### 3. Lines 16–27 — `RoutineStep`

```kotlin
data class RoutineStep(
    val number: Int,
    @StringRes val category: Int,
    @StringRes val title: Int,
    @StringRes val description: Int,
    val icon: ImageVector,
    val meta: StepMeta,
    val footerIcon: ImageVector,
    @StringRes val footerText: Int,
    val footerPositive: Boolean = false,
    @StringRes val action: Int
)
```


- **Explanation:** One routine card: its number, category, title, description, icon, meta line, footer and action
  button text. A `data class` gets `equals`, `hashCode`, `toString` and `copy` generated automatically.

---

## File: `…/core/utils/OnboardingUtiles.kt`

**Purpose:** Remembers whether the user has finished onboarding.

### 1. Lines 1–7 — Imports and keys

```kotlin
package com.codenytra.amme.dermaxrai.core.utils

import android.content.Context
import androidx.core.content.edit

private const val PREFS_ONBOARDING = "onboarding"
private const val KEY_DONE = "onboarding_done"
```


- **Explanation:** The preferences file name and the key. `private const val` makes them compile-time constants
  visible only in this file.

### 2. Lines 9–13 — `isOnboardingDone`

```kotlin
fun isOnboardingDone(context: Context): Boolean {
    return context
        .getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE)
        .getBoolean(KEY_DONE, false)
}
```


- **How it works:** `SharedPreferences` is Android's small key–value store in an XML file inside the app's private
  folder (`MODE_PRIVATE`). Returns `false` until the flag is set.

### 3. Lines 15–21 — `markOnboardingDone`

```kotlin
fun markOnboardingDone(context: Context) {
    context
        .getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE)
        .edit {
            putBoolean(KEY_DONE, true)
        }
}
```


- **How it works:** The `edit { }` extension from `androidx.core` opens an editor, runs the block and calls
  `apply()`, which saves in the background.
- **Interaction:** Called by `OnboardingActivity` when the user accepts the disclaimer (Part 10).

---

## File: `…/core/utils/PermissionsUtiles.kt`

### 1. Lines 1–14 — `isCameraPermissionGranted`

```kotlin
package com.codenytra.amme.dermaxrai.core.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

fun isCameraPermissionGranted(context: Context): Boolean {
    val permissionStatus = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CAMERA
    )
    return permissionStatus == PackageManager.PERMISSION_GRANTED
}
```


- **Explanation:** Returns whether the user has granted the camera permission.
- **Interaction:** Used by `SettingsActivity` to show the permission's state (Part 10). `CameraActivity` asks for
  the permission itself (Part 9).

---

## File: `…/core/utils/ThemePreferences.kt`

**Purpose:** Saves the chosen theme: follow the system, always light, or always dark.

### 1. Lines 1–10 — Theme modes and keys

```kotlin
package com.codenytra.amme.dermaxrai.core.utils

import android.content.Context
import androidx.core.content.edit

enum class ThemeMode { SYSTEM, LIGHT, DARK }

object ThemePreferences {
    private const val PREFS_NAME = "theme_prefs"
    private const val KEY_THEME_MODE  = "theme_mode"
```


- **Explanation:** `enum class ThemeMode` lists the three choices. `object ThemePreferences` is a singleton: one
  instance, created on first use.

### 2. Lines 12–21 — `getThemeMode`

```kotlin
    fun getThemeMode(context: Context): ThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)

        return try {
            enumValueOf(saved ?: ThemeMode.SYSTEM.name)
        } catch (_: IllegalArgumentException) {
            ThemeMode.SYSTEM
        }
    }
```


- **How it works:** Reads the saved name (default `"SYSTEM"`) and converts it with `enumValueOf`. An unknown name,
  for example from an older app version, throws `IllegalArgumentException`, which is caught and treated as `SYSTEM`.

### 3. Lines 23–27 — `setThemeMode`

```kotlin
    fun setThemeMode(context: Context, themeMode: ThemeMode) {
        val prefs = context.getSharedPreferences(ThemePreferences.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit { putString(ThemePreferences.KEY_THEME_MODE, themeMode.name) }
    }
}
```


- **Explanation:** Saves the enum's name.

---

## File: `…/features/settings/ThemeViewModel.kt`

**Purpose:** Holds the theme mode as Compose state, so changing it redraws every screen at once.

### 1. Lines 1–9 — Imports

```kotlin
package com.codenytra.amme.dermaxrai.features.settings

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.codenytra.amme.dermaxrai.core.utils.ThemeMode
import com.codenytra.amme.dermaxrai.core.utils.ThemePreferences
```


### 2. Lines 11–15 — Observable theme state

```kotlin
class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    // ─── Theme State (Observable by Compose) ──────────────
    var themeMode by mutableStateOf(ThemePreferences.getThemeMode(application))
        private set
```


- **How it works:** Starts from the saved mode. Because `themeMode` is a `mutableStateOf`, any composable that reads
  it (here, `DermaXRAITheme`) recomposes when it changes.

### 3. Lines 17–21 — `updateThemeMode`

```kotlin
    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        ThemePreferences.setThemeMode(getApplication(), mode)
    }
}
```


- **Explanation:** Updates the state (the UI changes immediately) and saves the choice.
- **Interaction:** Called from the appearance card in Settings (Part 10).

---

## File: `…/ui/navigation/AppDestinations.kt`

### 1. Lines 1–10 — Imports

```kotlin
package com.codenytra.amme.dermaxrai.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.ui.graphics.vector.ImageVector
```


### 2. Lines 12–19 — The two tabs

```kotlin
enum class AppDestinations(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
) {
    HOME("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    SKIN("Skin", Icons.Outlined.Spa, Icons.Rounded.Spa),
}
```


- **Explanation:** Each tab has a label, an outlined icon and a filled icon for when it is selected: Home and Skin
  (a spa leaf). The bottom bar builds itself from this list (`AppDestinations.entries`).
- **Note:** The labels "Home" and "Skin" are written in code, while the top bar uses `strings.xml`, so only the
  top bar would be translated.

---

## File: `…/ui/navigation/CradleBottomBar.kt`

**Purpose:** A bottom navigation bar with a round scan button sitting in a semicircular notch (a *cradle*) in the
middle.

### 1. Lines 1–36 — Imports

```kotlin
package com.codenytra.amme.dermaxrai.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
```


- **Explanation:** Layout, Material components, and the geometry classes (`Path`, `Rect`, `Outline`,
  `PathOperation`) used to draw the notch.

### 2. Lines 38–54 — Parameters, sizes and tab halves

```kotlin
@Composable
fun CradleBottomBar(
    currentDestination: AppDestinations,
    onDestinationClick: (AppDestinations) -> Unit,
    onFabClick: () -> Unit,
    modifier: Modifier = Modifier,
    cradleMargin: Dp = 8.dp
) {
    val fabSize = 56.dp
    val barHeight = 80.dp

    val cradleShape = remember(cradleMargin) {
        FabCradleShape(cradleRadius = fabSize / 2 + cradleMargin)
    }

    val destinations = AppDestinations.entries
    val half = destinations.size / 2
```


- **How it works:**
  - The notch radius is half the 56 dp button plus an 8 dp margin.
  - `remember(cradleMargin)` creates the shape once, and again only if the margin changes.
  - The tabs are split into two halves around the button; with two tabs, one goes on each side.

### 3. Lines 56–66 — The bar surface

```kotlin
    Box(modifier = modifier.fillMaxWidth()) {

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(top = fabSize / 2) // نص الـ FAB اللي طالع فوق البار
                .fillMaxWidth(),
            shape = cradleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp
        ) {
```


- **How it works:** A `Box` stacks children. The bar is aligned to the bottom and pushed down by half the button's
  height (the Arabic comment: "half the FAB that sticks out above the bar"), and clipped to the cradle shape.

### 4. Lines 67–84 — Tabs and the gap for the button

```kotlin
            Row(
                modifier = Modifier
                    .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                    .height(barHeight),
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.take(half).forEach { destination ->
                    BarItem(destination, destination == currentDestination, onDestinationClick)
                }

                // مكان الـ FAB في النص
                Spacer(Modifier.width(fabSize + cradleMargin * 2))

                destinations.drop(half).forEach { destination ->
                    BarItem(destination, destination == currentDestination, onDestinationClick)
                }
            }
        }
```


- **How it works:** `windowInsetsPadding` keeps the row above the system navigation bar. A spacer as wide as the
  button plus margins leaves its place empty (comment: "the FAB's place in the middle").

### 5. Lines 86–100 — The scan button

```kotlin
        FloatingActionButton(
            onClick = onFabClick,
            shape = CircleShape,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.TopCenter)
                .padding(bottom = barHeight - 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FaceRetouchingNatural,
                contentDescription = "Scan"
            )
        }
    }
}
```


- **Explanation:** A circular floating action button (FAB) at the top centre, in the primary colour, with a face icon
  and the accessibility description "Scan".

### 6. Lines 102–119 — `BarItem`

```kotlin
@Composable
private fun RowScope.BarItem(
    destination: AppDestinations,
    selected: Boolean,
    onClick: (AppDestinations) -> Unit
) {
    NavigationBarItem(
        selected = selected,
        onClick = { onClick(destination) },
        icon = {
            Icon(
                imageVector = if (selected) destination.selectedIcon else destination.icon,
                contentDescription = destination.label
            )
        },
        label = { Text(destination.label) }
    )
}
```


- **How it works:** An extension on `RowScope`, so `NavigationBarItem` (which needs a row) can be used. The selected
  tab shows its filled icon.

### 7. Lines 121–138 — `FabCradleShape`

```kotlin
private class FabCradleShape(
    private val cradleRadius: Dp
) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val radius = with(density) { cradleRadius.toPx() }
        val centerX = size.width / 2f

        val bar = Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
        val cutout = Path().apply { addOval(Rect(Offset(centerX, 0f), radius)) }

        return Outline.Generic(Path.combine(PathOperation.Difference, bar, cutout))
    }
}
```


- **How it works:**
  - A custom `Shape` builds an outline from paths: a rectangle the size of the bar minus (`PathOperation.Difference`)
    a circle centred on the bar's top edge.
  - The result is the bar with a round bite out of the middle.

---

## File: `…/ui/theme/Color.kt`

### 1. Lines 1–8 — Three brand colours

```kotlin
package com.codenytra.amme.dermaxrai.ui.theme

import androidx.compose.ui.graphics.Color


val CocoaBrown = Color(0xFF7A5138)
val IconDark = Color(0xFF160B08)
val IconLight = Color(0xFFF4DED0)
```


- **Explanation:** `0xFF7A5138` is ARGB: alpha `FF` (opaque), then red, green, blue.
- **Note:** A search of the Kotlin sources finds no use of these three values; the theme defines its own colours.

---

## File: `…/ui/theme/Type.kt`

### 1. Lines 1–34 — Typography

```kotlin
package com.codenytra.amme.dermaxrai.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Set of Material typography styles to start with
val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
    /* Other default text styles to override
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
    */
)
```


- **Explanation:** Android Studio's template: it sets only `bodyLarge`; the commented-out block shows how to override
  other styles. The app instead builds text styles with `dermaType` from `bodyMedium`.

---

## File: `…/ui/theme/Theme.kt`

**Purpose:** The app's colours for light and dark mode, and the `DermaXRAITheme` composable that applies them. The
comments are in Arabic; translations are given below.

### 1. Lines 1–18 — Imports

```kotlin
package com.codenytra.amme.dermaxrai.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.codenytra.amme.dermaxrai.DermaApp
import com.codenytra.amme.dermaxrai.core.utils.ThemeMode
```


### 2. Lines 20–23 — Section comment

```kotlin
/* ════════════════════════════════════════════════════════════════
 *  1) ألوان Material (الـ TopAppBar والـ BottomBar وباقي التطبيق)
 *     كلها hex مأخوذة من تصميم فيجما
 * ════════════════════════════════════════════════════════════════ */
```


- **Translation:** "1) Material colours (the TopAppBar, the BottomBar and the rest of the app). All hex values are
  taken from the Figma design."

### 3. Lines 25–68 — Light Material colour scheme

```kotlin
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF7A3E2B),                // FAB + تاب الرئيسية
    onPrimary = Color(0xFFFFF8F6),
    primaryContainer = Color(0xFFFFDBCE),
    onPrimaryContainer = Color(0xFF5E2817),
    inversePrimary = Color(0xFFFFDBCE),

    secondary = Color(0xFF914A2D),
    onSecondary = Color(0xFFFFF8F6),
    secondaryContainer = Color(0xFFFFE2D7),
    onSecondaryContainer = Color(0xFF924B2E),

    tertiary = Color(0xFFFDA27F),
    onTertiary = Color(0xFF5E2817),
    tertiaryContainer = Color(0xFFFFE9E1),
    onTertiaryContainer = Color(0xFF5E2817),

    background = Color(0xFFFFF8F6),
    onBackground = Color(0xFF29170F),
    surface = Color(0xFFFFF8F6),                // TopAppBar
    onSurface = Color(0xFF29170F),
    surfaceVariant = Color(0xFFFFE9E1),
    onSurfaceVariant = Color(0xFF53433F),       // نص/أيقونات التنقل غير المختارة
    surfaceTint = Color(0xFF7A3E2B),
    inverseSurface = Color(0xFF29170F),
    inverseOnSurface = Color(0xFFFFF1EC),

    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),

    outline = Color(0xFFA99690),
    outlineVariant = Color(0xFFFFDBCE),
    scrim = Color.Black,

    surfaceBright = Color(0xFFFFF8F6),
    surfaceDim = Color(0xFFF3D5CB),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF1EC),
    surfaceContainer = Color(0xFFFFF8F6),       // BottomBar
    surfaceContainerHigh = Color(0xFFFFE2D7),
    surfaceContainerHighest = Color(0xFFFFDBCE)
)
```


- **Explanation:** Material 3 roles:
  - `primary`: the scan button and selected tab (a cocoa brown);
  - `on…` colours: text on top of each colour;
  - containers, `surface` (top bar), `surfaceContainer` (bottom bar), error colours and outlines.
  - Comments: "FAB + home tab", "TopAppBar", "unselected navigation text/icons", "BottomBar".

### 4. Lines 70–113 — Dark Material colour scheme

```kotlin
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFA85A3C),                // FAB + تاب الرئيسية
    onPrimary = Color(0xFFFFF4E3),
    primaryContainer = Color(0xFF4A261C),
    onPrimaryContainer = Color(0xFFFFF4E3),
    inversePrimary = Color(0xFF7A3E2B),

    secondary = Color(0xFFC9805E),
    onSecondary = Color(0xFF1E0E09),
    secondaryContainer = Color(0xFF4A261C),
    onSecondaryContainer = Color(0xFFE58A68),

    tertiary = Color(0xFFE58A68),
    onTertiary = Color(0xFF1E0E09),
    tertiaryContainer = Color(0xFF3A1F16),
    onTertiaryContainer = Color(0xFFFFF4E3),

    background = Color(0xFF1E0E09),
    onBackground = Color(0xFFFFF4E3),
    surface = Color(0xFF29140D),                // TopAppBar
    onSurface = Color(0xFFFFF4E3),
    surfaceVariant = Color(0xFF3A1F16),
    onSurfaceVariant = Color(0xFFCDB5A8),       // نص/أيقونات التنقل غير المختارة
    surfaceTint = Color(0xFFA85A3C),
    inverseSurface = Color(0xFFFFF4E3),
    inverseOnSurface = Color(0xFF29140D),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Color(0xFFAC9185),
    outlineVariant = Color(0xFF4D2D22),
    scrim = Color.Black,

    surfaceBright = Color(0xFF4A261C),
    surfaceDim = Color(0xFF1E0E09),
    surfaceContainerLowest = Color(0xFF180B07),
    surfaceContainerLow = Color(0xFF2A140D),
    surfaceContainer = Color(0xFF29140D),       // BottomBar
    surfaceContainerHigh = Color(0xFF3A1F16),
    surfaceContainerHighest = Color(0xFF4A261C)
)
```


- **Explanation:** The same roles in dark browns with light cream text.

### 5. Lines 115–118 — Section comment

```kotlin
/* ════════════════════════════════════════════════════════════════
 *  2) ألوان التصميم المخصوصة (كل مكوّن بلونه بالظبط زي فيجما)
 *     الاستخدام:  MaterialTheme.derma.card
 * ════════════════════════════════════════════════════════════════ */
```


- **Translation:** "2) The design's own colours (each component with exactly its Figma colour). Usage:
  `MaterialTheme.derma.card`."

### 6. Lines 120–199 — `DermaColors`: the custom colour roles

```kotlin
@Immutable
class DermaColors(
    // نصوص
    val heading: Color,          // العناوين الكبيرة + قيمة نوع البشرة + نص "عرض التفاصيل"
    val bodyText: Color,         // النصوص الفرعية داخل الكروت
    val percentText: Color,
    val accentText: Color,       // نص الـ chips الصغيرة + نقطة الحالة
    // أيقونات
    val iconTint: Color,
    val iconMuted: Color,
    val chevron: Color,
    // أسطح
    val card: Color,
    val zoneBox: Color,
    val tipCard: Color,
    val disclaimer: Color,
    val chipStrong: Color,
    val chipSoft: Color,
    val circleStrong: Color,
    val circleSoft: Color,
    val track: Color,
    val border: Color,           // شفاف في الـ light
    val shadow: Color,           // شفاف في الـ dark
    // hero
    val heroGradient: List<Color>,
    // زرار الفحص
    val buttonStart: Color,
    val buttonEnd: Color,
    val buttonText: Color,
    // مؤشرات البشرة
    val acneStart: Color,
    val acneEnd: Color,
    val pigmentStart: Color,
    val pigmentEnd: Color,
    val drynessFill: Color,
    val acneDot: Color,
    val pigmentDot: Color,
    val drynessDot: Color,
    // صفحة الروتين
    val peach: Color,            // نص/أيقونات الإجراءات والـ chips (#FFB59A في الـ dark)
    val green: Color,            // توافق عالي + استجابة ممتازة + المكونات
    val greenSurface: Color,
    val greenBorder: Color,
    val tagBorder: Color,        // إطار علامة SPF
    val buttonGlow: Color,       // توهج زرار التسجيل
    // صفحة الإعدادات
    val emphasis: Color,         // دايرة الدرع (5E2817 في الـ light، A85A3C في الـ dark)
    val trustGradient: List<Color>,
    val activeBadge: Color,
    val privacyBadge: Color,
    val tile: Color,             // مربع القفل
    val rowCircle: Color,        // دوائر أيقونات الأذونات
    val headerCircle: Color,     // دايرة أيقونة العنوان
    val privacyCard: Color,
    val deepInset: Color,         // صف التشفير E2EE

    // الـ Onboarding
    val heroBase: Color,
    val heroGlow: Color,
    val heroTile: Color,
    val heroTileCircle: Color,
    val stepChip: Color,
    val noticeCard: Color,
    val noticeBorder: Color,
    val noticeCircle: Color,
    val noticeTitle: Color,
    val noticeBody: Color,
    val consentCard: Color,
    val pagerInactive: Color,
    val ctaStart: Color,
    val ctaEnd: Color,
    val outlinePill: Color,
    val brandText: Color,
    // Camera + Result
    val cameraBar: Color,
    val alertCard: Color,
    val alertTitle: Color,
    val alertBody: Color,
    val mapBase: Color
)
```


- **Explanation:**
  - About 70 named colours that Material's roles do not cover.
  - Grouped by comments: texts, icons, surfaces, hero, scan button, skin indicators, routine page, settings page,
    onboarding, camera and result.
  - `@Immutable` tells Compose the object never changes, so it can skip work.
- **Translations of the comments:**
  - large headings, the skin-type value and the "view details" text;
  - secondary text inside cards; small chip text and the status dot;
  - transparent in light (border); transparent in dark (shadow);
  - text and icons of actions and chips (`#FFB59A` in dark);
  - high compatibility, excellent response and ingredients (green);
  - border of the SPF tag; glow of the log button;
  - the shield circle (`5E2817` in light, `A85A3C` in dark); the lock tile;
  - circles of the permission icons; circle of the header icon;
  - the E2EE (end-to-end encryption) row.

### 7. Lines 201–268 — Light values

```kotlin
private val LightDerma = DermaColors(
    heading = Color(0xFF5E2817),
    bodyText = Color(0xFF53433F),
    percentText = Color(0xFF5E2817),
    accentText = Color(0xFF924B2E),
    iconTint = Color(0xFF5E2817),
    iconMuted = Color(0xFF53433F),
    chevron = Color(0xFF5E2817),
    card = Color(0xFFFFFFFF),
    zoneBox = Color(0xFFFFF1EC),
    tipCard = Color(0xFFFFF1EC),
    disclaimer = Color(0xFFFFEBE3),
    chipStrong = Color(0xFFFFE2D7),
    chipSoft = Color(0xFFFFE9E1),
    circleStrong = Color(0xFFFFDBCE),
    circleSoft = Color(0xFFFFE9E1),
    track = Color(0xFFFFE9E1),
    border = Color.Transparent,
    shadow = Color(0x2E5E2817),
    heroGradient = listOf(Color(0xFFFFE1D6), Color(0xFFFFECE5), Color(0xFFF3D5CB)),
    buttonStart = Color(0xFF602918),
    buttonEnd = Color(0xFF914A2D),
    buttonText = Color(0xFFFFF8F6),
    acneStart = Color(0xFF8F492D),
    acneEnd = Color(0xFF5F2918),
    pigmentStart = Color(0xFFF89E7B),
    pigmentEnd = Color(0xFF964E31),
    drynessFill = Color(0xFFFDA989),
    acneDot = Color(0xFF7A3E2B),
    pigmentDot = Color(0xFF7A3E2B),
    drynessDot = Color(0xFFFDA27F),
    peach = Color(0xFF924B2E),
    green = Color(0xFF4F7A3A),
    greenSurface = Color(0xFFE9F0DF),
    greenBorder = Color(0x404F7A3A),
    tagBorder = Color(0xFF924B2E),
    buttonGlow = Color(0x4D7A3E2B),
    emphasis = Color(0xFF5E2817),
    trustGradient = listOf(Color(0xFFFFE0D5), Color(0xFFFFF1EB)),
    activeBadge = Color(0xFFFFE9E1),
    privacyBadge = Color(0xFFFFE9E1),
    tile = Color(0xFFFFDBCE),
    rowCircle = Color(0xFFFFE9E1),
    headerCircle = Color(0xFFFFE9E1),
    privacyCard = Color(0xFFFFFFFF),
    deepInset = Color(0xFFFFF1EC),
    heroBase = Color(0xFFFFF1EC),
    heroGlow = Color(0xFFFFD8CA),
    heroTile = Color(0xFFFFE2D7),
    heroTileCircle = Color(0xFFFFDBCE),
    stepChip = Color(0xFFFFE2D7),
    noticeCard = Color(0xFFFFF0EE),
    noticeBorder = Color(0xFFEAA6A4),
    noticeCircle = Color(0xFFFFDAD6),
    noticeTitle = Color(0xFFBA1A1A),
    noticeBody = Color(0xFF53433F),
    consentCard = Color(0xFFFFE2D7),
    pagerInactive = Color(0xFFD8C2BA),
    ctaStart = Color(0xFF602918),
    ctaEnd = Color(0xFF914A2D),
    outlinePill = Color(0xFFFFE2D7),
    brandText = Color(0xFF5E2817),
    cameraBar = Color(0xCC8C7C76),
    alertCard = Color(0xFFFFDAD6),
    alertTitle = Color(0xFF9C1414),
    alertBody = Color(0xFFBA1A1A),
    mapBase = Color(0xFFFFF0EA)
)
```


- **Explanation:** In light mode borders are transparent and cards cast a soft brown shadow.

### 8. Lines 270–337 — Dark values

```kotlin
private val DarkDerma = DermaColors(
    heading = Color(0xFFFFF4E3),
    bodyText = Color(0xFFE4D8C8),
    percentText = Color(0xFFE58A68),
    accentText = Color(0xFFE58A68),
    iconTint = Color(0xFFE58A68),
    iconMuted = Color(0xFFCDB5A8),
    chevron = Color(0xFFCDB5A8),
    card = Color(0xFF3A1F16),
    zoneBox = Color(0xFF2A140D),
    tipCard = Color(0xFF3A1F16),
    disclaimer = Color(0xFF321A12),
    chipStrong = Color(0xFF4A261C),
    chipSoft = Color(0xFF4A261C),
    circleStrong = Color(0xFF4A261C),
    circleSoft = Color(0xFF4A261C),
    track = Color(0xFF2A140D),
    border = Color(0xFF4D2D22),
    shadow = Color.Transparent,
    heroGradient = listOf(Color(0xFF502B1D), Color(0xFF3A1F16), Color(0xFF4F2E21)),
    buttonStart = Color(0xFFA85A3C),
    buttonEnd = Color(0xFFC9805E),
    buttonText = Color(0xFFFFF4E3),
    acneStart = Color(0xFFAB5D3F),
    acneEnd = Color(0xFFC77E5C),
    pigmentStart = Color(0xFF7C381C),
    pigmentEnd = Color(0xFFA45739),
    drynessFill = Color(0xFF8F4C33),
    acneDot = Color(0xFFE58A68),
    pigmentDot = Color(0xFFC9805E),
    drynessDot = Color(0xFF793519),
    peach = Color(0xFFFFB59A),
    green = Color(0xFF8DB07C),
    greenSurface = Color(0xFF392B1E),
    greenBorder = Color(0xFF48432E),
    tagBorder = Color(0xFF934F35),
    buttonGlow = Color(0x66A85A3C),
    emphasis = Color(0xFFA85A3C),
    trustGradient = listOf(Color(0xFF49271B), Color(0xFF3A1F15)),
    activeBadge = Color(0xFF2A140D),
    privacyBadge = Color(0xFF3A1F16),
    tile = Color(0xFF3A1F16),
    rowCircle = Color(0xFF2A140D),
    headerCircle = Color(0xFF3A1F16),
    privacyCard = Color(0xFF2A140D),
    deepInset = Color(0xFF1E0E09),
    heroBase = Color(0xFF281612),
    heroGlow = Color(0xFF48281C),
    heroTile = Color(0xFF180A06),
    heroTileCircle = Color(0xFF2C1A16),
    stepChip = Color(0xFF2A140D),
    noticeCard = Color(0xFF2C1412),
    noticeBorder = Color(0xFF5C403E),
    noticeCircle = Color(0xFF563430),
    noticeTitle = Color(0xFFFFDAD6),
    noticeBody = Color(0xFFEAC6C2),
    consentCard = Color(0xFF281612),
    pagerInactive = Color(0xFF48342E),
    ctaStart = Color(0xFFA85A3C),
    ctaEnd = Color(0xFFA85A3C),
    outlinePill = Color(0xFF1E0E09),
    brandText = Color(0xFFFFB59A),
    cameraBar = Color(0xFF180A06),
    alertCard = Color(0xFF3C1C14),
    alertTitle = Color(0xFFE58A68),
    alertBody = Color(0xFFC9805E),
    mapBase = Color(0xFF2A140C)
)
```


- **Explanation:** In dark mode the opposite: visible borders, transparent shadows.

### 9. Lines 339–344 — `MaterialTheme.derma`

```kotlin
private val LocalDermaColors = staticCompositionLocalOf { LightDerma }

val MaterialTheme.derma: DermaColors
    @Composable
    @ReadOnlyComposable
    get() = LocalDermaColors.current
```


- **How it works:**
  - A `CompositionLocal` passes a value down the UI tree without passing it as a parameter.
  - `staticCompositionLocalOf` suits values that rarely change.
  - The extension property lets any composable write `MaterialTheme.derma.card`.

### 10. Lines 346–360 — `DermaXRAITheme`: choosing light or dark

```kotlin
@Composable
fun DermaXRAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val vm = DermaApp.instance.themeViewModel

    val systemDark  = isSystemInDarkTheme()
    val darkTheme = when (vm.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT  -> false
        ThemeMode.DARK   -> true
    }
```


- **How it works:** Reads the mode from the shared `ThemeViewModel`; `SYSTEM` follows the phone's setting. Because
  the mode is Compose state, changing it in Settings recolours every open screen.
- **Note:**
  - The local `val darkTheme` hides the `darkTheme` parameter, which is therefore ignored.
  - So previews that call `DermaXRAITheme(darkTheme = true)` show the saved or system theme instead.
  - The function also needs `DermaApp.instance`, which is not set in Android Studio's preview.

### 11. Lines 362–370 — Choosing the colour scheme

```kotlin
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
```


- **Explanation:** On Android 12 or later, *dynamic colour* would take colours from the wallpaper, but
  `dynamicColor` defaults to `false` and no caller sets it, so the brand colours are always used.

### 12. Lines 372–379 — Providing both colour sets

```kotlin
    CompositionLocalProvider(LocalDermaColors provides if (darkTheme) DarkDerma else LightDerma) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
```


- **Explanation:** Provides the matching `DermaColors` and wraps the content in `MaterialTheme`.

---

## File: `…/ui/DermaComponents.kt`

**Purpose:** Small helpers shared by all screens.

### 1. Lines 1–27 — Imports

```kotlin
package com.codenytra.amme.dermaxrai.ui


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codenytra.amme.dermaxrai.ui.theme.derma
```


### 2. Lines 29–40 — `dermaType`

```kotlin
/** بياخد الخط من Typography، وبيصفّر letterSpacing عشان الحروف العربي ماتتفكش. */
@Composable
fun dermaType(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal
): TextStyle = MaterialTheme.typography.bodyMedium.copy(
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = 0.sp
)
```


- **Explanation:** Returns `bodyMedium` with the given size, line height and weight, and zero letter spacing.
- **Translation of the comment:** "Takes the font from Typography and sets letterSpacing to zero so Arabic letters do
  not come apart." (Arabic letters join; extra spacing breaks the joins.)

### 3. Lines 42–64 — `Panel`

```kotlin
/** سطح بحدود (dark) وظل (light) زي التصميم. */
@Composable
fun Panel(
    shape: Shape,
    color: Color,
    modifier: Modifier = Modifier,
    withShadow: Boolean = false,
    borderColor: Color = MaterialTheme.derma.border,
    shadowColor: Color = MaterialTheme.derma.shadow,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shaped = if (withShadow) {
        modifier.shadow(10.dp, shape, ambientColor = shadowColor, spotColor = shadowColor)
    } else modifier
    val border = BorderStroke(1.dp, borderColor)

    if (onClick != null) {
        Surface(onClick = onClick, modifier = shaped, shape = shape, color = color, border = border, content = content)
    } else {
        Surface(modifier = shaped, shape = shape, color = color, border = border, content = content)
    }
}
```


- **Explanation:** A card surface with a border (visible in dark mode) and, when asked, a shadow (visible in light
  mode). With `onClick` it becomes a clickable surface.
- **Translation of the comment:** "A surface with a border (dark) and a shadow (light), as in the design."

### 4. Lines 66–85 — `IconCircle`

```kotlin
@Composable
fun IconCircle(
    icon: ImageVector,
    size: Dp,
    container: Color,
    tint: Color,
    iconSize: Dp = 22.dp,
    borderColor: Color = MaterialTheme.derma.border
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}
```


- **Explanation:** An icon centred in a coloured circle with a thin border. `contentDescription = null` marks the icon
  as decorative for screen readers.

### 5. Lines 87–95 — `Dot`

```kotlin
@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Spacer(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}
```


- **Explanation:** A small coloured circle used as a bullet or status dot.

---

## File: template tests

- **Generated templates:** `test/…/ExampleUnitTest.kt` and `androidTest/…/ExampleInstrumentedTest.kt` are created by
  Android Studio for every new project.

### 1. Lines 1–17 — `ExampleUnitTest`

```kotlin
package com.codenytra.amme.dermaxrai

import org.junit.Test

import org.junit.Assert.*

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }
}
```


- **Explanation:** Checks that `2 + 2 == 4` on the development machine. It tests no app code.

### 2. Lines 1–24 — `ExampleInstrumentedTest`

```kotlin
package com.codenytra.amme.dermaxrai

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4

import org.junit.Test
import org.junit.runner.RunWith

import org.junit.Assert.*

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // Context of the app under test.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.codenytra.amme.dermaxrai", appContext.packageName)
    }
}
```


- **Explanation:** Runs on a device or emulator and checks the app's package name. These are the only Android tests in
  the repository.
