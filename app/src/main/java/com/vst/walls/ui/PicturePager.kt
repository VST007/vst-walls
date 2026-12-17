package com.vst.walls.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.imageLoader
import coil.request.ImageRequest
import com.vst.walls.data.CatalogItem
import com.vst.walls.data.LicenseInfo
import com.vst.walls.data.MatchingPairs

/**
 * The pictures you can swipe through, and which one is open. [items] is the list as it was when the first one was
 * opened, so removing a favorite doesn't make the others jump.
 */
data class OpenPictures(val items: List<CatalogItem>, val index: Int, val licenses: Map<String, LicenseInfo>)

/** Opened pictures from Explore. A swipe goes to the next or previous one, except while a picture is shown alone. */
@Composable
fun PicturePager(
    open: OpenPictures,
    onIndex: (Int) -> Unit,
    applying: Boolean,
    favorites: Set<String>,
    hidden: Set<String>,
    pairs: MatchingPairs?,
    onEdit: (CatalogItem) -> Unit,
    onBack: () -> Unit,
    onFavorite: (CatalogItem) -> Unit,
    onPair: (opened: CatalogItem, partner: CatalogItem) -> Unit,
    onShare: (CatalogItem) -> Unit,
    onHide: (CatalogItem) -> Unit,
) {
    val context = LocalContext.current
    val pager = rememberPagerState(open.index) { open.items.size }
    val tellIndex by rememberUpdatedState(onIndex)
    var viewing by remember { mutableStateOf(false) }

    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { page ->
            tellIndex(page)
            // Small versions of the neighbors, so a swipe never shows an empty screen while the large one loads.
            listOf(page + 1, page - 1, page + 2).mapNotNull(open.items::getOrNull).forEach {
                context.imageLoader.enqueue(ImageRequest.Builder(context).data(it.thumb).memoryCacheKey(it.thumb).build())
            }
        }
    }

    HorizontalPager(
        pager,
        Modifier.fillMaxSize(),
        pageSpacing = 12.dp,
        userScrollEnabled = !viewing,
        key = { open.items[it].id },
    ) { page ->
        val item = open.items[page]
        val partner = remember(item, pairs, hidden) { pairs?.partner(item, hidden) }
        ArtworkScreen(
            item = item,
            license = open.licenses[item.license],
            storyLicense = open.licenses[item.storyLicense],
            eyebrow = item.collections.firstOrNull()?.let(::collectionLabel).orEmpty(),
            applying = applying,
            onEdit = {
                onIndex(page)
                onEdit(item)
            },
            onBack = onBack,
            favorite = item.id in favorites,
            onFavorite = { onFavorite(item) },
            hidden = item.id in hidden,
            onShare = { onShare(item) },
            onHide = { onHide(item) },
            onPair = partner?.let { { onPair(item, it) } },
            onViewing = { viewing = it },
        )
    }
}
