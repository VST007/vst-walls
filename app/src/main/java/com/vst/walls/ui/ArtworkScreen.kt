package com.vst.walls.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.vst.walls.data.AppLinks
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.LicenseInfo
import com.vst.walls.data.isOwnPhoto
import com.vst.walls.R
import com.vst.walls.ui.theme.Amber
import com.vst.walls.ui.theme.Ink
import com.vst.walls.ui.theme.Line
import com.vst.walls.ui.theme.Muted
import com.vst.walls.ui.theme.OnAmber
import com.vst.walls.ui.theme.Paper
import com.vst.walls.ui.theme.SpaceGrotesk
import com.vst.walls.ui.theme.Surface
import com.vst.walls.ui.theme.SurfaceHigh
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One artwork, full screen, with its details card. Used for the wallpaper of the day and for
 * images opened from Explore.
 *
 * @param eyebrow small amber line above the title; leave empty to show only the license.
 * @param onBack shows a back button instead of the app name, and lets a tap open the picture alone.
 * @param onViewing called when the picture is shown alone (true) and when its card is back (false).
 * @param hidden the picture is already marked "Not for me"; the menu then offers to bring it back.
 * @param storyLicense the license of the museum's text, see [CatalogItem.story]. Today shows the story only in the About sheet.
 * @param onPair opens the matching pair. Null when the picture has none; Today never shows it.
 * @param onFavorite shows a heart next to the back button. Today has none: its layout stays as it is.
 */
@Composable
fun ArtworkScreen(
    item: CatalogItem,
    license: LicenseInfo?,
    eyebrow: String,
    applying: Boolean,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onHide: () -> Unit,
    storyLicense: LicenseInfo? = null,
    hidden: Boolean = false,
    onBack: (() -> Unit)? = null,
    favorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
    onPair: (() -> Unit)? = null,
    onViewing: (Boolean) -> Unit = {},
) {
    var showInfo by remember { mutableStateOf(false) }
    // Not null while the picture is shown alone (Explore only): the card and back button are hidden then.
    val viewer = remember(item) { mutableStateOf<ViewerState?>(null) }
    val viewing by remember(viewer) { derivedStateOf { viewer.value != null } }
    val card = RoundedCornerShape(20.dp)
    val tellViewing by rememberUpdatedState(onViewing)
    LaunchedEffect(viewing) { tellViewing(viewing) }

    // Registered after AppRoot's handler, so it goes first: Back leaves the viewer, the next Back the artwork.
    BackHandler(enabled = viewing) { viewer.value = null }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        if (onBack != null) {
            ZoomablePicture(item, viewer, viewing)
            // Keeps the white status bar icons readable on pale pictures.
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Ink.copy(alpha = 0.7f), Ink.copy(alpha = 0f))))
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(32.dp),
            )
        } else {
            AsyncImage(
                model = pictureRequest(item).build(),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(item.focusX * 2 - 1, item.focusY * 2 - 1),
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (onBack != null) {
            AnimatedVisibility(!viewing, enter = fadeIn(), exit = fadeOut()) {
                val colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = Ink.copy(alpha = 0.6f), contentColor = Paper,
                )
                Row(
                    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FilledIconButton(onClick = onBack, colors = colors, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    if (onFavorite != null) {
                        FilledIconButton(onClick = onFavorite, colors = colors, modifier = Modifier.size(48.dp)) {
                            Icon(
                                if (favorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                                tint = if (favorite) Amber else Paper,
                            )
                        }
                    }
                }
            }
        } else {
            Text(
                "VST Walls",
                color = Paper,
                fontFamily = SpaceGrotesk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 17.sp,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Ink.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        AnimatedVisibility(
            !viewing, Modifier.align(Alignment.BottomCenter), enter = fadeIn(), exit = fadeOut(),
        ) {
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp)
                    .widthIn(max = 560.dp) // tablets: a card, not a banner
                    .fillMaxWidth()
                    .clip(card)
                    .background(Surface.copy(alpha = 0.94f))
                    .border(1.dp, Line, card)
                    // Taps on the card itself must not reach the picture behind it.
                    .then(if (onBack != null) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!item.isOwnPhoto) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        eyebrow.uppercase(Locale.ENGLISH),
                        color = Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp,
                    )
                    Text(license?.label ?: item.license, color = Muted, fontSize = 12.sp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.title, color = Paper, fontSize = 22.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.isOwnPhoto) Text(
                        byline(item), color = Muted, fontSize = 14.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                // A phone turned sideways has no room for it; the About sheet still has the whole story.
                if (onBack != null && item.story.isNotEmpty() && LocalConfiguration.current.screenHeightDp >= 480) Text(
                    item.story, color = Paper, fontSize = 14.sp, lineHeight = 20.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Read the story", role = Role.Button) { showInfo = true }
                        .padding(vertical = 4.dp),
                )
                if (onPair != null) Column {
                    HorizontalDivider(color = Line, thickness = 1.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !applying, role = Role.Button, onClick = onPair)
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Matching pair", color = Paper, fontSize = 14.sp)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = onEdit,
                        enabled = !applying,
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        if (applying) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = OnAmber, strokeWidth = 2.dp)
                        } else {
                            Text("Set as wallpaper", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (!item.isOwnPhoto) MoreMenu(hidden, onShare = onShare, onInfo = { showInfo = true }, onHide = onHide)
                }
            }
        }

        if (showInfo) InfoSheet(item, license, storyLicense, onDismiss = { showInfo = false })
    }
}

/** The three dots next to the main button: everything that isn't needed for setting a wallpaper. */
@Composable
private fun MoreMenu(hidden: Boolean, onShare: () -> Unit, onInfo: () -> Unit, onHide: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    @Composable
    fun Entry(label: String, icon: Painter, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(label, color = Paper, fontSize = 14.sp) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = Muted, modifier = Modifier.size(20.dp)) },
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        OutlinedIconButton(onClick = { open = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Paper)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = SurfaceHigh,
            border = BorderStroke(1.dp, Line),
        ) {
            Entry("Share", rememberVectorPainter(Icons.Outlined.Share), onShare)
            Entry("About this image", rememberVectorPainter(Icons.Outlined.Info), onInfo)
            Entry(if (hidden) "Bring back" else "Not for me", painterResource(R.drawable.ic_hide), onHide)
        }
    }
}

@Composable
internal fun pictureRequest(item: CatalogItem) =
    // Opened from the grid, the thumbnail is already in memory: show it while the full image loads.
    ImageRequest.Builder(LocalContext.current)
        .data(item.image)
        .placeholderMemoryCacheKey(item.thumb)
        .crossfade(true)

/**
 * The picture behind the card in Explore. A tap shows it alone, where it can be zoomed and moved;
 * another tap brings the card back.
 */
@Composable
private fun ZoomablePicture(item: CatalogItem, viewer: MutableState<ViewerState?>, viewing: Boolean) {
    // From the catalog; if it doesn't know the size, from the picture once loaded.
    var imageSize by remember(item) { mutableStateOf(IntSize(item.width, item.height)) }
    fun fit(viewW: Int, viewH: Int) = CoverFit.of(imageSize.width, imageSize.height, viewW, viewH)

    AsyncImage(
        // Larger than the screen, so there is detail to zoom into, but small enough for any phone's memory.
        model = pictureRequest(item).size(VIEWER_IMAGE_SIZE).scale(Scale.FIT).build(),
        contentDescription = item.title,
        contentScale = ContentScale.Crop,
        onSuccess = {
            val size = it.painter.intrinsicSize
            if ((imageSize.width <= 0 || imageSize.height <= 0) && size.isSpecified) {
                imageSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item) {
                detectTapGestures {
                    viewer.value =
                        if (viewer.value == null) fit(size.width, size.height).start(item.focusX, item.focusY) else null
                }
            }
            .pointerInput(item, viewing) {
                // While the card is showing, a drag belongs to the pager, which goes to the next picture.
                if (!viewing) return@pointerInput
                detectTransformGestures { centroid, pan, zoom, _ ->
                    viewer.value?.let {
                        viewer.value =
                            fit(size.width, size.height).move(it, centroid.x, centroid.y, pan.x, pan.y, zoom)
                    }
                }
            }
            .layout { measurable, constraints ->
                val viewW = constraints.maxWidth
                val viewH = constraints.maxHeight
                val fit = fit(viewW, viewH)
                val picture = measurable.measure(Constraints.fixed(fit.width.roundToInt(), fit.height.roundToInt()))
                layout(viewW, viewH) {
                    picture.placeWithLayer((viewW - picture.width) / 2, (viewH - picture.height) / 2) {
                        val v = viewer.value ?: fit.start(item.focusX, item.focusY)
                        scaleX = v.zoom
                        scaleY = v.zoom
                        translationX = v.panX
                        translationY = v.panY
                    }
                }
            },
    )
}

private const val VIEWER_IMAGE_SIZE = 3000

private fun byline(item: CatalogItem): String {
    val who = listOf(item.creator, item.year).filter { it.isNotBlank() }.joinToString(", ")
    return listOf(who, item.source).filter { it.isNotBlank() }.joinToString(" · ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InfoSheet(item: CatalogItem, license: LicenseInfo?, storyLicense: LicenseInfo?, onDismiss: () -> Unit) {
    val uri = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Surface) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, color = Paper, fontSize = 22.sp, fontFamily = SpaceGrotesk, fontWeight = FontWeight.SemiBold)
                if (item.creator.isNotBlank()) Text(item.creator, color = Muted, fontSize = 14.sp)
            }
            if (item.story.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(item.story, color = Paper, fontSize = 16.sp, lineHeight = 24.sp)
                Text(
                    buildAnnotatedString {
                        append("Source: ${item.source}")
                        if (item.storyShortened) append(", shortened")
                        // Chicago's texts ask for their license to be named and linked; the others are free without any condition.
                        if (storyLicense?.creditRequired == true) {
                            append(" \u00b7 ")
                            withLink(
                                LinkAnnotation.Clickable(
                                    "license", TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline)),
                                ) { runCatching { uri.openUri(storyLicense.url) } },
                            ) { append(storyLicense.label) }
                        }
                    },
                    color = Muted, fontSize = 12.sp, lineHeight = 18.sp,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoRow("Source", item.source)
                InfoRow("License", license?.label ?: item.license)
                if (item.year.isNotBlank()) InfoRow("Date", item.year)
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SurfaceHigh).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("Credit line", color = Muted, fontSize = 12.sp)
                Text(item.credit, color = Paper, fontSize = 14.sp)
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(item.credit))
                    copied = true
                }) { Text(if (copied) "Copied" else "Copy credit") }
            }
            OutlinedButton(
                onClick = { runCatching { uri.openUri(item.sourceUrl) } },
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text("View on source site", color = Paper) }
            if (license != null) {
                TextButton(onClick = { runCatching { uri.openUri(license.url) } }) { Text("Read the license") }
            }
            if (!item.isOwnPhoto) {
                TextButton(onClick = { runCatching { uri.openUri(AppLinks.reportImage(item)) } }) {
                    Text("Report this image", color = Muted)
                }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row {
        Text(label, color = Muted, fontSize = 14.sp, modifier = Modifier.width(88.dp))
        Text(value, color = Paper, fontSize = 14.sp)
    }
}
