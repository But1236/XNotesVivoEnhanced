package com.xnotes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.sync.Direction
import com.xnotes.core.sync.SyncPaths
import com.xnotes.core.util.DocumentKind
import com.xnotes.platform.sync.LocalTree
import com.xnotes.platform.sync.MultiSyncManager
import com.xnotes.platform.sync.SyncEngine
import com.xnotes.platform.sync.WebDavAccount
import com.xnotes.platform.sync.WebDavAccountState
import com.xnotes.settings.Preferences
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

private const val DRIVE_TARGET_ID = "google_drive"
private val BOTTOM_NOTES_BOX_HEIGHT = 200.dp

private data class LocalNoteInfo(
    val path: String,
    val documentUri: String,
    val fileName: String,
    val modified: Long,
)

private data class CloudTargetUi(
    val id: String,
    val name: String,
    val isDrive: Boolean,
    val autoEnabled: Boolean,
    val downloadMode: String,
    val intervalMinutes: Int,
    val syncing: Boolean,
    val nextCheck: Long,
    val lastNote: String,
    val lastAt: Long,
    val error: String?,
    val syncedPaths: List<String>,
    val webDav: WebDavAccount? = null,
    val webDavState: WebDavAccountState? = null,
)

private fun noteDisplayName(path: String): String =
    DocumentKind.stripSuffix(SyncPaths.name(path)).ifEmpty { path.substringAfterLast('/') }

private fun formatSyncTime(ms: Long): String {
    if (ms <= 0L) return "--"
    val fmt = java.text.SimpleDateFormat("yyyy.MM.dd HH:mm", java.util.Locale.getDefault())
    return fmt.format(Date(ms))
}

private fun formatShortTime(ms: Long): String {
    if (ms <= 0L) return ""
    val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
    return fmt.format(Date(ms))
}

private fun formatNextSyncTime(ms: Long, autoEnabled: Boolean, interval: Int): String {
    if (!autoEnabled || interval <= 0) return "手动"
    if (ms <= 0L) return "待定"
    val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
    return fmt.format(Date(ms))
}

/**
 * Direct card-carousel Sync pane (no separate overview page):
 * - Upper full-height HorizontalPager card extends straight to the top edge.
 * - Each card header has: `<Name> (n)`, next sync time, and [↑] [↓] [↻] [⚙].
 * - Card settings dialog edits ONLY that cloud's (auto-sync, download new notes, check interval).
 * - Lower rounded box shows "未同步" notes using Home preview thumbnails.
 */
@Composable
internal fun MultiSyncPane(
    editor: Editor,
    sidebarOpen: Boolean,
    onShowSidebar: () -> Unit,
    live: Boolean = true,
) {
    val palette = LocalPalette.current
    val context = LocalContext.current
    val drive by remember(live) { if (live) SyncEngine.state else emptyFlow() }.collectAsState(SyncEngine.state.value)
    val davAccounts by MultiSyncManager.accounts.collectAsState()
    val davStates by MultiSyncManager.states.collectAsState()
    val prefs = remember(editor.prefsVersion) { editor.preferences }

    var settingsTarget by remember { mutableStateOf<CloudTargetUi?>(null) }

    var localNotes by remember { mutableStateOf<List<LocalNoteInfo>>(emptyList()) }
    LaunchedEffect(editor.browseRoot, drive.tick, davStates.size) {
        val root = editor.browseRoot
        if (root.isNullOrEmpty()) {
            localNotes = emptyList()
            return@LaunchedEffect
        }
        localNotes = withContext(Dispatchers.IO) {
            runCatching {
                val tree = LocalTree(context, root)
                tree.scan().items
                    .filter { !it.folder }
                    .mapNotNull { item ->
                        val uri = tree.uriOf(item.path) ?: return@mapNotNull null
                        LocalNoteInfo(
                            path = item.path,
                            documentUri = uri,
                            fileName = SyncPaths.name(item.path),
                            modified = item.modified,
                        )
                    }
                    .sortedBy { noteDisplayName(it.path).lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    val targets = remember(drive, davAccounts, davStates, prefs) {
        buildList {
            if (drive.connected) {
                add(
                    CloudTargetUi(
                        id = DRIVE_TARGET_ID,
                        name = "Google Drive",
                        isDrive = true,
                        autoEnabled = prefs.syncAutoEnabled,
                        downloadMode = prefs.syncDownloads,
                        intervalMinutes = prefs.syncInterval,
                        syncing = drive.status == SyncEngine.Status.CHECKING || drive.transfers.isNotEmpty(),
                        nextCheck = drive.nextCheck,
                        lastNote = drive.lastPass?.let { "共 ${it.up + it.down} 项" }.orEmpty(),
                        lastAt = drive.lastChecked,
                        error = drive.trouble?.name,
                        syncedPaths = drive.synced.sortedBy { noteDisplayName(it).lowercase() },
                    ),
                )
            }
            for (acc in davAccounts) {
                val st = davStates[acc.id] ?: WebDavAccountState(acc.id)
                add(
                    CloudTargetUi(
                        id = acc.id,
                        name = acc.name,
                        isDrive = false,
                        autoEnabled = acc.autoEnabled,
                        downloadMode = acc.downloadMode,
                        intervalMinutes = acc.intervalMinutes,
                        syncing = st.syncing,
                        nextCheck = st.nextCheck,
                        lastNote = st.lastUpdatedNote,
                        lastAt = st.lastUpdatedAt.takeIf { it > 0L } ?: st.lastChecked,
                        error = st.error,
                        syncedPaths = st.syncedPaths.sortedBy { noteDisplayName(it).lowercase() },
                        webDav = acc,
                        webDavState = st,
                    ),
                )
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Clean header bar with "云同步" title (and menu button when sidebar is collapsed)
        Row(
            Modifier.fillMaxWidth().height(52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!sidebarOpen) {
                Tooltip(stringResource(R.string.show_sidebar)) {
                    IconButton(onClick = onShowSidebar) {
                        Icon(XnotesIcons.menu, stringResource(R.string.show_sidebar), tint = palette.text.toComposeColor(), modifier = Modifier.size(24.dp))
                    }
                }
            }
            Text(
                text = "云同步",
                color = palette.text.toComposeColor(),
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                maxLines = 1,
            )
        }

        if (targets.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(22.dp))
                    .background(palette.panel.toComposeColor()),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(XnotesIcons.cloud, null, tint = palette.textDim.toComposeColor(), modifier = Modifier.size(36.dp))
                    Text(stringResource(R.string.sync_no_clouds), color = palette.text.toComposeColor(), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.sync_config_hint), color = palette.textDim.toComposeColor(), fontSize = 13.sp)
                }
            }
        } else {
            val scope = rememberCoroutineScope()
            val density = LocalDensity.current
            val pagerState = rememberPagerState(initialPage = 0, pageCount = { targets.size })
            val activeTarget = targets.getOrNull(pagerState.currentPage) ?: targets.first()
            val unsyncedNotes = remember(localNotes, activeTarget.syncedPaths) {
                val syncedSet = activeTarget.syncedPaths.toHashSet()
                localNotes.filterNot { it.path in syncedSet }
            }
            val localByPath = remember(localNotes) { localNotes.associateBy { it.path } }

            // Progressive rubber-band overscroll state (caps smoothly at 1/4 width and always springs back to 0).
            var rawOverscroll by remember { mutableStateOf(0f) }
            val rubberOffset = remember { Animatable(0f) }
            var maxPullPx by remember { mutableStateOf(200f) }

            val rubberConnection = remember(targets.size) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        val dx = available.x
                        if (dx == 0f || rawOverscroll == 0f) return Offset.Zero
                        // If user drags back towards center while overscrolled, unwind the rubber band first.
                        val sameDir = (rawOverscroll > 0f && dx > 0f) || (rawOverscroll < 0f && dx < 0f)
                        if (sameDir) return Offset.Zero
                        val nextRaw = if ((rawOverscroll > 0f && rawOverscroll + dx <= 0f) ||
                            (rawOverscroll < 0f && rawOverscroll + dx >= 0f)
                        ) 0f else rawOverscroll + dx
                        val consumedX = nextRaw - rawOverscroll
                        rawOverscroll = nextRaw
                        val damped = (maxPullPx * kotlin.math.tanh((nextRaw / maxPullPx).toDouble())).toFloat()
                        scope.launch { rubberOffset.snapTo(damped) }
                        return Offset(consumedX, 0f)
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (source != NestedScrollSource.UserInput) return Offset.Zero
                        val dx = available.x
                        if (dx == 0f) return Offset.Zero
                        val atStart = pagerState.currentPage == 0 && pagerState.currentPageOffsetFraction <= 0f && dx > 0f
                        val atEnd = pagerState.currentPage == targets.lastIndex && pagerState.currentPageOffsetFraction >= 0f && dx < 0f
                        if (!atStart && !atEnd) return Offset.Zero
                        rawOverscroll += dx
                        // Asymptotic tanh curve: harder to pull as distance grows, strictly capped at 1/4 width.
                        val damped = (maxPullPx * kotlin.math.tanh((rawOverscroll / maxPullPx).toDouble())).toFloat()
                        scope.launch { rubberOffset.snapTo(damped) }
                        return Offset(dx, 0f)
                    }

                    override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                        if (rawOverscroll != 0f || rubberOffset.value != 0f) {
                            rawOverscroll = 0f
                            rubberOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                            return available
                        }
                        return androidx.compose.ui.unit.Velocity.Zero
                    }
                }
            }

            // Guarantee automatic snap-back whenever dragging stops even with zero fling velocity.
            LaunchedEffect(pagerState.isScrollInProgress) {
                if (!pagerState.isScrollInProgress && (rawOverscroll != 0f || rubberOffset.value != 0f)) {
                    rawOverscroll = 0f
                    rubberOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .nestedScroll(rubberConnection),
                ) {
                    val containerWidthPx = with(density) { maxWidth.toPx() }
                    val sidePadDp = 42.dp
                    val gapDp = 14.dp
                    val sidePadPx = with(density) { sidePadDp.toPx() }
                    val gapPx = with(density) { gapDp.toPx() }
                    val cardWidthPx = (containerWidthPx - 2f * sidePadPx).coerceAtLeast(100f)
                    maxPullPx = containerWidthPx * 0.25f

                    val shiftX = rubberOffset.value
                    val atFirst = pagerState.currentPage == 0
                    val atLast = pagerState.currentPage == targets.lastIndex
                    val frac = pagerState.currentPageOffsetFraction

                    // Left ghost card peeks from the left edge when on the first real cloud.
                    if (atFirst) {
                        Box(
                            modifier = Modifier
                                .width(with(density) { cardWidthPx.toDp() })
                                .fillMaxHeight()
                                .graphicsLayer {
                                    translationX = sidePadPx - cardWidthPx - gapPx - frac * (cardWidthPx + gapPx) + shiftX
                                },
                        ) {
                            EmptyGhostCloudCard()
                        }
                    }

                    // Right ghost card peeks from the right edge when on the last real cloud.
                    if (atLast) {
                        Box(
                            modifier = Modifier
                                .width(with(density) { cardWidthPx.toDp() })
                                .fillMaxHeight()
                                .graphicsLayer {
                                    translationX = sidePadPx + cardWidthPx + gapPx - frac * (cardWidthPx + gapPx) + shiftX
                                },
                        ) {
                            EmptyGhostCloudCard()
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        contentPadding = PaddingValues(horizontal = sidePadDp),
                        pageSpacing = gapDp,
                        userScrollEnabled = true,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = shiftX },
                    ) { pageIdx ->
                        val target = targets[pageIdx]
                        val isCurrent = pageIdx == pagerState.currentPage
                        CloudCarouselCard(
                            target = target,
                            isCurrent = isCurrent,
                            localByPath = localByPath,
                            driveState = drive,
                            onTapPeek = {
                                if (!isCurrent) scope.launch { pagerState.animateScrollToPage(pageIdx) }
                            },
                            onSyncNow = { dir ->
                                if (target.isDrive) SyncEngine.run(dir)
                                else MultiSyncManager.sync(target.id, dir)
                            },
                            onOpenSettings = { settingsTarget = target },
                            onRemoveNote = { path ->
                                if (target.isDrive) SyncEngine.ignore(path, folder = false, on = true) {}
                                else MultiSyncManager.removeNote(target.id, path)
                            },
                        )
                    }
                }

                // Bottom "未同步" box with Home preview thumbnails
                BottomNotesBox(
                    title = stringResource(R.string.sync_unsynced),
                    emptyText = stringResource(R.string.sync_all_in_cloud),
                    notes = unsyncedNotes,
                    editor = editor,
                    onNoteClick = { info ->
                        if (activeTarget.isDrive) {
                            SyncEngine.ignore(info.path, folder = false, on = false) {}
                            SyncEngine.run(Direction.PUSH)
                        } else {
                            MultiSyncManager.addNote(activeTarget.id, info.path)
                        }
                    },
                )
            }
        }
    }

    settingsTarget?.let { t ->
        PerCloudSettingsDialog(
            target = t,
            onSave = { auto, download, interval ->
                if (t.isDrive) {
                    editor.applyHomePreferences(
                        prefs.copy(
                            syncAutoEnabled = auto,
                            syncDownloads = download,
                            syncInterval = interval,
                        ),
                    )
                } else {
                    MultiSyncManager.updateAccountSettings(t.id, auto, download, interval)
                }
                settingsTarget = null
            },
            onDismiss = { settingsTarget = null },
        )
    }
}

@Composable
private fun BottomNotesBox(
    title: String,
    emptyText: String,
    notes: List<LocalNoteInfo>,
    editor: Editor,
    onNoteClick: (LocalNoteInfo) -> Unit,
) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            color = palette.text.toComposeColor(),
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(BOTTOM_NOTES_BOX_HEIGHT)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(20.dp))
                .background(palette.panel.toComposeColor())
                .padding(14.dp),
        ) {
            if (notes.isEmpty()) {
                Text(
                    text = emptyText,
                    color = palette.textDim.toComposeColor(),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(notes, key = { it.path }) { info ->
                        NoteThumbTile(
                            editor = editor,
                            info = info,
                            onClick = { onNoteClick(info) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteThumbTile(
    editor: Editor,
    info: LocalNoteInfo,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val thumb by produceState<ImageBitmap?>(
        initialValue = editor.cachedNoteTile(info.documentUri, info.fileName, info.modified),
        key1 = info.documentUri,
        key2 = info.modified,
    ) {
        if (value == null) {
            value = editor.tileThumbnail(info.documentUri, info.fileName, info.modified)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, palette.border.toComposeColor(), RoundedCornerShape(10.dp))
                .background(palette.desk.toComposeColor().copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = noteDisplayName(info.path),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    XnotesIcons.note,
                    contentDescription = null,
                    tint = palette.textDim.toComposeColor().copy(alpha = 0.45f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = noteDisplayName(info.path),
            color = palette.text.toComposeColor(),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Minimal placeholder card (outline + header/footer horizontal dividers only) flanking the first & last cloud. */
@Composable
private fun EmptyGhostCloudCard() {
    val palette = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, palette.border.toComposeColor().copy(alpha = 0.7f), RoundedCornerShape(22.dp))
            .background(palette.panel.toComposeColor().copy(alpha = 0.45f)),
    ) {
        Spacer(Modifier.height(64.dp))
        HorizontalDivider(color = palette.border.toComposeColor().copy(alpha = 0.65f))
        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = palette.border.toComposeColor().copy(alpha = 0.65f))
        Spacer(Modifier.height(38.dp))
    }
}

@Composable
private fun CloudCarouselCard(
    target: CloudTargetUi,
    isCurrent: Boolean,
    localByPath: Map<String, LocalNoteInfo>,
    driveState: SyncEngine.State,
    onTapPeek: () -> Unit,
    onSyncNow: (Direction) -> Unit,
    onOpenSettings: () -> Unit,
    onRemoveNote: (String) -> Unit,
) {
    val palette = LocalPalette.current
    var logExpanded by remember(target.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(22.dp))
            .border(
                width = if (isCurrent) 1.2.dp else 1.dp,
                color = palette.border.toComposeColor(),
                shape = RoundedCornerShape(22.dp),
            )
            .background(palette.panel.toComposeColor().copy(alpha = if (isCurrent) 1f else 0.72f))
            .then(if (!isCurrent) Modifier.clickable(onClick = onTapPeek) else Modifier),
    ) {
        // Card header: <Name> (n) · next sync time     [↑] [↓] [↻] [⚙]
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "${target.name} (${target.syncedPaths.size})",
                color = palette.text.toComposeColor(),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(
                    R.string.sync_next_time,
                    formatNextSyncTime(target.nextCheck, target.autoEnabled, target.intervalMinutes),
                ),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Tooltip(stringResource(R.string.sync_push_only)) {
                IconButton(
                    onClick = { onSyncNow(Direction.PUSH) },
                    enabled = isCurrent && !target.syncing,
                ) {
                    Icon(XnotesIcons.push, stringResource(R.string.sync_push_only), tint = palette.textDim.toComposeColor(), modifier = Modifier.size(21.dp))
                }
            }
            Tooltip(stringResource(R.string.sync_pull_only)) {
                IconButton(
                    onClick = { onSyncNow(Direction.PULL) },
                    enabled = isCurrent && !target.syncing,
                ) {
                    Icon(XnotesIcons.pull, stringResource(R.string.sync_pull_only), tint = palette.textDim.toComposeColor(), modifier = Modifier.size(21.dp))
                }
            }
            Tooltip(stringResource(R.string.sync_now)) {
                IconButton(
                    onClick = { onSyncNow(Direction.SYNC) },
                    enabled = isCurrent && !target.syncing,
                ) {
                    if (target.syncing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.textDim.toComposeColor())
                    } else {
                        Icon(XnotesIcons.sync, stringResource(R.string.sync_now), tint = palette.textDim.toComposeColor(), modifier = Modifier.size(21.dp))
                    }
                }
            }
            Tooltip(stringResource(R.string.sync_settings)) {
                IconButton(
                    onClick = onOpenSettings,
                    enabled = isCurrent,
                ) {
                    Icon(XnotesIcons.settings, stringResource(R.string.sync_settings), tint = palette.text.toComposeColor(), modifier = Modifier.size(20.dp))
                }
            }
        }

        HorizontalDivider(color = palette.border.toComposeColor())

        if (target.error != null) {
            Text(
                text = target.error,
                color = Color(0xFFD32F2F),
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // Plain-text synced list with right-aligned crossed-out cloud icon
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            if (target.syncedPaths.isEmpty()) {
                Text(
                    text = stringResource(R.string.sync_tap_below_to_add),
                    color = palette.textDim.toComposeColor(),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(target.syncedPaths, key = { it }) { path ->
                        val info = localByPath[path]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = noteDisplayName(path),
                                color = palette.text.toComposeColor(),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val ts = info?.modified ?: 0L
                            if (ts > 0L) {
                                Text(
                                    text = formatShortTime(ts),
                                    color = palette.textDim.toComposeColor(),
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = isCurrent) { onRemoveNote(path) },
                                contentAlignment = Alignment.Center,
                            ) {
                                CloudOffIcon(tint = palette.textDim.toComposeColor(), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = isCurrent && logExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 140.dp)
                    .background(palette.desk.toComposeColor().copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                val entries = if (target.isDrive) {
                    driveState.log.take(20).map { Triple(it.at, noteDisplayName(it.path), it.kind.name) }
                } else {
                    target.webDavState?.log?.take(20)?.map { Triple(it.timeMs, it.note, it.summary) }.orEmpty()
                }
                if (entries.isEmpty()) {
                    Text(stringResource(R.string.sync_no_log), color = palette.textDim.toComposeColor(), fontSize = 12.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(entries) { (time, note, summary) ->
                            Text(
                                text = "${formatSyncTime(time)}  ${if (note.isNotEmpty()) "$note · " else ""}$summary",
                                color = palette.textDim.toComposeColor(),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = palette.border.toComposeColor())

        // Footer bar: last updated note + timestamp + "同步记录 ^/v"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = isCurrent) { logExpanded = !logExpanded }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (target.lastNote.isNotEmpty()) stringResource(R.string.sync_last_updated, target.lastNote) else stringResource(R.string.sync_last_updated_none),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (target.lastAt > 0L) {
                Text(
                    text = formatSyncTime(target.lastAt),
                    color = palette.textDim.toComposeColor(),
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(if (logExpanded) R.string.sync_collapse_log else R.string.sync_expand_log),
                    color = palette.textDim.toComposeColor(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Icon(
                    imageVector = if (logExpanded) XnotesIcons.chevronDown else XnotesIcons.chevronUp,
                    contentDescription = null,
                    tint = palette.textDim.toComposeColor(),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CloudOffIcon(tint: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Icon(XnotesIcons.cloud, contentDescription = null, tint = tint, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            drawLine(
                color = tint,
                start = Offset(size.width * 0.14f, size.height * 0.14f),
                end = Offset(size.width * 0.86f, size.height * 0.86f),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Per-cloud sync settings dialog containing ONLY: Auto sync, Download new notes, Check every. */
@Composable
private fun PerCloudSettingsDialog(
    target: CloudTargetUi,
    onSave: (autoEnabled: Boolean, downloadMode: String, intervalMinutes: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalPalette.current
    var autoEnabled by remember(target.id) { mutableStateOf(target.autoEnabled) }
    var downloadMode by remember(target.id) { mutableStateOf(target.downloadMode) }
    var intervalMinutes by remember(target.id) { mutableStateOf(target.intervalMinutes) }

    val downloads = listOf(
        "open" to stringResource(R.string.sync_download_open),
        "auto" to stringResource(R.string.sync_download_auto),
    )
    val intervals = Preferences.SYNC_INTERVALS.map { it to intervalLabel(it) }
    SheetDialog(
        title = "${target.name} · ${stringResource(R.string.sync_settings)}",
        onDismiss = onDismiss,
        foot = {
            FilledButton(null, stringResource(R.string.save)) {
                onSave(autoEnabled, downloadMode, intervalMinutes)
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pref_sync_auto), color = palette.text.toComposeColor(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(
                    checked = autoEnabled,
                    onCheckedChange = { autoEnabled = it },
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sync_download_label), color = palette.text.toComposeColor(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                ChoiceField(downloads, downloadMode) { downloadMode = it }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sync_interval), color = palette.text.toComposeColor(), fontSize = 14.sp, modifier = Modifier.weight(1f))
                ChoiceField(intervals, intervalMinutes) { intervalMinutes = it }
            }
        }
    }
}
