package com.vst.walls.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vst.walls.R
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.LicenseInfo
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import kotlinx.coroutines.delay

/** The tabs that exist so far. Generate and Settings join when they are built. */
private enum class Tab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    EXPLORE("Explore", R.drawable.ic_explore),
}

private data class OpenArtwork(val item: CatalogItem, val license: LicenseInfo?)

/** The app. The very first time, it starts with a short welcome. */
@Composable
fun AppRoot() {
    val context = LocalContext.current
    val welcome = remember { Welcome(context) }
    var started by remember { mutableStateOf(welcome.seen) }
    Crossfade(started, animationSpec = tween(400), label = "welcome") { show ->
        if (show) {
            Tabs()
        } else {
            val today by viewModel<TodayViewModel>().state.collectAsStateWithLifecycle()
            WelcomeScreen((today as? TodayState.Ready)?.item) {
                welcome.seen = true
                started = true
            }
        }
    }
}

/** Tabs, plus the two full-screen layers on top of them: an opened artwork and the editor. */
@Composable
private fun Tabs(applyVm: ApplyViewModel = viewModel(), favoritesVm: FavoritesViewModel = viewModel()) {
    val applying by applyVm.applying.collectAsStateWithLifecycle()
    val message by applyVm.message.collectAsStateWithLifecycle()
    val looks by favoritesVm.looks.collectAsStateWithLifecycle()
    val favoritesMessage by favoritesVm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var opened by remember { mutableStateOf<OpenArtwork?>(null) }
    var editing by remember { mutableStateOf<CatalogItem?>(null) }
    // Lives here so the grid is where you left it after opening an image or changing tabs.
    val gridState = rememberLazyStaggeredGridState()

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            applyVm.messageShown()
        }
    }

    LaunchedEffect(favoritesMessage) {
        favoritesMessage?.let {
            snackbar.showSnackbar(it)
            favoritesVm.messageShown()
        }
    }

    // Android's own photo picker: the app sees only the photo you choose, so it needs no permission.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) favoritesVm.openPhoto(uri) { editing = it }
    }

    val showBar = opened == null && editing == null
    // Waits a moment, so a wallpaper that is about to be set can still read its photo.
    LaunchedEffect(showBar, applying) {
        if (showBar && !applying) {
            delay(3000)
            favoritesVm.deleteUnusedPhotos()
        }
    }
    Scaffold(
        containerColor = Ink,
        contentColor = Paper,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = {
            SnackbarHost(snackbar, if (showBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars))
        },
        bottomBar = { if (showBar) BottomBar(tab, onSelect = { tab = it }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            val editItem = editing
            val open = opened
            when {
                editItem != null -> EditorScreen(
                    item = editItem,
                    savedLook = looks[editItem.id],
                    onHeart = { favoritesVm.saveLook(editItem, it) },
                    onClose = { editing = null },
                    onApply = { target, edit ->
                        editing = null
                        applyVm.apply(editItem, target, edit)
                    },
                )
                open != null -> {
                    BackHandler { opened = null }
                    ArtworkScreen(
                        item = open.item,
                        license = open.license,
                        eyebrow = open.item.collections.firstOrNull()?.let(::collectionLabel).orEmpty(),
                        applying = applying,
                        onEdit = { editing = open.item },
                        onBack = { opened = null },
                        favorite = open.item.id in looks,
                        onFavorite = { favoritesVm.toggle(open.item) },
                    )
                }
                tab == Tab.TODAY -> TodayScreen(applying, onEdit = { editing = it })
                else -> {
                    BackHandler { tab = Tab.TODAY }
                    ExploreScreen(
                        gridState,
                        hasFavorites = looks.isNotEmpty(),
                        onOpen = { item, license -> opened = OpenArtwork(item, license) },
                        onOwnPhoto = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    Column {
        HorizontalDivider(color = Line.copy(alpha = 0.5f), thickness = 1.dp)
        NavigationBar(containerColor = Ink) {
            Tab.entries.forEach { t ->
                NavigationBarItem(
                    selected = t == current,
                    onClick = { onSelect(t) },
                    icon = { Icon(painterResource(t.icon), contentDescription = null) },
                    label = { Text(t.label) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Amber,
                        selectedTextColor = Amber,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = Muted,
                        unselectedTextColor = Muted,
                    ),
                )
            }
        }
    }
}
