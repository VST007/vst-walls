package com.vst.walls.ui

import android.content.Intent
import android.os.Build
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vst.walls.BuildConfig
import com.vst.walls.R
import com.vst.walls.data.CatalogItem
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.update.UpdateState
import com.vst.walls.update.WhatsNew
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The tabs that exist so far. Generate and Settings join when they are built. */
private enum class Tab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    EXPLORE("Explore", R.drawable.ic_explore),
}

/**
 * The app. The very first time, it starts with a short welcome.
 *
 * @param widgetTaps each time it grows, the Today tab opens, whatever was on the screen.
 */
@Composable
fun AppRoot(widgetTaps: Int = 0) {
    val context = LocalContext.current
    val welcome = remember { Welcome(context) }
    var started by remember { mutableStateOf(welcome.seen) }
    remember { WhatsNew(context).also { if (!welcome.seen) it.seen = BuildConfig.VERSION_CODE } } // everything is new to a new user
    Crossfade(started, animationSpec = tween(400), label = "welcome") { show ->
        if (show) {
            Tabs(widgetTaps)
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
private fun Tabs(
    widgetTaps: Int,
    applyVm: ApplyViewModel = viewModel(),
    favoritesVm: FavoritesViewModel = viewModel(),
    updateVm: UpdateViewModel = viewModel(),
    hiddenVm: HiddenViewModel = viewModel(),
    pairVm: PairViewModel = viewModel(),
) {
    val applying by applyVm.applying.collectAsStateWithLifecycle()
    val message by applyVm.message.collectAsStateWithLifecycle()
    val looks by favoritesVm.looks.collectAsStateWithLifecycle()
    val favoritesMessage by favoritesVm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val hidden by hiddenVm.pictures.collectAsStateWithLifecycle()
    val hiddenIds = remember(hidden) { hidden.mapTo(HashSet()) { it.id } }
    val pairs by pairVm.pairs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val accessibility = LocalAccessibilityManager.current
    val context = LocalContext.current

    fun share(item: CatalogItem) =
        applyVm.share(item) { runCatching { context.startActivity(Intent.createChooser(it, null)) } }

    /** "Not for me", with a few seconds to undo it. On a picture that is already hidden: brings it back. */
    fun hideOrBringBack(item: CatalogItem) {
        if (item.id in hiddenIds) {
            hiddenVm.bringBack(item.id)
            return
        }
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            if (!hiddenVm.hide(item)) {
                snackbar.showSnackbar("Couldn\u2019t save that")
                return@launch
            }
            // Longer for people who set Android to give them more time to act.
            val time = accessibility?.calculateRecommendedTimeoutMillis(UNDO_TIME, containsText = true, containsControls = true)
            val answer = withTimeoutOrNull(time ?: UNDO_TIME) {
                snackbar.showSnackbar("Won\u2019t come up by itself again", actionLabel = "Undo", duration = SnackbarDuration.Indefinite)
            }
            if (answer == SnackbarResult.ActionPerformed) hiddenVm.bringBack(item.id)
        }
    }

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var opened by remember { mutableStateOf<OpenPictures?>(null) }
    var editing by remember { mutableStateOf<CatalogItem?>(null) }
    var pairing by remember { mutableStateOf<Pair<CatalogItem, CatalogItem>?>(null) }
    // Lives here so the grid is where you left it after opening an image or changing tabs.
    val gridState = rememberLazyStaggeredGridState()

    LaunchedEffect(widgetTaps) {
        if (widgetTaps > 0) {
            pairing = null
            editing = null
            opened = null
            tab = Tab.TODAY
        }
    }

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

    // After an update: what it brought. Then, once for each newer version: that it's there.
    val versions = remember { WhatsNew(context) }
    val news = remember { if (versions.seen < BuildConfig.VERSION_CODE) versions.highlights() else emptyList() }
    var showNews by rememberSaveable { mutableStateOf(news.isNotEmpty()) }
    val update by updateVm.state.collectAsStateWithLifecycle()
    var showUpdate by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(update, showNews, showBar) {
        val release = (update as? UpdateState.Available)?.release
        if (release != null && !showNews && showBar && release.versionCode > versions.offered) {
            versions.offered = release.versionCode
            showUpdate = true
        }
    }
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
            // Over a picture's card, a message covers exactly the row of buttons, not half of it.
            val overCard = editing == null && (opened != null || tab == Tab.TODAY)
            SnackbarHost(
                snackbar,
                (if (showBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars))
                    .padding(horizontal = if (overCard) 12.dp else 0.dp).padding(bottom = if (overCard) 24.dp else 0.dp),
            )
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
                    onSave = { if (Build.VERSION.SDK_INT >= 29) applyVm.save(editItem, it) },
                )
                open != null -> {
                    val explore = viewModel<ExploreViewModel>()
                    val close = {
                        // Back in the grid, the last picture you saw is on the screen.
                        val results = (explore.state.value as? ExploreState.Ready)?.results.orEmpty()
                        gridState.show(results.indexOfFirst { it.id == open.items[open.index].id })
                        opened = null
                    }
                    BackHandler(onBack = close)
                    PicturePager(
                        open,
                        onIndex = { opened = opened?.copy(index = it) },
                        applying = applying,
                        favorites = looks.keys,
                        hidden = hiddenIds,
                        pairs = pairs,
                        onEdit = { editing = it },
                        onBack = close,
                        onFavorite = favoritesVm::toggle,
                        onPair = { item, partner -> pairing = item to partner },
                        onShare = ::share,
                        onHide = ::hideOrBringBack,
                    )
                }
                tab == Tab.TODAY -> TodayScreen(applying, onEdit = { editing = it }, onShare = ::share, onHide = ::hideOrBringBack)
                else -> {
                    BackHandler { tab = Tab.TODAY }
                    ExploreScreen(
                        gridState,
                        hasFavorites = looks.isNotEmpty(),
                        update = update as? UpdateState.Found,
                        onUpdate = { showUpdate = true },
                        onOpen = { opened = it },
                        onOwnPhoto = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    )
                }
            }
        }
    }

    pairing?.let { (item, partner) ->
        PairSheet(item, partner, onDismiss = { pairing = null }) { lock, home ->
            pairing = null
            applyVm.applyPair(lock, home)
        }
    }

    val found = update as? UpdateState.Found
    if (showNews) {
        WhatsNewSheet(news) {
            versions.seen = BuildConfig.VERSION_CODE
            showNews = false
        }
    } else if (showUpdate && found != null) {
        UpdateSheet(found, onUpdate = updateVm::update, onDismiss = { showUpdate = false })
    }
}

/** How long Undo stays, in milliseconds. */
private const val UNDO_TIME = 6000L

/** Scrolls to a tile, unless it was still on the screen when the grid was left. */
private fun LazyStaggeredGridState.show(tile: Int) {
    val place = tile + 1 // the filters come first
    if (tile >= 0 && layoutInfo.visibleItemsInfo.none { it.index == place }) requestScrollToItem(place)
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
