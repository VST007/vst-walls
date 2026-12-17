package com.vst.walls.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vst.walls.data.CatalogItem
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.wallpaper.DuotoneColors
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.FocusZone
import com.vst.walls.wallpaper.GallerySaver
import com.vst.walls.wallpaper.PreviewEffects
import com.vst.walls.wallpaper.PreviewOverlayMode
import com.vst.walls.wallpaper.Renderer
import com.vst.walls.wallpaper.RibbedGlass
import com.vst.walls.wallpaper.SceneAnalysis
import com.vst.walls.wallpaper.SceneAssets
import com.vst.walls.wallpaper.ScreenSize
import com.vst.walls.wallpaper.Target
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperFilter
import com.vst.walls.wallpaper.WallpaperSetter
import com.vst.walls.wallpaper.WallpaperTransform
import com.vst.walls.wallpaper.startingLook
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

private enum class EditorTab(val label: String) { FIT("Fit"), ADJUST("Adjust"), STYLE("Style") }

/**
 * Full-screen editor: a live, phone-shaped preview that you pinch, twist and drag, and small tabs
 * that show one group of controls at a time.
 *
 * @param savedLook the look kept with this picture if it is a favorite; the editor then starts with it.
 * @param onHeart saves the given look, or removes the favorite if that look is the saved one.
 */
@Composable
fun EditorScreen(
    item: CatalogItem,
    savedLook: WallpaperEditState?,
    onHeart: (WallpaperEditState) -> Unit,
    onClose: () -> Unit,
    onApply: (Target, WallpaperEditState) -> Unit,
    onSave: (WallpaperEditState) -> Unit,
) {
    val context = LocalContext.current
    // Read again when a foldable opens or closes.
    val (screenW, screenH) = remember(LocalConfiguration.current) { ScreenSize.get(context) }

    // Passed on as a state object and read as late as possible, so a slider only redraws what it changes.
    val edit = remember { mutableStateOf(savedLook?.look ?: startingLook(item, screenW, screenH)) }
    var tab by remember { mutableStateOf(EditorTab.FIT) }
    var choosingTarget by remember { mutableStateOf(false) }
    // Radial focus: whether fingers move the circle or the picture. Only while its switch is on screen.
    val moveFocus = remember { mutableStateOf(true) }
    val movesFocus = remember {
        derivedStateOf { tab == EditorTab.STYLE && moveFocus.value && edit.value.focusEnabled }
    }
    val heartTapped = remember { mutableStateOf(false) }

    var scene by remember { mutableStateOf<SceneAssets?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(item.image, screenW, screenH) {
        runCatching { WallpaperSetter.loadScene(context, item.image, 1600, screenW, screenH) }
            .onSuccess { scene = it }
            .onFailure { failed = true }
    }

    BackHandler(onBack = onClose)

    val picture: @Composable ColumnScope.() -> Unit = {
        Preview(
            edit, scene, failed, screenW, screenH, movesFocus,
            Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
        )
        Hint(
            edit, savedLook, heartTapped, movesFocus,
            Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 20.dp),
        )
    }
    val controls: @Composable ColumnScope.() -> Unit = {
        TabRow(
            selectedTabIndex = tab.ordinal,
            containerColor = Color.Transparent,
            divider = {},
            modifier = Modifier.padding(horizontal = 20.dp),
        ) {
            EditorTab.entries.forEach { t ->
                Tab(
                    selected = t == tab,
                    onClick = { tab = t },
                    selectedContentColor = Amber,
                    unselectedContentColor = Muted,
                    modifier = Modifier.height(44.dp),
                ) { Text(t.label, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
            }
        }
        OneGroupAtATime(tab.ordinal, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
            FitControls(edit)
            AdjustControls(edit)
            StyleControls(edit, scene, screenW, screenH, moveFocus)
        }

        Button(
            onClick = { choosingTarget = true },
            enabled = scene != null,
            modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 12.dp).fillMaxWidth().height(50.dp),
        ) { Text("Set wallpaper", fontWeight = FontWeight.SemiBold) }
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Paper)
            }
            Text(
                "Adjust wallpaper", color = Paper, fontSize = 18.sp,
                fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { edit.value = edit.value.reset() }) { Text("Reset", color = Paper) }
            Heart(edit, savedLook) {
                heartTapped.value = true
                onHeart(it)
            }
        }

        // Turned sideways, or in a wide window: the picture on the left, the controls on the right.
        BoxWithConstraints(Modifier.weight(1f)) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) { picture() }
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) { controls() }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    picture()
                    controls()
                }
            }
        }
    }

    if (choosingTarget) {
        TargetSheet(
            onDismiss = { choosingTarget = false },
            onChoose = { onApply(it, edit.value.look) },
            onSave = { choosingTarget = false; onSave(edit.value.look) },
        )
    }
}

/** Empty: not a favorite. Amber outline: a favorite, but this look isn't saved yet. Full: this look is saved. */
@Composable
private fun Heart(
    edit: MutableState<WallpaperEditState>, savedLook: WallpaperEditState?, onHeart: (WallpaperEditState) -> Unit,
) {
    val isSaved by remember(savedLook) { derivedStateOf { edit.value.look == savedLook } }
    IconButton(onClick = { onHeart(edit.value.look) }) {
        Icon(
            if (isSaved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = when {
                isSaved -> "Remove from favorites"
                savedLook != null -> "Update the look in favorites"
                else -> "Add to favorites with this look"
            },
            tint = if (savedLook != null) Amber else Paper,
        )
    }
}

/**
 * One line of help under the preview. It confirms a tap on the heart only when [savedLook] has really changed,
 * so a failed save shows nothing. Always one line, so the preview never jumps.
 */
@Composable
private fun Hint(
    edit: MutableState<WallpaperEditState>,
    savedLook: WallpaperEditState?,
    heartTapped: MutableState<Boolean>,
    movesFocus: State<Boolean>,
    modifier: Modifier,
) {
    val isSaved by remember(savedLook) { derivedStateOf { edit.value.look == savedLook } }
    val justDone = remember(savedLook) { mutableStateOf(heartResult(heartTapped.value, savedLook != null)) }
    LaunchedEffect(justDone) {
        if (justDone.value != null) {
            heartTapped.value = false
            delay(3_000)
            justDone.value = null
        }
    }
    Text(
        editorHint(isFavorite = savedLook != null, isSaved = isSaved, justDone = justDone.value, movesFocus = movesFocus.value),
        color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Preview(
    state: MutableState<WallpaperEditState>,
    scene: SceneAssets?,
    failed: Boolean,
    screenW: Int,
    screenH: Int,
    movesFocus: State<Boolean>,
    modifier: Modifier,
) {
    var edit by state
    val currentScene by rememberUpdatedState(scene)
    var touching by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            Modifier
                .fillMaxHeight()
                .aspectRatio(screenW.toFloat() / screenH, matchHeightConstraintsFirst = true)
                .clip(shape)
                .border(1.dp, Line, shape)
                .semantics { contentDescription = "Wallpaper preview" }
                .pointerInput(Unit) {
                    // Only watches, for the focus outline and the Lock / Home preview.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        touching = true
                        try {
                            do { val event = awaitPointerEvent() } while (event.changes.any { it.pressed })
                        } finally {
                            touching = false
                            moving = false
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        moving = true
                        val image = currentScene?.image
                        if (image != null && movesFocus.value) {
                            edit = FocusZone.move(
                                edit, image.width, image.height, size.width, size.height, pan.x, pan.y, zoom,
                            )
                            return@detectTransformGestures
                        }
                        edit = edit.copy(
                            offsetX = edit.offsetX + pan.x / size.width,
                            offsetY = edit.offsetY + pan.y / size.height,
                            zoom = (edit.zoom * zoom).coerceIn(WallpaperEditState.MIN_ZOOM, WallpaperEditState.MAX_ZOOM),
                            rotation = edit.rotation + rotation,
                        )
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                failed -> Text("Couldn't load the image", color = Muted, modifier = Modifier.padding(16.dp))
                scene == null -> CircularProgressIndicator(color = Amber)
                else -> {
                    // Same order as Renderer.render(): scene and tone, blur, filter, focus, vignette, dim.
                    // The Blur slider shows live on Android 12+; older phones still get it in the saved wallpaper.
                    val effects = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PreviewEffects() else null }
                    Canvas(
                        Modifier.fillMaxSize().drawWithContent {
                            if (edit.selectedFilter == WallpaperFilter.RIBBED_GLASS) {
                                drawIntoCanvas {
                                    RibbedGlass.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt()) { drawContent() }
                                }
                            } else {
                                drawContent()
                            }
                        }.graphicsLayer {
                            clip = true
                            if (effects != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                renderEffect = effects.create(edit, screenW, size.width, size.height)?.asComposeRenderEffect()
                            }
                        },
                    ) {
                        val (w, h) = size.width.toInt() to size.height.toInt()
                        drawIntoCanvas {
                            val canvas = it.nativeCanvas
                            if (effects != null) {
                                Renderer.drawScene(canvas, scene, w, h, edit)
                            } else {
                                Renderer.drawSimplePreview(canvas, scene, w, h, edit)
                            }
                        }
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val (w, h) = size.width.toInt() to size.height.toInt()
                        drawIntoCanvas {
                            val grain = edit.selectedFilter == WallpaperFilter.FILM_GRAIN
                            if (grain && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Renderer.drawGrain(it.nativeCanvas, w, h)
                            }
                            Renderer.drawFocus(it.nativeCanvas, scene, w, h, edit)
                            Renderer.drawVignette(it.nativeCanvas, w, h, edit)
                            Renderer.drawDim(it.nativeCanvas, w, h, edit)
                        }
                    }
                    FocusOutline(state, scene, touching, movesFocus)
                    LockHomePreview(state, scene, screenW, screenH, moving, Modifier.align(Alignment.TopEnd))
                }
            }
        }
    }
}

/** The line of the focus circle, only while a finger is on the picture and for a second after. */
@Composable
private fun FocusOutline(
    state: MutableState<WallpaperEditState>, scene: SceneAssets, touching: Boolean, movesFocus: State<Boolean>,
) {
    val on = movesFocus.value
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(touching, on) {
        visible = on
        if (on && !touching) {
            delay(1_000)
            visible = false
        }
    }
    val opacity by animateFloatAsState(if (visible && on) 1f else 0f, label = "focus outline")
    Canvas(Modifier.fillMaxSize()) {
        if (opacity == 0f) return@Canvas
        val e = state.value
        val (w, h) = scene.image.width to scene.image.height
        val p = WallpaperTransform.placement(w, h, size.width.toInt(), size.height.toInt(), e)
        val (x, y) = WallpaperTransform.map(p, w, h, e.focusX * w, e.focusY * h)
        val radius = FocusZone.radius(w, h, e) * p.scale
        // A dark line under the light one, so it shows on every picture.
        drawCircle(Ink.copy(alpha = 0.35f * opacity), radius, Offset(x, y), style = Stroke(3.dp.toPx()))
        drawCircle(Paper.copy(alpha = 0.9f * opacity), radius, Offset(x, y), style = Stroke(1.dp.toPx()))
    }
}

/** The Lock / Home preview with its button. Steps aside while the picture is being moved. */
@Composable
private fun LockHomePreview(
    state: MutableState<WallpaperEditState>, scene: SceneAssets, screenW: Int, screenH: Int, moving: Boolean,
    buttonModifier: Modifier,
) {
    val mode by remember { derivedStateOf { state.value.previewOverlayMode } }
    var darkText by remember { mutableStateOf(false) }
    val on = mode != PreviewOverlayMode.OFF
    LaunchedEffect(on, scene) {
        if (!on) return@LaunchedEffect
        snapshotFlow { state.value.look }.collectLatest { look ->
            delay(150)
            darkText = withContext(Dispatchers.Default) { SceneAnalysis.needsDarkText(scene, screenW, screenH, look) }
        }
    }
    PreviewOverlay(if (moving) PreviewOverlayMode.OFF else mode, darkText)
    PreviewOverlayButton(
        mode, onClick = { state.value = state.value.copy(previewOverlayMode = mode.next()) }, buttonModifier,
    )
}

/** Shows one child but is always as tall as the tallest, so the preview never jumps when the tab changes. */
@Composable
private fun OneGroupAtATime(shown: Int, modifier: Modifier, groups: @Composable () -> Unit) {
    Layout(groups, modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        layout(constraints.maxWidth, placeables.maxOf { it.height }) { placeables[shown].place(0, 0) }
    }
}

@Composable
private fun FitControls(state: MutableState<WallpaperEditState>) {
    var edit by state
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // An older favorite can have BLURRED, which is drawn exactly like CROP.
            val gradient = edit.fitMode == FitMode.GRADIENT
            ChoiceChip("Crop", !gradient) { edit = edit.withFit(FitMode.CROP) }
            ChoiceChip("Gradient fade", gradient) { edit = edit.withFit(FitMode.GRADIENT) }
        }
        OutlinedButton(
            onClick = { edit = edit.copy(rotation = WallpaperTransform.nextQuarterTurn(edit.rotation)) },
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(44.dp),
        ) { Text("Rotate 90°", color = Paper) }
    }
}

@Composable
private fun AdjustControls(state: MutableState<WallpaperEditState>) {
    var edit by state
    Column(Modifier.padding(horizontal = 20.dp)) {
        SliderRow("Blur", edit.blur, 0f..1f, amountLabel(edit.blur)) { edit = edit.copy(blur = it) }
        SliderRow("Dim", edit.dim, 0f..WallpaperEditState.MAX_DIM, amountLabel(edit.dim)) { edit = edit.copy(dim = it) }
        SliderRow("Contrast", edit.contrast, 0.5f..1.5f, changeLabel(edit.contrast)) {
            edit = edit.copy(contrast = snapToNeutral(it))
        }
        SliderRow("Saturation", edit.saturation, 0f..2f, changeLabel(edit.saturation)) {
            edit = edit.copy(saturation = snapToNeutral(it))
        }
    }
}

@Composable
private fun StyleControls(
    state: MutableState<WallpaperEditState>, scene: SceneAssets?, screenW: Int, screenH: Int, moveFocus: MutableState<Boolean>,
) {
    var edit by state
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WallpaperFilter.entries.forEach { f ->
                ChoiceChip(f.label, edit.selectedFilter == f) { edit = edit.copy(selectedFilter = f) }
            }
        }
        if (edit.selectedFilter == WallpaperFilter.DUOTONE) {
            DuotoneDots(edit.duotoneColors) { edit = edit.copy(duotoneColors = it) }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoiceChip("Radial focus", edit.focusEnabled, enabled = scene != null) {
                val image = scene?.image ?: return@ChoiceChip
                if (edit.focusEnabled) {
                    edit = FocusZone.turnOff(edit)
                } else {
                    edit = FocusZone.turnOn(edit, image.width, image.height, screenW, screenH)
                    moveFocus.value = true
                }
            }
            ChoiceChip("Vignette", edit.vignette) { edit = edit.copy(vignette = !edit.vignette) }
            ChoiceChip("Progressive blur", edit.progressiveBlur) { edit = edit.copy(progressiveBlur = !edit.progressiveBlur) }
        }
        if (edit.focusEnabled) {
            Row(
                Modifier.padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Move", color = Muted, fontSize = 13.sp)
                ChoiceChip("Focus", moveFocus.value) { moveFocus.value = true }
                ChoiceChip("Picture", !moveFocus.value) { moveFocus.value = false }
            }
        }
    }
}

/**
 * The color pairs of Duotone, half shadow and half highlight. Only as high as the dots look, so the Style tab never gets
 * higher than Adjust; Compose still lets a finger hit them from further away.
 */
@Composable
private fun DuotoneDots(selected: DuotoneColors, onChoose: (DuotoneColors) -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        DuotoneColors.entries.forEach { colors ->
            Canvas(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .selectable(colors == selected, role = Role.RadioButton) { onChoose(colors) }
                    .semantics { contentDescription = "Duotone colors: ${colors.label}" },
            ) {
                val dot = 8.dp.toPx()
                val corner = Offset(center.x - dot, center.y - dot)
                val (dark, light) = listOf(colors.dark, colors.light).map { (r, g, b) -> Color(r, g, b) }
                drawArc(dark, 135f, 180f, useCenter = true, topLeft = corner, size = Size(2 * dot, 2 * dot))
                drawArc(light, 315f, 180f, useCenter = true, topLeft = corner, size = Size(2 * dot, 2 * dot))
                drawCircle(Line, dot, style = Stroke(1.dp.toPx()))
                if (colors == selected) drawCircle(Amber, 11.dp.toPx(), style = Stroke(2.dp.toPx()))
            }
        }
    }
}

private val DuotoneColors.label: String
    get() = when (this) {
        DuotoneColors.MIDNIGHT -> "Midnight"
        DuotoneColors.FOREST -> "Forest"
        DuotoneColors.PLUM -> "Plum"
        DuotoneColors.EMBER -> "Ember"
        DuotoneColors.OCEAN -> "Ocean"
    }

private val WallpaperFilter.label: String
    get() = when (this) {
        WallpaperFilter.ORIGINAL -> "Original"
        WallpaperFilter.OLED_NOIR -> "OLED Noir"
        WallpaperFilter.DUOTONE -> "Duotone"
        WallpaperFilter.FILM_GRAIN -> "Film grain"
        WallpaperFilter.RIBBED_GLASS -> "Ribbed glass"
        WallpaperFilter.GLOW -> "Glow"
    }

private fun amountLabel(v: Float) = if (v < 0.005f) "Off" else "${(v * 100).roundToInt()}%"

/** 1 reads "0", 1.2 reads "+20", 0.8 reads "-20". */
private fun changeLabel(v: Float): String {
    val change = ((v - 1) * 100).roundToInt()
    return if (change > 0) "+$change" else "$change"
}

/** Makes the unchanged middle easy to hit with a finger. */
private fun snapToNeutral(v: Float) = if (abs(v - 1) < 0.02f) 1f else v

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit,
) {
    val colors = SliderDefaults.colors(thumbColor = Amber, activeTrackColor = Amber, inactiveTrackColor = Line)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Paper, fontSize = 14.sp, maxLines = 1, modifier = Modifier.width(88.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = colors,
            track = { SliderDefaults.Track(it, colors = colors, drawStopIndicator = null) },
            modifier = Modifier.weight(1f).semantics {
                contentDescription = label
                stateDescription = valueLabel
            },
        )
        Text(
            valueLabel, color = Muted, fontSize = 13.sp, maxLines = 1, textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetSheet(onDismiss: () -> Unit, onChoose: (Target) -> Unit, onSave: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Surface) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Set wallpaper on", color = Paper, fontSize = 18.sp,
                fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onChoose(Target.HOME) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text("Home", color = Paper)
                }
                OutlinedButton(onClick = { onChoose(Target.LOCK) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text("Lock", color = Paper)
                }
                Button(onClick = { onChoose(Target.BOTH) }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Text("Both", fontWeight = FontWeight.SemiBold)
                }
            }
            if (GallerySaver.available) TextButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Save to gallery instead")
            }
        }
    }
}
