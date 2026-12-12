package com.vaultindex.tv.ui

import android.content.Context
import android.text.format.Formatter
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vaultindex.tv.data.ArchiveFile
import com.vaultindex.tv.data.ArchiveItem
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.FileCategory
import com.vaultindex.tv.data.FileSourceFilter
import com.vaultindex.tv.data.MediaScope
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.SortMode
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.player.ExternalPlayerLauncher
import com.vaultindex.tv.ui.theme.VaultAmber
import com.vaultindex.tv.ui.theme.VaultBgCanvas
import com.vaultindex.tv.ui.theme.VaultBgElevated
import com.vaultindex.tv.ui.theme.VaultBgFocused
import com.vaultindex.tv.ui.theme.VaultBgSurface
import com.vaultindex.tv.ui.theme.VaultBorder
import com.vaultindex.tv.ui.theme.VaultIvory
import com.vaultindex.tv.ui.theme.VaultMuted
import com.vaultindex.tv.ui.theme.VaultPatina
import com.vaultindex.tv.ui.theme.VaultSky
import com.vaultindex.tv.ui.theme.VaultVermilion
import com.vaultindex.tv.ui.theme.VaultVermilionBright
import java.util.Locale

private data class TvLayoutSpec(
  val isCompact: Boolean,
  val isTiny: Boolean,
  val railWidth: Dp,
  val contentPadH: Dp,
  val contentPadV: Dp,
  val thumbWidth: Dp,
)

@Composable
fun MainTvApp(
  viewModel: VaultViewModel,
  onVoiceSearch: () -> Unit,
  onShareM3u8File: (String) -> Unit,
  onExitApp: () -> Unit,
) {
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val context = LocalContext.current

  BackHandler {
    when {
      ui.selectedItem != null -> viewModel.closeItemDetail()
      ui.navSection != TvNavSection.SEARCH -> viewModel.setSection(TvNavSection.SEARCH)
      else -> onExitApp()
    }
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(VaultBgCanvas),
  ) {
    val isTiny = maxWidth < 800.dp || maxHeight < 480.dp
    val isCompact = maxWidth < 1080.dp || maxHeight < 620.dp
    val layoutSpec = remember(maxWidth, maxHeight) {
      TvLayoutSpec(
        isCompact = isCompact,
        isTiny = isTiny,
        railWidth = when {
          isTiny -> 152.dp
          isCompact -> 178.dp
          else -> 212.dp
        },
        contentPadH = if (isTiny) 14.dp else if (isCompact) 18.dp else 28.dp,
        contentPadV = if (isTiny) 10.dp else if (isCompact) 14.dp else 20.dp,
        thumbWidth = when {
          isTiny -> 108.dp
          isCompact -> 126.dp
          else -> 156.dp
        },
      )
    }

    Row(modifier = Modifier.fillMaxSize()) {
      // Left TV Navigation Rail
      TvNavigationRail(
        current = ui.navSection,
        bucketTrackCount = ui.persisted.buckets.sumOf { it.tracks.size },
        favoritesCount = ui.persisted.favorites.size,
        layoutSpec = layoutSpec,
        onSelect = { viewModel.setSection(it) },
      )

      // Main Content Area with display-proportional overscan-safe padding
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .padding(horizontal = layoutSpec.contentPadH, vertical = layoutSpec.contentPadV),
      ) {
        if (!ui.statusBanner.isNullOrBlank()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = if (isCompact) 8.dp else 12.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(VaultBgElevated)
              .border(1.dp, VaultVermilionBright.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
              .padding(horizontal = 14.dp, vertical = 8.dp),
          ) {
            Text(text = ui.statusBanner.orEmpty(), color = VaultIvory, fontSize = if (isCompact) 13.sp else 14.sp)
          }
        }

        if (ui.selectedItem != null) {
          ItemDetailScreen(
            item = ui.selectedItem!!,
            ui = ui,
            context = context,
            layoutSpec = layoutSpec,
            onBack = { viewModel.closeItemDetail() },
            onSelectCategory = { viewModel.setFileCategoryFilter(it) },
            onPlayBest = { eng -> viewModel.playBestForItem(context, ui.selectedItem!!, eng) },
            onPlayFile = { f, eng -> viewModel.playFile(context, f, ui.selectedItem!!.title, eng) },
            onAddFileToBucket = { f -> viewModel.addFileToActiveBucket(f, ui.selectedItem!!) },
            onAddAllPlayable = { viewModel.addAllPlayableToActiveBucket(ui.selectedItem!!) },
            onToggleFavorite = { viewModel.toggleFavorite(ui.selectedItem!!) },
          )
        } else {
          when (ui.navSection) {
            TvNavSection.SEARCH -> SearchAndRankScreen(
              ui = ui,
              context = context,
              layoutSpec = layoutSpec,
              onQueryChange = { viewModel.updateQuery(it) },
              onSearch = { viewModel.runSearch(it) },
              onClearSearch = { viewModel.clearSearch() },
              onClearRecentSearches = { viewModel.clearRecentSearches() },
              onVoiceSearch = onVoiceSearch,
              onScopeSelect = { viewModel.setScope(it) },
              onSortSelect = { viewModel.setSort(it) },
              onInspectItem = { viewModel.openItemDetail(it) },
              onQuickPlayBest = { viewModel.playBestForItem(context, it) },
              onQuickBucketAdd = { viewModel.quickAddItemBestToBucket(it) },
              onPrefetchItem = { viewModel.prefetchOnFocus(it) },
            )

            TvNavSection.BUCKETS -> BucketsScreen(
              ui = ui,
              context = context,
              layoutSpec = layoutSpec,
              onSelectBucket = { viewModel.selectBucket(it) },
              onCreateBucket = { viewModel.createBucket(it) },
              onPlayTrack = { idx, eng -> viewModel.playBucketTrack(context, idx, eng) },
              onMoveTrack = { tid, delta -> viewModel.moveBucketTrack(tid, delta) },
              onRemoveTrack = { tid -> viewModel.removeBucketTrack(tid) },
              onImportM3uUrl = { viewModel.importM3uFromUrl(it) },
              onExportM3u8 = {
                val file = viewModel.exportActiveBucketM3u8()
                onShareM3u8File(file.absolutePath)
              },
            )

            TvNavSection.FAVORITES -> FavoritesScreen(
              favorites = ui.persisted.favorites,
              onInspect = { viewModel.openItemDetail(it) },
              onPlayBest = { viewModel.playBestForItem(context, it) },
              onRemove = { viewModel.toggleFavorite(it) },
            )

            TvNavSection.SETTINGS -> SettingsScreen(
              ui = ui,
              context = context,
              onSelectPlayer = { eng -> viewModel.updateSettings { it.copy(defaultPlayer = eng) } },
              onSelectPassthrough = { mode -> viewModel.updateSettings { it.copy(passthroughMode = mode) } },
              onToggleDeepScrape = { enabled -> viewModel.updateSettings { it.copy(deepScrapeEnabled = enabled) } },
              onToggleStreamProxy = { enabled -> viewModel.updateSettings { it.copy(useStreamBoosterProxy = enabled) } },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TvNavigationRail(
  current: TvNavSection,
  bucketTrackCount: Int,
  favoritesCount: Int,
  layoutSpec: TvLayoutSpec,
  onSelect: (TvNavSection) -> Unit,
) {
  Column(
    modifier = Modifier
      .width(layoutSpec.railWidth)
      .fillMaxHeight()
      .background(VaultBgSurface)
      .border(1.dp, VaultBorder)
      .padding(
        horizontal = if (layoutSpec.isCompact) 10.dp else 14.dp,
        vertical = layoutSpec.contentPadV,
      ),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 10.dp),
  ) {
    Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
      Text(
        text = "VaultIndex",
        fontFamily = FontFamily.Serif,
        fontSize = if (layoutSpec.isTiny) 20.sp else if (layoutSpec.isCompact) 22.sp else 26.sp,
        color = VaultIvory,
        maxLines = 1,
      )
      Text(
        text = "Archive.org TV",
        fontSize = if (layoutSpec.isCompact) 11.sp else 12.sp,
        color = VaultVermilionBright,
        fontWeight = FontWeight.SemiBold,
      )
    }

    Spacer(modifier = Modifier.height(if (layoutSpec.isCompact) 2.dp else 6.dp))

    TvNavItem(
      label = "Search & Rank",
      icon = Icons.Default.Search,
      selected = current == TvNavSection.SEARCH,
      compact = layoutSpec.isCompact,
      onClick = { onSelect(TvNavSection.SEARCH) },
    )
    TvNavItem(
      label = "Buckets ($bucketTrackCount)",
      icon = VaultPlaylistIcon,
      selected = current == TvNavSection.BUCKETS,
      compact = layoutSpec.isCompact,
      onClick = { onSelect(TvNavSection.BUCKETS) },
    )
    TvNavItem(
      label = "Favorites ($favoritesCount)",
      icon = VaultBookmarkIcon,
      selected = current == TvNavSection.FAVORITES,
      compact = layoutSpec.isCompact,
      onClick = { onSelect(TvNavSection.FAVORITES) },
    )
    TvNavItem(
      label = "Players & Audio",
      icon = Icons.Default.Settings,
      selected = current == TvNavSection.SETTINGS,
      compact = layoutSpec.isCompact,
      onClick = { onSelect(TvNavSection.SETTINGS) },
    )

    Spacer(modifier = Modifier.weight(1f))

    Text(
      text = "D-Pad / OK / Back\nVoice Mic & Media Keys",
      fontSize = if (layoutSpec.isCompact) 11.sp else 12.sp,
      lineHeight = if (layoutSpec.isCompact) 14.sp else 16.sp,
      color = VaultMuted,
      modifier = Modifier.padding(horizontal = 6.dp),
    )
  }
}

@Composable
private fun TvNavItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  compact: Boolean = false,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = if (selected) VaultBgElevated else Color.Transparent,
      focusedContainerColor = VaultVermilion,
      contentColor = if (selected) VaultIvory else VaultMuted,
      focusedContentColor = Color.White,
    ),
    border = ClickableSurfaceDefaults.border(
      border = if (selected) Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)) else Border.None,
      focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(10.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 9.dp else 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
      Text(
        text = label,
        fontSize = if (compact) 13.sp else 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchAndRankScreen(
  ui: TvUiState,
  context: Context,
  layoutSpec: TvLayoutSpec,
  onQueryChange: (String) -> Unit,
  onSearch: (String) -> Unit,
  onClearSearch: () -> Unit,
  onClearRecentSearches: () -> Unit,
  onVoiceSearch: () -> Unit,
  onScopeSelect: (MediaScope) -> Unit,
  onSortSelect: (SortMode) -> Unit,
  onInspectItem: (ArchiveItem) -> Unit,
  onQuickPlayBest: (ArchiveItem) -> Unit,
  onQuickBucketAdd: (ArchiveItem) -> Unit,
  onPrefetchItem: (ArchiveItem) -> Unit,
) {
  val searchFieldFocus = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current
  var inputFocused by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 12.dp),
  ) {
    // Search Bar Row (Remote Keyboard + Clear + Voice + Scrape CTA)
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = {
          searchFieldFocus.requestFocus()
          keyboardController?.show()
        },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = VaultBgSurface,
          focusedContainerColor = VaultBgElevated,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, if (inputFocused) VaultVermilionBright else VaultBorder), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
        modifier = Modifier.weight(1f),
      ) {
        Row(
          modifier = Modifier.padding(
            horizontal = if (layoutSpec.isCompact) 12.dp else 14.dp,
            vertical = if (layoutSpec.isCompact) 9.dp else 12.dp,
          ),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.Default.Search, contentDescription = null, tint = VaultMuted, modifier = Modifier.size(18.dp))
          BasicTextField(
            value = ui.query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = VaultIvory, fontSize = if (layoutSpec.isCompact) 14.sp else 16.sp),
            cursorBrush = SolidColor(VaultVermilionBright),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
              keyboardController?.hide()
              onSearch(ui.query)
            }),
            modifier = Modifier
              .weight(1f)
              .focusRequester(searchFieldFocus)
              .onFocusChanged { inputFocused = it.isFocused }
              .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER) {
                  keyboardController?.hide()
                  onSearch(ui.query)
                  true
                } else {
                  false
                }
              },
            decorationBox = { inner ->
              if (ui.query.isEmpty()) {
                Text(
                  text = "Search movies, concerts, FLAC audio, or archive.org/details/...",
                  color = VaultMuted,
                  fontSize = if (layoutSpec.isCompact) 13.sp else 15.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              inner()
            },
          )
        }
      }

      if (ui.query.isNotBlank()) {
        OutlinedButton(onClick = onClearSearch) {
          Text("Clear", maxLines = 1)
        }
      }

      OutlinedButton(onClick = onVoiceSearch) {
        Icon(VaultMicIcon, contentDescription = "Voice search", modifier = Modifier.size(16.dp))
        if (!layoutSpec.isTiny) {
          Spacer(modifier = Modifier.width(6.dp))
          Text("Voice", maxLines = 1)
        }
      }

      Button(
        onClick = {
          keyboardController?.hide()
          onSearch(ui.query)
        },
        colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
      ) {
        Text(
          text = when {
            ui.searching -> "Scraping…"
            layoutSpec.isCompact -> "Search"
            else -> "Scrape & Rank"
          },
          maxLines = 1,
        )
      }
    }

    // Scope + Sort Filter Strip (FlowRow prevents right-edge clipping on any TV display)
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MediaScope.entries.forEach { scope ->
        TvChip(
          label = scope.label,
          selected = ui.scope == scope,
          compact = layoutSpec.isCompact,
          onClick = { onScopeSelect(scope) },
        )
      }
      SortMode.entries.forEach { sort ->
        TvChip(
          label = "Sort: ${sort.label}",
          selected = ui.sortMode == sort,
          accentSecondary = true,
          compact = layoutSpec.isCompact,
          onClick = { onSortSelect(sort) },
        )
      }
    }

    // Recent Searches + Telemetry Summary
    if (ui.persisted.recentSearches.isNotEmpty() || ui.results.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        FlowRow(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (ui.persisted.recentSearches.isNotEmpty()) {
            Text(
              text = "Recent:",
              color = VaultMuted,
              fontSize = 12.sp,
              modifier = Modifier.padding(top = 6.dp),
            )
            ui.persisted.recentSearches.take(if (layoutSpec.isCompact) 7 else 10).forEach { recentQuery ->
              TvChip(
                label = recentQuery,
                selected = ui.query.equals(recentQuery, ignoreCase = true) && ui.hasSearched,
                compact = true,
                onClick = {
                  onQueryChange(recentQuery)
                  onSearch(recentQuery)
                },
              )
            }
            TvChip(
              label = "Clear History",
              selected = false,
              accentSecondary = true,
              compact = true,
              onClick = onClearRecentSearches,
            )
          }
        }

        if (ui.results.isNotEmpty()) {
          Spacer(modifier = Modifier.width(12.dp))
          Text(
            text = "${ui.results.size} ranked · ${ui.numFound} in Archive · ${ui.latencyMs}ms",
            color = VaultMuted,
            fontSize = 12.sp,
            maxLines = 1,
          )
        }
      }
    }

    // Results List / Idle Welcome State
    when {
      ui.searching && ui.results.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Querying Archive.org pools and computing rank scores…", color = VaultMuted, fontSize = 16.sp)
        }
      }
      ui.searchError != null -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Search error: ${ui.searchError}", color = VaultVermilionBright, fontSize = 16.sp)
        }
      }
      !ui.hasSearched && ui.results.isEmpty() -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(14.dp))
            .background(VaultBgSurface)
            .border(1.dp, VaultBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = if (layoutSpec.isCompact) 20.dp else 28.dp, vertical = 20.dp),
          contentAlignment = Alignment.CenterStart,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
              text = "Search Archive.org or Pick a Recent Query",
              color = VaultIvory,
              fontSize = if (layoutSpec.isCompact) 18.sp else 20.sp,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Enter a film, concert, documentary, or FLAC query above (or use Voice search). Any searches you run will be saved under Recent Searches.",
              color = VaultMuted,
              fontSize = if (layoutSpec.isCompact) 13.sp else 14.sp,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              listOf(
                "Charlie Chaplin" to MediaScope.MOVIES,
                "Grateful Dead 1977" to MediaScope.AUDIO,
                "Beethoven Symphony 9" to MediaScope.AUDIO,
                "Metropolis" to MediaScope.MOVIES,
                "Apollo 11" to MediaScope.ALL,
              ).forEach { (sampleQ, sampleScope) ->
                TvChip(
                  label = sampleQ,
                  selected = false,
                  compact = layoutSpec.isCompact,
                  onClick = {
                    onScopeSelect(sampleScope)
                    onQueryChange(sampleQ)
                    onSearch(sampleQ)
                  },
                )
              }
            }
          }
        }
      }
      ui.results.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = "No items matched \"${ui.query}\". Try broader keywords or change Media Scope.",
            color = VaultMuted,
            fontSize = 16.sp,
          )
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 10.dp else 12.dp),
          contentPadding = PaddingValues(bottom = 20.dp),
        ) {
          itemsIndexed(ui.results, key = { _, item -> item.identifier }, contentType = { _, _ -> "result_card" }) { index, item ->
            ArchiveResultTvCard(
              rank = index + 1,
              item = item,
              context = context,
              layoutSpec = layoutSpec,
              onFocused = { onPrefetchItem(item) },
              onInspect = { onInspectItem(item) },
              onPlayBest = { onQuickPlayBest(item) },
              onAddBucket = { onQuickBucketAdd(item) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ArchiveResultTvCard(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  layoutSpec: TvLayoutSpec,
  onFocused: () -> Unit,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      onClick = onInspect,
      shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
      colors = ClickableSurfaceDefaults.colors(
        containerColor = VaultBgSurface,
        focusedContainerColor = VaultBgFocused,
      ),
      border = ClickableSurfaceDefaults.border(
        border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(12.dp)),
        focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(12.dp)),
      ),
      scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
      modifier = Modifier
        .weight(1f)
        .onFocusChanged { if (it.isFocused) onFocused() },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(if (layoutSpec.isCompact) 10.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Poster thumbnail with rank badge
        Box(
          modifier = Modifier
            .width(layoutSpec.thumbWidth)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .background(VaultBgCanvas),
        ) {
          val imgReq = remember(item.thumbnailUrl) {
            ImageRequest.Builder(context)
              .data(item.thumbnailUrl)
              .size(312, 176)
              .crossfade(false)
              .build()
          }
          AsyncImage(
            model = imgReq,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier = Modifier
              .align(Alignment.TopStart)
              .padding(6.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(Color.Black.copy(alpha = 0.85f))
              .padding(horizontal = 7.dp, vertical = 2.dp),
          ) {
            Text("#$rank", color = VaultIvory, fontSize = 12.sp, fontWeight = FontWeight.Bold)
          }
        }

        // Main metadata & score bars
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = item.title,
              color = VaultIvory,
              fontSize = 17.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(VaultBgElevated)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = String.format(Locale.US, "%.1f", item.score.total),
                color = VaultVermilionBright,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          val subParts = buildList {
            add(item.mediatype)
            if (item.year > 0) add(item.year.toString())
            if (item.creator.isNotBlank()) add(item.creator.take(36))
            add("${formatCompactCount(item.downloads)} dl")
            if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
          }
          Text(
            text = subParts.joinToString("  •  "),
            color = VaultMuted,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          // Format pills
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item.contentFormats.take(5).forEach { fmt ->
              val isHq = fmt in setOf("MPEG4", "Matroska", "h.264", "h.264 HD", "Flac", "FLAC", "24bit Flac")
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(4.dp))
                  .background(if (isHq) VaultPatina.copy(alpha = 0.16f) else VaultBgElevated)
                  .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = fmt,
                  color = if (isHq) VaultPatina else VaultMuted,
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                )
              }
            }
          }

          // Compact 3-segment rank decomposition bar
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ScoreSegment("Match", item.score.match, 45.0, VaultVermilionBright, Modifier.weight(1f))
            ScoreSegment("Format", item.score.quality, 25.0, VaultPatina, Modifier.weight(1f))
            ScoreSegment("Trust", item.score.popularity, 30.0, VaultSky, Modifier.weight(1f))
          }
        }
      }
    }

    // Sibling action buttons so D-pad RIGHT navigates directly onto Play / + Bucket
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = onPlayBest,
        colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
      ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Play", fontSize = 13.sp)
      }
      OutlinedButton(onClick = onAddBucket) {
        Text("+ Bucket", fontSize = 13.sp)
      }
    }
  }
}

@Composable
private fun ScoreSegment(
  label: String,
  value: Double,
  maxVal: Double,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, fontSize = 11.sp, color = VaultMuted)
      Text(String.format(Locale.US, "%.0f/%.0f", value, maxVal), fontSize = 11.sp, color = VaultMuted)
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(4.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(VaultBgCanvas),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth((value / maxVal).toFloat().coerceIn(0f, 1f))
          .height(4.dp)
          .background(color),
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemDetailScreen(
  item: ArchiveItem,
  ui: TvUiState,
  context: Context,
  layoutSpec: TvLayoutSpec,
  onBack: () -> Unit,
  onSelectCategory: (FileCategory?) -> Unit,
  onPlayBest: (PlayerEngine?) -> Unit,
  onPlayFile: (ArchiveFile, PlayerEngine?) -> Unit,
  onAddFileToBucket: (ArchiveFile) -> Unit,
  onAddAllPlayable: () -> Unit,
  onToggleFavorite: () -> Unit,
) {
  val isFav = ui.persisted.favorites.any { it.identifier == item.identifier }
  val backFocus = remember { FocusRequester() }
  LaunchedEffect(item.identifier) { runCatching { backFocus.requestFocus() } }

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 12.dp),
  ) {
    // Top Header
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      OutlinedButton(onClick = onBack, modifier = Modifier.focusRequester(backFocus)) {
        Text("Back", maxLines = 1)
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.title,
          fontSize = if (layoutSpec.isCompact) 18.sp else 22.sp,
          fontWeight = FontWeight.Bold,
          color = VaultIvory,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.identifier}  •  ${item.mediatype}  •  Score ${item.score.total}",
          fontSize = 12.sp,
          color = VaultMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!layoutSpec.isCompact) {
        Button(
          onClick = { onPlayBest(null) },
          colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})", maxLines = 1)
        }
        OutlinedButton(onClick = onAddAllPlayable) { Text("+ All Playable to Bucket", maxLines = 1) }
        OutlinedButton(onClick = onToggleFavorite) { Text(if (isFav) "Saved ★" else "Favorite", maxLines = 1) }
      }
    }

    if (layoutSpec.isCompact) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Button(
          onClick = { onPlayBest(null) },
          colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})", maxLines = 1)
        }
        OutlinedButton(onClick = onAddAllPlayable) { Text("+ All Playable", maxLines = 1) }
        OutlinedButton(onClick = onToggleFavorite) { Text(if (isFav) "Saved ★" else "Favorite", maxLines = 1) }
      }
    }

    // Play-With Engine Selector Row (wrapping FlowRow prevents clipping)
    val installedMap = remember(context) {
      PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
    }
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Play Best With:",
        color = VaultMuted,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 6.dp),
      )
      listOf(
        PlayerEngine.LIBVLC to "LibVLC (DTS/MKV)",
        PlayerEngine.EXOPLAYER to "ExoPlayer",
        PlayerEngine.VLC to "VLC",
        PlayerEngine.MPV to "MPV",
        PlayerEngine.KODI to "Kodi",
        PlayerEngine.MX_FREE to "MX Player",
        PlayerEngine.SYSTEM_CHOOSER to "System Chooser…",
      ).forEach { (eng, lbl) ->
        val installed = installedMap[eng] ?: true
        TvChip(
          label = if (installed || eng.packageName == null) lbl else "$lbl (Install)",
          selected = ui.persisted.settings.defaultPlayer == eng,
          compact = layoutSpec.isCompact,
          onClick = { onPlayBest(eng) },
        )
      }
    }

    // Category + Source (Original / Derivative) filter tabs for scraped files
    var sourceFilter by remember(item.identifier) { mutableStateOf(FileSourceFilter.ALL) }
    val categoryScopedFiles = ui.itemFiles.filter { ui.selectedFileCategory == null || it.category == ui.selectedFileCategory }
    val origCount = categoryScopedFiles.count { it.source.equals("original", ignoreCase = true) }
    val derivCount = categoryScopedFiles.count { !it.source.equals("original", ignoreCase = true) }
    val visibleFiles = categoryScopedFiles.filter { f ->
      when (sourceFilter) {
        FileSourceFilter.ALL -> true
        FileSourceFilter.ORIGINAL -> f.source.equals("original", ignoreCase = true)
        FileSourceFilter.DERIVATIVE -> !f.source.equals("original", ignoreCase = true)
      }
    }
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      TvChip(
        label = "All Files (${ui.itemFiles.size})",
        selected = ui.selectedFileCategory == null,
        compact = layoutSpec.isCompact,
        onClick = { onSelectCategory(null) },
      )
      FileCategory.entries.forEach { cat ->
        val count = ui.itemFiles.count { it.category == cat }
        if (count > 0) {
          TvChip(
            label = "${cat.label} ($count)",
            selected = ui.selectedFileCategory == cat,
            compact = layoutSpec.isCompact,
            onClick = { onSelectCategory(cat) },
          )
        }
      }
    }
    if (ui.itemFiles.isNotEmpty()) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "Source:",
          color = VaultMuted,
          fontSize = 12.sp,
          modifier = Modifier.padding(top = 6.dp),
        )
        TvChip(
          label = "All (${categoryScopedFiles.size})",
          selected = sourceFilter == FileSourceFilter.ALL,
          compact = layoutSpec.isCompact,
          onClick = { sourceFilter = FileSourceFilter.ALL },
        )
        TvChip(
          label = "Original ($origCount)",
          selected = sourceFilter == FileSourceFilter.ORIGINAL,
          compact = layoutSpec.isCompact,
          onClick = { sourceFilter = FileSourceFilter.ORIGINAL },
        )
        TvChip(
          label = "Derivative ($derivCount)",
          selected = sourceFilter == FileSourceFilter.DERIVATIVE,
          compact = layoutSpec.isCompact,
          onClick = { sourceFilter = FileSourceFilter.DERIVATIVE },
        )
      }
    }

    when {
      ui.loadingFiles -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Scraping all files from archive.org/metadata/${item.identifier}…", color = VaultMuted, fontSize = 16.sp)
      }
      ui.filesError != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Failed scraping files: ${ui.filesError}", color = VaultVermilionBright, fontSize = 16.sp)
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          items(visibleFiles, key = { it.name }) { f ->
            val playable = f.category == FileCategory.VIDEO || f.category == FileCategory.AUDIO
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                onClick = { if (playable) onPlayFile(f, null) else onAddFileToBucket(f) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgFocused),
                border = ClickableSurfaceDefaults.border(
                  border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)),
                  focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(10.dp)),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
                modifier = Modifier.weight(1f),
              ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                  Text(f.name, color = VaultIvory, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                  val specs = buildList {
                    add(f.format)
                    add(f.source)
                    if (f.width > 0 && f.height > 0) add("${f.width}×${f.height}")
                    if (f.durationLabel.isNotBlank()) add(f.durationLabel)
                    if (f.sizeBytes > 0) add(Formatter.formatShortFileSize(context, f.sizeBytes))
                  }
                  Text(specs.joinToString("  •  "), color = VaultMuted, fontSize = 12.sp)
                }
              }
              if (playable) {
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                  modifier = if (layoutSpec.isCompact) Modifier.widthIn(max = 220.dp) else Modifier,
                ) {
                  Button(
                    onClick = { onPlayFile(f, null) },
                    colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
                  ) { Text("Play", fontSize = 12.sp, maxLines = 1) }
                  OutlinedButton(onClick = { onPlayFile(f, PlayerEngine.VLC) }) { Text("VLC", fontSize = 12.sp, maxLines = 1) }
                  OutlinedButton(onClick = { onPlayFile(f, PlayerEngine.MPV) }) { Text("MPV", fontSize = 12.sp, maxLines = 1) }
                  OutlinedButton(onClick = { onAddFileToBucket(f) }) { Text("+ Bucket", fontSize = 12.sp, maxLines = 1) }
                }
              } else {
                OutlinedButton(onClick = { onAddFileToBucket(f) }) { Text("+ Bucket", fontSize = 12.sp, maxLines = 1) }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BucketsScreen(
  ui: TvUiState,
  context: Context,
  layoutSpec: TvLayoutSpec,
  onSelectBucket: (String) -> Unit,
  onCreateBucket: (String) -> Unit,
  onPlayTrack: (Int, PlayerEngine?) -> Unit,
  onMoveTrack: (String, Int) -> Unit,
  onRemoveTrack: (String) -> Unit,
  onImportM3uUrl: (String) -> Unit,
  onExportM3u8: () -> Unit,
) {
  var newBucketName by remember { mutableStateOf("") }
  var lanM3u8Url by remember(ui.persisted.settings.preferredLanM3u8Url) {
    mutableStateOf(ui.persisted.settings.preferredLanM3u8Url)
  }

  val bucket = ui.activeBucket

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 12.dp),
  ) {
    Text(
      text = "Stream Buckets & M3U8 Playlists",
      fontSize = if (layoutSpec.isCompact) 20.sp else 24.sp,
      fontWeight = FontWeight.Bold,
      color = VaultIvory,
    )

    // Bucket selector chips + New Bucket input
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ui.persisted.buckets.forEach { b ->
        TvChip(
          label = "${b.name} (${b.tracks.size})",
          selected = b.id == bucket.id,
          compact = layoutSpec.isCompact,
          onClick = { onSelectBucket(b.id) },
        )
      }
      TvInlineInput(
        value = newBucketName,
        onValueChange = { newBucketName = it },
        placeholder = "New bucket name",
        modifier = Modifier.width(if (layoutSpec.isCompact) 168.dp else 200.dp),
      )
      OutlinedButton(onClick = {
        onCreateBucket(newBucketName)
        newBucketName = ""
      }) { Text("+ Create", maxLines = 1) }
    }

    // LAN / Direct M3U8 Importer + Local Export
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TvInlineInput(
          value = lanM3u8Url,
          onValueChange = { lanM3u8Url = it },
          placeholder = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8",
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = { onImportM3uUrl(lanM3u8Url) },
          colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
        ) { Text("Import M3U8", maxLines = 1) }
        if (!layoutSpec.isCompact) {
          OutlinedButton(onClick = onExportM3u8, enabled = bucket.tracks.isNotEmpty()) { Text("Export .m3u8", maxLines = 1) }
          if (bucket.tracks.isNotEmpty()) {
            OutlinedButton(onClick = { onPlayTrack(0, null) }) { Text("Play Queue", maxLines = 1) }
          }
        }
      }

      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (layoutSpec.isCompact) {
          OutlinedButton(onClick = onExportM3u8, enabled = bucket.tracks.isNotEmpty()) { Text("Export .m3u8", maxLines = 1) }
          if (bucket.tracks.isNotEmpty()) {
            OutlinedButton(onClick = { onPlayTrack(0, null) }) { Text("Play Queue", maxLines = 1) }
          }
        }
        Text("Quick Load:", color = VaultMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        TvChip(
          label = "Hindi Video Songs (Dolby & DTS · Vercel M3U8)",
          selected = false,
          compact = layoutSpec.isCompact,
          onClick = {
            val u = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8"
            lanM3u8Url = u
            onImportM3uUrl(u)
          },
        )
      }
    }

    if (bucket.tracks.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          "Bucket \"${bucket.name}\" is empty. Add streams from Search Results or import an M3U8 URL from your PC.",
          color = VaultMuted,
          fontSize = 15.sp,
        )
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
      ) {
        itemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              onClick = { onPlayTrack(idx, null) },
              shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
              colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgFocused),
              border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)),
                focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(10.dp)),
              ),
              scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text("#${idx + 1}", color = VaultAmber, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(
                    t.title,
                    color = VaultIvory,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text("${t.format}  •  ${t.url}", color = VaultMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = if (layoutSpec.isCompact) Modifier.widthIn(max = 240.dp) else Modifier,
            ) {
              Button(
                onClick = { onPlayTrack(idx, null) },
                colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
              ) { Text("Play", fontSize = 12.sp, maxLines = 1) }
              OutlinedButton(onClick = { onPlayTrack(idx, PlayerEngine.VLC) }) { Text("VLC", fontSize = 12.sp, maxLines = 1) }
              OutlinedButton(onClick = { onPlayTrack(idx, PlayerEngine.MPV) }) { Text("MPV", fontSize = 12.sp, maxLines = 1) }
              OutlinedButton(onClick = { onMoveTrack(t.id, -1) }, enabled = idx > 0) { Text("↑", fontSize = 12.sp, maxLines = 1) }
              OutlinedButton(onClick = { onMoveTrack(t.id, 1) }, enabled = idx < bucket.tracks.lastIndex) { Text("↓", fontSize = 12.sp, maxLines = 1) }
              OutlinedButton(onClick = { onRemoveTrack(t.id) }) { Text("Remove", fontSize = 12.sp, maxLines = 1) }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FavoritesScreen(
  favorites: List<ArchiveItem>,
  onInspect: (ArchiveItem) -> Unit,
  onPlayBest: (ArchiveItem) -> Unit,
  onRemove: (ArchiveItem) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Saved Favorites", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = VaultIvory)
    if (favorites.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No favorites saved yet. Open any Archive.org item and select Favorite.", color = VaultMuted, fontSize = 15.sp)
      }
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(favorites, key = { it.identifier }) { item ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              onClick = { onInspect(item) },
              shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
              colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgFocused),
              border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)),
                focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(10.dp)),
              ),
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  item.title,
                  color = VaultIvory,
                  fontSize = 16.sp,
                  lineHeight = 20.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )
                Text("${item.identifier} • ${item.mediatype}", color = VaultMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Button(
              onClick = { onPlayBest(item) },
              colors = ButtonDefaults.colors(containerColor = VaultVermilion, contentColor = Color.White),
            ) { Text("Play Best") }
            OutlinedButton(onClick = { onRemove(item) }) { Text("Remove") }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsScreen(
  ui: TvUiState,
  context: Context,
  onSelectPlayer: (PlayerEngine) -> Unit,
  onSelectPassthrough: (AudioPassthroughMode) -> Unit,
  onToggleDeepScrape: (Boolean) -> Unit,
  onToggleStreamProxy: (Boolean) -> Unit,
) {
  val settings = ui.persisted.settings
  val installedMap = remember(context) {
    PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
  }
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    contentPadding = PaddingValues(bottom = 28.dp),
  ) {
    item {
      Text("Player & HDMI Audio Passthrough", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = VaultIvory)
      Spacer(modifier = Modifier.height(4.dp))
      Text("Choose your default player engine (LibVLC Stremio-style built-in or ExoPlayer/external) and bitstream passthrough.", color = VaultMuted, fontSize = 14.sp)
    }

    item {
      Text("Default Media Player", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = VaultIvory)
    }
    items(PlayerEngine.entries, key = { it.name }) { engine ->
      val installed = installedMap[engine] ?: true
      val selected = settings.defaultPlayer == engine
      Surface(
        onClick = { onSelectPlayer(engine) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = if (selected) VaultBgElevated else VaultBgSurface,
          focusedContainerColor = VaultBgFocused,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, if (selected) VaultVermilionBright else VaultBorder), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(10.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(engine.label, color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (engine.packageName != null) {
              Text(
                text = if (installed) "Installed (${engine.packageName})" else "Not detected (${engine.packageName})",
                color = if (installed) VaultPatina else VaultMuted,
                fontSize = 12.sp,
              )
            }
          }
          if (selected) Text("Active", color = VaultVermilionBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(6.dp))
      Text("HDMI Audio Output & Passthrough (ExoPlayer)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = VaultIvory)
    }
    items(AudioPassthroughMode.entries) { mode ->
      val selected = settings.passthroughMode == mode
      Surface(
        onClick = { onSelectPassthrough(mode) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = if (selected) VaultBgElevated else VaultBgSurface,
          focusedContainerColor = VaultBgFocused,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, if (selected) VaultPatina else VaultBorder), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(10.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(mode.label, color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(mode.description, color = VaultMuted, fontSize = 12.sp)
          }
          if (selected) Text("Active", color = VaultPatina, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        onClick = { onToggleDeepScrape(!settings.deepScrapeEnabled) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgFocused),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(10.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Deep Candidate Scrape Pool", color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Fetch 70 items per Archive.org pool instead of 45 (slower on low-end STBs).", color = VaultMuted, fontSize = 12.sp)
          }
          Text(
            if (settings.deepScrapeEnabled) "Enabled" else "Standard",
            color = if (settings.deepScrapeEnabled) VaultPatina else VaultMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }
    }

    item {
      Surface(
        onClick = { onToggleStreamProxy(!settings.useStreamBoosterProxy) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgFocused),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, VaultBorder), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(10.dp)),
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Stream Booster Proxy (Parallel Range Cache)", color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Resolves Archive.org redirects once and buffers parallel 512 KB read-ahead chunks in RAM for faster start & seeking.", color = VaultMuted, fontSize = 12.sp)
          }
          Text(
            if (settings.useStreamBoosterProxy) "Active" else "Off",
            color = if (settings.useStreamBoosterProxy) VaultPatina else VaultMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun TvChip(
  label: String,
  selected: Boolean,
  accentSecondary: Boolean = false,
  compact: Boolean = false,
  onClick: () -> Unit,
) {
  val selectedColor = if (accentSecondary) VaultPatina else VaultVermilion
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = if (selected) selectedColor.copy(alpha = 0.22f) else VaultBgSurface,
      focusedContainerColor = selectedColor,
      contentColor = if (selected) (if (accentSecondary) VaultPatina else VaultVermilionBright) else VaultIvory,
      focusedContentColor = if (accentSecondary && selected) VaultBgCanvas else Color.White,
    ),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, if (selected) selectedColor else VaultBorder), shape = RoundedCornerShape(999.dp)),
      focusedBorder = Border(BorderStroke(2.dp, VaultIvory), shape = RoundedCornerShape(999.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
  ) {
    Text(
      text = label,
      fontSize = if (compact) 12.sp else 13.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.padding(
        horizontal = if (compact) 11.dp else 14.dp,
        vertical = if (compact) 5.dp else 7.dp,
      ),
      maxLines = 1,
    )
  }
}

@Composable
private fun TvInlineInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
) {
  val focusReq = remember { FocusRequester() }
  val kb = LocalSoftwareKeyboardController.current
  var focused by remember { mutableStateOf(false) }

  Surface(
    onClick = {
      focusReq.requestFocus()
      kb?.show()
    },
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
    colors = ClickableSurfaceDefaults.colors(containerColor = VaultBgSurface, focusedContainerColor = VaultBgElevated),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, if (focused) VaultVermilionBright else VaultBorder), shape = RoundedCornerShape(8.dp)),
      focusedBorder = Border(BorderStroke(2.dp, VaultVermilionBright), shape = RoundedCornerShape(8.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
    modifier = modifier,
  ) {
    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = VaultIvory, fontSize = 14.sp),
        cursorBrush = SolidColor(VaultVermilionBright),
        modifier = Modifier
          .fillMaxWidth()
          .focusRequester(focusReq)
          .onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
          if (value.isEmpty()) Text(placeholder, color = VaultMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          inner()
        },
      )
    }
  }
}

private fun formatCompactCount(n: Long): String = when {
  n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
  n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
  else -> n.toString()
}

private val VaultPlaylistIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Playlist", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(3f, 10f); lineTo(14f, 10f); lineTo(14f, 12f); lineTo(3f, 12f); close()
      moveTo(3f, 6f); lineTo(14f, 6f); lineTo(14f, 8f); lineTo(3f, 8f); close()
      moveTo(3f, 14f); lineTo(10f, 14f); lineTo(10f, 16f); lineTo(3f, 16f); close()
      moveTo(16f, 13f); lineTo(16f, 21f); lineTo(22f, 17f); close()
    }
  }.build()
}

private val VaultBookmarkIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Bookmark", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(17f, 3f); lineTo(7f, 3f); curveTo(5.9f, 3f, 5f, 3.9f, 5f, 5f); lineTo(5f, 21f); lineTo(12f, 18f); lineTo(19f, 21f); lineTo(19f, 5f); curveTo(19f, 3.9f, 18.1f, 3f, 17f, 3f); close()
    }
  }.build()
}

private val VaultMicIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Mic", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(12f, 14f); curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f); lineTo(15f, 5f); curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f); curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f); lineTo(9f, 11f); curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f); close()
      moveTo(17f, 11f); curveTo(17f, 13.76f, 14.76f, 16f, 12f, 16f); curveTo(9.24f, 16f, 7f, 13.76f, 7f, 11f); lineTo(5f, 11f); curveTo(5f, 14.53f, 7.61f, 17.43f, 11f, 17.92f); lineTo(11f, 21f); lineTo(13f, 21f); lineTo(13f, 17.92f); curveTo(16.39f, 17.43f, 19f, 14.53f, 19f, 11f); lineTo(17f, 11f); close()
    }
  }.build()
}
