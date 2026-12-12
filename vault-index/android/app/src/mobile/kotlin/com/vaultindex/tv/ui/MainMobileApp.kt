package com.vaultindex.tv.ui

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.vaultindex.tv.ui.theme.VaultBgSurface
import com.vaultindex.tv.ui.theme.VaultBorder
import com.vaultindex.tv.ui.theme.VaultIvory
import com.vaultindex.tv.ui.theme.VaultMuted
import com.vaultindex.tv.ui.theme.VaultPatina
import com.vaultindex.tv.ui.theme.VaultSky
import com.vaultindex.tv.ui.theme.VaultVermilion
import com.vaultindex.tv.ui.theme.VaultVermilionBright
import java.util.Locale

@Composable
fun MainMobileApp(
  viewModel: VaultViewModel,
  onVoiceSearch: () -> Unit,
  onShareM3u8File: (String) -> Unit,
  onExitApp: () -> Unit,
) {
  val ui by viewModel.ui.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val bucketCount = ui.persisted.buckets.sumOf { it.tracks.size }
  val favCount = ui.persisted.favorites.size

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
    val isTabletWide = maxWidth >= 720.dp
    val isNarrowPhone = maxWidth < 540.dp

    val contentBlock: @Composable (Modifier) -> Unit = { contentMod ->
      Column(modifier = contentMod.fillMaxSize()) {
        if (!ui.statusBanner.isNullOrBlank()) {
          Surface(
            color = VaultBgElevated,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, VaultVermilionBright.copy(alpha = 0.6f)),
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 10.dp),
          ) {
            Text(
              text = ui.statusBanner.orEmpty(),
              color = VaultIvory,
              fontSize = 13.sp,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
          }
        }

        if (ui.selectedItem != null) {
          MobileItemDetailScreen(
            item = ui.selectedItem!!,
            ui = ui,
            context = context,
            isNarrow = isNarrowPhone,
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
              onInspectItem = { viewModel.openItemDetail(it) },
              onQuickPlayBest = { viewModel.playBestForItem(context, it) },
              onQuickBucketAdd = { viewModel.quickAddItemBestToBucket(it) },
            )

            TvNavSection.BUCKETS -> MobileBucketsScreen(
              ui = ui,
              isNarrow = isNarrowPhone,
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
              onToggleDeepScrape = { enabled -> viewModel.updateSettings { it.copy(deepScrapeEnabled = enabled) } },
              onToggleStreamProxy = { enabled -> viewModel.updateSettings { it.copy(useStreamBoosterProxy = enabled) } },
            )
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
          containerColor = VaultBgSurface,
          contentColor = VaultIvory,
          modifier = Modifier.fillMaxHeight(),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 12.dp, bottom = 14.dp, start = 6.dp, end = 6.dp),
          ) {
            Text(
              text = "Vault",
              fontFamily = FontFamily.Serif,
              fontSize = 18.sp,
              color = VaultIvory,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = "Index",
              fontSize = 11.sp,
              color = VaultVermilionBright,
              fontWeight = FontWeight.Bold,
            )
          }
          val itemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = Color.White,
            selectedTextColor = VaultIvory,
            indicatorColor = VaultVermilion,
            unselectedIconColor = VaultMuted,
            unselectedTextColor = VaultMuted,
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.SEARCH,
            onClick = { viewModel.setSection(TvNavSection.SEARCH) },
            icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
            label = { Text("Search", maxLines = 1) },
            colors = itemColors,
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.BUCKETS,
            onClick = { viewModel.setSection(TvNavSection.BUCKETS) },
            icon = { Icon(VaultPlaylistIcon, contentDescription = "Buckets") },
            label = { Text("Buckets ($bucketCount)", maxLines = 1) },
            colors = itemColors,
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.FAVORITES,
            onClick = { viewModel.setSection(TvNavSection.FAVORITES) },
            icon = { Icon(VaultBookmarkIcon, contentDescription = "Favorites") },
            label = { Text("Saved ($favCount)", maxLines = 1) },
            colors = itemColors,
          )
          NavigationRailItem(
            selected = ui.navSection == TvNavSection.SETTINGS,
            onClick = { viewModel.setSection(TvNavSection.SETTINGS) },
            icon = { Icon(Icons.Default.Settings, contentDescription = "Players") },
            label = { Text("Players", maxLines = 1) },
            colors = itemColors,
          )
        }
        contentBlock(Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 14.dp))
      }
    } else {
      Scaffold(
        containerColor = VaultBgCanvas,
        bottomBar = {
          NavigationBar(containerColor = VaultBgSurface) {
            val navColors = NavigationBarItemDefaults.colors(
              selectedIconColor = Color.White,
              selectedTextColor = VaultIvory,
              indicatorColor = VaultVermilion,
              unselectedIconColor = VaultMuted,
              unselectedTextColor = VaultMuted,
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.SEARCH,
              onClick = { viewModel.setSection(TvNavSection.SEARCH) },
              icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
              label = { Text("Search", maxLines = 1) },
              colors = navColors,
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.BUCKETS,
              onClick = { viewModel.setSection(TvNavSection.BUCKETS) },
              icon = { Icon(VaultPlaylistIcon, contentDescription = "Buckets") },
              label = { Text("Buckets", maxLines = 1) },
              colors = navColors,
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.FAVORITES,
              onClick = { viewModel.setSection(TvNavSection.FAVORITES) },
              icon = { Icon(VaultBookmarkIcon, contentDescription = "Saved") },
              label = { Text("Saved", maxLines = 1) },
              colors = navColors,
            )
            NavigationBarItem(
              selected = ui.navSection == TvNavSection.SETTINGS,
              onClick = { viewModel.setSection(TvNavSection.SETTINGS) },
              icon = { Icon(Icons.Default.Settings, contentDescription = "Players") },
              label = { Text("Players", maxLines = 1) },
              colors = navColors,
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
  onInspectItem: (ArchiveItem) -> Unit,
  onQuickPlayBest: (ArchiveItem) -> Unit,
  onQuickBucketAdd: (ArchiveItem) -> Unit,
) {
  val kb = LocalSoftwareKeyboardController.current

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // Touch-first search bar row
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = ui.query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = {
          Text(
            text = "Search Archive.org movies, concerts, FLAC…",
            color = VaultMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = VaultMuted) },
        trailingIcon = {
          if (ui.query.isNotEmpty()) {
            Surface(
              color = Color.Transparent,
              modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onClearSearch() },
            ) {
              Icon(
                imageVector = VaultCloseIcon,
                contentDescription = "Clear search",
                tint = VaultMuted,
                modifier = Modifier.padding(6.dp).size(18.dp),
              )
            }
          }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
          kb?.hide()
          onSearch(ui.query)
        }),
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = VaultIvory,
          unfocusedTextColor = VaultIvory,
          focusedContainerColor = VaultBgSurface,
          unfocusedContainerColor = VaultBgSurface,
          focusedBorderColor = VaultVermilionBright,
          unfocusedBorderColor = VaultBorder,
          cursorColor = VaultVermilionBright,
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f),
      )

      FilledTonalIconButton(
        onClick = onVoiceSearch,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
          containerColor = VaultBgElevated,
          contentColor = VaultIvory,
        ),
      ) {
        Icon(VaultMicIcon, contentDescription = "Voice search", modifier = Modifier.size(20.dp))
      }

      Button(
        onClick = {
          kb?.hide()
          onSearch(ui.query)
        },
        colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
      ) {
        Text(if (ui.searching) "…" else "Search", maxLines = 1)
      }
    }

    // Scope + Sort FilterChips (horizontally scrollable strips for compact vertical space)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(MediaScope.entries) { scope ->
        val sel = ui.scope == scope
        FilterChip(
          selected = sel,
          onClick = { onScopeSelect(scope) },
          label = { Text(scope.label, maxLines = 1) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VaultVermilion.copy(alpha = 0.25f),
            selectedLabelColor = VaultVermilionBright,
            containerColor = VaultBgSurface,
            labelColor = VaultIvory,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = sel,
            borderColor = VaultBorder,
            selectedBorderColor = VaultVermilion,
          ),
        )
      }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(SortMode.entries) { sort ->
        val sel = ui.sortMode == sort
        FilterChip(
          selected = sel,
          onClick = { onSortSelect(sort) },
          label = { Text("Sort: ${sort.label}", maxLines = 1) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VaultPatina.copy(alpha = 0.22f),
            selectedLabelColor = VaultPatina,
            containerColor = VaultBgSurface,
            labelColor = VaultIvory,
          ),
          border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = sel,
            borderColor = VaultBorder,
            selectedBorderColor = VaultPatina,
          ),
        )
      }
    }

    if (ui.persisted.recentSearches.isNotEmpty() || ui.results.isNotEmpty()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        if (ui.persisted.recentSearches.isNotEmpty()) {
          LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            item { Text("Recent:", color = VaultMuted, fontSize = 12.sp) }
            items(ui.persisted.recentSearches.take(10)) { recentQ ->
              AssistChip(
                onClick = {
                  kb?.hide()
                  onQueryChange(recentQ)
                  onSearch(recentQ)
                },
                label = { Text(recentQ, maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                  containerColor = VaultBgSurface,
                  labelColor = VaultIvory,
                ),
                border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = VaultBorder),
              )
            }
            item {
              AssistChip(
                onClick = onClearRecentSearches,
                label = { Text("Clear", maxLines = 1) },
                colors = AssistChipDefaults.assistChipColors(
                  containerColor = VaultBgElevated,
                  labelColor = VaultPatina,
                ),
                border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = VaultPatina.copy(alpha = 0.5f)),
              )
            }
          }
        }
        if (ui.results.isNotEmpty()) {
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "${ui.results.size} · ${ui.latencyMs}ms",
            color = VaultMuted,
            fontSize = 12.sp,
            maxLines = 1,
          )
        }
      }
    }

    when {
      ui.searching && ui.results.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Querying Archive.org and computing rank scores…", color = VaultMuted, fontSize = 15.sp)
        }
      }
      ui.searchError != null -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Search error: ${ui.searchError}", color = VaultVermilionBright, fontSize = 15.sp)
        }
      }
      !ui.hasSearched && ui.results.isEmpty() -> {
        Card(
          colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
          border = BorderStroke(1.dp, VaultBorder),
          shape = RoundedCornerShape(14.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Search Archive.org", color = VaultIvory, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
              "Tap the search box or mic above to find movies, concerts, and lossless FLAC audio. Recent searches save automatically.",
              color = VaultMuted,
              fontSize = 13.sp,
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
                  colors = AssistChipDefaults.assistChipColors(
                    containerColor = VaultBgElevated,
                    labelColor = VaultIvory,
                  ),
                  border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = VaultBorder),
                )
              }
            }
          }
        }
      }
      ui.results.isEmpty() -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("No items matched \"${ui.query}\". Try broader keywords or change Media Scope.", color = VaultMuted, fontSize = 15.sp)
        }
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          itemsIndexed(ui.results, key = { _, item -> item.identifier }, contentType = { _, _ -> "mobile_card" }) { index, item ->
            MobileArchiveResultCard(
              rank = index + 1,
              item = item,
              context = context,
              isNarrow = isNarrow,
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
private fun MobileArchiveResultCard(
  rank: Int,
  item: ArchiveItem,
  context: Context,
  isNarrow: Boolean,
  onInspect: () -> Unit,
  onPlayBest: () -> Unit,
  onAddBucket: () -> Unit,
) {
  Card(
    onClick = onInspect,
    colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
    border = BorderStroke(1.dp, VaultBorder),
    shape = RoundedCornerShape(12.dp),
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
            .width(if (isNarrow) 104.dp else 144.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .background(VaultBgCanvas),
        ) {
          val imgReq = remember(item.thumbnailUrl) {
            ImageRequest.Builder(context)
              .data(item.thumbnailUrl)
              .size(288, 162)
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
              .padding(4.dp)
              .clip(RoundedCornerShape(4.dp))
              .background(Color.Black.copy(alpha = 0.85f))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text("#$rank", color = VaultIvory, fontSize = 11.sp, fontWeight = FontWeight.Bold)
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
          ) {
            Text(
              text = item.title,
              color = VaultIvory,
              fontSize = if (isNarrow) 15.sp else 16.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(VaultBgElevated)
                .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
              Text(
                text = String.format(Locale.US, "%.1f", item.score.total),
                color = VaultVermilionBright,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
              )
            }
          }

          val subParts = buildList {
            add(item.mediatype)
            if (item.year > 0) add(item.year.toString())
            add("${formatCompactCount(item.downloads)} dl")
            if (item.itemSize > 0) add(Formatter.formatShortFileSize(context, item.itemSize))
          }
          Text(
            text = subParts.joinToString("  •  "),
            color = VaultMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MiniScoreBar("Match", item.score.match, 45.0, VaultVermilionBright, Modifier.weight(1f))
            MiniScoreBar("Fmt", item.score.quality, 25.0, VaultPatina, Modifier.weight(1f))
            MiniScoreBar("Trust", item.score.popularity, 30.0, VaultSky, Modifier.weight(1f))
          }
        }

        if (!isNarrow) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
              onClick = onPlayBest,
              colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Play", fontSize = 13.sp)
            }
            OutlinedButton(
              onClick = onAddBucket,
              border = BorderStroke(1.dp, VaultBorder),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) { Text("+ Bucket", fontSize = 12.sp) }
          }
        }
      }

      if (isNarrow) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onPlayBest,
            colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
            modifier = Modifier.weight(1f),
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Play Best", fontSize = 13.sp)
          }
          FilledTonalButton(
            onClick = onInspect,
            modifier = Modifier.weight(1f),
          ) { Text("Files", fontSize = 13.sp) }
          OutlinedButton(
            onClick = onAddBucket,
            border = BorderStroke(1.dp, VaultBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
          ) { Text("+ Bucket", fontSize = 12.sp) }
        }
      }
    }
  }
}

@Composable
private fun MiniScoreBar(label: String, value: Double, maxVal: Double, color: Color, modifier: Modifier = Modifier) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text("$label ${value.toInt()}/${maxVal.toInt()}", fontSize = 10.sp, color = VaultMuted, maxLines = 1)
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
  onToggleFavorite: () -> Unit,
) {
  val isFav = ui.persisted.favorites.any { it.identifier == item.identifier }
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onBack,
        border = BorderStroke(1.dp, VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
      ) { Text("← Back", maxLines = 1) }

      Column(modifier = Modifier.weight(1f)) {
        Text(item.title, color = VaultIvory, fontSize = if (isNarrow) 16.sp else 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${item.identifier} • ${item.mediatype} • Score ${item.score.total}", color = VaultMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = { onPlayBest(null) },
        colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
      ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Play Best (${ui.persisted.settings.defaultPlayer.label.substringBefore(' ')})")
      }
      OutlinedButton(
        onClick = onAddAllPlayable,
        border = BorderStroke(1.dp, VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
      ) { Text("+ All Playable") }
      OutlinedButton(
        onClick = onToggleFavorite,
        border = BorderStroke(1.dp, if (isFav) VaultAmber else VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (isFav) VaultAmber else VaultIvory),
      ) { Text(if (isFav) "Saved ★" else "Favorite") }
    }

    val installedMap = remember(context) {
      PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      item { Text("Play With:", color = VaultMuted, fontSize = 12.sp) }
      items(
        listOf(
          PlayerEngine.LIBVLC to "LibVLC (DTS/MKV)",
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
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VaultVermilion.copy(alpha = 0.25f),
            selectedLabelColor = VaultVermilionBright,
            containerColor = VaultBgSurface,
            labelColor = VaultIvory,
          ),
          border = FilterChipDefaults.filterChipBorder(enabled = true, selected = sel, borderColor = VaultBorder, selectedBorderColor = VaultVermilion),
        )
      }
    }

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
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      item {
        val sel = ui.selectedFileCategory == null
        FilterChip(
          selected = sel,
          onClick = { onSelectCategory(null) },
          label = { Text("All Files (${ui.itemFiles.size})") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VaultPatina.copy(alpha = 0.22f),
            selectedLabelColor = VaultPatina,
            containerColor = VaultBgSurface,
            labelColor = VaultIvory,
          ),
        )
      }
      items(FileCategory.entries) { cat ->
        val count = ui.itemFiles.count { it.category == cat }
        if (count > 0) {
          val sel = ui.selectedFileCategory == cat
          FilterChip(
            selected = sel,
            onClick = { onSelectCategory(cat) },
            label = { Text("${cat.label} ($count)") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VaultPatina.copy(alpha = 0.22f),
              selectedLabelColor = VaultPatina,
              containerColor = VaultBgSurface,
              labelColor = VaultIvory,
            ),
          )
        }
      }
    }

    if (ui.itemFiles.isNotEmpty()) {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          val sel = sourceFilter == FileSourceFilter.ALL
          FilterChip(
            selected = sel,
            onClick = { sourceFilter = FileSourceFilter.ALL },
            label = { Text("All Sources (${categoryScopedFiles.size})") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VaultVermilion.copy(alpha = 0.22f),
              selectedLabelColor = VaultVermilionBright,
              containerColor = VaultBgSurface,
              labelColor = VaultIvory,
            ),
          )
        }
        item {
          val sel = sourceFilter == FileSourceFilter.ORIGINAL
          FilterChip(
            selected = sel,
            onClick = { sourceFilter = FileSourceFilter.ORIGINAL },
            label = { Text("Original ($origCount)") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VaultVermilion.copy(alpha = 0.22f),
              selectedLabelColor = VaultVermilionBright,
              containerColor = VaultBgSurface,
              labelColor = VaultIvory,
            ),
          )
        }
        item {
          val sel = sourceFilter == FileSourceFilter.DERIVATIVE
          FilterChip(
            selected = sel,
            onClick = { sourceFilter = FileSourceFilter.DERIVATIVE },
            label = { Text("Derivative ($derivCount)") },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = VaultVermilion.copy(alpha = 0.22f),
              selectedLabelColor = VaultVermilionBright,
              containerColor = VaultBgSurface,
              labelColor = VaultIvory,
            ),
          )
        }
      }
    }

    when {
      ui.loadingFiles -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Scraping files from archive.org/metadata/${item.identifier}…", color = VaultMuted, fontSize = 14.sp)
      }
      ui.filesError != null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Failed scraping files: ${ui.filesError}", color = VaultVermilionBright, fontSize = 14.sp)
      }
      else -> {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
        ) {
          items(visibleFiles, key = { it.name }) { f ->
            val playable = f.category == FileCategory.VIDEO || f.category == FileCategory.AUDIO
            Card(
              onClick = { if (playable) onPlayFile(f, null) else onAddFileToBucket(f) },
              colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
              border = BorderStroke(1.dp, VaultBorder),
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(f.name, color = VaultIvory, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val specs = buildList {
                  add(f.format)
                  add(f.source)
                  if (f.width > 0 && f.height > 0) add("${f.width}×${f.height}")
                  if (f.durationLabel.isNotBlank()) add(f.durationLabel)
                  if (f.sizeBytes > 0) add(Formatter.formatShortFileSize(context, f.sizeBytes))
                }
                Text(specs.joinToString("  •  "), color = VaultMuted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  if (playable) {
                    Button(
                      onClick = { onPlayFile(f, null) },
                      colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
                      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Play", fontSize = 12.sp) }
                    OutlinedButton(
                      onClick = { onPlayFile(f, PlayerEngine.VLC) },
                      border = BorderStroke(1.dp, VaultBorder),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("VLC", fontSize = 12.sp) }
                    OutlinedButton(
                      onClick = { onPlayFile(f, PlayerEngine.MPV) },
                      border = BorderStroke(1.dp, VaultBorder),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("MPV", fontSize = 12.sp) }
                  }
                  OutlinedButton(
                    onClick = { onAddFileToBucket(f) },
                    border = BorderStroke(1.dp, VaultBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                  ) { Text("+ Bucket", fontSize = 12.sp) }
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

  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("Stream Buckets & M3U8 Playlists", color = VaultIvory, fontSize = if (isNarrow) 19.sp else 22.sp, fontWeight = FontWeight.Bold)

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      ui.persisted.buckets.forEach { b ->
        val sel = b.id == bucket.id
        FilterChip(
          selected = sel,
          onClick = { onSelectBucket(b.id) },
          label = { Text("${b.name} (${b.tracks.size})") },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = VaultVermilion.copy(alpha = 0.25f),
            selectedLabelColor = VaultVermilionBright,
            containerColor = VaultBgSurface,
            labelColor = VaultIvory,
          ),
          border = FilterChipDefaults.filterChipBorder(enabled = true, selected = sel, borderColor = VaultBorder, selectedBorderColor = VaultVermilion),
        )
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      OutlinedTextField(
        value = newBucketName,
        onValueChange = { newBucketName = it },
        singleLine = true,
        placeholder = { Text("New bucket name", color = VaultMuted, fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
          focusedTextColor = VaultIvory,
          unfocusedTextColor = VaultIvory,
          focusedContainerColor = VaultBgSurface,
          unfocusedContainerColor = VaultBgSurface,
          focusedBorderColor = VaultVermilionBright,
          unfocusedBorderColor = VaultBorder,
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.weight(1f),
      )
      OutlinedButton(
        onClick = {
          onCreateBucket(newBucketName)
          newBucketName = ""
        },
        border = BorderStroke(1.dp, VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
      ) { Text("+ Create", maxLines = 1) }
    }

    OutlinedTextField(
      value = lanM3u8Url,
      onValueChange = { lanM3u8Url = it },
      singleLine = true,
      placeholder = { Text("https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8", color = VaultMuted, fontSize = 13.sp) },
      colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = VaultIvory,
        unfocusedTextColor = VaultIvory,
        focusedContainerColor = VaultBgSurface,
        unfocusedContainerColor = VaultBgSurface,
        focusedBorderColor = VaultVermilionBright,
        unfocusedBorderColor = VaultBorder,
      ),
      shape = RoundedCornerShape(10.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Button(
        onClick = { onImportM3uUrl(lanM3u8Url) },
        colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
      ) { Text("Import M3U8 URL") }
      OutlinedButton(
        onClick = onExportM3u8,
        enabled = bucket.tracks.isNotEmpty(),
        border = BorderStroke(1.dp, VaultBorder),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
      ) { Text("Export .m3u8") }
      if (bucket.tracks.isNotEmpty()) {
        FilledTonalButton(onClick = { onPlayTrack(0, null) }) { Text("Play Queue") }
      }
      AssistChip(
        onClick = {
          val u = "https://vaultindex.vercel.app/hindi-video-songs-dolby-dts.m3u8"
          lanM3u8Url = u
          onImportM3uUrl(u)
        },
        label = { Text("Hindi Video Songs (Dolby & DTS)") },
        colors = AssistChipDefaults.assistChipColors(containerColor = VaultBgSurface, labelColor = VaultPatina),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = VaultPatina.copy(alpha = 0.5f)),
      )
    }

    if (bucket.tracks.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("Bucket \"${bucket.name}\" is empty. Add streams from Search Results or import an M3U8 URL.", color = VaultMuted, fontSize = 14.sp)
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp),
      ) {
        itemsIndexed(bucket.tracks, key = { _, t -> t.id }) { idx, t ->
          Card(
            onClick = { onPlayTrack(idx, null) },
            colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
            border = BorderStroke(1.dp, VaultBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("#${idx + 1}", color = VaultAmber, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(t.title, color = VaultIvory, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                  Text("${t.format}  •  ${t.url}", color = VaultMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                  onClick = { onPlayTrack(idx, null) },
                  colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) { Text("Play", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onPlayTrack(idx, PlayerEngine.VLC) },
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text("VLC", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onPlayTrack(idx, PlayerEngine.MPV) },
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text("MPV", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onMoveTrack(t.id, -1) },
                  enabled = idx > 0,
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text("↑", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onMoveTrack(t.id, 1) },
                  enabled = idx < bucket.tracks.lastIndex,
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text("↓", fontSize = 12.sp) }
                OutlinedButton(
                  onClick = { onRemoveTrack(t.id) },
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) { Text("Remove", fontSize = 12.sp) }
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
private fun MobileFavoritesScreen(
  favorites: List<ArchiveItem>,
  onInspect: (ArchiveItem) -> Unit,
  onPlayBest: (ArchiveItem) -> Unit,
  onRemove: (ArchiveItem) -> Unit,
) {
  Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("Saved Favorites", color = VaultIvory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (favorites.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("No favorites saved yet. Open any Archive.org item and tap Favorite.", color = VaultMuted, fontSize = 14.sp)
      }
    } else {
      LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(favorites, key = { it.identifier }) { item ->
          Card(
            onClick = { onInspect(item) },
            colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
            border = BorderStroke(1.dp, VaultBorder),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(item.title, color = VaultIvory, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
              Text("${item.identifier} • ${item.mediatype}", color = VaultMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onPlayBest(item) },
                  colors = ButtonDefaults.buttonColors(containerColor = VaultVermilion, contentColor = Color.White),
                ) { Text("Play Best") }
                OutlinedButton(
                  onClick = { onRemove(item) },
                  border = BorderStroke(1.dp, VaultBorder),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = VaultIvory),
                ) { Text("Remove") }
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
  onToggleDeepScrape: (Boolean) -> Unit,
  onToggleStreamProxy: (Boolean) -> Unit,
) {
  val settings = ui.persisted.settings
  val installedMap = remember(context) {
    PlayerEngine.entries.associateWith { ExternalPlayerLauncher.isInstalled(context, it) }
  }
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    contentPadding = PaddingValues(bottom = 20.dp),
  ) {
    item {
      Text("Players & Audio Settings", color = VaultIvory, fontSize = 20.sp, fontWeight = FontWeight.Bold)
      Spacer(modifier = Modifier.height(4.dp))
      Text("Choose your built-in or external player engine and bitstream passthrough.", color = VaultMuted, fontSize = 13.sp)
    }

    item { Text("Default Media Player", color = VaultIvory, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    items(PlayerEngine.entries, key = { it.name }) { engine ->
      val installed = installedMap[engine] ?: true
      val selected = settings.defaultPlayer == engine
      Card(
        onClick = { onSelectPlayer(engine) },
        colors = CardDefaults.cardColors(containerColor = if (selected) VaultBgElevated else VaultBgSurface),
        border = BorderStroke(1.dp, if (selected) VaultVermilionBright else VaultBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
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
      Spacer(modifier = Modifier.height(4.dp))
      Text("HDMI Audio Output & Passthrough (ExoPlayer)", color = VaultIvory, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
    items(AudioPassthroughMode.entries) { mode ->
      val selected = settings.passthroughMode == mode
      Card(
        onClick = { onSelectPassthrough(mode) },
        colors = CardDefaults.cardColors(containerColor = if (selected) VaultBgElevated else VaultBgSurface),
        border = BorderStroke(1.dp, if (selected) VaultPatina else VaultBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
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
      Card(
        onClick = { onToggleDeepScrape(!settings.deepScrapeEnabled) },
        colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
        border = BorderStroke(1.dp, VaultBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Deep Candidate Scrape Pool", color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Fetch 70 items per Archive.org pool instead of 45.", color = VaultMuted, fontSize = 12.sp)
          }
          Switch(
            checked = settings.deepScrapeEnabled,
            onCheckedChange = onToggleDeepScrape,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = VaultPatina),
          )
        }
      }
    }

    item {
      Card(
        onClick = { onToggleStreamProxy(!settings.useStreamBoosterProxy) },
        colors = CardDefaults.cardColors(containerColor = VaultBgSurface),
        border = BorderStroke(1.dp, VaultBorder),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Stream Booster Proxy (Parallel Range Cache)", color = VaultIvory, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("Caches CDN redirects and parallel 512 KB read-ahead chunks in RAM.", color = VaultMuted, fontSize = 12.sp)
          }
          Switch(
            checked = settings.useStreamBoosterProxy,
            onCheckedChange = onToggleStreamProxy,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = VaultPatina),
          )
        }
      }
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

private val VaultCloseIcon: ImageVector by lazy {
  ImageVector.Builder(name = "Close", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
    path(fill = SolidColor(Color.White)) {
      moveTo(19f, 6.41f); lineTo(17.59f, 5f); lineTo(12f, 10.59f); lineTo(6.41f, 5f); lineTo(5f, 6.41f); lineTo(10.59f, 12f); lineTo(5f, 17.59f); lineTo(6.41f, 19f); lineTo(12f, 13.41f); lineTo(17.59f, 19f); lineTo(19f, 17.59f); lineTo(13.41f, 12f); close()
    }
  }.build()
}
