package com.vst.walls.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vst.walls.R
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.ExploreQuery
import com.vst.walls.data.LicenseInfo
import com.vst.walls.data.isOwnPhoto
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.SurfaceHigh
import com.vst.walls.update.UpdateState
import com.vst.walls.work.RotationScheduler

/** "paintings" -> "Paintings". Collection and color ids are lower-case words in the catalog. */
fun collectionLabel(id: String): String = id.replaceFirstChar { it.uppercase() }

private val Swatches = mapOf(
    "blue" to Color(0xFF2F5D8A),
    "green" to Color(0xFF4F7A4A),
    "amber" to Color(0xFFD79A3D),
    "red" to Color(0xFFA8453A),
    "dark" to Color(0xFF15171C),
    "light" to Color(0xFFE6DFCF),
)

@Composable
fun ExploreScreen(
    gridState: LazyStaggeredGridState,
    hasFavorites: Boolean,
    onOpen: (OpenPictures) -> Unit,
    onOwnPhoto: () -> Unit,
    update: UpdateState.Found?,
    onUpdate: () -> Unit,
    vm: ExploreViewModel = viewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (val s = state) {
        ExploreState.Loading -> LoadingView()
        is ExploreState.Empty -> MessageView(s.message, action = "Try again", onAction = vm::load)
        is ExploreState.Ready -> LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(minSize = 150.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 16.dp,
        ) {
            item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
                Column {
                    if (update != null) UpdateLine(update, onUpdate)
                    Filters(s, hasFavorites, onOwnPhoto, onUpdate, onChange = vm::search)
                }
            }
            if (s.results.isEmpty()) {
                val noFavorites = s.query.collection == ExploreQuery.FAVORITES && !hasFavorites
                item(key = "nothing", span = StaggeredGridItemSpan.FullLine) {
                    MessageView(
                        if (noFavorites) "No favorites yet. Open a picture and tap the heart to keep it here."
                        else "Nothing matches. Try fewer filters or another word.",
                        action = if (noFavorites) "Show all pictures" else "Clear filters",
                        onAction = { vm.search(ExploreQuery()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(s.results, key = { it.id }) { item ->
                val license = s.licenses[item.license]
                Tile(item, license, Modifier.appearOnce(item.id, vm.seenTiles)) {
                    onOpen(OpenPictures(s.results, s.results.indexOf(item), s.licenses))
                }
            }
        }
    }
}

/** The quiet reminder, after the pop-up was closed. */
@Composable
private fun UpdateLine(update: UpdateState.Found, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Version ${update.release.versionName} is here", color = Paper, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(
            when (update) {
                is UpdateState.Available, is UpdateState.Failed -> "Update"
                is UpdateState.Downloading -> update.progress?.let { "${(it * 100).toInt()}%" } ?: "Downloading"
                is UpdateState.Installing -> "Installing"
            },
            color = Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun Filters(
    s: ExploreState.Ready, hasFavorites: Boolean, onOwnPhoto: () -> Unit, onUpdate: () -> Unit, onChange: (ExploreQuery) -> Unit,
) {
    val query = s.query
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Explore", color = Paper, fontSize = 28.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            IconButton(onClick = onOwnPhoto) {
                Icon(painterResource(R.drawable.ic_add_photo), contentDescription = "Use your own photo", tint = Paper)
            }
            RotationButton(hasFavorites)
            CreditsButton(onUpdate)
        }
        SearchField(query.text, onChange = { onChange(query.copy(text = it)) })

        if (s.collections.isNotEmpty() || s.moods.isNotEmpty()) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (s.moods.isNotEmpty()) MoodChip(s.moods, query.mood, onChange = { onChange(query.withMood(it)) })
                s.collections.forEach { id ->
                    val on = query.collection == id
                    ChoiceChip(collectionLabel(id), on) { onChange(query.withCollection(if (on) null else id)) }
                }
            }
        }

        // An older catalog has no color data; a filter that finds nothing would only confuse.
        if (s.colors.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Color", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
                s.colors.forEach { id ->
                    val on = query.color == id
                    Swatch(id, on, onClick = { onChange(query.copy(color = if (on) null else id)) })
                }
            }
        }

        Text(
            if (s.results.size == 1) "1 image" else "${s.results.size} images",
            color = Muted, fontSize = 12.sp,
        )
    }
}

/** One chip for all moods: it opens a small menu. A chosen mood takes its place, and a tap clears it, as with every chip. */
@Composable
private fun MoodChip(moods: List<String>, chosen: String?, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ChoiceChip(
            chosen?.let(::collectionLabel) ?: "Mood",
            selected = chosen != null,
            trailingIcon = {
                Icon(
                    if (chosen != null) Icons.Filled.Clear else Icons.Filled.ArrowDropDown,
                    contentDescription = if (chosen != null) "Clear mood" else "Choose a mood",
                    modifier = Modifier.size(if (chosen != null) 16.dp else 20.dp),
                )
            },
        ) { if (chosen != null) onChange(null) else open = true }
        SmallMenu(open, onDismiss = { open = false }) {
            moods.forEach { id ->
                DropdownMenuItem(
                    text = { Text(collectionLabel(id), color = Paper, fontSize = 14.sp) },
                    onClick = {
                        open = false
                        onChange(id)
                    },
                )
            }
        }
    }
}

/** The clock icon, amber while the wallpaper changes by itself, and the sheet it opens. */
@Composable
private fun RotationButton(hasFavorites: Boolean, hiddenVm: HiddenViewModel = viewModel()) {
    val context = LocalContext.current
    val scheduler = remember { RotationScheduler(context) }
    var settings by remember { mutableStateOf(scheduler.settings) }
    var open by remember { mutableStateOf(false) }
    val hidden by hiddenVm.pictures.collectAsStateWithLifecycle()
    var showHidden by remember { mutableStateOf(false) }

    IconButton(onClick = { open = true }) {
        Icon(
            painterResource(R.drawable.ic_schedule),
            contentDescription = "Change wallpaper automatically, " + if (settings.enabled) "on" else "off",
            tint = if (settings.enabled) Amber else Paper,
        )
    }
    if (open) {
        RotationSheet(
            settings, hasFavorites, hidden = hidden.size, onHidden = { showHidden = true }, onDismiss = { open = false },
        ) {
            scheduler.save(it)
            settings = it
            open = false
        }
        // With the last picture brought back, there is nothing left to show.
        if (showHidden && hidden.isNotEmpty()) {
            HiddenSheet(
                hidden,
                onBringBack = {
                    if (hidden.size == 1) showHidden = false
                    hiddenVm.bringBack(it)
                },
                onDismiss = { showHidden = false },
            )
        }
    }
}

/** The quiet way to the credits, the licenses and the app's version. */
@Composable
private fun CreditsButton(onUpdate: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Outlined.Info, contentDescription = "About and credits", tint = Muted)
    }
    if (open) CreditsSheet(onDismiss = { open = false }) {
        open = false
        onUpdate()
    }
}

@Composable
private fun SearchField(text: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    // Local copy: the cursor must never wait for the filtered state to come back.
    var value by remember { mutableStateOf(text) }
    LaunchedEffect(text) { if (text.isEmpty()) value = "" } // "Clear filters" was pressed
    OutlinedTextField(
        value = value,
        onValueChange = { value = it; onChange(it) },
        label = { Text("Search by title, artist or mission") },
        placeholder = { Text("Try “night”, “Hokusai”, “aurora”", color = Muted) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = Muted) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { value = ""; onChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear search", tint = Muted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Paper, unfocusedTextColor = Paper,
            unfocusedLabelColor = Muted, unfocusedBorderColor = Line,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A 24 dp dot inside a 44 dp touch area. */
@Composable
private fun Swatch(id: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .selectable(selected = selected, onClick = onClick)
            .semantics { contentDescription = collectionLabel(id) },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(34.dp).border(2.dp, Paper, CircleShape))
        Box(
            Modifier
                .size(24.dp)
                .background(Swatches.getValue(id), CircleShape)
                .border(1.dp, if (id == "dark") Line else Color.Transparent, CircleShape),
        )
    }
}

@Composable
private fun Tile(item: CatalogItem, license: LicenseInfo?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    // Very long scrolls and panoramas are trimmed so one image can't take over the grid.
    val ratio = if (item.aspect > 0f) item.aspect.coerceIn(0.65f, 1.6f) else 1f
    Column(
        modifier.fillMaxWidth().clip(shape).clickable(onClickLabel = "Open", onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(item.thumb)
                .memoryCacheKey(item.thumb)
                .crossfade(true)
                .build(),
            contentDescription = null, // the title right below says the same
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(ratio).clip(shape).background(SurfaceHigh),
        )
        Text(
            item.title, color = Paper, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
        if (!item.isOwnPhoto) Text(
            // "National Park Service" leaves no room for the license, which the opened photo shows.
            if (ExploreQuery.NATURE in item.collections) item.source else "${item.source} · ${license?.label ?: item.license}",
            color = Muted, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 4.dp),
        )
    }
}
