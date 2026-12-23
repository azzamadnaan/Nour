package com.example

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainDestination
import com.example.ui.MuqriViewModel
import com.example.ui.screens.PacksScreen
import com.example.ui.screens.RecitationStudioScreen
import com.example.ui.screens.SurahLibraryScreen
import com.example.ui.screens.ThemesAndStatsScreen
import com.example.ui.theme.AppearanceSettings
import com.example.ui.theme.MosqueBackdrop
import com.example.ui.theme.MuqriTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as MuqriApp
        val factory = MuqriViewModel.Factory(
            repository = app.repository,
            audioPipeline = app.audioPipeline,
            reciterAudioManager = app.reciterAudioManager,
            appearancePrefs = app.appearancePrefs
        )

        setContent {
            val viewModel: MuqriViewModel = viewModel(factory = factory)
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            val hasBackdrop = appearance.backdrop != MosqueBackdrop.NONE

            MuqriTheme(
                darkTheme = appearance.themePreset.isDarkPalette,
                hasBackdropPhoto = hasBackdrop
            ) {
                NoorRootScaffold(
                    viewModel = viewModel,
                    appearance = appearance
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoorRootScaffold(
    viewModel: MuqriViewModel,
    appearance: AppearanceSettings
) {
    var activeTab by rememberSaveable { mutableStateOf(MainDestination.STUDIO) }

    BackHandler(enabled = activeTab != MainDestination.STUDIO) {
        activeTab = MainDestination.STUDIO
    }

    val customBitmap = remember(appearance.customPhotoPath) {
        appearance.customPhotoPath?.let { path ->
            val file = File(path)
            if (file.exists()) runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() else null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Layer 1: Full-bleed serene Mosque Background Photo
        when (appearance.backdrop) {
            MosqueBackdrop.MOSQUE_WHITE -> {
                Image(
                    painter = painterResource(id = R.drawable.img_mosque_white_1798039361428),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MosqueBackdrop.MOSQUE_EMERALD -> {
                Image(
                    painter = painterResource(id = R.drawable.img_mosque_emerald_1798039361219),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MosqueBackdrop.MOSQUE_NIGHT -> {
                Image(
                    painter = painterResource(id = R.drawable.img_mosque_night_1798039362901),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            MosqueBackdrop.CUSTOM_PHOTO -> {
                if (customBitmap != null) {
                    Image(
                        bitmap = customBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.img_mosque_white_1798039361428),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            MosqueBackdrop.NONE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (appearance.themePreset.isDarkPalette) Color(0xFF0B1412)
                            else Color(0xFFFBF8F1)
                        )
                )
            }
        }

        // Layer 2: Configurable translucent frosted White (or Dark) Veil for razor-sharp readability!
        if (appearance.backdrop != MosqueBackdrop.NONE) {
            val veilColor = if (appearance.useWhiteVeil) {
                Color(0xFFFBF9F4).copy(alpha = appearance.veilOpacity)
            } else {
                Color(0xFF081412).copy(alpha = appearance.veilOpacity)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(veilColor)
            )
        }

        // Layer 3: Adaptive Edge-to-Edge Scaffold floating gracefully over the veiled Mosque canvas
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                containerColor = Color.Transparent,
                topBar = {
                    CenterAlignedTopAppBar(
                        title = {
                            Text(
                                text = when (activeTab) {
                                    MainDestination.STUDIO -> "نور • التسميع"
                                    MainDestination.LIBRARY -> "نور • المصحف (114)"
                                    MainDestination.PACKS -> "نور • الشيوخ والنماذج"
                                    MainDestination.THEMES -> "نور • المظهر والأيقونات"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.toggleDarkVeilQuick() },
                                modifier = Modifier.testTag("topbar_theme_toggle")
                            ) {
                                Icon(
                                    imageVector = if (appearance.themePreset.isDarkPalette) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "تبديل الثيم النهاري/الليلي"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = activeTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = dest },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest, selected),
                                            contentDescription = dest.labelArabic
                                        )
                                    },
                                    label = { Text(dest.labelArabic, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = activeTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = dest },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest, selected),
                                            contentDescription = dest.labelArabic
                                        )
                                    },
                                    label = { Text(dest.labelArabic, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Crossfade(
                            targetState = activeTab,
                            modifier = Modifier.widthIn(max = 760.dp),
                            label = "tabCrossfade"
                        ) { tab ->
                            when (tab) {
                                MainDestination.STUDIO -> RecitationStudioScreen(
                                    viewModel = viewModel,
                                    onOpenLibrary = { activeTab = MainDestination.LIBRARY }
                                )
                                MainDestination.LIBRARY -> SurahLibraryScreen(
                                    viewModel = viewModel,
                                    onSurahSelected = { surahNum ->
                                        viewModel.selectSurah(surahNum, 1)
                                        activeTab = MainDestination.STUDIO
                                    }
                                )
                                MainDestination.PACKS -> PacksScreen(
                                    viewModel = viewModel,
                                    onJumpToStudio = { activeTab = MainDestination.STUDIO }
                                )
                                MainDestination.THEMES -> ThemesAndStatsScreen(
                                    viewModel = viewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun destinationIcon(dest: MainDestination, selected: Boolean) = when (dest) {
    MainDestination.STUDIO -> if (selected) Icons.Rounded.Mic else Icons.Outlined.Mic
    MainDestination.LIBRARY -> if (selected) Icons.Rounded.LibraryBooks else Icons.Outlined.LibraryBooks
    MainDestination.PACKS -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
    MainDestination.THEMES -> if (selected) Icons.Rounded.Palette else Icons.Outlined.Palette
}
