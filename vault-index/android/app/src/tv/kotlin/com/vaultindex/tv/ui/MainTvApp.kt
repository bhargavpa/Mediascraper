package com.vaultindex.tv.ui

import android.content.Context
import android.text.format.Formatter
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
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
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.vaultindex.tv.data.AppThemeMode
import com.vaultindex.tv.data.ArchiveFile
import com.vaultindex.tv.data.ArchiveItem
import com.vaultindex.tv.data.ArchiveRepository
import com.vaultindex.tv.data.AudioPassthroughMode
import com.vaultindex.tv.data.BucketTrack
import com.vaultindex.tv.data.FileCategory
import com.vaultindex.tv.data.FileSourceFilter
import com.vaultindex.tv.data.FolderAudioCodecFilter
import com.vaultindex.tv.data.FolderTypeFilter
import com.vaultindex.tv.data.MediaFolder
import com.vaultindex.tv.data.MediaScope
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.SearchCodecPreset
import com.vaultindex.tv.data.SearchEraFilter
import com.vaultindex.tv.data.SortMode
import com.vaultindex.tv.data.StreamProxyServer
import com.vaultindex.tv.data.VaultViewMode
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
import com.vaultindex.tv.ui.theme.VaultTvBorder
import com.vaultindex.tv.ui.theme.VaultTvCanvas
import com.vaultindex.tv.ui.theme.VaultTvCobalt
import com.vaultindex.tv.ui.theme.VaultTvCobaltBright
import com.vaultindex.tv.ui.theme.VaultTvColors
import com.vaultindex.tv.ui.theme.VaultTvCyan
import com.vaultindex.tv.ui.theme.VaultTvRail
import com.vaultindex.tv.ui.theme.VaultTvSurface
import com.vaultindex.tv.ui.theme.VaultTvSurfaceFocused
import com.vaultindex.tv.ui.theme.VaultTvSurfaceHigh
import com.vaultindex.tv.ui.theme.VaultVermilion
import com.vaultindex.tv.ui.theme.VaultVermilionBright
import java.util.Locale

private sealed interface PendingFolderAdd {
  data class Item(val item: ArchiveItem, val allPlayable: Boolean = true) : PendingFolderAdd
  data class Files(val item: ArchiveItem, val files: List<ArchiveFile>) : PendingFolderAdd
}

private data class TvLayoutSpec(
  val isCompact: Boolean,
  val isTiny: Boolean,
  val railWidth: Dp,
  val railCollapsedWidth: Dp,
  val gridColumns: Int,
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
  val tv = VaultTvColors
  var pendingFolderAdd by remember { mutableStateOf<PendingFolderAdd?>(null) }
  var showAdvancedFilters by remember { mutableStateOf(false) }

  BackHandler {
    when {
      pendingFolderAdd != null -> pendingFolderAdd = null
      showAdvancedFilters -> showAdvancedFilters = false
      ui.selectedItem != null -> viewModel.closeItemDetail()
      ui.navSection == TvNavSection.FOLDERS && ui.currentFolderId != null -> viewModel.navigateFolderUp()
      ui.navSection != TvNavSection.SEARCH -> viewModel.setSection(TvNavSection.SEARCH)
      else -> onExitApp()
    }
  }

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(tv.canvasAccent, tv.canvas, tv.canvasBottom),
          radius = 1600f,
        ),
      ),
  ) {
    val isTiny = maxWidth < 800.dp || maxHeight < 480.dp
    val isCompact = maxWidth < 1080.dp || maxHeight < 620.dp
    val layoutSpec = remember(maxWidth, maxHeight) {
      TvLayoutSpec(
        isCompact = isCompact,
        isTiny = isTiny,
        railWidth = when {
          isTiny -> 160.dp
          isCompact -> 186.dp
          else -> 212.dp
        },
        railCollapsedWidth = if (isTiny) 64.dp else 76.dp,
        gridColumns = when {
          isTiny -> 2
          isCompact -> 3
          else -> 4
        },
        contentPadH = if (isTiny) 14.dp else if (isCompact) 18.dp else 24.dp,
        contentPadV = if (isTiny) 10.dp else if (isCompact) 12.dp else 18.dp,
        thumbWidth = when {
          isTiny -> 104.dp
          isCompact -> 124.dp
          else -> 148.dp
        },
      )
    }

    val contentEntryFocus = remember { FocusRequester() }
    val railSelectedFocus = remember { FocusRequester() }
    val rootFocusManager = LocalFocusManager.current

    Row(
      modifier = Modifier
        .fillMaxSize()
        .focusProperties { canFocus = pendingFolderAdd == null && !showAdvancedFilters },
    ) {
      // Left TV Navigation Rail
      TvNavigationRail(
        current = ui.navSection,
        bucketTrackCount = ui.persisted.buckets.sumOf { it.tracks.size },
        folderCount = ui.persisted.folders.size,
        favoritesCount = ui.persisted.favorites.size,
        layoutSpec = layoutSpec,
        contentEntryFocus = contentEntryFocus,
        railSelectedFocus = railSelectedFocus,
        onSelect = { viewModel.setSection(it) },
      )

      // Main Content Area with display-proportional overscan-safe padding
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .onKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
              if (!rootFocusManager.moveFocus(FocusDirection.Left)) {
                runCatching { railSelectedFocus.requestFocus() }
              }
              true
            } else {
              false
            }
          }
          .padding(horizontal = layoutSpec.contentPadH, vertical = layoutSpec.contentPadV),
      ) {
        if (!ui.statusBanner.isNullOrBlank()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = if (isCompact) 8.dp else 10.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(tv.surfaceHigh)
              .border(1.dp, tv.accentBright.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
              .padding(horizontal = 14.dp, vertical = 7.dp),
          ) {
            Text(text = ui.statusBanner.orEmpty(), color = tv.textPrimary, fontSize = if (isCompact) 12.sp else 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }

        if (ui.selectedItem != null) {
          ItemDetailScreen(
            item = ui.selectedItem!!,
            ui = ui,
            context = context,
            layoutSpec = layoutSpec,
            contentEntryFocus = contentEntryFocus,
            onBack = { viewModel.closeItemDetail() },
            onSelectCategory = { viewModel.setFileCategoryFilter(it) },
            onPlayBest = { eng -> viewModel.playBestForItem(context, ui.selectedItem!!, eng) },
            onPlayFile = { f, eng -> viewModel.playFile(context, f, ui.selectedItem!!.title, eng) },
            onAddFileToBucket = { f -> viewModel.addFileToActiveBucket(f, ui.selectedItem!!) },
            onAddAllPlayable = { viewModel.addAllPlayableToActiveBucket(ui.selectedItem!!) },
            onAddFileToFolder = { f -> pendingFolderAdd = PendingFolderAdd.Files(ui.selectedItem!!, listOf(f)) },
            onAddFilesToFolder = { files -> pendingFolderAdd = PendingFolderAdd.Files(ui.selectedItem!!, files) },
            onToggleFavorite = { viewModel.toggleFavorite(ui.selectedItem!!) },
          )
        } else {
          when (ui.navSection) {
            TvNavSection.SEARCH -> SearchAndRankScreen(
              ui = ui,
              context = context,
              layoutSpec = layoutSpec,
              contentEntryFocus = contentEntryFocus,
              onQueryChange = { viewModel.updateQuery(it) },
              onSearch = { viewModel.runSearch(it) },
              onRunPresetSearch = { scope, codec, query ->
                viewModel.setScope(scope)
                viewModel.setCodecPreset(codec)
                viewModel.updateQuery(query)
                viewModel.runSearch(query)
              },
              onClearSearch = { viewModel.clearSearch() },
              onClearRecentSearches = { viewModel.clearRecentSearches() },
              onVoiceSearch = onVoiceSearch,
              onOpenAdvancedFilters = { showAdvancedFilters = true },
              onSelectViewMode = { viewModel.setViewMode(it) },
              onInspectItem = { viewModel.openItemDetail(it) },
              onQuickPlayBest = { viewModel.playBestForItem(context, it) },
              onQuickBucketAdd = { viewModel.quickAddItemBestToBucket(it) },
              onQuickFolderAdd = { pendingFolderAdd = PendingFolderAdd.Item(it, allPlayable = true) },
              onPrefetchItem = { viewModel.prefetchOnFocus(it) },
            )

            TvNavSection.BUCKETS -> BucketsScreen(
              ui = ui,
              context = context,
              layoutSpec = layoutSpec,
              contentEntryFocus = contentEntryFocus,
              onSelectBucket = { viewModel.selectBucket(it) },
              onCreateBucket = { viewModel.createBucket(it) },
              onSelectViewMode = { viewModel.setViewMode(it) },
              onPlayTrack = { idx, eng -> viewModel.playBucketTrack(context, idx, eng) },
              onMoveTrack = { tid, delta -> viewModel.moveBucketTrack(tid, delta) },
              onRemoveTrack = { tid -> viewModel.removeBucketTrack(tid) },
              onImportM3uUrl = { viewModel.importM3uFromUrl(it) },
              onExportM3u8 = {
                val file = viewModel.exportActiveBucketM3u8()
                onShareM3u8File(file.absolutePath)
              },
            )

            TvNavSection.FOLDERS -> FoldersScreen(
              ui = ui,
              layoutSpec = layoutSpec,
              viewModel = viewModel,
              context = context,
              contentEntryFocus = contentEntryFocus,
              onShareM3u8File = onShareM3u8File,
            )

            TvNavSection.FAVORITES -> FavoritesScreen(
              favorites = ui.persisted.favorites,
              contentEntryFocus = contentEntryFocus,
              onInspect = { viewModel.openItemDetail(it) },
              onPlayBest = { viewModel.playBestForItem(context, it) },
              onRemove = { viewModel.toggleFavorite(it) },
            )

            TvNavSection.SETTINGS -> SettingsScreen(
              ui = ui,
              context = context,
              contentEntryFocus = contentEntryFocus,
              onSelectThemeMode = { tm -> viewModel.updateSettings { it.copy(themeMode = tm) } },
              onSelectPlayer = { eng -> viewModel.updateSettings { it.copy(defaultPlayer = eng) } },
              onSelectPassthrough = { mode -> viewModel.updateSettings { it.copy(passthroughMode = mode) } },
              onSelectViewMode = { viewModel.setViewMode(it) },
              onToggleDeepScrape = { enabled -> viewModel.updateSettings { it.copy(deepScrapeEnabled = enabled) } },
              onToggleStreamProxy = { enabled -> viewModel.updateSettings { it.copy(useStreamBoosterProxy = enabled) } },
              onExportBackup = { viewModel.exportVaultBackup() },
              onImportBackup = { viewModel.importVaultBackup() },
            )
          }
        }
      }
    }

    if (showAdvancedFilters) {
      TvAdvancedSearchDrawer(
        ui = ui,
        onDismiss = { showAdvancedFilters = false },
        onApply = { scope, sort, codec, era, deepScrape ->
          viewModel.setScope(scope)
          viewModel.setSort(sort)
          viewModel.setCodecPreset(codec)
          viewModel.setEraFilter(era)
          if (ui.persisted.settings.deepScrapeEnabled != deepScrape) {
            viewModel.updateSettings { it.copy(deepScrapeEnabled = deepScrape) }
          }
          showAdvancedFilters = false
          viewModel.runSearch(ui.query)
        },
        onReset = {
          viewModel.resetSearchFilters()
          if (ui.persisted.settings.deepScrapeEnabled) {
            viewModel.updateSettings { it.copy(deepScrapeEnabled = false) }
          }
        },
      )
    }

    pendingFolderAdd?.let { pending ->
      TvFolderPickerDialog(
        pending = pending,
        viewModel = viewModel,
        ui = ui,
        onDismiss = { pendingFolderAdd = null },
        onConfirmFolder = { folderId, allPlayableItem, createAlbumSubfolder ->
          when (pending) {
            is PendingFolderAdd.Item -> viewModel.quickAddItemBestToFolder(
              pending.item,
              folderId,
              includeAllPlayable = allPlayableItem,
              createAlbumSubfolder = createAlbumSubfolder,
            )
            is PendingFolderAdd.Files -> viewModel.addFilesToFolder(pending.files, pending.item, folderId)
          }
          pendingFolderAdd = null
        },
      )
    }
  }
}

@Composable
private fun TvNavigationRail(
  current: TvNavSection,
  bucketTrackCount: Int,
  folderCount: Int,
  favoritesCount: Int,
  layoutSpec: TvLayoutSpec,
  contentEntryFocus: FocusRequester,
  railSelectedFocus: FocusRequester,
  onSelect: (TvNavSection) -> Unit,
) {
  val tv = VaultTvColors
  val focusManager = LocalFocusManager.current
  var railHasFocus by remember { mutableStateOf(false) }
  val expanded = railHasFocus
  val railWidth by animateDpAsState(
    targetValue = if (expanded) layoutSpec.railWidth else layoutSpec.railCollapsedWidth,
    label = "railWidth",
  )

  Column(
    modifier = Modifier
      .width(railWidth)
      .fillMaxHeight()
      .background(tv.rail)
      .border(BorderStroke(1.dp, tv.border))
      .onFocusChanged { railHasFocus = it.hasFocus }
      .onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
          if (!focusManager.moveFocus(FocusDirection.Right)) {
            runCatching { contentEntryFocus.requestFocus() }
          }
          true
        } else {
          false
        }
      }
      .padding(
        horizontal = if (expanded) (if (layoutSpec.isCompact) 10.dp else 14.dp) else 10.dp,
        vertical = layoutSpec.contentPadV,
      ),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 10.dp),
  ) {
    Column(modifier = Modifier.padding(horizontal = if (expanded) 6.dp else 4.dp, vertical = 4.dp)) {
      if (expanded) {
        Text(
          text = "VaultIndex",
          fontFamily = FontFamily.Serif,
          fontSize = if (layoutSpec.isTiny) 20.sp else if (layoutSpec.isCompact) 22.sp else 25.sp,
          color = tv.textPrimary,
          maxLines = 1,
        )
        Text(
          text = "Archive.org TV",
          fontSize = if (layoutSpec.isCompact) 11.sp else 12.sp,
          color = tv.accentBright,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
        )
      } else {
        Box(
          modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tv.accent),
          contentAlignment = Alignment.Center,
        ) {
          Text("VI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
      }
    }

    Spacer(modifier = Modifier.height(if (layoutSpec.isCompact) 2.dp else 6.dp))

    TvNavItem(
      label = "Search & Rank",
      icon = Icons.Default.Search,
      selected = current == TvNavSection.SEARCH,
      expanded = expanded,
      compact = layoutSpec.isCompact,
      modifier = if (current == TvNavSection.SEARCH) Modifier.focusRequester(railSelectedFocus) else Modifier,
      onClick = { onSelect(TvNavSection.SEARCH) },
    )
    TvNavItem(
      label = "Buckets ($bucketTrackCount)",
      icon = VaultPlaylistIcon,
      selected = current == TvNavSection.BUCKETS,
      expanded = expanded,
      compact = layoutSpec.isCompact,
      modifier = if (current == TvNavSection.BUCKETS) Modifier.focusRequester(railSelectedFocus) else Modifier,
      onClick = { onSelect(TvNavSection.BUCKETS) },
    )
    TvNavItem(
      label = "Folders ($folderCount)",
      icon = VaultFolderIcon,
      selected = current == TvNavSection.FOLDERS,
      expanded = expanded,
      compact = layoutSpec.isCompact,
      modifier = if (current == TvNavSection.FOLDERS) Modifier.focusRequester(railSelectedFocus) else Modifier,
      onClick = { onSelect(TvNavSection.FOLDERS) },
    )
    TvNavItem(
      label = "Favorites ($favoritesCount)",
      icon = VaultBookmarkIcon,
      selected = current == TvNavSection.FAVORITES,
      expanded = expanded,
      compact = layoutSpec.isCompact,
      modifier = if (current == TvNavSection.FAVORITES) Modifier.focusRequester(railSelectedFocus) else Modifier,
      onClick = { onSelect(TvNavSection.FAVORITES) },
    )
    TvNavItem(
      label = "Players & Theme",
      icon = Icons.Default.Settings,
      selected = current == TvNavSection.SETTINGS,
      expanded = expanded,
      compact = layoutSpec.isCompact,
      modifier = if (current == TvNavSection.SETTINGS) Modifier.focusRequester(railSelectedFocus) else Modifier,
      onClick = { onSelect(TvNavSection.SETTINGS) },
    )

    Spacer(modifier = Modifier.weight(1f))

    if (expanded) {
      Text(
        text = "D-Pad / OK / Back\nVoice Mic & Media Keys",
        fontSize = if (layoutSpec.isCompact) 11.sp else 12.sp,
        lineHeight = if (layoutSpec.isCompact) 14.sp else 16.sp,
        color = tv.textMuted,
        modifier = Modifier.padding(horizontal = 6.dp),
      )
    }
  }
}

@Composable
private fun TvNavItem(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  expanded: Boolean,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tv = VaultTvColors
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = if (selected) tv.accent.copy(alpha = if (tv.isDark) 0.24f else 0.14f) else Color.Transparent,
      focusedContainerColor = tv.accent,
      contentColor = if (selected) tv.textPrimary else tv.textMuted,
      focusedContentColor = Color.White,
    ),
    border = ClickableSurfaceDefaults.border(
      border = if (selected) Border(BorderStroke(1.dp, tv.accentBright.copy(alpha = 0.7f)), shape = RoundedCornerShape(12.dp)) else Border.None,
      focusedBorder = Border(BorderStroke(2.dp, tv.focusRing), shape = RoundedCornerShape(12.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = if (expanded) (if (compact) 10.dp else 12.dp) else 0.dp, vertical = if (compact) 10.dp else 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = if (expanded) Arrangement.spacedBy(if (compact) 8.dp else 10.dp) else Arrangement.Center,
    ) {
      Icon(icon, contentDescription = label, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
      if (expanded) {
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
}

private data class SearchIntentPreset(
  val title: String,
  val subtitle: String,
  val badge: String,
  val accentColor: Color,
  val scope: MediaScope,
  val codec: SearchCodecPreset,
  val query: String,
  val focusInputOnly: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchAndRankScreen(
  ui: TvUiState,
  context: Context,
  layoutSpec: TvLayoutSpec,
  contentEntryFocus: FocusRequester,
  onQueryChange: (String) -> Unit,
  onSearch: (String) -> Unit,
  onRunPresetSearch: (MediaScope, SearchCodecPreset, String) -> Unit,
  onClearSearch: () -> Unit,
  onClearRecentSearches: () -> Unit,
  onVoiceSearch: () -> Unit,
  onOpenAdvancedFilters: () -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onInspectItem: (ArchiveItem) -> Unit,
  onQuickPlayBest: (ArchiveItem) -> Unit,
  onQuickBucketAdd: (ArchiveItem) -> Unit,
  onQuickFolderAdd: (ArchiveItem) -> Unit,
  onPrefetchItem: (ArchiveItem) -> Unit,
) {
  val tv = VaultTvColors
  val searchFieldFocus = remember { FocusRequester() }
  val searchButtonFocus = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  var editingQuery by remember { mutableStateOf(false) }
  var fieldHadFocus by remember(editingQuery) { mutableStateOf(false) }
  var inputFocused by remember { mutableStateOf(false) }
  var pendingFocusResults by remember { mutableStateOf(false) }
  val viewMode = ui.persisted.settings.viewMode
  var focusedItem by remember(ui.results) { mutableStateOf(ui.results.firstOrNull()) }
  var focusedRank by remember(ui.results) { mutableStateOf(1) }
  val isIdleHome = !ui.hasSearched && ui.results.isEmpty() && !ui.searching && ui.searchError == null
  val activeFilters = ui.activeSearchFilterCount + (if (ui.persisted.settings.deepScrapeEnabled) 1 else 0)
  val filterLabel = if (activeFilters > 0) "Filters · $activeFilters" else "Advanced Filters"

  LaunchedEffect(editingQuery) {
    if (editingQuery) {
      runCatching { searchFieldFocus.requestFocus() }
      keyboardController?.show()
    }
  }
  BackHandler(enabled = editingQuery) {
    editingQuery = false
    keyboardController?.hide()
    runCatching { searchButtonFocus.requestFocus() }
  }

  @Composable
  fun SearchCommandRow(prominent: Boolean) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        onClick = { editingQuery = true },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(if (prominent) 14.dp else 12.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = if (prominent) tv.surfaceHigh else tv.surface,
          focusedContainerColor = tv.surfaceFocused,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(
            BorderStroke(if (inputFocused || editingQuery) 2.dp else 1.2.dp, if (inputFocused || editingQuery) tv.accentBright else tv.border),
            shape = RoundedCornerShape(if (prominent) 14.dp else 12.dp),
          ),
          focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(if (prominent) 14.dp else 12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        modifier = Modifier
          .weight(1f)
          .focusRequester(contentEntryFocus),
      ) {
        Row(
          modifier = Modifier.padding(
            horizontal = if (layoutSpec.isCompact) 12.dp else if (prominent) 18.dp else 14.dp,
            vertical = if (layoutSpec.isCompact) (if (prominent) 12.dp else 9.dp) else (if (prominent) 14.dp else 11.dp),
          ),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            Icons.Default.Search,
            contentDescription = null,
            tint = tv.accentBright,
            modifier = Modifier.size(if (prominent) 22.dp else 18.dp),
          )
          BasicTextField(
            value = ui.query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(
              color = tv.textPrimary,
              fontSize = if (layoutSpec.isCompact) (if (prominent) 15.sp else 14.sp) else (if (prominent) 17.sp else 15.sp),
            ),
            cursorBrush = SolidColor(tv.accentBright),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
              editingQuery = false
              keyboardController?.hide()
              pendingFocusResults = true
              onSearch(ui.query)
              runCatching { searchButtonFocus.requestFocus() }
            }),
            modifier = Modifier
              .weight(1f)
              .focusProperties { canFocus = editingQuery }
              .focusRequester(searchFieldFocus)
              .onFocusChanged {
                inputFocused = it.isFocused
                if (it.isFocused) {
                  fieldHadFocus = true
                } else if (fieldHadFocus && editingQuery) {
                  editingQuery = false
                  keyboardController?.hide()
                }
              }
              .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER) {
                  editingQuery = false
                  keyboardController?.hide()
                  pendingFocusResults = true
                  onSearch(ui.query)
                  runCatching { searchButtonFocus.requestFocus() }
                  true
                } else {
                  false
                }
              },
            decorationBox = { inner ->
              if (ui.query.isEmpty()) {
                Text(
                  text = "Press OK to type · Search Atmos 5.1, DTS, FLAC concerts, or URL…",
                  color = tv.textMuted,
                  fontSize = if (layoutSpec.isCompact) 13.sp else (if (prominent) 15.sp else 14.sp),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              inner()
            },
          )
        }
      }

      if (ui.query.isNotBlank() || ui.hasSearched || ui.results.isNotEmpty()) {
        OutlinedButton(
          onClick = onClearSearch,
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) {
          Text(if (ui.query.isBlank()) "Home" else "Clear", maxLines = 1)
        }
      }

      OutlinedButton(
        onClick = onVoiceSearch,
        colors = vaultOutlinedButtonColors(),
        border = vaultOutlinedButtonBorder(),
      ) {
        Icon(VaultMicIcon, contentDescription = "Voice search", modifier = Modifier.size(16.dp))
        if (!layoutSpec.isTiny) {
          Spacer(modifier = Modifier.width(6.dp))
          Text("Voice", maxLines = 1)
        }
      }

      Button(
        onClick = {
          keyboardController?.hide()
          pendingFocusResults = true
          onSearch(ui.query)
        },
        colors = vaultPrimaryButtonColors(),
        border = vaultPrimaryButtonBorder(),
        modifier = Modifier.focusRequester(searchButtonFocus),
      ) {
        Text(
          text = if (ui.searching) "Searching…" else "Search",
          maxLines = 1,
        )
      }

      TvChip(
        label = if (prominent || layoutSpec.isCompact) filterLabel else if (activeFilters > 0) "Filters · $activeFilters" else "Filters",
        selected = activeFilters > 0,
        accentSecondary = true,
        compact = layoutSpec.isCompact,
        onClick = {
          editingQuery = false
          focusManager.clearFocus(force = true)
          keyboardController?.hide()
          onOpenAdvancedFilters()
        },
      )
    }
  }

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 10.dp else 12.dp),
  ) {
    if (isIdleHome) {
      // PRIMARY FOCUS: Hero Search Command Center (zero idle filter clutter)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(18.dp))
          .background(
            Brush.linearGradient(
              colors = listOf(tv.surfaceHigh, tv.surface),
            ),
          )
          .border(1.2.dp, tv.border, RoundedCornerShape(18.dp))
          .padding(
            horizontal = if (layoutSpec.isCompact) 18.dp else 24.dp,
            vertical = if (layoutSpec.isCompact) 16.dp else 20.dp,
          ),
        verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 10.dp else 12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = "ARCHIVE.ORG RUST SEARCH ENGINE",
              color = tv.accentBright,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.sp,
            )
            Text(
              text = "Find Multi-Channel Movies, Concerts & Lossless Audio",
              fontFamily = FontFamily.Serif,
              color = tv.textPrimary,
              fontSize = if (layoutSpec.isTiny) 20.sp else if (layoutSpec.isCompact) 22.sp else 26.sp,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Search anything across Archive.org, use Voice Mic, or open Advanced Filters for codec, era & ranking options.",
              color = tv.textMuted,
              fontSize = if (layoutSpec.isCompact) 12.sp else 13.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (activeFilters > 0) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(tv.accentSecondary.copy(alpha = 0.20f))
                .border(1.dp, tv.accentSecondary, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
              Text(
                text = "${ui.scope.label} · ${ui.codecPreset.label} · ${ui.eraFilter.label}",
                color = tv.accentSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }
        }

        SearchCommandRow(prominent = true)
      }

      // SECONDARY FOCUS: What You Can Search (Visual Intent Cards)
      val presets = remember(tv.accent, tv.accentBright, tv.accentSecondary, tv.positive, tv.amber) {
        listOf(
          SearchIntentPreset(
            title = "Dolby Atmos & 5.1 Video",
            subtitle = "Movies & concert rips with DD+ / AC3 multi-channel audio",
            badge = "5.1 / ATMOS",
            accentColor = tv.accentBright,
            scope = MediaScope.MOVIES,
            codec = SearchCodecPreset.SURROUND,
            query = "Atmos 5.1",
          ),
          SearchIntentPreset(
            title = "DTS / DTS-HD & Blu-ray",
            subtitle = "High-bitrate MKV masters & full HD/UHD archives",
            badge = "UHD / MKV",
            accentColor = tv.accentSecondary,
            scope = MediaScope.MOVIES,
            codec = SearchCodecPreset.UHD_MKV,
            query = "DTS BluRay",
          ),
          SearchIntentPreset(
            title = "24-Bit FLAC & Lossless",
            subtitle = "Surround FLAC/WAV/PCM concerts & audiophile albums",
            badge = "LOSSLESS",
            accentColor = tv.positive,
            scope = MediaScope.AUDIO,
            codec = SearchCodecPreset.LOSSLESS,
            query = "FLAC 5.1",
          ),
          SearchIntentPreset(
            title = "Regional Video Songs",
            subtitle = "Telugu, Hindi, Tamil & Kannada 5.1 surround collections",
            badge = "REGIONAL",
            accentColor = tv.amber,
            scope = MediaScope.MOVIES,
            codec = SearchCodecPreset.SURROUND,
            query = "video song 5.1",
          ),
          SearchIntentPreset(
            title = "Paste Archive URL / ID",
            subtitle = "Jump straight into archive.org/details/... or an item ID",
            badge = "DIRECT",
            accentColor = tv.accent,
            scope = MediaScope.ALL,
            codec = SearchCodecPreset.ANY,
            query = "",
            focusInputOnly = true,
          ),
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "What You Can Search",
            color = tv.textPrimary,
            fontSize = if (layoutSpec.isCompact) 15.sp else 17.sp,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Select a preset to search immediately, or open Advanced Filters above",
            color = tv.textMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val presetListState = rememberLazyListState()
        val presetEntryFocus = remember { FocusRequester() }
        val presetEntryKey = rememberLazyListEntryFocusKey(presetListState) ?: presets.firstOrNull()?.title

        LazyRow(
          state = presetListState,
          modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
              if (it.isFocused && presets.isNotEmpty()) {
                runCatching { presetEntryFocus.requestFocus() }
              }
            },
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
        ) {
          itemsIndexed(presets, key = { _, preset -> preset.title }) { _, preset ->
            Surface(
              onClick = {
                if (preset.focusInputOnly) {
                  editingQuery = true
                } else {
                  pendingFocusResults = true
                  onRunPresetSearch(preset.scope, preset.codec, preset.query)
                }
              },
              shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
              colors = ClickableSurfaceDefaults.colors(
                containerColor = tv.surface,
                focusedContainerColor = tv.surfaceFocused,
              ),
              border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(14.dp)),
                focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(14.dp)),
              ),
              scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
              modifier = Modifier
                .width(if (layoutSpec.isCompact) 224.dp else 252.dp)
                .height(if (layoutSpec.isCompact) 118.dp else 132.dp)
                .then(if (preset.title == presetEntryKey) Modifier.focusRequester(presetEntryFocus) else Modifier),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(if (layoutSpec.isCompact) 12.dp else 14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
              ) {
                Box(
                  modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(preset.accentColor.copy(alpha = if (tv.isDark) 0.22f else 0.14f))
                    .border(1.dp, preset.accentColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                  Text(
                    text = preset.badge,
                    color = preset.accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    text = preset.title,
                    color = tv.textPrimary,
                    fontSize = if (layoutSpec.isCompact) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = preset.subtitle,
                    color = tv.textMuted,
                    fontSize = if (layoutSpec.isCompact) 11.sp else 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        if (ui.persisted.recentSearches.isNotEmpty()) {
          Spacer(modifier = Modifier.height(2.dp))
          val recentState = rememberLazyListState()
          val recentEntryFocus = remember { FocusRequester() }
          val recentItems = remember(ui.persisted.recentSearches) { ui.persisted.recentSearches.take(8) }
          val recentEntryKey = rememberLazyListEntryFocusKey(recentState, "recent_hdr")
            ?: recentItems.firstOrNull()?.let { "recent_0_$it" }
            ?: "recent_clear"
          LazyRow(
            state = recentState,
            modifier = Modifier
              .fillMaxWidth()
              .onFocusChanged {
                if (it.isFocused) {
                  runCatching { recentEntryFocus.requestFocus() }
                }
              },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
          ) {
            item(key = "recent_hdr") {
              Text(
                text = "Recent:",
                color = tv.textMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
            itemsIndexed(recentItems, key = { idx, q -> "recent_${idx}_$q" }) { idx, recentQuery ->
              val key = "recent_${idx}_$recentQuery"
              Box(modifier = if (key == recentEntryKey) Modifier.focusRequester(recentEntryFocus) else Modifier) {
                TvChip(
                  label = recentQuery,
                  selected = false,
                  compact = true,
                  onClick = {
                    pendingFocusResults = true
                    onQueryChange(recentQuery)
                    onSearch(recentQuery)
                  },
                )
              }
            }
            item(key = "recent_clear") {
              Box(modifier = if ("recent_clear" == recentEntryKey) Modifier.focusRequester(recentEntryFocus) else Modifier) {
                TvChip(
                  label = "Clear History",
                  selected = false,
                  accentSecondary = true,
                  compact = true,
                  onClick = onClearRecentSearches,
                )
              }
            }
          }
        }
      }
    } else {
      // RESULTS / ACTIVE SEARCH VIEW
      SearchCommandRow(prominent = false)

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        TvViewModeBar(
          current = viewMode,
          compact = true,
          onSelect = onSelectViewMode,
        )
        Text(
          text = buildString {
            append(ui.scope.label)
            if (ui.codecPreset != SearchCodecPreset.ANY) append(" · ${ui.codecPreset.label}")
            if (ui.eraFilter != SearchEraFilter.ALL) append(" · ${ui.eraFilter.label}")
            append(" · ${ui.sortMode.label}")
            if (ui.results.isNotEmpty()) {
              append(" · ${ui.results.size} ranked (${ui.latencyMs}ms)")
            }
          },
          color = tv.textMuted,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      when {
        ui.searching && ui.results.isEmpty() -> {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Querying Archive.org pools and ranking in Rust…", color = tv.textMuted, fontSize = 16.sp)
          }
        }
        ui.searchError != null -> {
          LaunchedEffect(pendingFocusResults, ui.searchError) {
            if (pendingFocusResults) {
              pendingFocusResults = false
              runCatching { contentEntryFocus.requestFocus() }
            }
          }
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Search error: ${ui.searchError}", color = VaultVermilionBright, fontSize = 16.sp)
          }
        }
        ui.results.isEmpty() -> {
          LaunchedEffect(pendingFocusResults, ui.searching, ui.results.size) {
            if (pendingFocusResults && !ui.searching) {
              pendingFocusResults = false
              runCatching { contentEntryFocus.requestFocus() }
            }
          }
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "No items matched \"${ui.query.ifBlank { "current filters" }}\". Try broader keywords or adjust Advanced Filters.",
                color = tv.textMuted,
                fontSize = 16.sp,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                  onClick = onOpenAdvancedFilters,
                  colors = vaultOutlinedButtonColors(),
                  border = vaultOutlinedButtonBorder(),
                ) {
                  Text("Open Advanced Filters")
                }
                OutlinedButton(
                  onClick = onClearSearch,
                  colors = vaultOutlinedButtonColors(),
                  border = vaultOutlinedButtonBorder(),
                ) {
                  Text("Back to Home")
                }
              }
            }
          }
        }
        else -> {
          val spotItem = focusedItem ?: ui.results.first()
          SearchHeroSpotlight(
            rank = focusedRank,
            item = spotItem,
            context = context,
            showActions = viewMode == VaultViewMode.GRID,
            onPlayBest = { onQuickPlayBest(spotItem) },
            onAddBucket = { onQuickBucketAdd(spotItem) },
            onAddFolder = { onQuickFolderAdd(spotItem) },
            onInspect = { onInspectItem(spotItem) },
          )

          if (viewMode == VaultViewMode.GRID) {
            val gridState = rememberLazyGridState()
            val gridEntryFocus = remember { FocusRequester() }
            val gridEntryKey = rememberLazyGridEntryFocusKey(gridState) ?: ui.results.firstOrNull()?.identifier
            LaunchedEffect(pendingFocusResults, ui.searching, ui.results) {
              if (pendingFocusResults && !ui.searching && ui.results.isNotEmpty()) {
                pendingFocusResults = false
                runCatching { gridEntryFocus.requestFocus() }
              }
            }
            LazyVerticalGrid(
              columns = GridCells.Fixed(layoutSpec.gridColumns),
              state = gridState,
              modifier = Modifier
                .fillMaxSize()
                .onFocusChanged {
                  if (it.isFocused && ui.results.isNotEmpty()) {
                    runCatching { gridEntryFocus.requestFocus() }
                  }
                },
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
            ) {
              gridItemsIndexed(ui.results, key = { _, item -> item.identifier }) { index, item ->
                ArchiveResultTvGridTile(
                  rank = index + 1,
                  item = item,
                  context = context,
                  surfaceModifier = if (item.identifier == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
                  onFocused = {
                    focusedItem = item
                    focusedRank = index + 1
                    onPrefetchItem(item)
                  },
                  onInspect = { onInspectItem(item) },
                )
              }
            }
          } else {
            val resultsListState = rememberLazyListState()
            val resultsEntryFocus = remember { FocusRequester() }
            val resultsEntryKey = rememberLazyListEntryFocusKey(resultsListState) ?: ui.results.firstOrNull()?.identifier
            LaunchedEffect(pendingFocusResults, ui.searching, ui.results) {
              if (pendingFocusResults && !ui.searching && ui.results.isNotEmpty()) {
                pendingFocusResults = false
                runCatching { resultsEntryFocus.requestFocus() }
              }
            }
            LazyColumn(
              state = resultsListState,
              modifier = Modifier
                .fillMaxSize()
                .onFocusChanged {
                  if (it.isFocused && ui.results.isNotEmpty()) {
                    runCatching { resultsEntryFocus.requestFocus() }
                  }
                },
              verticalArrangement = Arrangement.spacedBy(if (viewMode == VaultViewMode.LIST) 8.dp else 11.dp),
              contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
            ) {
              itemsIndexed(ui.results, key = { _, item -> item.identifier }, contentType = { _, _ -> viewMode.name }) { index, item ->
                val rowEntryMod = if (item.identifier == resultsEntryKey) Modifier.focusRequester(resultsEntryFocus) else Modifier
                if (viewMode == VaultViewMode.LIST) {
                  ArchiveResultTvCompactRow(
                    rank = index + 1,
                    item = item,
                    context = context,
                    surfaceModifier = rowEntryMod,
                    onFocused = {
                      focusedItem = item
                      focusedRank = index + 1
                      onPrefetchItem(item)
                    },
                    onInspect = { onInspectItem(item) },
                    onPlayBest = { onQuickPlayBest(item) },
                    onAddBucket = { onQuickBucketAdd(item) },
                    onAddFolder = { onQuickFolderAdd(item) },
                  )
                } else {
                  ArchiveResultTvCard(
                    rank = index + 1,
                    item = item,
                    context = context,
                    layoutSpec = layoutSpec,
                    surfaceModifier = rowEntryMod,
                    onFocused = {
                      focusedItem = item
                      focusedRank = index + 1
                      onPrefetchItem(item)
                    },
                    onInspect = { onInspectItem(item) },
                    onPlayBest = { onQuickPlayBest(item) },
                    onAddBucket = { onQuickBucketAdd(item) },
                    onAddFolder = { onQuickFolderAdd(item) },
                  )
                }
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
private fun TvAdvancedSearchDrawer(
  ui: TvUiState,
  onDismiss: () -> Unit,
  onApply: (MediaScope, SortMode, SearchCodecPreset, SearchEraFilter, Boolean) -> Unit,
  onReset: () -> Unit,
) {
  val tv = VaultTvColors
  val initialFocus = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  var draftScope by remember(ui.scope) { mutableStateOf(ui.scope) }
  var draftSort by remember(ui.sortMode) { mutableStateOf(ui.sortMode) }
  var draftCodec by remember(ui.codecPreset) { mutableStateOf(ui.codecPreset) }
  var draftEra by remember(ui.eraFilter) { mutableStateOf(ui.eraFilter) }
  var draftDeepScrape by remember(ui.persisted.settings.deepScrapeEnabled) {
    mutableStateOf(ui.persisted.settings.deepScrapeEnabled)
  }

  LaunchedEffect(Unit) {
    focusManager.clearFocus(force = true)
    keyboardController?.hide()
    runCatching { initialFocus.requestFocus() }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = tv.scrimAlpha))
      .focusable(false),
  ) {
    Box(
      modifier = Modifier
        .matchParentSize()
        .clickable(onClick = onDismiss)
        .focusable(false),
    )

    Column(
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .widthIn(min = 440.dp, max = 560.dp)
        .fillMaxHeight()
        .background(tv.rail)
        .border(1.5.dp, tv.border)
        .padding(horizontal = 20.dp, vertical = 18.dp)
        .focusGroup(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Advanced Search & Filters",
            fontFamily = FontFamily.Serif,
            color = tv.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Tune Archive.org pools, surround codecs, release era, and Rust rank sorting.",
            color = tv.textMuted,
            fontSize = 12.sp,
          )
        }
        OutlinedButton(
          onClick = onDismiss,
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) {
          Text("Close")
        }
      }

      val drawerListState = rememberLazyListState()
      val drawerEntryFocus = remember { FocusRequester() }
      val drawerEntryKey = rememberLazyListEntryFocusKey(drawerListState) ?: "sec_scope"
      LazyColumn(
        state = drawerListState,
        modifier = Modifier
          .weight(1f)
          .onFocusChanged {
            if (it.isFocused) {
              runCatching { drawerEntryFocus.requestFocus() }
            }
          },
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
      ) {
        item(key = "sec_scope") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Media Scope", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              MediaScope.entries.forEachIndexed { idx, scope ->
                val mod = Modifier
                  .then(if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier)
                  .then(if (idx == 0 && drawerEntryKey == "sec_scope") Modifier.focusRequester(drawerEntryFocus) else Modifier)
                Box(modifier = mod) {
                  TvChip(
                    label = scope.label,
                    selected = draftScope == scope,
                    compact = true,
                    onClick = { draftScope = scope },
                  )
                }
              }
            }
          }
        }

        item(key = "sec_codec") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Codec & Quality Boost", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SearchCodecPreset.entries.forEachIndexed { idx, preset ->
                Box(modifier = if (idx == 0 && drawerEntryKey == "sec_codec") Modifier.focusRequester(drawerEntryFocus) else Modifier) {
                  TvChip(
                    label = preset.label,
                    selected = draftCodec == preset,
                    accentSecondary = true,
                    compact = true,
                    onClick = { draftCodec = preset },
                  )
                }
              }
            }
          }
        }

        item(key = "sec_era") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Release Era", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SearchEraFilter.entries.forEachIndexed { idx, era ->
                Box(modifier = if (idx == 0 && drawerEntryKey == "sec_era") Modifier.focusRequester(drawerEntryFocus) else Modifier) {
                  TvChip(
                    label = era.label,
                    selected = draftEra == era,
                    compact = true,
                    onClick = { draftEra = era },
                  )
                }
              }
            }
          }
        }

        item(key = "sec_sort") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sort & Ranking Mode", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SortMode.entries.forEachIndexed { idx, sort ->
                Box(modifier = if (idx == 0 && drawerEntryKey == "sec_sort") Modifier.focusRequester(drawerEntryFocus) else Modifier) {
                  TvChip(
                    label = sort.label,
                    selected = draftSort == sort,
                    accentSecondary = true,
                    compact = true,
                    onClick = { draftSort = sort },
                  )
                }
              }
            }
          }
        }

        item(key = "sec_scrape") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Archive Scrape Depth", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(tv.surface)
                .border(1.dp, tv.border, RoundedCornerShape(12.dp))
                .padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Deep Multi-Pool Scrape", color = tv.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                  "Queries extra Archive.org pools when enabled",
                  color = tv.textMuted,
                  fontSize = 11.sp,
                )
              }
              Box(modifier = if (drawerEntryKey == "sec_scrape") Modifier.focusRequester(drawerEntryFocus) else Modifier) {
                TvChip(
                  label = if (draftDeepScrape) "ON" else "OFF",
                  selected = draftDeepScrape,
                  compact = true,
                  onClick = { draftDeepScrape = !draftDeepScrape },
                )
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = { onApply(draftScope, draftSort, draftCodec, draftEra, draftDeepScrape) },
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
          modifier = Modifier.weight(1f),
        ) {
          Text("Apply & Search")
        }
        OutlinedButton(
          onClick = {
            draftScope = MediaScope.ALL
            draftSort = SortMode.COMPOSITE
            draftCodec = SearchCodecPreset.ANY
            draftEra = SearchEraFilter.ALL
            draftDeepScrape = false
            onReset()
          },
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) {
          Text("Reset")
        }
      }
    }
  }
}

@Composable
private fun SearchHeroSpotlight(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  showActions: Boolean,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
  onInspect: () -> Unit,
) {
  val tv = VaultTvColors
  val metaLine = remember(item.identifier, item.mediatype, item.year, item.downloads, item.itemSize) {
    buildList {
      add(item.mediatype)
      if (item.year > 0) add(item.year.toString())
      if (item.creator.isNotBlank()) add(item.creator.take(28))
      add("${formatCompactCount(item.downloads)} dl")
      if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
    }.joinToString("  •  ")
  }
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(if (showActions) 136.dp else 94.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(tv.surface)
      .border(1.dp, tv.border, RoundedCornerShape(14.dp)),
  ) {
    val imgReq = remember(item.thumbnailUrl) {
      ImageRequest.Builder(context)
        .data(item.thumbnailUrl)
        .size(480, 270)
        .crossfade(false)
        .build()
    }
    AsyncImage(
      model = imgReq,
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .fillMaxHeight()
        .fillMaxWidth(0.42f),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            0.0f to tv.surface,
            0.55f to tv.surface.copy(alpha = 0.96f),
            0.82f to tv.surface.copy(alpha = 0.65f),
            1.0f to tv.surface.copy(alpha = 0.25f),
          ),
        ),
    )
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(tv.accent)
              .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text("#$rank", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(6.dp))
              .background(tv.surfaceHigh)
              .padding(horizontal = 8.dp, vertical = 2.dp),
          ) {
            Text(
              text = "Score ${String.format(Locale.US, "%.1f", item.score.total)}",
              color = tv.accentSecondary,
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          item.contentFormats.take(3).forEach { fmt ->
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(tv.positive.copy(alpha = 0.14f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
              Text(fmt, color = tv.positive, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
          }
        }
        Text(
          text = item.title,
          color = tv.textPrimary,
          fontSize = 17.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.fillMaxWidth(0.76f),
        )
        Text(
          text = metaLine,
          color = tv.textMuted,
          fontSize = 12.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (showActions) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Button(
            onClick = onPlayBest,
            colors = vaultPrimaryButtonColors(),
            border = vaultPrimaryButtonBorder(),
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Play Best", fontSize = 12.sp, maxLines = 1)
          }
          OutlinedButton(
            onClick = onAddBucket,
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("+ Bucket", fontSize = 12.sp, maxLines = 1) }
          OutlinedButton(
            onClick = onAddFolder,
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("+ Folder", fontSize = 12.sp, maxLines = 1) }
          OutlinedButton(
            onClick = onInspect,
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("Details & Files", fontSize = 12.sp, maxLines = 1) }
        }
      }
    }
  }
}

@Composable
private fun ArchiveResultTvGridTile(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  surfaceModifier: Modifier = Modifier,
  onFocused: () -> Unit,
  onInspect: () -> Unit,
) {
  val tv = VaultTvColors
  var tileFocused by remember { mutableStateOf(false) }
  Surface(
    onClick = onInspect,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = tv.surface,
      focusedContainerColor = tv.surfaceFocused,
    ),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(14.dp)),
      focusedBorder = Border(BorderStroke(3.dp, tv.focusRing), shape = RoundedCornerShape(14.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    modifier = Modifier
      .fillMaxWidth()
      .then(surfaceModifier)
      .onFocusChanged {
        tileFocused = it.isFocused
        if (it.isFocused) onFocused()
      },
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .background(tv.canvas),
      ) {
        val imgReq = remember(item.thumbnailUrl) {
          ImageRequest.Builder(context)
            .data(item.thumbnailUrl)
            .size(320, 180)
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
            .padding(7.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(if (tileFocused) tv.accent else Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
          Text("#$rank", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(7.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color.Black.copy(alpha = 0.82f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
          Text(
            text = String.format(Locale.US, "%.1f", item.score.total),
            color = VaultTvCyan,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = item.title,
          color = tv.textPrimary,
          fontSize = 14.sp,
          lineHeight = 18.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val topFmt = item.contentFormats.firstOrNull().orEmpty()
        Text(
          text = buildList {
            add(item.mediatype)
            if (item.year > 0) add(item.year.toString())
            if (topFmt.isNotEmpty()) add(topFmt)
          }.joinToString(" • "),
          color = if (tileFocused) tv.accentBright else tv.textMuted,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun ArchiveResultTvCompactRow(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  surfaceModifier: Modifier = Modifier,
  onFocused: () -> Unit,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
) {
  val tv = VaultTvColors
  var rowFocused by remember { mutableStateOf(false) }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      onClick = onInspect,
      shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
      colors = ClickableSurfaceDefaults.colors(
        containerColor = tv.surface,
        focusedContainerColor = tv.surfaceFocused,
      ),
      border = ClickableSurfaceDefaults.border(
        border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(10.dp)),
        focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
      ),
      scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
      modifier = Modifier
        .weight(1f)
        .then(surfaceModifier)
        .onFocusChanged {
          rowFocused = it.isFocused
          if (it.isFocused) onFocused()
        },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(if (rowFocused) tv.accent else tv.surfaceHigh)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
          Text("#$rank", color = if (rowFocused) Color.White else tv.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(item.title, color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          val meta = buildList {
            add(item.mediatype)
            if (item.year > 0) add(item.year.toString())
            if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
            if (item.contentFormats.isNotEmpty()) add(item.contentFormats.take(2).joinToString("/"))
          }.joinToString(" • ")
          Text(meta, color = tv.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(tv.surfaceHigh)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(String.format(Locale.US, "%.1f", item.score.total), color = tv.accentSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
      TvLogoButton(
        tooltip = "Play Best",
        variant = TvLogoVariant.PRIMARY,
        onClick = onPlayBest,
      ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
      TvLogoButton(
        tooltip = "+ Bucket",
        onClick = onAddBucket,
      ) { Icon(VaultBucketAddIcon, contentDescription = "+ Bucket", tint = tv.accentSecondary, modifier = Modifier.size(17.dp)) }
      TvLogoButton(
        tooltip = "+ Folder",
        onClick = onAddFolder,
      ) { Icon(VaultFolderIcon, contentDescription = "+ Folder", tint = tv.amber, modifier = Modifier.size(17.dp)) }
    }
  }
}

@Composable
private fun ArchiveResultTvCard(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  layoutSpec: TvLayoutSpec,
  surfaceModifier: Modifier = Modifier,
  onFocused: () -> Unit,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
) {
  val tv = VaultTvColors
  var cardFocused by remember { mutableStateOf(false) }
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      onClick = onInspect,
      shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
      colors = ClickableSurfaceDefaults.colors(
        containerColor = tv.surface,
        focusedContainerColor = tv.surfaceFocused,
      ),
      border = ClickableSurfaceDefaults.border(
        border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(12.dp)),
        focusedBorder = Border(BorderStroke(3.dp, tv.focusRing), shape = RoundedCornerShape(12.dp)),
      ),
      scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f),
      modifier = Modifier
        .weight(1f)
        .then(surfaceModifier)
        .onFocusChanged {
          cardFocused = it.isFocused
          if (it.isFocused) onFocused()
        },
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
            .background(tv.canvas),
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
              .background(if (cardFocused) tv.accent else Color.Black.copy(alpha = 0.85f))
              .padding(horizontal = 7.dp, vertical = 2.dp),
          ) {
            Text("#$rank", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
              color = tv.textPrimary,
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
                .background(tv.surfaceHigh)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Text(
                text = String.format(Locale.US, "%.1f", item.score.total),
                color = tv.accentSecondary,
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
            color = tv.textMuted,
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
                  .background(if (isHq) tv.positive.copy(alpha = 0.16f) else tv.surfaceHigh)
                  .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = fmt,
                  color = if (isHq) tv.positive else tv.textMuted,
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
            ScoreSegment("Format", item.score.quality, 25.0, tv.positive, Modifier.weight(1f))
            ScoreSegment("Trust", item.score.popularity, 30.0, tv.accentSecondary, Modifier.weight(1f))
          }
        }
      }
    }

    // Sibling action buttons so D-pad RIGHT navigates directly onto Play / + Bucket
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = onPlayBest,
        colors = vaultPrimaryButtonColors(),
        border = vaultPrimaryButtonBorder(),
      ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Play", fontSize = 13.sp)
      }
      OutlinedButton(
        onClick = onAddBucket,
        colors = vaultOutlinedButtonColors(),
        border = vaultOutlinedButtonBorder(),
      ) {
        Text("+ Bucket", fontSize = 13.sp)
      }
      OutlinedButton(
        onClick = onAddFolder,
        colors = vaultOutlinedButtonColors(),
        border = vaultOutlinedButtonBorder(),
      ) {
        Text("+ Folder", fontSize = 13.sp)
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
  val tv = VaultTvColors
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, fontSize = 11.sp, color = tv.textMuted)
      Text(String.format(Locale.US, "%.0f/%.0f", value, maxVal), fontSize = 11.sp, color = tv.textMuted)
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(4.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(tv.border.copy(alpha = 0.55f)),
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
  contentEntryFocus: FocusRequester,
  onBack: () -> Unit,
  onSelectCategory: (FileCategory?) -> Unit,
  onPlayBest: (PlayerEngine?) -> Unit,
  onPlayFile: (ArchiveFile, PlayerEngine?) -> Unit,
  onAddFileToBucket: (ArchiveFile) -> Unit,
  onAddAllPlayable: () -> Unit,
  onAddFileToFolder: (ArchiveFile) -> Unit,
  onAddFilesToFolder: (List<ArchiveFile>) -> Unit,
  onToggleFavorite: () -> Unit,
) {
  val tv = VaultTvColors
  val isFav = ui.persisted.favorites.any { it.identifier == item.identifier }
  val backFocus = remember { FocusRequester() }
  LaunchedEffect(item.identifier) { runCatching { backFocus.requestFocus() } }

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
  val visibleBatchFiles = remember(visibleFiles) {
    val mediaOnly = visibleFiles.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true)
    }
    mediaOnly.ifEmpty { visibleFiles }
  }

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
      OutlinedButton(
        onClick = onBack,
        colors = vaultOutlinedButtonColors(),
        border = vaultOutlinedButtonBorder(),
        modifier = Modifier
          .focusRequester(backFocus)
          .focusRequester(contentEntryFocus),
      ) {
        Text("Back", maxLines = 1)
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = item.title,
          fontSize = if (layoutSpec.isCompact) 18.sp else 22.sp,
          fontWeight = FontWeight.Bold,
          color = tv.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${item.identifier}  •  ${item.mediatype}  •  Score ${item.score.total}",
          fontSize = 12.sp,
          color = tv.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (!layoutSpec.isCompact) {
        Button(
          onClick = { onPlayBest(null) },
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})", maxLines = 1)
        }
        OutlinedButton(onClick = onAddAllPlayable, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) {
          Text("+ All Playable to Bucket", maxLines = 1)
        }
        OutlinedButton(
          onClick = { if (visibleBatchFiles.isNotEmpty()) onAddFilesToFolder(visibleBatchFiles) },
          enabled = visibleBatchFiles.isNotEmpty(),
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("+ All to Folder (${visibleBatchFiles.size})", maxLines = 1) }
        OutlinedButton(onClick = onToggleFavorite, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) {
          Text(if (isFav) "Saved ★" else "Favorite", maxLines = 1)
        }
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
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})", maxLines = 1)
        }
        OutlinedButton(onClick = onAddAllPlayable, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) {
          Text("+ All Playable", maxLines = 1)
        }
        OutlinedButton(
          onClick = { if (visibleBatchFiles.isNotEmpty()) onAddFilesToFolder(visibleBatchFiles) },
          enabled = visibleBatchFiles.isNotEmpty(),
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("+ All→Folder (${visibleBatchFiles.size})", maxLines = 1) }
        OutlinedButton(onClick = onToggleFavorite, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) {
          Text(if (isFav) "Saved ★" else "Favorite", maxLines = 1)
        }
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
        color = tv.textMuted,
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
          color = tv.textMuted,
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
        Text("Scraping all files from archive.org/metadata/${item.identifier}…", color = tv.textMuted, fontSize = 16.sp)
      }
      ui.filesError != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Failed scraping files: ${ui.filesError}", color = VaultVermilionBright, fontSize = 16.sp)
      }
      else -> {
        val filesListState = rememberLazyListState()
        val filesEntryFocus = remember { FocusRequester() }
        val filesEntryKey = rememberLazyListEntryFocusKey(filesListState) ?: visibleFiles.firstOrNull()?.name
        var focusedFileAction by remember { mutableStateOf("") }
        if (visibleFiles.isNotEmpty()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Files (${visibleFiles.size})",
              color = tv.positive,
              fontSize = 12.sp,
              fontWeight = FontWeight.SemiBold,
            )
            if (focusedFileAction.isNotBlank()) {
              Text(
                text = focusedFileAction,
                color = tv.accentBright,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
        LazyColumn(
          state = filesListState,
          modifier = Modifier
            .fillMaxSize()
            .onFocusChanged {
              if (it.isFocused && visibleFiles.isNotEmpty()) {
                runCatching { filesEntryFocus.requestFocus() }
              }
            },
          verticalArrangement = Arrangement.spacedBy(5.dp),
          contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 20.dp),
        ) {
          itemsIndexed(visibleFiles, key = { _, f -> f.name }) { _, f ->
            val playable = f.category == FileCategory.VIDEO || f.category == FileCategory.AUDIO
            val isDisc = ArchiveRepository.isDiscImageName(f.name)
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                onClick = { if (playable) onPlayFile(f, null) else onAddFileToBucket(f) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                border = ClickableSurfaceDefaults.border(
                  border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                  focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.005f),
                modifier = Modifier
                  .weight(1f)
                  .onFocusChanged { if (it.isFocused) focusedFileAction = "" }
                  .then(if (f.name == filesEntryKey) Modifier.focusRequester(filesEntryFocus) else Modifier),
              ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                  Text(f.name, color = tv.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  val specs = buildList {
                    if (isDisc) add("Disc ISO")
                    add(f.format)
                    add(f.source)
                    if (f.width > 0 && f.height > 0) add("${f.width}×${f.height}")
                    if (f.durationLabel.isNotBlank()) add(f.durationLabel)
                    if (f.sizeBytes > 0) add(Formatter.formatShortFileSize(context, f.sizeBytes))
                  }
                  Text(specs.joinToString("  •  "), color = tv.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (playable) {
                  TvLogoButton(
                    tooltip = "Play",
                    variant = TvLogoVariant.PRIMARY,
                    onFocusLabel = { focusedFileAction = it },
                    onClick = { onPlayFile(f, null) },
                  ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
                  TvLogoButton(
                    tooltip = "Open in VLC",
                    onFocusLabel = { focusedFileAction = it },
                    onClick = { onPlayFile(f, PlayerEngine.VLC) },
                  ) { VaultVlcConeLogo() }
                  if (isDisc || (installedMap[PlayerEngine.KODI] == true)) {
                    TvLogoButton(
                      tooltip = "Open in Kodi",
                      onFocusLabel = { focusedFileAction = it },
                      onClick = { onPlayFile(f, PlayerEngine.KODI) },
                    ) { VaultKodiDiamondLogo() }
                  }
                  TvLogoButton(
                    tooltip = "Open in MPV",
                    onFocusLabel = { focusedFileAction = it },
                    onClick = { onPlayFile(f, PlayerEngine.MPV) },
                  ) { VaultMpvCircleLogo() }
                }
                TvLogoButton(
                  tooltip = "+ Add to Bucket",
                  onFocusLabel = { focusedFileAction = it },
                  onClick = { onAddFileToBucket(f) },
                ) { Icon(VaultBucketAddIcon, contentDescription = "+ Bucket", tint = tv.accentSecondary, modifier = Modifier.size(17.dp)) }
                TvLogoButton(
                  tooltip = "+ Add to Folder",
                  onFocusLabel = { focusedFileAction = it },
                  onClick = { onAddFileToFolder(f) },
                ) { Icon(VaultFolderIcon, contentDescription = "+ Folder", tint = tv.amber, modifier = Modifier.size(17.dp)) }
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
  contentEntryFocus: FocusRequester,
  onSelectBucket: (String) -> Unit,
  onCreateBucket: (String) -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onPlayTrack: (Int, PlayerEngine?) -> Unit,
  onMoveTrack: (String, Int) -> Unit,
  onRemoveTrack: (String) -> Unit,
  onImportM3uUrl: (String) -> Unit,
  onExportM3u8: () -> Unit,
) {
  val tv = VaultTvColors
  var newBucketName by remember { mutableStateOf("") }
  var lanM3u8Url by remember(ui.persisted.settings.preferredLanM3u8Url) {
    mutableStateOf(ui.persisted.settings.preferredLanM3u8Url)
  }
  var showManage by remember { mutableStateOf(false) }

  val bucket = ui.activeBucket
  val viewMode = ui.persisted.settings.viewMode

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 8.dp else 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Buckets & Playlists (${ui.persisted.buckets.size})",
          fontSize = if (layoutSpec.isCompact) 20.sp else 23.sp,
          fontWeight = FontWeight.Bold,
          color = tv.textPrimary,
        )
        Text(
          text = "Active: ${bucket.name} (${bucket.tracks.size} items)",
          color = tv.accentBright,
          fontSize = 12.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
      TvViewModeBar(current = viewMode, compact = true, onSelect = onSelectViewMode)
    }

    // Single-line horizontal Bucket selector rail + action bar
    val bucketChipsState = rememberLazyListState()
    val bucketChipsEntryFocus = remember { FocusRequester() }
    val bucketChipsEntryKey = rememberLazyListEntryFocusKey(bucketChipsState) ?: ui.persisted.buckets.firstOrNull()?.id
    LazyRow(
      state = bucketChipsState,
      modifier = Modifier
        .fillMaxWidth()
        .onFocusChanged {
          if (it.isFocused && ui.persisted.buckets.isNotEmpty()) {
            runCatching { bucketChipsEntryFocus.requestFocus() }
          }
        },
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    ) {
      items(ui.persisted.buckets, key = { it.id }) { b ->
        val chipMod = if (b.id == bucketChipsEntryKey) {
          Modifier.focusRequester(bucketChipsEntryFocus).focusRequester(contentEntryFocus)
        } else {
          Modifier
        }
        Box(modifier = chipMod) {
          TvChip(
            label = "${b.name} (${b.tracks.size})",
            selected = b.id == bucket.id,
            compact = true,
            onClick = { onSelectBucket(b.id) },
          )
        }
      }
    }

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (bucket.tracks.isNotEmpty()) {
        Button(
          onClick = { onPlayTrack(0, null) },
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
        ) { Text("Play Queue (${bucket.tracks.size})", maxLines = 1) }
        OutlinedButton(
          onClick = onExportM3u8,
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("Export .m3u8", maxLines = 1) }
      }
      TvChip(
        label = if (showManage) "Hide New / Import ▴" else "+ New / Import M3U8 ▾",
        selected = showManage,
        accentSecondary = true,
        compact = true,
        onClick = { showManage = !showManage },
      )
    }

    AnimatedVisibility(visible = showManage) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(tv.surface)
          .border(1.dp, tv.border, RoundedCornerShape(12.dp))
          .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TvInlineInput(
            value = newBucketName,
            onValueChange = { newBucketName = it },
            placeholder = "New bucket name…",
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = {
              onCreateBucket(newBucketName)
              newBucketName = ""
            },
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("+ Create", maxLines = 1) }
        }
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
            colors = vaultPrimaryButtonColors(),
            border = vaultPrimaryButtonBorder(),
          ) { Text("Import M3U8", maxLines = 1) }
        }
      }
    }

    if (bucket.tracks.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          "Bucket \"${bucket.name}\" is empty. Add streams from Search Results or Folders (+ Bucket).",
          color = tv.textMuted,
          fontSize = 15.sp,
        )
      }
    } else if (viewMode == VaultViewMode.GRID) {
      val gridState = rememberLazyGridState()
      val gridEntryFocus = remember { FocusRequester() }
      val gridEntryKey = rememberLazyGridEntryFocusKey(gridState) ?: bucket.tracks.firstOrNull()?.id
      val cols = if (layoutSpec.isTiny) 2 else 3
      LazyVerticalGrid(
        columns = GridCells.Fixed(cols),
        state = gridState,
        modifier = Modifier
          .fillMaxSize()
          .onFocusChanged {
            if (it.isFocused && bucket.tracks.isNotEmpty()) runCatching { gridEntryFocus.requestFocus() }
          },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
      ) {
        gridItemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          TvTrackGridTile(
            index = idx + 1,
            track = t,
            subtitle = t.url,
            surfaceModifier = if (t.id == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
            onClick = { onPlayTrack(idx, null) },
          )
        }
      }
    } else {
      val listState = rememberLazyListState()
      val listEntryFocus = remember { FocusRequester() }
      val listEntryKey = rememberLazyListEntryFocusKey(listState) ?: bucket.tracks.firstOrNull()?.id
      var focusedBucketAction by remember { mutableStateOf("") }
      if (focusedBucketAction.isNotBlank()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          Text(
            text = focusedBucketAction,
            color = tv.accentBright,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .onFocusChanged {
            if (it.isFocused && bucket.tracks.isNotEmpty()) runCatching { listEntryFocus.requestFocus() }
          },
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 20.dp),
      ) {
        itemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              onClick = { onPlayTrack(idx, null) },
              shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
              colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
              border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
              ),
              scale = ClickableSurfaceDefaults.scale(focusedScale = 1.005f),
              modifier = Modifier
                .weight(1f)
                .onFocusChanged { if (it.isFocused) focusedBucketAction = "" }
                .then(if (t.id == listEntryKey) Modifier.focusRequester(listEntryFocus) else Modifier),
            ) {
              Row(
                modifier = Modifier.padding(
                  horizontal = 12.dp,
                  vertical = if (viewMode == VaultViewMode.LIST) 6.dp else 7.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text("#${idx + 1}", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                  Text(
                    t.title,
                    color = tv.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    if (viewMode == VaultViewMode.LIST) t.format else "${t.format}  •  ${t.url}",
                    color = tv.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              TvLogoButton(
                tooltip = "Play",
                variant = TvLogoVariant.PRIMARY,
                onFocusLabel = { focusedBucketAction = it },
                onClick = { onPlayTrack(idx, null) },
              ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
              TvLogoButton(
                tooltip = "Open in VLC",
                onFocusLabel = { focusedBucketAction = it },
                onClick = { onPlayTrack(idx, PlayerEngine.VLC) },
              ) { VaultVlcConeLogo() }
              TvLogoButton(
                tooltip = "Open in MPV",
                onFocusLabel = { focusedBucketAction = it },
                onClick = { onPlayTrack(idx, PlayerEngine.MPV) },
              ) { VaultMpvCircleLogo() }
              if (viewMode == VaultViewMode.DETAILED_LIST) {
                TvLogoButton(
                  tooltip = "Move Up",
                  enabled = idx > 0,
                  onFocusLabel = { focusedBucketAction = it },
                  onClick = { onMoveTrack(t.id, -1) },
                ) { Icon(VaultArrowUpIcon, contentDescription = "Move Up", tint = tv.textPrimary, modifier = Modifier.size(16.dp)) }
                TvLogoButton(
                  tooltip = "Move Down",
                  enabled = idx < bucket.tracks.lastIndex,
                  onFocusLabel = { focusedBucketAction = it },
                  onClick = { onMoveTrack(t.id, 1) },
                ) { Icon(VaultArrowDownIcon, contentDescription = "Move Down", tint = tv.textPrimary, modifier = Modifier.size(16.dp)) }
                TvLogoButton(
                  tooltip = "Remove from Bucket",
                  variant = TvLogoVariant.DANGER,
                  onFocusLabel = { focusedBucketAction = it },
                  onClick = { onRemoveTrack(t.id) },
                ) { Icon(VaultTrashIcon, contentDescription = "Remove", tint = Color(0xFFF87171), modifier = Modifier.size(16.dp)) }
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
private fun FoldersScreen(
  ui: TvUiState,
  layoutSpec: TvLayoutSpec,
  viewModel: VaultViewModel,
  context: Context,
  contentEntryFocus: FocusRequester,
  onShareM3u8File: (String) -> Unit,
) {
  val tv = VaultTvColors
  val currentFolder = ui.currentFolder
  val subfolders = remember(ui.persisted.folders, ui.currentFolderId) {
    ui.persisted.folders.filter { it.parentId == ui.currentFolderId }
  }
  val breadcrumbs = remember(ui.persisted.folders, ui.currentFolderId) {
    viewModel.folderPath(ui.currentFolderId)
  }
  val rootCount = remember(ui.persisted.folders) {
    ui.persisted.folders.count { it.parentId == null }
  }
  var newFolderName by remember(ui.currentFolderId) { mutableStateOf("") }
  var renamingFolderId by remember(ui.currentFolderId) { mutableStateOf<String?>(null) }
  var renameDraft by remember { mutableStateOf("") }
  var m3uImportUrl by remember(ui.currentFolderId) { mutableStateOf("") }
  var showManageControls by remember { mutableStateOf(false) }
  var showFolderFilters by remember { mutableStateOf(false) }
  val isFiltering = ui.folderFilteringActive
  val searchMatches = ui.folderSearchMatches
  val filteredTrackQueue = remember(searchMatches) { searchMatches.map { it.track } }
  val matchingSubfolders = remember(subfolders, ui.folderQuery, isFiltering) {
    val q = ui.folderQuery.trim()
    if (!isFiltering || q.isBlank()) emptyList()
    else subfolders.filter { it.name.contains(q, ignoreCase = true) }
  }
  val viewMode = ui.persisted.settings.viewMode

  var focusedRowAction by remember(ui.currentFolderId, isFiltering) { mutableStateOf("") }

  Column(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(if (layoutSpec.isCompact) 6.dp else 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (currentFolder != null) {
        OutlinedButton(
          onClick = { viewModel.navigateFolderUp() },
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) {
          Text("↑ Up", maxLines = 1)
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = currentFolder?.name ?: "Folders & Hierarchies",
          fontSize = if (layoutSpec.isCompact) 20.sp else 23.sp,
          fontWeight = FontWeight.Bold,
          color = tv.textPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (currentFolder == null) {
            "Organize Video & Audio hierarchies · Grid, List, or Detailed views"
          } else {
            "${viewModel.folderFullPathLabel(currentFolder.id)}  •  ${subfolders.size} subfolders  •  ${currentFolder.tracks.size} items"
          },
          fontSize = 12.sp,
          color = tv.textMuted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      TvViewModeBar(current = viewMode, compact = true, onSelect = { viewModel.setViewMode(it) })
      if (currentFolder != null) {
        OutlinedButton(
          onClick = {
            renamingFolderId = currentFolder.id
            renameDraft = currentFolder.name
          },
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("Rename", maxLines = 1) }
        OutlinedButton(
          onClick = { viewModel.deleteFolder(currentFolder.id) },
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("Delete", maxLines = 1) }
      }
    }

    // Breadcrumb trail + compact actions on a clean bar
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      TvChip(
        label = "Root ($rootCount)",
        selected = ui.currentFolderId == null,
        compact = true,
        onClick = { viewModel.openFolder(null) },
      )
      breadcrumbs.forEach { crumb ->
        TvChip(
          label = "› ${crumb.name} (${crumb.tracks.size})",
          selected = crumb.id == ui.currentFolderId,
          compact = true,
          onClick = { viewModel.openFolder(crumb.id) },
        )
      }
      TvChip(
        label = if (showManageControls) "Hide New ▴" else "+ New / M3U8 ▾",
        selected = showManageControls,
        accentSecondary = true,
        compact = true,
        onClick = { showManageControls = !showManageControls },
      )
      if (currentFolder != null && currentFolder.tracks.isNotEmpty() && !isFiltering) {
        TvChip(
          label = "▶ Queue (${currentFolder.tracks.size})",
          selected = true,
          compact = true,
          onClick = { viewModel.playFolderTrack(context, currentFolder.id, 0, null) },
        )
        TvChip(
          label = "+ All → Bucket",
          selected = false,
          compact = true,
          onClick = { viewModel.addTracksToActiveBucket(currentFolder.tracks) },
        )
        TvChip(
          label = ".m3u8",
          selected = false,
          compact = true,
          onClick = {
            viewModel.exportFolderM3u8(currentFolder.id)?.let { file ->
              onShareM3u8File(file.absolutePath)
            }
          },
        )
      }
    }

    // Folder Search bar + collapsible Type / Original-Derivative / Audio Codec Filters
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TvInlineInput(
        value = ui.folderQuery,
        onValueChange = { viewModel.updateFolderQuery(it) },
        placeholder = if (currentFolder == null) {
          "Search all folders (title, language, Atmos, DTS, FLAC…)"
        } else {
          "Search inside ${currentFolder.name} & subfolders…"
        },
        modifier = Modifier
          .weight(1f)
          .focusRequester(contentEntryFocus),
      )
      TvChip(
        label = if (showFolderFilters || isFiltering) "Filters ▴" else "Filters ▾",
        selected = showFolderFilters || isFiltering,
        accentSecondary = true,
        compact = true,
        onClick = { showFolderFilters = !showFolderFilters },
      )
      if (isFiltering) {
        OutlinedButton(
          onClick = { viewModel.clearFolderFilters() },
          colors = vaultOutlinedButtonColors(),
          border = vaultOutlinedButtonBorder(),
        ) { Text("Clear", maxLines = 1) }
        if (searchMatches.isNotEmpty()) {
          Button(
            onClick = { viewModel.playTracks(context, filteredTrackQueue, 0, null) },
            colors = vaultPrimaryButtonColors(),
            border = vaultPrimaryButtonBorder(),
          ) { Text("Play (${searchMatches.size})", maxLines = 1) }
          OutlinedButton(
            onClick = { viewModel.addTracksToActiveBucket(filteredTrackQueue) },
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("+ Bucket (${searchMatches.size})", maxLines = 1) }
        }
      }
    }

    // Collapsible Type + Source + Surround Codec filters
    AnimatedVisibility(visible = showFolderFilters || isFiltering) {
      FlowRow(
        modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(tv.surface)
          .border(1.dp, tv.border, RoundedCornerShape(12.dp))
          .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(FolderTypeFilter.ALL, FolderTypeFilter.VIDEO, FolderTypeFilter.AUDIO).forEach { tf ->
          TvChip(
            label = tf.label,
            selected = ui.folderTypeFilter == tf,
            compact = true,
            onClick = { viewModel.setFolderTypeFilter(tf) },
          )
        }
        FileSourceFilter.entries.forEach { sf ->
          val lbl = when (sf) {
            FileSourceFilter.ALL -> "All Sources"
            FileSourceFilter.ORIGINAL -> "Original"
            FileSourceFilter.DERIVATIVE -> "Derivative"
          }
          TvChip(
            label = lbl,
            selected = ui.folderSourceFilter == sf,
            accentSecondary = true,
            compact = true,
            onClick = { viewModel.setFolderSourceFilter(sf) },
          )
        }
        FolderAudioCodecFilter.entries.forEach { af ->
          TvChip(
            label = af.label,
            selected = ui.folderAudioFilter == af,
            compact = true,
            onClick = { viewModel.setFolderAudioFilter(af) },
          )
        }
      }
    }

    // Create Folder / Subfolder + M3U8 Importer (visible when toggled or when root is empty)
    if (showManageControls || ui.persisted.folders.isEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TvInlineInput(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          placeholder = if (currentFolder == null) {
            "New root folder (e.g. Video)"
          } else {
            "New subfolder in ${currentFolder.name} (e.g. English)"
          },
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            val created = viewModel.createFolder(newFolderName, ui.currentFolderId)
            if (created != null) newFolderName = ""
          },
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
        ) {
          Text(if (currentFolder == null) "+ Create Folder" else "+ Create Subfolder", maxLines = 1)
        }
      }
      if (currentFolder != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TvInlineInput(
            value = m3uImportUrl,
            onValueChange = { m3uImportUrl = it },
            placeholder = "Import M3U8 URL into ${currentFolder.name}…",
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = {
              if (m3uImportUrl.isNotBlank()) {
                viewModel.importM3uToFolder(m3uImportUrl, currentFolder.id)
                m3uImportUrl = ""
              }
            },
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("Import M3U8", maxLines = 1) }
        }
      }
    }

    if (renamingFolderId != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TvInlineInput(
          value = renameDraft,
          onValueChange = { renameDraft = it },
          placeholder = "Rename folder…",
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            renamingFolderId?.let { viewModel.renameFolder(it, renameDraft) }
            renamingFolderId = null
          },
          colors = vaultPrimaryButtonColors(),
          border = vaultPrimaryButtonBorder(),
        ) { Text("Save Name", maxLines = 1) }
        OutlinedButton(onClick = { renamingFolderId = null }, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) {
          Text("Cancel", maxLines = 1)
        }
      }
    }

    if (isFiltering) {
      if (matchingSubfolders.isEmpty() && searchMatches.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = "No matching tracks or folders found. Try clearing one of the filters above.",
            color = tv.textMuted,
            fontSize = 15.sp,
          )
        }
      } else if (viewMode == VaultViewMode.GRID) {
        val gridState = rememberLazyGridState()
        val gridEntryFocus = remember { FocusRequester() }
        val gridEntryKey = rememberLazyGridEntryFocusKey(gridState, "match_folders_hdr", "match_tracks_hdr")
          ?: matchingSubfolders.firstOrNull()?.let { "mf_${it.id}" }
          ?: searchMatches.firstOrNull()?.let { "sm_${it.folder.id}_${it.track.id}" }
        val cols = if (layoutSpec.isTiny) 2 else 3
        LazyVerticalGrid(
          columns = GridCells.Fixed(cols),
          state = gridState,
          modifier = Modifier
            .fillMaxSize()
            .onFocusChanged {
              if (it.isFocused && (matchingSubfolders.isNotEmpty() || searchMatches.isNotEmpty())) {
                runCatching { gridEntryFocus.requestFocus() }
              }
            },
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
        ) {
          if (matchingSubfolders.isNotEmpty()) {
            item(key = "match_folders_hdr", span = { GridItemSpan(maxLineSpan) }) {
              Text("Matching Subfolders (${matchingSubfolders.size})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tv.positive)
            }
            gridItemsIndexed(matchingSubfolders, key = { _, f -> "mf_${f.id}" }) { _, folder ->
              val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
              TvFolderGridTile(
                name = folder.name,
                meta = "$totalSongs songs",
                surfaceModifier = if ("mf_${folder.id}" == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
                onClick = { viewModel.openFolder(folder.id) },
              )
            }
          }
          if (searchMatches.isNotEmpty()) {
            item(key = "match_tracks_hdr", span = { GridItemSpan(maxLineSpan) }) {
              Text(
                text = "Matching Songs (${searchMatches.size} in ${currentFolder?.name ?: "All Folders"})",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = tv.positive,
              )
            }
            gridItemsIndexed(searchMatches, key = { _, m -> "sm_${m.folder.id}_${m.track.id}" }) { idx, m ->
              val t = m.track
              val sub = if (t.source.isNotBlank()) "${m.folderPath} • ${t.source}" else m.folderPath
              TvTrackGridTile(
                index = idx + 1,
                track = t,
                subtitle = sub,
                surfaceModifier = if ("sm_${m.folder.id}_${m.track.id}" == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
                onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
              )
            }
          }
        }
      } else {
        val listState = rememberLazyListState()
        val listEntryFocus = remember { FocusRequester() }
        val listEntryKey = rememberLazyListEntryFocusKey(listState, "match_folders_hdr", "match_tracks_hdr")
          ?: matchingSubfolders.firstOrNull()?.let { "mf_${it.id}" }
          ?: searchMatches.firstOrNull()?.let { "sm_${it.folder.id}_${it.track.id}" }
        LazyColumn(
          state = listState,
          modifier = Modifier
            .fillMaxSize()
            .onFocusChanged {
              if (it.isFocused && (matchingSubfolders.isNotEmpty() || searchMatches.isNotEmpty())) {
                runCatching { listEntryFocus.requestFocus() }
              }
            },
          verticalArrangement = Arrangement.spacedBy(4.dp),
          contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 20.dp),
        ) {
          if (matchingSubfolders.isNotEmpty()) {
            item(key = "match_folders_hdr") {
              Text("Matching Subfolders (${matchingSubfolders.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tv.positive)
            }
            itemsIndexed(matchingSubfolders, key = { _, f -> "mf_${f.id}" }) { _, folder ->
              val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
              Surface(
                onClick = { viewModel.openFolder(folder.id) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                border = ClickableSurfaceDefaults.border(
                  border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                  focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .onFocusChanged { if (it.isFocused) focusedRowAction = "" }
                  .then(if ("mf_${folder.id}" == listEntryKey) Modifier.focusRequester(listEntryFocus) else Modifier),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(VaultFolderIcon, contentDescription = null, tint = tv.amber, modifier = Modifier.size(18.dp))
                  Text(folder.name, color = tv.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                  Text("$totalSongs songs  •  Open →", color = tv.accentBright, fontSize = 12.sp)
                }
              }
            }
          }
          if (searchMatches.isNotEmpty()) {
            item(key = "match_tracks_hdr") {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "Matching Songs (${searchMatches.size} in ${currentFolder?.name ?: "All Folders"})",
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold,
                  color = tv.positive,
                )
                if (focusedRowAction.isNotBlank()) {
                  Text(focusedRowAction, color = tv.accentBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
              }
            }
            itemsIndexed(searchMatches, key = { _, m -> "sm_${m.folder.id}_${m.track.id}" }) { idx, m ->
              val t = m.track
              val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Surface(
                  onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
                  shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                  colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                  border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                    focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
                  ),
                  scale = ClickableSurfaceDefaults.scale(focusedScale = 1.005f),
                  modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { if (it.isFocused) focusedRowAction = "" }
                    .then(if ("sm_${m.folder.id}_${m.track.id}" == listEntryKey) Modifier.focusRequester(listEntryFocus) else Modifier),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Text("#${idx + 1}", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                      Text(
                        t.title,
                        color = tv.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        "${m.folderPath}  •  $srcTag${t.format}",
                        color = tv.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
                Row(
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  TvLogoButton(
                    tooltip = "Play",
                    variant = TvLogoVariant.PRIMARY,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
                  ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
                  TvLogoButton(
                    tooltip = "Open in VLC",
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, PlayerEngine.VLC) },
                  ) { VaultVlcConeLogo() }
                  TvLogoButton(
                    tooltip = "Open in MPV",
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, PlayerEngine.MPV) },
                  ) { VaultMpvCircleLogo() }
                  TvLogoButton(
                    tooltip = "+ Add to Bucket",
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.addTrackToActiveBucket(t) },
                  ) { Icon(VaultBucketAddIcon, contentDescription = "+ Bucket", tint = tv.accentSecondary, modifier = Modifier.size(17.dp)) }
                }
              }
            }
          }
        }
      }
    } else if (subfolders.isEmpty() && (currentFolder == null || currentFolder.tracks.isEmpty())) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = if (currentFolder == null) {
            "No folders yet. Select + New / M3U8 above to create folders."
          } else {
            "Folder \"${currentFolder.name}\" is empty. Add subfolders above or use + Folder from Search Results."
          },
          color = tv.textMuted,
          fontSize = 15.sp,
        )
      }
    } else if (viewMode == VaultViewMode.GRID) {
      val gridState = rememberLazyGridState()
      val gridEntryFocus = remember { FocusRequester() }
      val gridEntryKey = rememberLazyGridEntryFocusKey(gridState, "subfolders_header", "tracks_header")
        ?: subfolders.firstOrNull()?.let { "folder_${it.id}" }
        ?: currentFolder?.tracks?.firstOrNull()?.let { "ftrack_${it.id}" }
      val folderCols = layoutSpec.gridColumns
      LazyVerticalGrid(
        columns = GridCells.Fixed(folderCols),
        state = gridState,
        modifier = Modifier
          .fillMaxSize()
          .onFocusChanged {
            if (it.isFocused && (subfolders.isNotEmpty() || (currentFolder?.tracks?.isNotEmpty() == true))) {
              runCatching { gridEntryFocus.requestFocus() }
            }
          },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 24.dp),
      ) {
        if (subfolders.isNotEmpty()) {
          item(key = "subfolders_header", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              text = if (currentFolder == null) "Folders (${subfolders.size})" else "Subfolders in ${currentFolder.name} (${subfolders.size})",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = tv.positive,
            )
          }
          gridItemsIndexed(subfolders, key = { _, f -> "folder_${f.id}" }) { _, folder ->
            val childCount = ui.persisted.folders.count { it.parentId == folder.id }
            val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
            TvFolderGridTile(
              name = folder.name,
              meta = if (childCount > 0) "$childCount subfolders • $totalSongs songs" else "$totalSongs songs",
              surfaceModifier = if ("folder_${folder.id}" == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
              onClick = { viewModel.openFolder(folder.id) },
            )
          }
        }
        if (currentFolder != null && currentFolder.tracks.isNotEmpty()) {
          item(key = "tracks_header", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              text = "Saved Media in ${currentFolder.name} (${currentFolder.tracks.size})",
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold,
              color = tv.positive,
              modifier = Modifier.padding(top = if (subfolders.isNotEmpty()) 6.dp else 0.dp),
            )
          }
          gridItemsIndexed(currentFolder.tracks, key = { _, t -> "ftrack_${t.id}" }) { idx, t ->
            val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
            TvTrackGridTile(
              index = idx + 1,
              track = t,
              subtitle = "$srcTag${t.format}",
              surfaceModifier = if ("ftrack_${t.id}" == gridEntryKey) Modifier.focusRequester(gridEntryFocus) else Modifier,
              onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
            )
          }
        }
      }
    } else {
      val listState = rememberLazyListState()
      val listEntryFocus = remember { FocusRequester() }
      val listEntryKey = rememberLazyListEntryFocusKey(listState, "subfolders_header", "tracks_header")
        ?: subfolders.firstOrNull()?.let { "folder_${it.id}" }
        ?: currentFolder?.tracks?.firstOrNull()?.let { "ftrack_${it.id}" }
      LazyColumn(
        state = listState,
        modifier = Modifier
          .fillMaxSize()
          .onFocusChanged {
            if (it.isFocused && (subfolders.isNotEmpty() || (currentFolder?.tracks?.isNotEmpty() == true))) {
              runCatching { listEntryFocus.requestFocus() }
            }
          },
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 20.dp),
      ) {
        if (subfolders.isNotEmpty()) {
          item(key = "subfolders_header") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (currentFolder == null) "Folders (${subfolders.size})" else "Subfolders in ${currentFolder.name} (${subfolders.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tv.positive,
              )
              if (focusedRowAction.isNotBlank()) {
                Text(focusedRowAction, color = tv.accentBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }
          itemsIndexed(subfolders, key = { _, f -> "folder_${f.id}" }) { _, folder ->
            val childCount = ui.persisted.folders.count { it.parentId == folder.id }
            val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                onClick = { viewModel.openFolder(folder.id) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                border = ClickableSurfaceDefaults.border(
                  border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                  focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.005f),
                modifier = Modifier
                  .weight(1f)
                  .onFocusChanged { if (it.isFocused) focusedRowAction = "" }
                  .then(if ("folder_${folder.id}" == listEntryKey) Modifier.focusRequester(listEntryFocus) else Modifier),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(VaultFolderIcon, contentDescription = null, tint = tv.amber, modifier = Modifier.size(20.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                      folder.name,
                      color = tv.textPrimary,
                      fontSize = 15.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      if (childCount > 0) "$childCount subfolders  •  $totalSongs songs" else "$totalSongs songs",
                      color = tv.textMuted,
                      fontSize = 11.sp,
                    )
                  }
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TvLogoButton(
                  tooltip = "Open Folder",
                  onFocusLabel = { focusedRowAction = it },
                  onClick = { viewModel.openFolder(folder.id) },
                ) { Icon(VaultOpenFolderIcon, contentDescription = "Open", tint = tv.accentBright, modifier = Modifier.size(16.dp)) }
                if (folder.tracks.isNotEmpty()) {
                  TvLogoButton(
                    tooltip = "Play Folder",
                    variant = TvLogoVariant.PRIMARY,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.playFolderTrack(context, folder.id, 0, null) },
                  ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
                if (viewMode == VaultViewMode.DETAILED_LIST) {
                  TvLogoButton(
                    tooltip = "Rename Folder",
                    onFocusLabel = { focusedRowAction = it },
                    onClick = {
                      renamingFolderId = folder.id
                      renameDraft = folder.name
                    },
                  ) { Icon(VaultEditIcon, contentDescription = "Rename", tint = tv.textPrimary, modifier = Modifier.size(16.dp)) }
                  TvLogoButton(
                    tooltip = "Delete Folder",
                    variant = TvLogoVariant.DANGER,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.deleteFolder(folder.id) },
                  ) { Icon(VaultTrashIcon, contentDescription = "Delete", tint = Color(0xFFF87171), modifier = Modifier.size(16.dp)) }
                }
              }
            }
          }
        }

        if (currentFolder != null && currentFolder.tracks.isNotEmpty()) {
          item(key = "tracks_header") {
            Row(
              modifier = Modifier.fillMaxWidth().padding(top = if (subfolders.isNotEmpty()) 4.dp else 0.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Saved Media in ${currentFolder.name} (${currentFolder.tracks.size})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tv.positive,
              )
              if (focusedRowAction.isNotBlank()) {
                Text(focusedRowAction, color = tv.accentBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
              }
            }
          }
          itemsIndexed(currentFolder.tracks, key = { _, t -> "ftrack_${t.id}" }) { idx, t ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                border = ClickableSurfaceDefaults.border(
                  border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(9.dp)),
                  focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(9.dp)),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.005f),
                modifier = Modifier
                  .weight(1f)
                  .onFocusChanged { if (it.isFocused) focusedRowAction = "" }
                  .then(if ("ftrack_${t.id}" == listEntryKey) Modifier.focusRequester(listEntryFocus) else Modifier),
              ) {
                Row(
                  modifier = Modifier.padding(
                    horizontal = 12.dp,
                    vertical = if (viewMode == VaultViewMode.LIST) 6.dp else 7.dp,
                  ),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Text("#${idx + 1}", color = tv.accentBright, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                      t.title,
                      color = tv.textPrimary,
                      fontSize = 14.sp,
                      lineHeight = 18.sp,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val srcTag = if (t.source.isNotBlank()) "${t.source}  •  " else ""
                    Text(
                      if (viewMode == VaultViewMode.LIST) "$srcTag${t.format}" else "$srcTag${t.format}  •  ${t.url}",
                      color = tv.textMuted,
                      fontSize = 11.sp,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TvLogoButton(
                  tooltip = "Play",
                  variant = TvLogoVariant.PRIMARY,
                  onFocusLabel = { focusedRowAction = it },
                  onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
                ) { Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(18.dp)) }
                TvLogoButton(
                  tooltip = "Open in VLC",
                  onFocusLabel = { focusedRowAction = it },
                  onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, PlayerEngine.VLC) },
                ) { VaultVlcConeLogo() }
                TvLogoButton(
                  tooltip = "Open in MPV",
                  onFocusLabel = { focusedRowAction = it },
                  onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, PlayerEngine.MPV) },
                ) { VaultMpvCircleLogo() }
                TvLogoButton(
                  tooltip = "+ Add to Bucket",
                  onFocusLabel = { focusedRowAction = it },
                  onClick = { viewModel.addTrackToActiveBucket(t) },
                ) { Icon(VaultBucketAddIcon, contentDescription = "+ Bucket", tint = tv.accentSecondary, modifier = Modifier.size(17.dp)) }
                if (viewMode == VaultViewMode.DETAILED_LIST) {
                  TvLogoButton(
                    tooltip = "Move Up",
                    enabled = idx > 0,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.moveFolderTrack(currentFolder.id, t.id, -1) },
                  ) { Icon(VaultArrowUpIcon, contentDescription = "Move Up", tint = tv.textPrimary, modifier = Modifier.size(16.dp)) }
                  TvLogoButton(
                    tooltip = "Move Down",
                    enabled = idx < currentFolder.tracks.lastIndex,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.moveFolderTrack(currentFolder.id, t.id, 1) },
                  ) { Icon(VaultArrowDownIcon, contentDescription = "Move Down", tint = tv.textPrimary, modifier = Modifier.size(16.dp)) }
                  TvLogoButton(
                    tooltip = "Remove Track",
                    variant = TvLogoVariant.DANGER,
                    onFocusLabel = { focusedRowAction = it },
                    onClick = { viewModel.removeFolderTrack(currentFolder.id, t.id) },
                  ) { Icon(VaultTrashIcon, contentDescription = "Remove", tint = Color(0xFFF87171), modifier = Modifier.size(16.dp)) }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun TvFolderGridTile(
  name: String,
  meta: String,
  surfaceModifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tv = VaultTvColors
  var focused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
    colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(14.dp)),
      focusedBorder = Border(BorderStroke(3.dp, tv.focusRing), shape = RoundedCornerShape(14.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    modifier = Modifier
      .fillMaxWidth()
      .then(surfaceModifier)
      .onFocusChanged { focused = it.isFocused },
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) tv.accent else tv.surfaceHigh),
          contentAlignment = Alignment.Center,
        ) {
          Icon(VaultFolderIcon, contentDescription = null, tint = if (focused) Color.White else tv.amber, modifier = Modifier.size(22.dp))
        }
        Text("Open →", color = if (focused) tv.textPrimary else tv.accentBright, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
      }
      Text(name, color = tv.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(meta, color = tv.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun TvTrackGridTile(
  index: Int,
  track: BucketTrack,
  subtitle: String,
  surfaceModifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val tv = VaultTvColors
  var focused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
    colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(14.dp)),
      focusedBorder = Border(BorderStroke(3.dp, tv.focusRing), shape = RoundedCornerShape(14.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    modifier = Modifier
      .fillMaxWidth()
      .then(surfaceModifier)
      .onFocusChanged { focused = it.isFocused },
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) tv.accent else tv.surfaceHigh)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text("#$index", color = if (focused) Color.White else tv.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(
          modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tv.positive.copy(alpha = 0.16f))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
          Text(track.format.ifBlank { "Stream" }, color = tv.positive, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
      }
      Text(
        text = track.title,
        color = tv.textPrimary,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        color = if (focused) tv.accentBright else tv.textMuted,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TvFolderPickerDialog(
  pending: PendingFolderAdd,
  viewModel: VaultViewModel,
  ui: TvUiState,
  onDismiss: () -> Unit,
  onConfirmFolder: (folderId: String, allPlayableItem: Boolean, createAlbumSubfolder: Boolean) -> Unit,
) {
  val tv = VaultTvColors
  var newFolderName by remember { mutableStateOf("") }
  var newParentId by remember { mutableStateOf<String?>(ui.currentFolderId) }
  var includeAllPlayable by remember(pending) {
    mutableStateOf(pending !is PendingFolderAdd.Item || pending.allPlayable)
  }
  var createAlbumSubfolder by remember(pending) { mutableStateOf(false) }
  val tree = remember(ui.persisted.folders) { viewModel.flattenedFolders() }
  val initialFocus = remember { FocusRequester() }
  val kb = LocalSoftwareKeyboardController.current
  LaunchedEffect(pending) {
    kb?.hide()
    runCatching { initialFocus.requestFocus() }
  }

  val headerTitle = when (pending) {
    is PendingFolderAdd.Item -> "Add \"${pending.item.title}\" to Folder"
    is PendingFolderAdd.Files -> if (pending.files.size > 1) {
      "Add ${pending.files.size} Files to Folder"
    } else {
      "Add \"${pending.files.firstOrNull()?.name ?: pending.item.title}\" to Folder"
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black.copy(alpha = tv.scrimAlpha))
      .focusGroup()
      .padding(vertical = 18.dp, horizontal = 20.dp),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Box(
      modifier = Modifier
        .widthIn(min = 440.dp, max = 560.dp)
        .fillMaxHeight()
        .fillMaxWidth(0.46f)
        .clip(RoundedCornerShape(18.dp))
        .background(tv.rail)
        .border(BorderStroke(1.5.dp, tv.border), RoundedCornerShape(18.dp))
        .padding(18.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(headerTitle, color = tv.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("D-Pad Up/Down scrolls folders; choose one or create a hierarchy below.", color = tv.textMuted, fontSize = 12.sp)
          }
          OutlinedButton(
            onClick = onDismiss,
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
            modifier = if (tree.isEmpty()) Modifier.focusRequester(initialFocus) else Modifier,
          ) { Text("Close", maxLines = 1) }
        }

        if (pending is PendingFolderAdd.Item) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TvChip(
              label = "All Playable (Album / Group)",
              selected = includeAllPlayable,
              compact = true,
              onClick = { includeAllPlayable = true },
            )
            TvChip(
              label = "Best 1 File Only",
              selected = !includeAllPlayable,
              compact = true,
              onClick = { includeAllPlayable = false },
            )
            if (includeAllPlayable) {
              TvChip(
                label = "Save as Album Subfolder",
                selected = createAlbumSubfolder,
                accentSecondary = true,
                compact = true,
                onClick = { createAlbumSubfolder = !createAlbumSubfolder },
              )
            }
          }
        }

        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = if (newParentId == null) "Parent: Root" else "Parent: ${viewModel.folderFullPathLabel(newParentId!!)}",
            color = tv.positive,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 6.dp),
          )
          if (newParentId != null) {
            TvChip(label = "Reset to Root", selected = false, compact = true, onClick = { newParentId = null })
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TvInlineInput(
            value = newFolderName,
            onValueChange = { newFolderName = it },
            placeholder = if (newParentId == null) "New folder (e.g. Video)" else "New subfolder (e.g. Telugu)",
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = {
              val created = viewModel.createFolder(newFolderName, newParentId)
              if (created != null) {
                newFolderName = ""
                newParentId = created.id
              }
            },
            colors = vaultOutlinedButtonColors(),
            border = vaultOutlinedButtonBorder(),
          ) { Text("Create Here", maxLines = 1) }
          Button(
            onClick = {
              val created = viewModel.createFolder(newFolderName, newParentId)
              if (created != null) {
                newFolderName = ""
                onConfirmFolder(created.id, includeAllPlayable, createAlbumSubfolder)
              }
            },
            colors = vaultPrimaryButtonColors(),
            border = vaultPrimaryButtonBorder(),
          ) { Text("Create & Add", maxLines = 1) }
        }

        if (tree.isEmpty()) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              "No folders yet. Type \"Video\" above and select \"Create Here\" (or \"Create & Add\").",
              color = tv.textMuted,
              fontSize = 14.sp,
            )
          }
        } else {
          val pickerListState = rememberLazyListState()
          val pickerEntryFocus = remember { FocusRequester() }
          val pickerEntryKey = rememberLazyListEntryFocusKey(pickerListState) ?: tree.firstOrNull()?.first?.id
          LazyColumn(
            state = pickerListState,
            modifier = Modifier
              .fillMaxWidth()
              .weight(1f)
              .onFocusChanged {
                if (it.isFocused && tree.isNotEmpty()) {
                  runCatching { pickerEntryFocus.requestFocus() }
                }
              },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
          ) {
            itemsIndexed(tree, key = { _, pair -> pair.first.id }) { idx, (folder, depth) ->
              val totalItems = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = (depth * 14).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  onClick = { onConfirmFolder(folder.id, includeAllPlayable, createAlbumSubfolder) },
                  shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                  colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
                  border = ClickableSurfaceDefaults.border(
                    border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(10.dp)),
                    focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .then(if (idx == 0) Modifier.focusRequester(initialFocus) else Modifier)
                    .then(if (folder.id == pickerEntryKey) Modifier.focusRequester(pickerEntryFocus) else Modifier),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(VaultFolderIcon, contentDescription = null, tint = tv.amber, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(folder.name, color = tv.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(
                        "${viewModel.folderFullPathLabel(folder.id)}  •  $totalItems items",
                        color = tv.textMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Text("Add →", color = tv.accentBright, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                  }
                }
                OutlinedButton(
                  onClick = { newParentId = folder.id },
                  colors = vaultOutlinedButtonColors(),
                  border = vaultOutlinedButtonBorder(),
                ) {
                  Text("+ Sub", fontSize = 12.sp, maxLines = 1)
                }
              }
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
  contentEntryFocus: FocusRequester,
  onInspect: (ArchiveItem) -> Unit,
  onPlayBest: (ArchiveItem) -> Unit,
  onRemove: (ArchiveItem) -> Unit,
) {
  val tv = VaultTvColors
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("Saved Favorites", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = tv.textPrimary)
    if (favorites.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No favorites saved yet. Open any Archive.org item and select Favorite.", color = tv.textMuted, fontSize = 15.sp)
      }
    } else {
      val favListState = rememberLazyListState()
      val favEntryFocus = remember { FocusRequester() }
      val favEntryKey = rememberLazyListEntryFocusKey(favListState) ?: favorites.firstOrNull()?.identifier
      LazyColumn(
        state = favListState,
        modifier = Modifier
          .fillMaxSize()
          .onFocusChanged {
            if (it.isFocused && favorites.isNotEmpty()) {
              runCatching { favEntryFocus.requestFocus() }
            }
          },
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
      ) {
        itemsIndexed(favorites, key = { _, item -> item.identifier }) { _, item ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              onClick = { onInspect(item) },
              shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
              colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
              border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(10.dp)),
                focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
              ),
              modifier = Modifier
                .weight(1f)
                .then(
                  if (item.identifier == favEntryKey) {
                    Modifier.focusRequester(favEntryFocus).focusRequester(contentEntryFocus)
                  } else {
                    Modifier
                  },
                ),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  item.title,
                  color = tv.textPrimary,
                  fontSize = 16.sp,
                  lineHeight = 20.sp,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )
                Text("${item.identifier} • ${item.mediatype}", color = tv.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Button(
              onClick = { onPlayBest(item) },
              colors = vaultPrimaryButtonColors(),
              border = vaultPrimaryButtonBorder(),
            ) { Text("Play Best") }
            OutlinedButton(onClick = { onRemove(item) }, colors = vaultOutlinedButtonColors(), border = vaultOutlinedButtonBorder()) { Text("Remove") }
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
  contentEntryFocus: FocusRequester,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  onSelectPlayer: (PlayerEngine) -> Unit,
  onSelectPassthrough: (AudioPassthroughMode) -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onToggleDeepScrape: (Boolean) -> Unit,
  onToggleStreamProxy: (Boolean) -> Unit,
  onExportBackup: () -> Unit,
  onImportBackup: () -> Unit,
) {
  val tv = VaultTvColors
  val settings = ui.persisted.settings
  val installedMap = remember(context) {
    PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
  }
  val settingsListState = rememberLazyListState()
  val settingsEntryFocus = remember { FocusRequester() }
  val settingsEntryKey = rememberLazyListEntryFocusKey(
    settingsListState,
    "hdr_intro",
    "hdr_player",
    "hdr_passthrough",
  ) ?: "sec_theme"
  LazyColumn(
    state = settingsListState,
    modifier = Modifier
      .fillMaxSize()
      .onFocusChanged {
        if (it.isFocused) {
          runCatching { settingsEntryFocus.requestFocus() }
        }
      },
    verticalArrangement = Arrangement.spacedBy(12.dp),
    contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 28.dp),
  ) {
    item(key = "hdr_intro") {
      Text("Theme, Display, Player & HDMI Audio", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = tv.textPrimary)
      Spacer(modifier = Modifier.height(4.dp))
      Text("Switch Android TV Light/Dark appearance, layout views, default player engine, and HDMI bitstream passthrough.", color = tv.textMuted, fontSize = 14.sp)
    }

    item(key = "sec_theme") {
      Text("Android TV Appearance (Official Light & Dark)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = tv.textPrimary)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AppThemeMode.entries.forEachIndexed { idx, mode ->
          val selected = settings.themeMode == mode
          val title = when (mode) {
            AppThemeMode.DARK -> "Android TV Dark"
            AppThemeMode.LIGHT -> "Android TV Light"
            AppThemeMode.SYSTEM -> "Follow System"
          }
          val subtitle = when (mode) {
            AppThemeMode.DARK -> "Desaturated Obsidian Slate (living-room default)"
            AppThemeMode.LIGHT -> "Low-glare Soft Paper daylight surface & crisp ink"
            AppThemeMode.SYSTEM -> "Match Android TV system UI theme setting"
          }
          Surface(
            onClick = { onSelectThemeMode(mode) },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
              containerColor = if (selected) tv.surfaceHigh else tv.surface,
              focusedContainerColor = tv.surfaceFocused,
            ),
            border = ClickableSurfaceDefaults.border(
              border = Border(BorderStroke(1.5.dp, if (selected) tv.accentBright else tv.border), shape = RoundedCornerShape(12.dp)),
              focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(12.dp)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
            modifier = Modifier
              .weight(1f)
              .then(if (idx == 0) Modifier.focusRequester(contentEntryFocus) else Modifier)
              .then(if (idx == 0 && settingsEntryKey == "sec_theme") Modifier.focusRequester(settingsEntryFocus) else Modifier),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(title, color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (selected) Text("Active", color = tv.accentBright, fontWeight = FontWeight.Bold, fontSize = 12.sp)
              }
              Text(subtitle, color = tv.textMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
          }
        }
      }
    }

    item(key = "sec_layout") {
      Text("Default Layout Mode (Search, Folders & Buckets)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = tv.textPrimary)
      Spacer(modifier = Modifier.height(6.dp))
      TvViewModeBar(
        current = settings.viewMode,
        compact = false,
        firstChipModifier = if (settingsEntryKey == "sec_layout") Modifier.focusRequester(settingsEntryFocus) else Modifier,
        onSelect = onSelectViewMode,
      )
    }

    item(key = "hdr_player") {
      Text("Default Media Player", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = tv.textPrimary)
    }
    items(PlayerEngine.entries, key = { "player_${it.name}" }) { engine ->
      val installed = installedMap[engine] ?: true
      val selected = settings.defaultPlayer == engine
      Surface(
        onClick = { onSelectPlayer(engine) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = if (selected) tv.surfaceHigh else tv.surface,
          focusedContainerColor = tv.surfaceFocused,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, if (selected) tv.accentBright else tv.border), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        modifier = Modifier
          .fillMaxWidth()
          .then(if ("player_${engine.name}" == settingsEntryKey) Modifier.focusRequester(settingsEntryFocus) else Modifier),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(engine.label, color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            if (engine.packageName != null) {
              Text(
                text = if (installed) "Installed (${engine.packageName})" else "Not detected (${engine.packageName})",
                color = if (installed) tv.positive else tv.textMuted,
                fontSize = 12.sp,
              )
            }
          }
          if (selected) Text("Active", color = tv.accentBright, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
      }
    }

    item(key = "hdr_passthrough") {
      Spacer(modifier = Modifier.height(6.dp))
      Text("HDMI Audio Output & Passthrough (ExoPlayer)", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = tv.textPrimary)
    }
    items(AudioPassthroughMode.entries, key = { "pass_${it.name}" }) { mode ->
      val selected = settings.passthroughMode == mode
      Surface(
        onClick = { onSelectPassthrough(mode) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
          containerColor = if (selected) tv.surfaceHigh else tv.surface,
          focusedContainerColor = tv.surfaceFocused,
        ),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, if (selected) tv.positive else tv.border), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        modifier = Modifier
          .fillMaxWidth()
          .then(if ("pass_${mode.name}" == settingsEntryKey) Modifier.focusRequester(settingsEntryFocus) else Modifier),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(mode.label, color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(mode.description, color = tv.textMuted, fontSize = 12.sp)
          }
          if (selected) Text("Active", color = tv.positive, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
      }
    }

    item(key = "sec_deep_scrape") {
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        onClick = { onToggleDeepScrape(!settings.deepScrapeEnabled) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        modifier = Modifier
          .fillMaxWidth()
          .then(if (settingsEntryKey == "sec_deep_scrape") Modifier.focusRequester(settingsEntryFocus) else Modifier),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Deep Candidate Scrape Pool", color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Fetch 70 items per Archive.org pool instead of 45 (slower on low-end STBs).", color = tv.textMuted, fontSize = 12.sp)
          }
          Text(
            if (settings.deepScrapeEnabled) "Enabled" else "Standard",
            color = if (settings.deepScrapeEnabled) tv.positive else tv.textMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }
    }

    item(key = "sec_stream_proxy") {
      Surface(
        onClick = { onToggleStreamProxy(!settings.useStreamBoosterProxy) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
        border = ClickableSurfaceDefaults.border(
          border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(10.dp)),
          focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        modifier = Modifier
          .fillMaxWidth()
          .then(if (settingsEntryKey == "sec_stream_proxy") Modifier.focusRequester(settingsEntryFocus) else Modifier),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Stream Booster Proxy (Parallel Range Cache)", color = tv.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Resolves Archive.org redirects once and buffers parallel 512 KB read-ahead chunks in RAM for faster start & seeking.", color = tv.textMuted, fontSize = 12.sp)
          }
          Text(
            if (settings.useStreamBoosterProxy) "Active" else "Off",
            color = if (settings.useStreamBoosterProxy) tv.positive else tv.textMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
          )
        }
      }
    }

    item(key = "sec_backup") {
      Spacer(modifier = Modifier.height(6.dp))
      Text("Vault Backup & Device Sync", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = tv.textPrimary)
      Spacer(modifier = Modifier.height(6.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          onClick = onExportBackup,
          shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
          colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
          border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, tv.border), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(12.dp)),
          ),
          modifier = Modifier
            .weight(1f)
            .then(if (settingsEntryKey == "sec_backup") Modifier.focusRequester(settingsEntryFocus) else Modifier),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Export Full Backup (.json)", color = tv.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Saves all buckets, folders, favorites & settings to vaultindex_backup.json", color = tv.textMuted, fontSize = 11.sp)
          }
        }
        Surface(
          onClick = onImportBackup,
          shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
          colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
          border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, tv.accentBright), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(12.dp)),
          ),
          modifier = Modifier.weight(1f),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Import & Sync Backup (.json)", color = tv.accentBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text("Restores buckets, folders, favorites & settings from vaultindex_backup.json", color = tv.textMuted, fontSize = 11.sp)
          }
        }
      }
    }
  }
}

@Composable
private fun TvViewModeBar(
  current: VaultViewMode,
  compact: Boolean = false,
  firstChipModifier: Modifier = Modifier,
  onSelect: (VaultViewMode) -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    VaultViewMode.entries.forEachIndexed { idx, mode ->
      Box(modifier = if (idx == 0) firstChipModifier else Modifier) {
        TvChip(
          label = mode.label,
          selected = current == mode,
          compact = compact,
          onClick = { onSelect(mode) },
        )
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
  val tv = VaultTvColors
  val selectedColor = if (accentSecondary) tv.accentSecondary else tv.accent
  val selectedText = if (accentSecondary) tv.accentSecondary else tv.accentBright
  Surface(
    onClick = onClick,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = if (selected) selectedColor.copy(alpha = if (tv.isDark) 0.24f else 0.14f) else tv.surface,
      focusedContainerColor = selectedColor,
      contentColor = if (selected) selectedText else tv.textPrimary,
      focusedContentColor = if (accentSecondary && tv.isDark) tv.canvas else Color.White,
    ),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, if (selected) selectedColor else tv.border), shape = RoundedCornerShape(999.dp)),
      focusedBorder = Border(BorderStroke(2.dp, tv.focusRing), shape = RoundedCornerShape(999.dp)),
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
private fun vaultPrimaryButtonColors() = ButtonDefaults.colors(
  containerColor = VaultTvColors.accent,
  focusedContainerColor = VaultTvColors.accentBright,
  contentColor = Color.White,
  focusedContentColor = Color.White,
)

@Composable
private fun vaultPrimaryButtonBorder() = ButtonDefaults.border(
  focusedBorder = Border(BorderStroke(2.5.dp, VaultTvColors.focusRing), shape = RoundedCornerShape(999.dp)),
)

@Composable
private fun vaultOutlinedButtonColors() = OutlinedButtonDefaults.colors(
  containerColor = Color.Transparent,
  focusedContainerColor = VaultTvColors.surfaceFocused,
  contentColor = VaultTvColors.textPrimary,
  focusedContentColor = VaultTvColors.textPrimary,
)

@Composable
private fun vaultOutlinedButtonBorder() = OutlinedButtonDefaults.border(
  border = Border(BorderStroke(1.dp, VaultTvColors.border), shape = RoundedCornerShape(999.dp)),
  focusedBorder = Border(BorderStroke(2.5.dp, VaultTvColors.focusRing), shape = RoundedCornerShape(999.dp)),
)

@Composable
private fun rememberLazyListEntryFocusKey(
  state: LazyListState,
  vararg skipKeys: String,
): String? {
  val skipSet = remember(skipKeys.toList()) { skipKeys.toSet() }
  return remember(state, skipSet) {
    derivedStateOf {
          val visible = state.layoutInfo.visibleItemsInfo
            .filter { it.key.toString() !in skipSet }
          val preferred = visible.firstOrNull { info ->
            info.offset >= -12 || (info.offset + info.size) >= (info.size / 2)
          } ?: visible.firstOrNull()
          preferred?.key?.toString()
        }
      }.value
    }

@Composable
private fun rememberLazyGridEntryFocusKey(
  state: LazyGridState,
  vararg skipKeys: String,
): String? {
  val skipSet = remember(skipKeys.toList()) { skipKeys.toSet() }
  return remember(state, skipSet) {
    derivedStateOf {
      val visible = state.layoutInfo.visibleItemsInfo
        .filter { it.key.toString() !in skipSet }
      val preferred = visible.firstOrNull { info ->
        info.offset.y >= -12 || (info.offset.y + info.size.height) >= (info.size.height / 2)
      } ?: visible.firstOrNull()
      preferred?.key?.toString()
    }
  }.value
}

@Composable
private fun TvInlineInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
) {
  val tv = VaultTvColors
  val surfaceFocusReq = remember { FocusRequester() }
  val fieldFocusReq = remember { FocusRequester() }
  val kb = LocalSoftwareKeyboardController.current
  var editing by remember { mutableStateOf(false) }
  var fieldHadFocus by remember(editing) { mutableStateOf(false) }
  var focused by remember { mutableStateOf(false) }

  LaunchedEffect(editing) {
    if (editing) {
      runCatching { fieldFocusReq.requestFocus() }
      kb?.show()
    }
  }

  BackHandler(enabled = editing) {
    editing = false
    kb?.hide()
    runCatching { surfaceFocusReq.requestFocus() }
  }

  Surface(
    onClick = { editing = true },
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
    colors = ClickableSurfaceDefaults.colors(containerColor = tv.surface, focusedContainerColor = tv.surfaceFocused),
    border = ClickableSurfaceDefaults.border(
      border = Border(
        BorderStroke(if (focused || editing) 2.dp else 1.dp, if (focused || editing) tv.accentBright else tv.border),
        shape = RoundedCornerShape(10.dp),
      ),
      focusedBorder = Border(BorderStroke(2.5.dp, tv.focusRing), shape = RoundedCornerShape(10.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
    modifier = modifier
      .focusRequester(surfaceFocusReq)
      .onFocusChanged { focused = it.isFocused },
  ) {
    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = tv.textPrimary, fontSize = 14.sp),
        cursorBrush = SolidColor(tv.accentBright),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(
          onDone = {
            editing = false
            kb?.hide()
            runCatching { surfaceFocusReq.requestFocus() }
          },
          onSearch = {
            editing = false
            kb?.hide()
            runCatching { surfaceFocusReq.requestFocus() }
          },
        ),
        modifier = Modifier
          .fillMaxWidth()
          .focusProperties { canFocus = editing }
          .focusRequester(fieldFocusReq)
          .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) {
              fieldHadFocus = true
            } else if (fieldHadFocus && editing) {
              editing = false
              kb?.hide()
            }
          }
          .onPreviewKeyEvent { ev ->
            if (ev.type == KeyEventType.KeyDown &&
              (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER || ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_CENTER)
            ) {
              editing = false
              kb?.hide()
              runCatching { surfaceFocusReq.requestFocus() }
              true
            } else {
              false
            }
          },
        decorationBox = { inner ->
          if (value.isEmpty()) Text(placeholder, color = tv.textMuted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

private enum class TvLogoVariant { DEFAULT, PRIMARY, DANGER }

@Composable
private fun TvLogoButton(
  tooltip: String,
  variant: TvLogoVariant = TvLogoVariant.DEFAULT,
  enabled: Boolean = true,
  onFocusLabel: (String) -> Unit = {},
  onClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  val tv = VaultTvColors
  val containerColor = when (variant) {
    TvLogoVariant.PRIMARY -> tv.accent
    TvLogoVariant.DANGER -> Color(0xFF331818)
    TvLogoVariant.DEFAULT -> tv.surface
  }
  val focusedBg = when (variant) {
    TvLogoVariant.PRIMARY -> tv.accentBright
    TvLogoVariant.DANGER -> Color(0xFF991B1B)
    TvLogoVariant.DEFAULT -> tv.surfaceFocused
  }
  val idleBorder = when (variant) {
    TvLogoVariant.PRIMARY -> tv.accentBright
    TvLogoVariant.DANGER -> Color(0xFF7F1D1D)
    TvLogoVariant.DEFAULT -> tv.border
  }
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
    colors = ClickableSurfaceDefaults.colors(
      containerColor = if (enabled) containerColor else tv.surface.copy(alpha = 0.4f),
      focusedContainerColor = focusedBg,
      disabledContainerColor = tv.surface.copy(alpha = 0.35f),
    ),
    border = ClickableSurfaceDefaults.border(
      border = Border(BorderStroke(1.dp, if (enabled) idleBorder else tv.border.copy(alpha = 0.35f)), shape = RoundedCornerShape(8.dp)),
      focusedBorder = Border(BorderStroke(2.dp, tv.focusRing), shape = RoundedCornerShape(8.dp)),
    ),
    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
    modifier = Modifier
      .size(width = 36.dp, height = 32.dp)
      .onFocusChanged { if (it.isFocused) onFocusLabel(tooltip) },
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  }
}

@Composable
private fun VaultVlcConeLogo() {
  Canvas(modifier = Modifier.size(18.dp)) {
    val w = size.width
    val h = size.height
    val orange = Color(0xFFFF7A00)
    val darkOrange = Color(0xFFD95800)
    // Cone body
    val cone = Path().apply {
      moveTo(w * 0.42f, h * 0.08f)
      lineTo(w * 0.58f, h * 0.08f)
      lineTo(w * 0.79f, h * 0.78f)
      lineTo(w * 0.21f, h * 0.78f)
      close()
    }
    drawPath(cone, color = orange)
    // White middle stripe
    val stripe1 = Path().apply {
      moveTo(w * 0.35f, h * 0.32f)
      lineTo(w * 0.65f, h * 0.32f)
      lineTo(w * 0.70f, h * 0.47f)
      lineTo(w * 0.30f, h * 0.47f)
      close()
    }
    drawPath(stripe1, color = Color.White)
    // Second lower stripe
    val stripe2 = Path().apply {
      moveTo(w * 0.27f, h * 0.58f)
      lineTo(w * 0.73f, h * 0.58f)
      lineTo(w * 0.77f, h * 0.70f)
      lineTo(w * 0.23f, h * 0.70f)
      close()
    }
    drawPath(stripe2, color = Color.White)
    // Base plate
    drawRoundRect(
      color = darkOrange,
      topLeft = Offset(w * 0.12f, h * 0.76f),
      size = Size(w * 0.76f, h * 0.17f),
      cornerRadius = CornerRadius(2f, 2f),
    )
  }
}

@Composable
private fun VaultMpvCircleLogo() {
  Canvas(modifier = Modifier.size(18.dp)) {
    val w = size.width
    val h = size.height
    drawCircle(color = Color(0xFF7C3AED), radius = w * 0.45f)
    drawCircle(color = Color(0xFFC4B5FD), radius = w * 0.45f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f))
    val tri = Path().apply {
      moveTo(w * 0.40f, h * 0.31f)
      lineTo(w * 0.71f, h * 0.50f)
      lineTo(w * 0.40f, h * 0.69f)
      close()
    }
    drawPath(tri, color = Color.White)
  }
}

@Composable
private fun VaultKodiDiamondLogo() {
  Canvas(modifier = Modifier.size(18.dp)) {
    val w = size.width
    val h = size.height
    val diamond = Path().apply {
      moveTo(w * 0.50f, h * 0.06f)
      lineTo(w * 0.94f, h * 0.50f)
      lineTo(w * 0.50f, h * 0.94f)
      lineTo(w * 0.06f, h * 0.50f)
      close()
    }
    drawPath(diamond, color = Color(0xFF17B2E7))
    val tri = Path().apply {
      moveTo(w * 0.42f, h * 0.34f)
      lineTo(w * 0.68f, h * 0.50f)
      lineTo(w * 0.42f, h * 0.66f)
      close()
    }
    drawPath(tri, color = Color.White)
  }
}

private val VaultBucketAddIcon: ImageVector by lazy {
  ImageVector.Builder(name = "BucketAdd", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    // Handle + bucket pail silhouette + corner plus
    path(fill = SolidColor(Color.White)) {
      // Top arched handle bar
      moveTo(7f, 7f); curveTo(7f, 4.24f, 9.24f, 2f, 12f, 2f); curveTo(14.76f, 2f, 17f, 4.24f, 17f, 7f)
      lineTo(15f, 7f); curveTo(15f, 5.35f, 13.65f, 4f, 12f, 4f); curveTo(10.35f, 4f, 9f, 5.35f, 9f, 7f); close()
      // Bucket rim
      moveTo(3f, 8f); lineTo(21f, 8f); lineTo(21f, 10.5f); lineTo(3f, 10.5f); close()
      // Bucket tapered body
      moveTo(4.5f, 11.5f); lineTo(19.5f, 11.5f); lineTo(17.5f, 21f); lineTo(6.5f, 21f); close()
    }
  }.build()
}

private val VaultTrashIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Trash", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(6f, 19f); curveTo(6f, 20.1f, 6.9f, 21f, 8f, 21f); lineTo(16f, 21f); curveTo(17.1f, 21f, 18f, 20.1f, 18f, 19f)
      lineTo(18f, 7f); lineTo(6f, 7f); close()
      moveTo(19f, 4f); lineTo(15.5f, 4f); lineTo(14.5f, 3f); lineTo(9.5f, 3f); lineTo(8.5f, 4f); lineTo(5f, 4f); lineTo(5f, 6f); lineTo(19f, 6f); close()
    }
  }.build()
}

private val VaultArrowUpIcon: ImageVector by lazy {
  ImageVector.Builder(name = "ArrowUp", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(12f, 4f); lineTo(5f, 11f); lineTo(9.5f, 11f); lineTo(9.5f, 20f); lineTo(14.5f, 20f); lineTo(14.5f, 11f); lineTo(19f, 11f); close()
    }
  }.build()
}

private val VaultArrowDownIcon: ImageVector by lazy {
  ImageVector.Builder(name = "ArrowDown", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(12f, 20f); lineTo(19f, 13f); lineTo(14.5f, 13f); lineTo(14.5f, 4f); lineTo(9.5f, 4f); lineTo(9.5f, 13f); lineTo(5f, 13f); close()
    }
  }.build()
}

private val VaultOpenFolderIcon: ImageVector by lazy {
  ImageVector.Builder(name = "OpenFolder", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(19f, 19f); lineTo(5f, 19f); lineTo(5f, 5f); lineTo(12f, 5f); lineTo(12f, 3f); lineTo(5f, 3f)
      curveTo(3.89f, 3f, 3f, 3.9f, 3f, 5f); lineTo(3f, 19f); curveTo(3f, 20.1f, 3.89f, 21f, 5f, 21f)
      lineTo(19f, 21f); curveTo(20.1f, 21f, 21f, 20.1f, 21f, 19f); lineTo(21f, 12f); lineTo(19f, 12f); close()
      moveTo(14f, 3f); lineTo(14f, 5f); lineTo(17.59f, 5f); lineTo(7.76f, 14.83f); lineTo(9.17f, 16.24f)
      lineTo(19f, 6.41f); lineTo(19f, 10f); lineTo(21f, 10f); lineTo(21f, 3f); close()
    }
  }.build()
}

private val VaultEditIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Edit", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(3f, 17.25f); lineTo(3f, 21f); lineTo(6.75f, 21f); lineTo(17.81f, 9.94f); lineTo(14.06f, 6.19f); close()
      moveTo(20.71f, 7.04f); curveTo(21.1f, 6.65f, 21.1f, 6.02f, 20.71f, 5.63f); lineTo(18.37f, 3.29f)
      curveTo(17.98f, 2.9f, 17.35f, 2.9f, 16.96f, 3.29f); lineTo(15.13f, 5.12f); lineTo(18.88f, 8.87f); close()
    }
  }.build()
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

private val VaultFolderIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Folder", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(10f, 4f); lineTo(4f, 4f); curveTo(2.89f, 4f, 2f, 4.89f, 2f, 6f); lineTo(2f, 18f); curveTo(2f, 19.1f, 2.89f, 20f, 4f, 20f); lineTo(20f, 20f); curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 8f); curveTo(22f, 6.89f, 21.1f, 6f, 20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); close()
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
