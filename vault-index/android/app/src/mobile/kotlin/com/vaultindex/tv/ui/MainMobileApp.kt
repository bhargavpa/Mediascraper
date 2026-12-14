package com.vaultindex.tv.ui

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.border
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.vaultindex.tv.data.MediaScope
import com.vaultindex.tv.data.PlayerEngine
import com.vaultindex.tv.data.SortMode
import com.vaultindex.tv.data.VaultViewMode
import com.vaultindex.tv.player.ExternalPlayerLauncher
import java.util.Locale

private sealed interface PendingMobileFolderAdd {
  data class Item(val item: ArchiveItem, val allPlayable: Boolean = true) : PendingMobileFolderAdd
  data class Files(val item: ArchiveItem, val files: List<ArchiveFile>) : PendingMobileFolderAdd
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainMobileApp(
  viewModel: VaultViewModel,
  onVoiceSearch: () -> Unit,
  onShareM3u8File: (String) -> Unit,
  onExitApp: () -> Unit,
) {
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val bucketCount = remember(ui.persisted.buckets) { ui.persisted.buckets.sumOf { it.tracks.size } }
  val folderCount = ui.persisted.folders.size
  val favCount = ui.persisted.favorites.size
  var pendingFolderAdd by remember { mutableStateOf<PendingMobileFolderAdd?>(null) }

  BackHandler {
    when {
      pendingFolderAdd != null -> pendingFolderAdd = null
      ui.selectedItem != null -> viewModel.closeItemDetail()
      ui.navSection == TvNavSection.FOLDERS && ui.currentFolderId != null -> viewModel.navigateFolderUp()
      ui.navSection != TvNavSection.SEARCH -> viewModel.setSection(TvNavSection.SEARCH)
      else -> onExitApp()
    }
  }

  val cs = MaterialTheme.colorScheme

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .background(cs.background),
  ) {
    val isTabletWide = maxWidth >= 720.dp
    val isNarrowPhone = maxWidth < 540.dp

    val contentBlock: @Composable (Modifier) -> Unit = { contentMod ->
      Column(modifier = contentMod.fillMaxSize()) {
        AnimatedVisibility(visible = !ui.statusBanner.isNullOrBlank()) {
          Surface(
            color = cs.secondaryContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 10.dp),
          ) {
            Text(
              text = ui.statusBanner.orEmpty(),
              color = cs.onSecondaryContainer,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }

        AnimatedContent(
          targetState = (ui.selectedItem?.identifier) to ui.navSection,
          transitionSpec = {
            val detailEnter = targetState.first != null && initialState.first == null
            val detailExit = targetState.first == null && initialState.first != null
            when {
              detailEnter -> (slideInHorizontally(D3Spring.settleIntOffset) { it / 4 } + fadeIn(tween(180)))
                .togetherWith(fadeOut(tween(140)))
              detailExit -> fadeIn(tween(180))
                .togetherWith(slideOutHorizontally(D3Spring.settleIntOffset) { it / 4 } + fadeOut(tween(140)))
              else -> fadeIn(tween(160)).togetherWith(fadeOut(tween(120)))
            }
          },
          label = "mobile_screen_nav",
          modifier = Modifier.weight(1f),
        ) { (selectedId, section) ->
          val detailItem = if (selectedId != null) ui.selectedItem else null
          if (detailItem != null) {
            MobileItemDetailScreen(
              item = detailItem,
              ui = ui,
              context = context,
              isNarrow = isNarrowPhone,
              onBack = { viewModel.closeItemDetail() },
              onSelectCategory = { viewModel.setFileCategoryFilter(it) },
              onPlayBest = { eng -> viewModel.playBestForItem(context, detailItem, eng) },
              onPlayFile = { f, eng -> viewModel.playFile(context, f, detailItem.title, eng) },
              onAddFileToBucket = { f -> viewModel.addFileToActiveBucket(f, detailItem) },
              onAddAllPlayable = { viewModel.addAllPlayableToActiveBucket(detailItem) },
              onAddFileToFolder = { f -> pendingFolderAdd = PendingMobileFolderAdd.Files(detailItem, listOf(f)) },
              onAddFilesToFolder = { files -> pendingFolderAdd = PendingMobileFolderAdd.Files(detailItem, files) },
              onToggleFavorite = { viewModel.toggleFavorite(detailItem) },
            )
          } else {
            when (section) {
              TvNavSection.SEARCH -> MobileSearchScreen(
                ui = ui,
                context = context,
                isNarrow = isNarrowPhone,
                onQueryChange = { viewModel.updateQuery(it) },
                onSearch = { viewModel.runSearch(it) },
                onClearSearch = { viewModel.clearSearch() },
                onClearRecentSearches = { viewModel.clearRecentSearches() },
                onVoiceSearch = onVoiceSearch,
                onScopeSelect = { viewModel.setScope(it) },
                onSortSelect = { viewModel.setSort(it) },
                onSelectViewMode = { viewModel.setViewMode(it) },
                onInspectItem = { viewModel.openItemDetail(it) },
                onQuickPlayBest = { viewModel.playBestForItem(context, it) },
                onQuickBucketAdd = { viewModel.quickAddItemBestToBucket(it) },
                onQuickFolderAdd = { pendingFolderAdd = PendingMobileFolderAdd.Item(it, allPlayable = true) },
              )

              TvNavSection.BUCKETS -> MobileBucketsScreen(
                ui = ui,
                isNarrow = isNarrowPhone,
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

              TvNavSection.FOLDERS -> MobileFoldersScreen(
                ui = ui,
                isNarrow = isNarrowPhone,
                viewModel = viewModel,
                context = context,
                onShareM3u8File = onShareM3u8File,
              )

              TvNavSection.FAVORITES -> MobileFavoritesScreen(
                favorites = ui.persisted.favorites,
                onInspect = { viewModel.openItemDetail(it) },
                onPlayBest = { viewModel.playBestForItem(context, it) },
                onRemove = { viewModel.toggleFavorite(it) },
              )

              TvNavSection.SETTINGS -> MobileSettingsScreen(
                ui = ui,
                context = context,
                onSelectPlayer = { eng -> viewModel.updateSettings { it.copy(defaultPlayer = eng) } },
                onSelectPassthrough = { mode -> viewModel.updateSettings { it.copy(passthroughMode = mode) } },
                onSelectThemeMode = { tm -> viewModel.updateSettings { it.copy(themeMode = tm) } },
                onSelectViewMode = { viewModel.setViewMode(it) },
                onToggleDynamicColor = { dyn -> viewModel.updateSettings { it.copy(dynamicColor = dyn) } },
                onToggleDeepScrape = { enabled -> viewModel.updateSettings { it.copy(deepScrapeEnabled = enabled) } },
                onToggleStreamProxy = { enabled -> viewModel.updateSettings { it.copy(useStreamBoosterProxy = enabled) } },
                onSyncCatalog = { viewModel.syncCuratedCatalogFolders() },
              )
            }
          }
        }
      }
    }

    if (isTabletWide) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .statusBarsPadding()
          .navigationBarsPadding(),
      ) {
        NavigationRail(
          containerColor = cs.surfaceContainerLow,
          modifier = Modifier.fillMaxHeight(),
        ) {
          Spacer(modifier = Modifier.height(10.dp))
          Text(
            text = "VaultIndex",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = cs.onSurface,
            modifier = Modifier.padding(horizontal = 10.dp),
          )
          Text(
            text = "Rust + M3",
            style = MaterialTheme.typography.labelSmall,
            color = cs.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 14.dp),
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.SEARCH,
            onClick = { viewModel.setSection(TvNavSection.SEARCH) },
            icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            label = { Text("Search", maxLines = 1) },
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.BUCKETS,
            onClick = { viewModel.setSection(TvNavSection.BUCKETS) },
            icon = { Icon(VaultPlaylistIcon, contentDescription = "Buckets") },
            label = { Text("Buckets ($bucketCount)", maxLines = 1) },
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.FOLDERS,
            onClick = { viewModel.setSection(TvNavSection.FOLDERS) },
            icon = { Icon(VaultFolderIcon, contentDescription = "Folders") },
            label = { Text("Folders ($folderCount)", maxLines = 1) },
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.FAVORITES,
            onClick = { viewModel.setSection(TvNavSection.FAVORITES) },
            icon = { Icon(VaultBookmarkIcon, contentDescription = "Saved") },
            label = { Text("Saved ($favCount)", maxLines = 1) },
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.SETTINGS,
            onClick = { viewModel.setSection(TvNavSection.SETTINGS) },
            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
            label = { Text("Settings", maxLines = 1) },
          )
        }
        contentBlock(
          Modifier
            .weight(1f)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        )
      }
    } else {
      Scaffold(
        containerColor = cs.background,
        bottomBar = {
          NavigationBar(
            containerColor = cs.surfaceContainerLow,
            tonalElevation = 3.dp,
          ) {
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.SEARCH,
              onClick = { viewModel.setSection(TvNavSection.SEARCH) },
              icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
              label = { Text("Search", maxLines = 1) },
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.BUCKETS,
              onClick = { viewModel.setSection(TvNavSection.BUCKETS) },
              icon = { Icon(VaultPlaylistIcon, contentDescription = "Buckets") },
              label = { Text("Buckets", maxLines = 1) },
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.FOLDERS,
              onClick = { viewModel.setSection(TvNavSection.FOLDERS) },
              icon = { Icon(VaultFolderIcon, contentDescription = "Folders") },
              label = { Text("Folders", maxLines = 1) },
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.FAVORITES,
              onClick = { viewModel.setSection(TvNavSection.FAVORITES) },
              icon = { Icon(VaultBookmarkIcon, contentDescription = "Saved") },
              label = { Text("Saved", maxLines = 1) },
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.SETTINGS,
              onClick = { viewModel.setSection(TvNavSection.SETTINGS) },
              icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
              label = { Text("Settings", maxLines = 1) },
            )
          }
        },
      ) { innerPadding ->
        contentBlock(
          Modifier
            .statusBarsPadding()
            .padding(innerPadding)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        )
      }
    }

    pendingFolderAdd?.let { pending ->
      MobileFolderPickerSheet(
        pending = pending,
        viewModel = viewModel,
        ui = ui,
        onDismiss = { pendingFolderAdd = null },
        onConfirmFolder = { folderId, allPlayableItem, createAlbumSubfolder ->
          when (pending) {
            is PendingMobileFolderAdd.Item -> viewModel.quickAddItemBestToFolder(
              pending.item,
              folderId,
              includeAllPlayable = allPlayableItem,
              createAlbumSubfolder = createAlbumSubfolder,
            )
            is PendingMobileFolderAdd.Files -> viewModel.addFilesToFolder(pending.files, pending.item, folderId)
          }
          pendingFolderAdd = null
        },
      )
    }
  }
}

@Composable
private fun PillSearchInput(
  value: String,
  onValueChange: (String) -> Unit,
  placeholder: String,
  onSubmit: () -> Unit,
  onClear: () -> Unit,
  trailingAction: (@Composable () -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = CircleShape,
    color = cs.surfaceContainerHigh,
    tonalElevation = 2.dp,
    border = BorderStroke(1.dp, cs.outlineVariant),
    modifier = modifier.height(50.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(start = 16.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(Icons.Default.Search, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) {
          Text(
            text = placeholder,
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = value,
          onValueChange = onValueChange,
          singleLine = true,
          textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
          cursorBrush = SolidColor(cs.primary),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (value.isNotEmpty()) {
        IconButton(onClick = onClear, modifier = Modifier.size(34.dp)) {
          Icon(VaultCloseIcon, contentDescription = "Clear", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
      }
      trailingAction?.invoke()
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileSearchScreen(
  ui: TvUiState,
  context: Context,
  isNarrow: Boolean,
  onQueryChange: (String) -> Unit,
  onSearch: (String) -> Unit,
  onClearSearch: () -> Unit,
  onClearRecentSearches: () -> Unit,
  onVoiceSearch: () -> Unit,
  onScopeSelect: (MediaScope) -> Unit,
  onSortSelect: (SortMode) -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onInspectItem: (ArchiveItem) -> Unit,
  onQuickPlayBest: (ArchiveItem) -> Unit,
  onQuickBucketAdd: (ArchiveItem) -> Unit,
  onQuickFolderAdd: (ArchiveItem) -> Unit,
) {
  val kb = LocalSoftwareKeyboardController.current
  val cs = MaterialTheme.colorScheme
  val viewMode = ui.persisted.settings.viewMode

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PillSearchInput(
        value = ui.query,
        onValueChange = onQueryChange,
        placeholder = "Search Archive.org movies, concerts, FLAC…",
        onSubmit = {
          kb?.hide()
          onSearch(ui.query)
        },
        onClear = onClearSearch,
        trailingAction = {
          FilledTonalIconButton(
            onClick = onVoiceSearch,
            modifier = Modifier.size(38.dp),
          ) {
            Icon(VaultMicIcon, contentDescription = "Voice search", modifier = Modifier.size(18.dp))
          }
        },
        modifier = Modifier.weight(1f),
      )
      Button(
        onClick = {
          kb?.hide()
          onSearch(ui.query)
        },
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
      ) {
        Text(if (ui.searching) "…" else "Go", fontWeight = FontWeight.Bold)
      }
    }

    // Scope FilterChips
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(MediaScope.entries, key = { it.name }) { scope ->
        val sel = ui.scope == scope
        FilterChip(
          selected = sel,
          onClick = { onScopeSelect(scope) },
          label = { Text(scope.label, maxLines = 1) },
        )
      }
    }

    // Sort FilterChips
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      items(SortMode.entries, key = { it.name }) { mode ->
        val sel = ui.sortMode == mode
        FilterChip(
          selected = sel,
          onClick = { onSortSelect(mode) },
          label = { Text(mode.label, maxLines = 1) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = cs.secondaryContainer,
            selectedLabelColor = cs.onSecondaryContainer,
          ),
        )
      }
    }

    val recentList = ui.persisted.recentSearches
    if (recentList.isNotEmpty() || ui.results.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        if (recentList.isNotEmpty()) {
          LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            item { Text("Recent:", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
            items(recentList, key = { it }) { q ->
              AssistChip(
                onClick = {
                  onQueryChange(q)
                  onSearch(q)
                },
                label = { Text(q, maxLines = 1) },
              )
            }
            item {
              TextButton(onClick = onClearRecentSearches) { Text("Clear") }
            }
          }
        }
        if (ui.results.isNotEmpty()) {
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "${ui.results.size} · ${ui.latencyMs}ms",
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
          )
        }
      }
    }

    if (ui.searching && ui.results.isNotEmpty()) {
      LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(3.dp))
    }

    MobileViewModeSelector(current = viewMode, onSelect = onSelectViewMode)

    when {
      ui.searching && ui.results.isEmpty() -> {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          Text("Querying Archive.org & scoring in Rust…", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
      }
      ui.searchError != null -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Search error: ${ui.searchError}", color = cs.error, style = MaterialTheme.typography.bodyLarge)
        }
      }
      !ui.hasSearched && ui.results.isEmpty() -> {
        ElevatedCard(
          colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Explore Archive.org", color = cs.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
              "Search movies, concerts, and lossless surround audio, or jump straight into Folders to play 4,656+ catalog tracks.",
              color = cs.onSurfaceVariant,
              style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf(
                "Charlie Chaplin" to MediaScope.MOVIES,
                "Grateful Dead 1977" to MediaScope.AUDIO,
                "Beethoven Symphony 9" to MediaScope.AUDIO,
                "Metropolis" to MediaScope.MOVIES,
                "Apollo 11" to MediaScope.ALL,
              ).forEach { (q, sc) ->
                AssistChip(
                  onClick = {
                    onScopeSelect(sc)
                    onQueryChange(q)
                    onSearch(q)
                  },
                  label = { Text(q, maxLines = 1) },
                  colors = AssistChipDefaults.assistChipColors(containerColor = cs.surfaceContainerHigh),
                )
              }
            }
          }
        }
      }
      ui.results.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("No items matched \"${ui.query}\". Try broader keywords or change Media Scope.", color = cs.onSurfaceVariant)
        }
      }
      else -> {
        if (viewMode == VaultViewMode.GRID) {
          LazyVerticalGrid(
            columns = GridCells.Fixed(if (isNarrow) 2 else 3),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 18.dp),
          ) {
            gridItemsIndexed(ui.results, key = { _, item -> item.identifier }) { index, item ->
              MobileArchiveResultGridCard(
                rank = index + 1,
                item = item,
                context = context,
                onInspect = { onInspectItem(item) },
                onPlayBest = { onQuickPlayBest(item) },
                onAddBucket = { onQuickBucketAdd(item) },
                onAddFolder = { onQuickFolderAdd(item) },
              )
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (viewMode == VaultViewMode.LIST) 8.dp else 12.dp),
            contentPadding = PaddingValues(bottom = 18.dp),
          ) {
            itemsIndexed(ui.results, key = { _, item -> item.identifier }, contentType = { _, _ -> viewMode.name }) { index, item ->
              if (viewMode == VaultViewMode.LIST) {
                MobileArchiveResultCompactRow(
                  rank = index + 1,
                  item = item,
                  context = context,
                  onInspect = { onInspectItem(item) },
                  onPlayBest = { onQuickPlayBest(item) },
                  onAddBucket = { onQuickBucketAdd(item) },
                  onAddFolder = { onQuickFolderAdd(item) },
                )
              } else {
                MobileArchiveResultCard(
                  rank = index + 1,
                  item = item,
                  context = context,
                  isNarrow = isNarrow,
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

@Composable
private fun MobileArchiveResultCard(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  isNarrow: Boolean,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val subtitle = remember(item.identifier, item.mediatype, item.year, item.downloads, item.itemSize) {
    buildList {
      add(item.mediatype)
      if (item.year > 0) add(item.year.toString())
      add("${formatCompactCount(item.downloads)} dl")
      if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
    }.joinToString(" • ")
  }
  val scoreText = remember(item.score.total) { String.format(Locale.US, "%.1f", item.score.total) }

  ElevatedCard(
    onClick = onInspect,
    colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .width(if (isNarrow) 108.dp else 144.dp)
            .aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.small)
            .background(cs.surfaceContainerHighest),
        ) {
          val imgReq = remember(item.thumbnailUrl) {
            ImageRequest.Builder(context)
              .data(item.thumbnailUrl)
              .size(288, 162)
              .build()
          }
          AsyncImage(
            model = imgReq,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Surface(
            color = Color.Black.copy(alpha = 0.78f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
          ) {
            Text(
              "#$rank",
              color = Color.White,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = item.title,
              color = cs.onSurface,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
              color = cs.primaryContainer,
              shape = MaterialTheme.shapes.extraSmall,
            ) {
              Text(
                text = scoreText,
                color = cs.onPrimaryContainer,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }

          Text(
            text = subtitle,
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniScoreBar("Match", item.score.match, 45.0, cs.primary, Modifier.weight(1f))
            MiniScoreBar("Fmt", item.score.quality, 25.0, cs.secondary, Modifier.weight(1f))
            MiniScoreBar("Trust", item.score.popularity, 30.0, cs.tertiary, Modifier.weight(1f))
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Button(
          onClick = onPlayBest,
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          modifier = if (isNarrow) Modifier.weight(1f) else Modifier,
        ) {
          Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Play", fontSize = 13.sp, maxLines = 1)
        }
        FilledTonalButton(
          onClick = onInspect,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) { Text("Files", fontSize = 12.sp, maxLines = 1) }
        OutlinedButton(
          onClick = onAddBucket,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) { Text("+ Bucket", fontSize = 12.sp, maxLines = 1) }
        OutlinedButton(
          onClick = onAddFolder,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) { Text("+ Folder", fontSize = 12.sp, maxLines = 1) }
      }
    }
  }
}

@Composable
private fun MobileViewModeSelector(
  current: VaultViewMode,
  onSelect: (VaultViewMode) -> Unit,
) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    VaultViewMode.entries.forEach { mode ->
      FilterChip(
        selected = current == mode,
        onClick = { onSelect(mode) },
        label = { Text(mode.label, maxLines = 1, fontSize = 12.sp) },
      )
    }
  }
}

@Composable
private fun MobileArchiveResultGridCard(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val scoreText = remember(item.score.total) { String.format(Locale.US, "%.1f", item.score.total) }
  ElevatedCard(
    onClick = onInspect,
    colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .background(cs.surfaceContainerHighest),
      ) {
        val imgReq = remember(item.thumbnailUrl) {
          ImageRequest.Builder(context).data(item.thumbnailUrl).size(288, 162).build()
        }
        AsyncImage(
          model = imgReq,
          contentDescription = item.title,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          color = Color.Black.copy(alpha = 0.78f),
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
        ) {
          Text("#$rank", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
        Surface(
          color = cs.primaryContainer,
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
        ) {
          Text(scoreText, color = cs.onPrimaryContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
        }
      }
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = item.title,
          color = cs.onSurface,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = buildList {
            add(item.mediatype)
            if (item.year > 0) add(item.year.toString())
            item.contentFormats.firstOrNull()?.let { add(it) }
          }.joinToString(" • "),
          color = cs.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          FilledTonalIconButton(onClick = onPlayBest, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
          }
          OutlinedButton(
            onClick = onAddBucket,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
          ) { Text("+Bkt", fontSize = 11.sp, maxLines = 1) }
          OutlinedButton(
            onClick = onAddFolder,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f),
          ) { Text("+Fld", fontSize = 11.sp, maxLines = 1) }
        }
      }
    }
  }
}

@Composable
private fun MobileArchiveResultCompactRow(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
  onAddFolder: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val scoreText = remember(item.score.total) { String.format(Locale.US, "%.1f", item.score.total) }
  ElevatedCard(
    onClick = onInspect,
    colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text("#$rank", color = cs.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
          buildList {
            add(item.mediatype)
            if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
            if (item.contentFormats.isNotEmpty()) add(item.contentFormats.first())
            add("★ $scoreText")
          }.joinToString(" • "),
          color = cs.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      FilledTonalIconButton(onClick = onPlayBest, modifier = Modifier.size(34.dp)) {
        Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
      }
      OutlinedButton(onClick = onAddBucket, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Text("+B", fontSize = 11.sp, maxLines = 1)
      }
      OutlinedButton(onClick = onAddFolder, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        Text("+F", fontSize = 11.sp, maxLines = 1)
      }
    }
  }
}

@Composable
private fun MobileFolderGridCard(
  name: String,
  meta: String,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  ElevatedCard(
    onClick = onClick,
    colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Surface(
        color = cs.tertiaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(VaultFolderIcon, contentDescription = null, tint = cs.onTertiaryContainer, modifier = Modifier.size(20.dp))
        }
      }
      Text(name, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(meta, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun MobileTrackGridCard(
  index: Int,
  track: BucketTrack,
  subtitle: String,
  onPlay: () -> Unit,
  onAddBucket: (() -> Unit)? = null,
) {
  val cs = MaterialTheme.colorScheme
  ElevatedCard(
    onClick = onPlay,
    colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("#$index", color = cs.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Surface(color = cs.secondaryContainer, shape = RoundedCornerShape(6.dp)) {
          Text(
            track.format.ifBlank { "Stream" },
            color = cs.onSecondaryContainer,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Text(track.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(subtitle, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onPlay, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), modifier = Modifier.weight(1f)) {
          Text("Play", fontSize = 11.sp, maxLines = 1)
        }
        if (onAddBucket != null) {
          OutlinedButton(onClick = onAddBucket, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            Text("+B", fontSize = 11.sp, maxLines = 1)
          }
        }
      }
    }
  }
}

@Composable
private fun MiniScoreBar(label: String, value: Double, maxVal: Double, color: Color, modifier: Modifier = Modifier) {
  val cs = MaterialTheme.colorScheme
  val progress = (value / maxVal).toFloat().coerceIn(0f, 1f)
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text("$label ${value.toInt()}/${maxVal.toInt()}", fontSize = 10.sp, color = cs.onSurfaceVariant, maxLines = 1)
    LinearProgressIndicator(
      progress = { progress },
      color = color,
      trackColor = cs.surfaceContainerHighest,
      modifier = Modifier
        .fillMaxWidth()
        .height(4.dp)
        .clip(RoundedCornerShape(2.dp)),
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileItemDetailScreen(
  item: ArchiveItem,
  ui: TvUiState,
  context: Context,
  isNarrow: Boolean,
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
  val cs = MaterialTheme.colorScheme
  val isFav = ui.persisted.favorites.any { it.identifier == item.identifier }
  var sourceFilter by remember(item.identifier) { mutableStateOf(FileSourceFilter.ALL) }
  val categoryScopedFiles = remember(ui.itemFiles, ui.selectedFileCategory) {
    ui.itemFiles.filter { ui.selectedFileCategory == null || it.category == ui.selectedFileCategory }
  }
  val origCount = remember(categoryScopedFiles) { categoryScopedFiles.count { it.source.equals("original", ignoreCase = true) } }
  val derivCount = categoryScopedFiles.size - origCount
  val visibleFiles = remember(categoryScopedFiles, sourceFilter) {
    categoryScopedFiles.filter { f ->
      when (sourceFilter) {
        FileSourceFilter.ALL -> true
        FileSourceFilter.ORIGINAL -> f.source.equals("original", ignoreCase = true)
        FileSourceFilter.DERIVATIVE -> !f.source.equals("original", ignoreCase = true)
      }
    }
  }
  val visibleBatchFiles = remember(visibleFiles) {
    val mediaOnly = visibleFiles.filter {
      (it.category == FileCategory.VIDEO || it.category == FileCategory.AUDIO) &&
        !it.name.endsWith(".gif", ignoreCase = true)
    }
    mediaOnly.ifEmpty { visibleFiles }
  }

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FilledTonalButton(
        onClick = onBack,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      ) { Text("← Back", maxLines = 1) }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          item.title,
          color = cs.onSurface,
          style = if (isNarrow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          "${item.identifier} • ${item.mediatype} • Score ${item.score.total}",
          color = cs.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      D3LikeBurstButton(
        isLiked = isFav,
        inactiveColor = cs.onSurfaceVariant,
        size = 20.dp,
        onToggle = onToggleFavorite,
      )
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(onClick = { onPlayBest(null) }) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})")
      }
      FilledTonalButton(
        onClick = { if (visibleBatchFiles.isNotEmpty()) onAddFilesToFolder(visibleBatchFiles) },
        enabled = visibleBatchFiles.isNotEmpty(),
      ) { Text("+ All to Folder (${visibleBatchFiles.size})") }
      OutlinedButton(onClick = onAddAllPlayable) { Text("+ All Playable to Bucket") }
    }

    val installedMap = remember(context) {
      PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      item { Text("Player:", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
      items(
        listOf(
          PlayerEngine.LIBVLC to "LibVLC",
          PlayerEngine.EXOPLAYER to "ExoPlayer",
          PlayerEngine.VLC to "VLC",
          PlayerEngine.MPV to "MPV",
          PlayerEngine.KODI to "Kodi",
          PlayerEngine.MX_FREE to "MX Player",
          PlayerEngine.SYSTEM_CHOOSER to "Chooser…",
        ),
      ) { (eng, lbl) ->
        val installed = installedMap[eng] ?: true
        val sel = ui.persisted.settings.defaultPlayer == eng
        FilterChip(
          selected = sel,
          onClick = { onPlayBest(eng) },
          label = { Text(if (installed || eng.packageName == null) lbl else "$lbl (Install)", maxLines = 1) },
        )
      }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        FilterChip(
          selected = ui.selectedFileCategory == null,
          onClick = { onSelectCategory(null) },
          label = { Text("All (${ui.itemFiles.size})") },
        )
      }
      items(FileCategory.entries) { cat ->
        val count = ui.itemFiles.count { it.category == cat }
        if (count > 0) {
          FilterChip(
            selected = ui.selectedFileCategory == cat,
            onClick = { onSelectCategory(cat) },
            label = { Text("${cat.label} ($count)") },
          )
        }
      }
    }

    if (ui.itemFiles.isNotEmpty()) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(
            selected = sourceFilter == FileSourceFilter.ALL,
            onClick = { sourceFilter = FileSourceFilter.ALL },
            label = { Text("All Sources (${categoryScopedFiles.size})") },
          )
        }
        item {
          FilterChip(
            selected = sourceFilter == FileSourceFilter.ORIGINAL,
            onClick = { sourceFilter = FileSourceFilter.ORIGINAL },
            label = { Text("Original ($origCount)") },
          )
        }
        item {
          FilterChip(
            selected = sourceFilter == FileSourceFilter.DERIVATIVE,
            onClick = { sourceFilter = FileSourceFilter.DERIVATIVE },
            label = { Text("Derivative ($derivCount)") },
          )
        }
      }
    }

    when {
      ui.loadingFiles -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Scraping files from Archive.org…", color = cs.onSurfaceVariant)
      }
      ui.filesError != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Failed: ${ui.filesError}", color = cs.error)
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 18.dp),
        ) {
          items(visibleFiles, key = { it.name }) { f ->
            val playable = f.category == FileCategory.VIDEO || f.category == FileCategory.AUDIO
            val isDisc = ArchiveRepository.isDiscImageName(f.name)
            val specs = remember(f.name, f.format, f.source, f.width, f.height, f.durationLabel, f.sizeBytes) {
              buildList {
                if (isDisc) add("Disc ISO")
                add(f.format)
                add(f.source)
                if (f.width > 0 && f.height > 0) add("${f.width}×${f.height}")
                if (f.durationLabel.isNotBlank()) add(f.durationLabel)
                if (f.sizeBytes > 0) add(Formatter.formatShortFileSize(context, f.sizeBytes))
              }.joinToString(" • ")
            }
            ElevatedCard(
              onClick = { if (playable) onPlayFile(f, null) else onAddFileToBucket(f) },
              colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(f.name, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(specs, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  if (playable) {
                    Button(
                      onClick = { onPlayFile(f, null) },
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Play", fontSize = 12.sp) }
                    OutlinedButton(
                      onClick = { onPlayFile(f, PlayerEngine.VLC) },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("VLC", fontSize = 12.sp) }
                    if (isDisc || (installedMap[PlayerEngine.KODI] == true)) {
                      OutlinedButton(
                        onClick = { onPlayFile(f, PlayerEngine.KODI) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                      ) { Text("Kodi", fontSize = 12.sp) }
                    }
                    OutlinedButton(
                      onClick = { onPlayFile(f, PlayerEngine.MPV) },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("MPV", fontSize = 12.sp) }
                  }
                  OutlinedButton(
                    onClick = { onAddFileToBucket(f) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  ) { Text("+ Bucket", fontSize = 12.sp) }
                  OutlinedButton(
                    onClick = { onAddFileToFolder(f) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  ) { Text("+ Folder", fontSize = 12.sp) }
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
private fun MobileBucketsScreen(
  ui: TvUiState,
  isNarrow: Boolean,
  onSelectBucket: (String) -> Unit,
  onCreateBucket: (String) -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onPlayTrack: (Int, PlayerEngine?) -> Unit,
  onMoveTrack: (String, Int) -> Unit,
  onRemoveTrack: (String) -> Unit,
  onImportM3uUrl: (String) -> Unit,
  onExportM3u8: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val viewMode = ui.persisted.settings.viewMode
  var newBucketName by remember { mutableStateOf("") }
  var lanM3u8Url by remember(ui.persisted.settings.preferredLanM3u8Url) {
    mutableStateOf(ui.persisted.settings.preferredLanM3u8Url)
  }
  val bucket = ui.activeBucket

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "Stream Buckets & Playlists",
      color = cs.onSurface,
      style = if (isNarrow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.Bold,
    )
    MobileViewModeSelector(current = viewMode, onSelect = onSelectViewMode)

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(ui.persisted.buckets, key = { it.id }) { b ->
        FilterChip(
          selected = b.id == bucket.id,
          onClick = { onSelectBucket(b.id) },
          label = { Text("${b.name} (${b.tracks.size})", maxLines = 1) },
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = newBucketName,
        onValueChange = { newBucketName = it },
        singleLine = true,
        placeholder = { Text("New bucket name…") },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.weight(1f),
      )
      FilledTonalButton(
        onClick = {
          onCreateBucket(newBucketName)
          newBucketName = ""
        },
      ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Create")
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedTextField(
        value = lanM3u8Url,
        onValueChange = { lanM3u8Url = it },
        singleLine = true,
        placeholder = { Text("https://…/playlist.m3u8") },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.weight(1f),
      )
      Button(onClick = { onImportM3uUrl(lanM3u8Url) }) { Text("Import") }
    }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      if (bucket.tracks.isNotEmpty()) {
        Button(onClick = { onPlayTrack(0, null) }) { Text("Play Queue (${bucket.tracks.size})") }
        OutlinedButton(onClick = onExportM3u8) { Text("Export .m3u8") }
      }
      AssistChip(
        onClick = {
          val u = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8"
          lanM3u8Url = u
          onImportM3uUrl(u)
        },
        label = { Text("Load Hindi Dolby/DTS M3U8", maxLines = 1) },
      )
    }

    if (bucket.tracks.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Bucket \"${bucket.name}\" is empty. Add streams from Search Results or import an M3U8 URL.", color = cs.onSurfaceVariant)
      }
    } else if (viewMode == VaultViewMode.GRID) {
      LazyVerticalGrid(
        columns = GridCells.Fixed(if (isNarrow) 2 else 3),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
      ) {
        gridItemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          MobileTrackGridCard(
            index = idx + 1,
            track = t,
            subtitle = t.url,
            onPlay = { onPlayTrack(idx, null) },
          )
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (viewMode == VaultViewMode.LIST) 6.dp else 8.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
      ) {
        itemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          ElevatedCard(
            onClick = { onPlayTrack(idx, null) },
            colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            if (viewMode == VaultViewMode.LIST) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(t.format, color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalIconButton(onClick = { onPlayTrack(idx, null) }, modifier = Modifier.size(34.dp)) {
                  Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(onClick = { onRemoveTrack(t.id) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("Del", fontSize = 11.sp) }
              }
            } else {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                  Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${t.format} • ${t.url}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                MobileLogoActionStrip(
                  onPlay = { onPlayTrack(idx, null) },
                  onPlayVlc = { onPlayTrack(idx, PlayerEngine.VLC) },
                  onPlayMpv = { onPlayTrack(idx, PlayerEngine.MPV) },
                  onAddBucket = null,
                  canMoveUp = idx > 0,
                  canMoveDown = idx < bucket.tracks.lastIndex,
                  onMoveUp = { onMoveTrack(t.id, -1) },
                  onMoveDown = { onMoveTrack(t.id, 1) },
                  onRemove = { onRemoveTrack(t.id) },
                )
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
private fun MobileFoldersScreen(
  ui: TvUiState,
  isNarrow: Boolean,
  viewModel: VaultViewModel,
  context: Context,
  onShareM3u8File: (String) -> Unit,
) {
  val cs = MaterialTheme.colorScheme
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

  val isFiltering = ui.folderFilteringActive
  val searchMatches = ui.folderSearchMatches
  val filteredTrackQueue = remember(searchMatches) { searchMatches.map { it.track } }
  val matchingSubfolders = remember(subfolders, ui.folderQuery, isFiltering) {
    val q = ui.folderQuery.trim()
    if (!isFiltering || q.isBlank()) emptyList()
    else subfolders.filter { it.name.contains(q, ignoreCase = true) }
  }
  val viewMode = ui.persisted.settings.viewMode

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (currentFolder != null) {
        FilledTonalButton(
          onClick = { viewModel.navigateFolderUp() },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text("↑ Up", fontSize = 12.sp) }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = currentFolder?.name ?: "Folders & Library",
          color = cs.onSurface,
          style = if (isNarrow) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = if (currentFolder == null) {
            "Video Songs & Audio Songs • Rust-indexed instant search"
          } else {
            "${viewModel.folderFullPathLabel(currentFolder.id)} • ${subfolders.size} subfolders • ${currentFolder.tracks.size} items"
          },
          color = cs.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (currentFolder != null) {
        OutlinedButton(
          onClick = {
            renamingFolderId = currentFolder.id
            renameDraft = currentFolder.name
          },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text("Rename", fontSize = 12.sp) }
        OutlinedButton(
          onClick = { viewModel.deleteFolder(currentFolder.id) },
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
        ) { Text("Delete", fontSize = 12.sp) }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      MobileViewModeSelector(current = viewMode, onSelect = { viewModel.setViewMode(it) })
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        FilterChip(
          selected = ui.currentFolderId == null,
          onClick = { viewModel.openFolder(null) },
          label = { Text("Root ($rootCount)") },
        )
      }
      items(breadcrumbs, key = { it.id }) { crumb ->
        FilterChip(
          selected = crumb.id == ui.currentFolderId,
          onClick = { viewModel.openFolder(crumb.id) },
          label = { Text("› ${crumb.name} (${ui.folderSubtreeCounts[crumb.id] ?: crumb.tracks.size})") },
        )
      }
      item {
        FilterChip(
          selected = showManageControls,
          onClick = { showManageControls = !showManageControls },
          label = { Text(if (showManageControls) "Hide New / M3U8" else "+ New / M3U8") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = cs.secondaryContainer,
            selectedLabelColor = cs.onSecondaryContainer,
          ),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PillSearchInput(
        value = ui.folderQuery,
        onValueChange = { viewModel.updateFolderQuery(it) },
        placeholder = if (currentFolder == null) "Search all folders (title, Atmos, DTS, FLAC…)" else "Search inside ${currentFolder.name}…",
        onSubmit = {},
        onClear = { viewModel.clearFolderFilters() },
        modifier = Modifier.weight(1f),
      )
      if (isFiltering && searchMatches.isNotEmpty()) {
        Button(
          onClick = { viewModel.playTracks(context, filteredTrackQueue, 0, null) },
          shape = CircleShape,
        ) { Text("Play (${searchMatches.size})", maxLines = 1) }
        OutlinedButton(
          onClick = { viewModel.addTracksToActiveBucket(filteredTrackQueue) },
          shape = CircleShape,
        ) { Text("+ Bucket", maxLines = 1) }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      MobileViewModeSelector(current = viewMode, onSelect = { viewModel.setViewMode(it) })
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(listOf(FolderTypeFilter.ALL, FolderTypeFilter.VIDEO, FolderTypeFilter.AUDIO)) { tf ->
        FilterChip(
          selected = ui.folderTypeFilter == tf,
          onClick = { viewModel.setFolderTypeFilter(tf) },
          label = { Text(tf.label) },
        )
      }
      items(FileSourceFilter.entries) { sf ->
        val lbl = when (sf) {
          FileSourceFilter.ALL -> "All Sources"
          FileSourceFilter.ORIGINAL -> "Original"
          FileSourceFilter.DERIVATIVE -> "Derivative"
        }
        FilterChip(
          selected = ui.folderSourceFilter == sf,
          onClick = { viewModel.setFolderSourceFilter(sf) },
          label = { Text(lbl) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = cs.secondaryContainer,
            selectedLabelColor = cs.onSecondaryContainer,
          ),
        )
      }
      items(FolderAudioCodecFilter.entries) { af ->
        FilterChip(
          selected = ui.folderAudioFilter == af,
          onClick = { viewModel.setFolderAudioFilter(af) },
          label = { Text(af.label) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = cs.tertiaryContainer,
            selectedLabelColor = cs.onTertiaryContainer,
          ),
        )
      }
    }

    if (showManageControls || (ui.persisted.folders.isEmpty() && !ui.isInitializing)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          singleLine = true,
          placeholder = {
            Text(
              if (currentFolder == null) "New folder (e.g. Video)" else "Subfolder in ${currentFolder.name}…",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            val created = viewModel.createFolder(newFolderName, ui.currentFolderId)
            if (created != null) newFolderName = ""
          },
        ) { Text(if (currentFolder == null) "+ Folder" else "+ Sub", maxLines = 1) }
      }
    }

    if (renamingFolderId != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = renameDraft,
          onValueChange = { renameDraft = it },
          singleLine = true,
          placeholder = { Text("New folder name") },
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.weight(1f),
        )
        Button(
          onClick = {
            renamingFolderId?.let { viewModel.renameFolder(it, renameDraft) }
            renamingFolderId = null
          },
        ) { Text("Save") }
        OutlinedButton(onClick = { renamingFolderId = null }) { Text("Cancel") }
      }
    }

    if (currentFolder != null && !isFiltering) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (currentFolder.tracks.isNotEmpty()) {
          Button(onClick = { viewModel.playFolderTrack(context, currentFolder.id, 0, null) }) {
            Text("Play Queue (${currentFolder.tracks.size})")
          }
          OutlinedButton(onClick = { viewModel.addTracksToActiveBucket(currentFolder.tracks) }) {
            Text("+ All → Bucket")
          }
          OutlinedButton(
            onClick = {
              viewModel.exportFolderM3u8(currentFolder.id)?.let { file ->
                onShareM3u8File(file.absolutePath)
              }
            },
          ) { Text("Export .m3u8") }
        }
      }
      if (showManageControls) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = m3uImportUrl,
            onValueChange = { m3uImportUrl = it },
            singleLine = true,
            placeholder = { Text("Import M3U8 URL…") },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = {
              if (m3uImportUrl.isNotBlank()) {
                viewModel.importM3uToFolder(m3uImportUrl, currentFolder.id)
                m3uImportUrl = ""
              }
            },
          ) { Text("Import") }
        }
      }
    }

    if (isFiltering) {
      if (matchingSubfolders.isEmpty() && searchMatches.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("No matching tracks or folders. Clear filters above.", color = cs.onSurfaceVariant)
        }
      } else if (viewMode == VaultViewMode.GRID) {
        LazyVerticalGrid(
          columns = GridCells.Fixed(if (isNarrow) 2 else 3),
          modifier = Modifier.fillMaxSize(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(bottom = 18.dp),
        ) {
          if (matchingSubfolders.isNotEmpty()) {
            item(key = "mob_match_sub_hdr", span = { GridItemSpan(maxLineSpan) }) {
              Text("Matching Subfolders (${matchingSubfolders.size})", color = cs.secondary, style = MaterialTheme.typography.labelLarge)
            }
            gridItemsIndexed(matchingSubfolders, key = { _, f -> "mob_mf_${f.id}" }) { _, folder ->
              val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
              MobileFolderGridCard(name = folder.name, meta = "$totalSongs songs", onClick = { viewModel.openFolder(folder.id) })
            }
          }
          if (searchMatches.isNotEmpty()) {
            item(key = "mob_match_tr_hdr", span = { GridItemSpan(maxLineSpan) }) {
              Text("Matching Songs (${searchMatches.size})", color = cs.secondary, style = MaterialTheme.typography.labelLarge)
            }
            gridItemsIndexed(searchMatches, key = { _, m -> "mob_sm_${m.folder.id}_${m.track.id}" }) { idx, m ->
              val t = m.track
              val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
              MobileTrackGridCard(
                index = idx + 1,
                track = t,
                subtitle = "$srcTag${m.folderPath}",
                onPlay = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
                onAddBucket = { viewModel.addTrackToActiveBucket(t) },
              )
            }
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(if (viewMode == VaultViewMode.LIST) 6.dp else 8.dp),
          contentPadding = PaddingValues(bottom = 18.dp),
        ) {
          if (matchingSubfolders.isNotEmpty()) {
            item(key = "mob_match_sub_hdr") {
              Text("Matching Subfolders (${matchingSubfolders.size})", color = cs.secondary, style = MaterialTheme.typography.labelLarge)
            }
            items(matchingSubfolders, key = { "mob_mf_${it.id}" }) { folder ->
              val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
              ElevatedCard(
                onClick = { viewModel.openFolder(folder.id) },
                colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(VaultFolderIcon, contentDescription = null, tint = cs.tertiary, modifier = Modifier.size(22.dp))
                  Text(folder.name, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                  Text("$totalSongs songs", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
              }
            }
          }
          if (searchMatches.isNotEmpty()) {
            item(key = "mob_match_tr_hdr") {
              Text("Matching Songs (${searchMatches.size})", color = cs.secondary, style = MaterialTheme.typography.labelLarge)
            }
            itemsIndexed(searchMatches, key = { _, m -> "mob_sm_${m.folder.id}_${m.track.id}" }) { idx, m ->
              val t = m.track
              val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
              ElevatedCard(
                onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
                colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth(),
              ) {
                if (viewMode == VaultViewMode.LIST) {
                  Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text("${m.folderPath} • $srcTag${t.format}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalIconButton(onClick = { viewModel.playTracks(context, filteredTrackQueue, idx, null) }, modifier = Modifier.size(34.dp)) {
                      Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
                    }
                    OutlinedButton(onClick = { viewModel.addTrackToActiveBucket(t) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("+B", fontSize = 11.sp) }
                  }
                } else {
                  Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                      Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${m.folderPath} • $srcTag${t.format}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    }
                    MobileLogoActionStrip(
                      onPlay = { viewModel.playTracks(context, filteredTrackQueue, idx, null) },
                      onPlayVlc = { viewModel.playTracks(context, filteredTrackQueue, idx, PlayerEngine.VLC) },
                      onPlayMpv = { viewModel.playTracks(context, filteredTrackQueue, idx, PlayerEngine.MPV) },
                      onAddBucket = { viewModel.addTrackToActiveBucket(t) },
                      canMoveUp = false,
                      canMoveDown = false,
                      onMoveUp = null,
                      onMoveDown = null,
                      onRemove = null,
                    )
                  }
                }
              }
            }
          }
        }
      }
    } else if (ui.isInitializing && subfolders.isEmpty()) {
      Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text("Indexing library in Rust…", color = cs.onSurfaceVariant)
      }
    } else if (subfolders.isEmpty() && (currentFolder == null || currentFolder.tracks.isEmpty())) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = if (currentFolder == null) {
            "No folders yet. Tap + New / M3U8 above to create folders."
          } else {
            "Folder \"${currentFolder.name}\" is empty. Add subfolders or save files via + Folder."
          },
          color = cs.onSurfaceVariant,
        )
      }
    } else if (viewMode == VaultViewMode.GRID) {
      LazyVerticalGrid(
        columns = GridCells.Fixed(if (isNarrow) 2 else 3),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
      ) {
        if (subfolders.isNotEmpty()) {
          item(key = "mob_subfolders_header", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              text = if (currentFolder == null) "Library Roots (${subfolders.size})" else "Languages & Subfolders (${subfolders.size})",
              color = cs.secondary,
              style = MaterialTheme.typography.labelLarge,
            )
          }
          gridItemsIndexed(subfolders, key = { _, f -> "mfolder_${f.id}" }) { _, folder ->
            val childCount = remember(ui.persisted.folders, folder.id) { ui.persisted.folders.count { it.parentId == folder.id } }
            val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
            MobileFolderGridCard(
              name = folder.name,
              meta = if (childCount > 0) "$childCount sub • $totalSongs songs" else "$totalSongs songs",
              onClick = { viewModel.openFolder(folder.id) },
            )
          }
        }
        if (currentFolder != null && currentFolder.tracks.isNotEmpty()) {
          item(key = "mob_tracks_header", span = { GridItemSpan(maxLineSpan) }) {
            Text(
              text = "Saved Media (${currentFolder.tracks.size})",
              color = cs.secondary,
              style = MaterialTheme.typography.labelLarge,
            )
          }
          gridItemsIndexed(currentFolder.tracks, key = { _, t -> "mftrack_${t.id}" }) { idx, t ->
            val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
            MobileTrackGridCard(
              index = idx + 1,
              track = t,
              subtitle = "$srcTag${t.format}",
              onPlay = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
              onAddBucket = { viewModel.addTrackToActiveBucket(t) },
            )
          }
        }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (viewMode == VaultViewMode.LIST) 6.dp else 10.dp),
        contentPadding = PaddingValues(bottom = 18.dp),
      ) {
        if (subfolders.isNotEmpty()) {
          item(key = "mob_subfolders_header") {
            Text(
              text = if (currentFolder == null) "Library Roots (${subfolders.size})" else "Languages & Subfolders (${subfolders.size})",
              color = cs.secondary,
              style = MaterialTheme.typography.labelLarge,
            )
          }
          items(subfolders, key = { "mfolder_${it.id}" }) { folder ->
            val childCount = remember(ui.persisted.folders, folder.id) { ui.persisted.folders.count { it.parentId == folder.id } }
            val totalSongs = ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size
            ElevatedCard(
              onClick = { viewModel.openFolder(folder.id) },
              colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(if (viewMode == VaultViewMode.LIST) 10.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                  Surface(
                    color = cs.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.size(if (viewMode == VaultViewMode.LIST) 34.dp else 40.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(VaultFolderIcon, contentDescription = null, tint = cs.onTertiaryContainer, modifier = Modifier.size(20.dp))
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(folder.name, color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      if (childCount > 0) "$childCount subfolders • $totalSongs songs" else "$totalSongs songs",
                      color = cs.onSurfaceVariant,
                      style = MaterialTheme.typography.bodySmall,
                    )
                  }
                  FilledTonalButton(
                    onClick = { viewModel.openFolder(folder.id) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  ) { Text("Open", fontSize = 12.sp) }
                }
                if (viewMode == VaultViewMode.DETAILED_LIST) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (folder.tracks.isNotEmpty()) {
                      Button(
                        onClick = { viewModel.playFolderTrack(context, folder.id, 0, null) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                      ) { Text("Play", fontSize = 12.sp) }
                    }
                    OutlinedButton(
                      onClick = {
                        renamingFolderId = folder.id
                        renameDraft = folder.name
                      },
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("Rename", fontSize = 12.sp) }
                    D3HoldDeleteButton(
                      onConfirmedDelete = { viewModel.deleteFolder(folder.id) },
                      size = 34.dp,
                    )
                  }
                }
              }
            }
          }
        }

        if (currentFolder != null && currentFolder.tracks.isNotEmpty()) {
          item(key = "mob_tracks_header") {
            Text(
              text = "Saved Media (${currentFolder.tracks.size})",
              color = cs.secondary,
              style = MaterialTheme.typography.labelLarge,
            )
          }
          itemsIndexed(currentFolder.tracks, key = { _, t -> "mftrack_${t.id}" }) { idx, t ->
            val srcTag = if (t.source.isNotBlank()) "${t.source} • " else ""
            ElevatedCard(
              onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
              colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
              modifier = Modifier.fillMaxWidth(),
            ) {
              if (viewMode == VaultViewMode.LIST) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$srcTag${t.format}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  FilledTonalIconButton(onClick = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(16.dp))
                  }
                  OutlinedButton(onClick = { viewModel.addTrackToActiveBucket(t) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) { Text("+B", fontSize = 11.sp) }
                }
              } else {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Text("#${idx + 1}", color = cs.tertiary, fontWeight = FontWeight.Bold)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(t.title, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                      Text("$srcTag${t.format} • ${t.url}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  MobileLogoActionStrip(
                    onPlay = { viewModel.playFolderTrack(context, currentFolder.id, idx, null) },
                    onPlayVlc = { viewModel.playFolderTrack(context, currentFolder.id, idx, PlayerEngine.VLC) },
                    onPlayMpv = { viewModel.playFolderTrack(context, currentFolder.id, idx, PlayerEngine.MPV) },
                    onAddBucket = { viewModel.addTrackToActiveBucket(t) },
                    canMoveUp = idx > 0,
                    canMoveDown = idx < currentFolder.tracks.lastIndex,
                    onMoveUp = { viewModel.moveFolderTrack(currentFolder.id, t.id, -1) },
                    onMoveDown = { viewModel.moveFolderTrack(currentFolder.id, t.id, 1) },
                    onRemove = { viewModel.removeFolderTrack(currentFolder.id, t.id) },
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MobileFolderPickerSheet(
  pending: PendingMobileFolderAdd,
  viewModel: VaultViewModel,
  ui: TvUiState,
  onDismiss: () -> Unit,
  onConfirmFolder: (folderId: String, allPlayableItem: Boolean, createAlbumSubfolder: Boolean) -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var newFolderName by remember { mutableStateOf("") }
  var newParentId by remember { mutableStateOf<String?>(ui.currentFolderId) }
  var includeAllPlayable by remember(pending) {
    mutableStateOf(pending !is PendingMobileFolderAdd.Item || pending.allPlayable)
  }
  var createAlbumSubfolder by remember(pending) { mutableStateOf(false) }
  val tree = remember(ui.persisted.folders) { viewModel.flattenedFolders() }
  val titleText = when (pending) {
    is PendingMobileFolderAdd.Item -> "Save \"${pending.item.title}\""
    is PendingMobileFolderAdd.Files -> if (pending.files.size > 1) {
      "Save ${pending.files.size} Files to Folder"
    } else {
      "Save \"${pending.files.firstOrNull()?.name ?: pending.item.title}\""
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = cs.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 18.dp)
        .padding(bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(titleText, color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text("Pick a destination folder or build a Video / Audio language subfolder.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)

      if (pending is PendingMobileFolderAdd.Item) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = includeAllPlayable,
            onClick = { includeAllPlayable = true },
            label = { Text("All Playable (Album / Group)") },
          )
          FilterChip(
            selected = !includeAllPlayable,
            onClick = { includeAllPlayable = false },
            label = { Text("Best 1 File Only") },
          )
          if (includeAllPlayable) {
            FilterChip(
              selected = createAlbumSubfolder,
              onClick = { createAlbumSubfolder = !createAlbumSubfolder },
              label = { Text("Save as Album Subfolder") },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = if (newParentId == null) "Parent: Root" else "Parent: ${viewModel.folderFullPathLabel(newParentId!!)}",
          color = cs.secondary,
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.weight(1f),
        )
        if (newParentId != null) {
          TextButton(onClick = { newParentId = null }) { Text("Reset Root") }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          singleLine = true,
          placeholder = {
            Text(
              if (newParentId == null) "New folder (e.g. Video)" else "Subfolder (e.g. Kannada)",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          shape = MaterialTheme.shapes.medium,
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
        ) { Text("Create") }
        Button(
          onClick = {
            val created = viewModel.createFolder(newFolderName, newParentId)
            if (created != null) {
              newFolderName = ""
              onConfirmFolder(created.id, includeAllPlayable, createAlbumSubfolder)
            }
          },
        ) { Text("Add") }
      }

      HorizontalDivider(color = cs.outlineVariant)

      if (tree.isEmpty()) {
        Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
          Text("No folders yet. Create one above.", color = cs.onSurfaceVariant)
        }
      } else {
        LazyColumn(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 320.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(tree, key = { it.first.id }) { (folder, depth) ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = (depth * 14).dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              ElevatedCard(
                onClick = { onConfirmFolder(folder.id, includeAllPlayable, createAlbumSubfolder) },
                colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainer),
                modifier = Modifier.weight(1f),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(VaultFolderIcon, contentDescription = null, tint = cs.tertiary, modifier = Modifier.size(18.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(folder.name, color = cs.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                      "${viewModel.folderFullPathLabel(folder.id)} • ${ui.folderSubtreeCounts[folder.id] ?: folder.tracks.size}",
                      color = cs.onSurfaceVariant,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text("Save →", color = cs.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
              }
              OutlinedButton(
                onClick = { newParentId = folder.id },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
              ) { Text("+ Sub", fontSize = 11.sp) }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileFavoritesScreen(
  favorites: List<ArchiveItem>,
  onInspect: (ArchiveItem) -> Unit,
  onPlayBest: (ArchiveItem) -> Unit,
  onRemove: (ArchiveItem) -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("Saved Favorites", color = cs.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    if (favorites.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No favorites saved yet. Open any Archive.org item and tap the bookmark.", color = cs.onSurfaceVariant)
      }
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
        items(favorites, key = { it.identifier }) { item ->
          ElevatedCard(
            onClick = { onInspect(item) },
            colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(item.title, color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
              Text("${item.identifier} • ${item.mediatype}", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onPlayBest(item) }) { Text("Play Best") }
                OutlinedButton(onClick = { onRemove(item) }) { Text("Remove") }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MobileSettingsScreen(
  ui: TvUiState,
  context: Context,
  onSelectPlayer: (PlayerEngine) -> Unit,
  onSelectPassthrough: (AudioPassthroughMode) -> Unit,
  onSelectThemeMode: (AppThemeMode) -> Unit,
  onSelectViewMode: (VaultViewMode) -> Unit,
  onToggleDynamicColor: (Boolean) -> Unit,
  onToggleDeepScrape: (Boolean) -> Unit,
  onToggleStreamProxy: (Boolean) -> Unit,
  onSyncCatalog: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val settings = ui.persisted.settings
  val installedMap = remember(context) {
    PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
  }
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    contentPadding = PaddingValues(bottom = 24.dp),
  ) {
    item {
      Text("Appearance & Engine", color = cs.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      Spacer(modifier = Modifier.height(4.dp))
      Text("Material 3 appearance, Rust native engine, and player preferences.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }

    item {
      Text("Default Layout Mode (Search, Folders & Buckets)", color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Spacer(modifier = Modifier.height(6.dp))
      MobileViewModeSelector(current = settings.viewMode, onSelect = onSelectViewMode)
    }

    item { Text("Material 3 Theme", color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
    items(AppThemeMode.entries) { mode ->
      val selected = settings.themeMode == mode
      ElevatedCard(
        onClick = { onSelectThemeMode(mode) },
        colors = CardDefaults.elevatedCardColors(
          containerColor = if (selected) cs.primaryContainer else cs.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            mode.label,
            color = if (selected) cs.onPrimaryContainer else cs.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
          )
          if (selected) {
            Text("Active", color = cs.primary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    item {
      ElevatedCard(
        onClick = { onToggleDynamicColor(!settings.dynamicColor) },
        colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Material You Dynamic Color", color = cs.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("Match app palette to device wallpaper (Android 12+).", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = settings.dynamicColor, onCheckedChange = onToggleDynamicColor)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text("Default Media Player", color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    items(PlayerEngine.entries, key = { it.name }) { engine ->
      val installed = installedMap[engine] ?: true
      val selected = settings.defaultPlayer == engine
      ElevatedCard(
        onClick = { onSelectPlayer(engine) },
        colors = CardDefaults.elevatedCardColors(
          containerColor = if (selected) cs.primaryContainer else cs.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(engine.label, color = if (selected) cs.onPrimaryContainer else cs.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (engine.packageName != null) {
              Text(
                text = if (installed) "Installed (${engine.packageName})" else "Not detected (${engine.packageName})",
                color = if (installed) cs.secondary else cs.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
          if (selected) Text("Active", color = cs.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text("HDMI Audio Output & Passthrough", color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    items(AudioPassthroughMode.entries) { mode ->
      val selected = settings.passthroughMode == mode
      ElevatedCard(
        onClick = { onSelectPassthrough(mode) },
        colors = CardDefaults.elevatedCardColors(
          containerColor = if (selected) cs.secondaryContainer else cs.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(mode.label, color = if (selected) cs.onSecondaryContainer else cs.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
              when (mode) {
                AudioPassthroughMode.AUTO_PASSTHROUGH -> "Passes AC3 / E-AC3 / DTS / TrueHD natively when HDMI AVR supports it."
                AudioPassthroughMode.FORCE_PASSTHROUGH -> "Forces optical/HDMI IEC61937 bitstream passthrough for AVRs & soundbars."
                AudioPassthroughMode.PCM_STEREO -> "Decodes surround audio inside app to PCM Stereo."
              },
              color = cs.onSurfaceVariant,
              style = MaterialTheme.typography.bodySmall,
            )
          }
          if (selected) Text("Active", color = cs.secondary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text("Rust Native Core & Proxy", color = cs.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    item {
      ElevatedCard(
        onClick = { onToggleStreamProxy(!settings.useStreamBoosterProxy) },
        colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Rust Range Stream Booster", color = cs.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("Buffers parallel 512 KB read-ahead chunks in 24 MB native Rust RAM cache.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = settings.useStreamBoosterProxy, onCheckedChange = onToggleStreamProxy)
        }
      }
    }
    item {
      ElevatedCard(
        onClick = { onToggleDeepScrape(!settings.deepScrapeEnabled) },
        colors = CardDefaults.elevatedCardColors(containerColor = cs.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Deep Candidate Scrape Pool", color = cs.onSurface, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("Fetch 70 items per Archive.org pool instead of 45.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
          }
          Switch(checked = settings.deepScrapeEnabled, onCheckedChange = onToggleDeepScrape)
        }
      }
    }
    item {
      FilledTonalButton(
        onClick = onSyncCatalog,
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Re-Sync 4,656 Curated Excel Songs into Folders") }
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

private val VaultFolderIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Folder", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(10f, 4f); lineTo(4f, 4f); curveTo(2.89f, 4f, 2f, 4.89f, 2f, 6f); lineTo(2f, 18f); curveTo(2f, 19.1f, 2.89f, 20f, 4f, 20f); lineTo(20f, 20f); curveTo(21.1f, 20f, 22f, 19.1f, 22f, 18f); lineTo(22f, 8f); curveTo(22f, 6.89f, 21.1f, 6f, 20f, 6f); lineTo(12f, 6f); lineTo(10f, 4f); close()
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

private val VaultCloseIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Close", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f); lineTo(5f, 6.41f); lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f); lineTo(12f, 13.41f); lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
    }
  }.build()
}

@Composable
private fun MobileLogoTile(
  bgColor: Color,
  borderColor: Color,
  enabled: Boolean = true,
  onClick: () -> Unit,
  content: @Composable () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(width = 36.dp, height = 30.dp)
      .clip(RoundedCornerShape(D3Radius.Sm))
      .background(if (enabled) bgColor else bgColor.copy(alpha = 0.35f))
      .border(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.3f), RoundedCornerShape(D3Radius.Sm))
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Composable
private fun MobileLogoActionStrip(
  onPlay: () -> Unit,
  onPlayVlc: () -> Unit,
  onPlayMpv: () -> Unit,
  onAddBucket: (() -> Unit)?,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onMoveUp: (() -> Unit)?,
  onMoveDown: (() -> Unit)?,
  onRemove: (() -> Unit)?,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    horizontalArrangement = Arrangement.spacedBy(5.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    MobileLogoTile(bgColor = cs.primary, borderColor = cs.primary, onClick = onPlay) {
      VaultPlayTriangleIcon(tint = Color.White, modifier = Modifier.size(14.dp))
    }
    MobileLogoTile(bgColor = cs.surfaceContainerHigh, borderColor = cs.outline, onClick = onPlayVlc) {
      VaultVlcConeLogo(Modifier.size(17.dp))
    }
    MobileLogoTile(bgColor = cs.surfaceContainerHigh, borderColor = cs.outline, onClick = onPlayMpv) {
      VaultMpvCircleLogo(Modifier.size(17.dp))
    }
    if (onAddBucket != null) {
      MobileLogoTile(bgColor = cs.tertiaryContainer, borderColor = cs.tertiary.copy(alpha = 0.5f), onClick = onAddBucket) {
        VaultBucketAddLogo(tint = cs.onTertiaryContainer, modifier = Modifier.size(15.dp))
      }
    }
    if (onMoveUp != null) {
      MobileLogoTile(bgColor = cs.surfaceContainerHigh, borderColor = cs.outline, enabled = canMoveUp, onClick = onMoveUp) {
        VaultArrowUpLogo(tint = if (canMoveUp) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
      }
    }
    if (onMoveDown != null) {
      MobileLogoTile(bgColor = cs.surfaceContainerHigh, borderColor = cs.outline, enabled = canMoveDown, onClick = onMoveDown) {
        VaultArrowDownLogo(tint = if (canMoveDown) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.4f), modifier = Modifier.size(14.dp))
      }
    }
    if (onRemove != null) {
      MobileLogoTile(bgColor = cs.error.copy(alpha = 0.14f), borderColor = cs.error.copy(alpha = 0.45f), onClick = onRemove) {
        VaultTrashLogo(tint = cs.error, modifier = Modifier.size(15.dp))
      }
    }
  }
}
