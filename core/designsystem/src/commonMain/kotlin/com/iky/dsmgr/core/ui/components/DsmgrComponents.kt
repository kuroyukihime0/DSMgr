package com.iky.dsmgr.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iky.dsmgr.core.ui.icons.DsmgrIcons
import com.iky.dsmgr.core.ui.theme.LocalGlobalRefreshTick
import com.iky.dsmgr.core.ui.theme.LocalIsCompactScreen
import com.iky.dsmgr.core.ui.theme.dsmgrColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Signature two-layer soft-tonal page container:
 * tinted header backdrop + 28dp top-rounded sheet canvas underneath.
 */
@Composable
fun DsmgrPageShell(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = dsmgrColors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.headerTint)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onBack != null) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = palette.headerButtonBg,
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = DsmgrIcons.ArrowBack,
                            contentDescription = null,
                            tint = palette.headerTitle,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.headerTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.headerSubtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }

        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = palette.sheetCanvas,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                content = content,
            )
        }
    }
}

/**
 * Clean pure-white / deep-slate rounded card with ultra-soft hairline border.
 */
@Composable
fun DsmgrCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = dsmgrColors
    val shape = RoundedCornerShape(22.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = palette.cardSurface,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(content = content)
        }
    }
}

/**
 * Section label above grouped cards.
 */
@Composable
fun DsmgrSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

/**
 * Grouped list row with soft circular icon badge, title/subtitle, and chevron.
 */
@Composable
fun DsmgrListRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = dsmgrColors.iconBadgeTint,
    iconBg: Color = dsmgrColors.iconBadgeBg,
    showDivider: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 72.dp, end = 16.dp),
            thickness = 0.7.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = DsmgrIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Compact Bento tile card (icon + title + status dot & caption).
 */
@Composable
fun DsmgrBentoTile(
    icon: ImageVector,
    title: String,
    caption: String,
    dotColor: Color,
    iconTint: Color = dsmgrColors.iconBadgeTint,
    iconBg: Color = dsmgrColors.iconBadgeBg,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DsmgrCard(
        modifier = modifier,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Pill-shaped segmented toggle control (e.g. Direct / QuickConnect or Dark / Light / System).
 */
@Composable
fun <T> DsmgrSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    icon: ((T) -> ImageVector?)? = null,
) {
    val palette = dsmgrColors
    Surface(
        modifier = modifier.fillMaxWidth().height(46.dp),
        shape = RoundedCornerShape(23.dp),
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { item ->
                val isSelected = item == selected
                val bg by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                )
                val fg by animateColorAsState(
                    if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(20.dp))
                        .background(bg)
                        .clickable { onSelect(item) },
                    contentAlignment = Alignment.Center,
                ) {
                    val itemHorizontalPadding = if (options.size >= 4) 4.dp else 8.dp
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (options.size >= 4) 4.dp else 6.dp),
                        modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                    ) {
                        icon?.invoke(item)?.let { vec ->
                            Icon(
                                imageVector = vec,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = label(item),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Smooth rounded gradient progress bar (matching the reference status card).
 */
@Composable
fun DsmgrGradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val palette = dsmgrColors
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(palette.progressTrack),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(palette.progressStart, palette.progressEnd),
                        ),
                    ),
            )
        }
    }
}

/**
 * Adaptive scaffold for Ops tool screens:
 * - On desktop (wide rail): renders full DsmgrPageShell header matching Dashboard/Files/Settings.
 * - On mobile (compact): outer OpsToolTopBar already shows the page title, so only a compact
 *   subtitle + action row is rendered to eliminate double headers.
 */
@Composable
fun DsmgrOpsScaffold(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val isCompact = LocalIsCompactScreen.current
    if (!isCompact) {
        DsmgrPageShell(
            title = title,
            subtitle = subtitle,
            actions = actions,
            modifier = modifier,
            content = content,
        )
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = subtitle.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    content = actions,
                )
            }
            content()
        }
    }
}

/**
 * Compact 42dp unified search bar with focus-aware border and automatic clear button.
 */
@Composable
fun DsmgrSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "search_border",
    )
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) { focusRequester.requestFocus() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = DsmgrIcons.Search,
                contentDescription = null,
                tint = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Close,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * 42dp action toggle button matched to [DsmgrSearchField] height and corner radius.
 */
@Composable
fun DsmgrSearchToggleButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        label = "search_toggle_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "search_toggle_fg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
        label = "search_toggle_border",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.height(42.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = DsmgrIcons.CheckCircle,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Runs [onRefresh] when the global Cmd/Ctrl+R refresh shortcut increments [LocalGlobalRefreshTick],
 * ignoring any historical tick that was already present when this composable first entered composition.
 */
@Composable
fun OnGlobalRefresh(
    enabled: Boolean = true,
    onRefresh: suspend () -> Unit,
) {
    val tick = LocalGlobalRefreshTick.current
    var lastHandledTick by remember { mutableStateOf(tick) }
    LaunchedEffect(tick, enabled) {
        if (tick != lastHandledTick) {
            lastHandledTick = tick
            if (enabled) {
                onRefresh()
            }
        }
    }
}

/**
 * Unified pull-to-refresh wrapper for scrollable pages.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsmgrPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        content = content,
    )
}

/**
 * Compact one-click copy icon button with brief checkmark feedback.
 */
@Composable
fun DsmgrCopyIconButton(
    textToCopy: String,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember(textToCopy) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }
    IconButton(
        onClick = {
            if (textToCopy.isNotEmpty()) {
                clipboardManager.setText(AnnotatedString(textToCopy))
                copied = true
            }
        },
        modifier = modifier.size(32.dp),
    ) {
        if (copied) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.labelMedium,
                color = dsmgrColors.statusSuccess,
            )
        } else {
            Icon(
                imageVector = DsmgrIcons.Copy,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/**
 * Unified dismissible status or error banner.
 */
@Composable
fun DsmgrBanner(
    text: String,
    isError: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    copyText: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SelectionContainer(modifier = Modifier.weight(1f)) {
                Text(
                    text = text,
                    color = fg,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                TextButton(
                    onClick = onAction,
                    colors = ButtonDefaults.textButtonColors(contentColor = fg),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            if (!copyText.isNullOrBlank()) {
                DsmgrCopyIconButton(
                    textToCopy = copyText,
                    tint = fg,
                )
            }
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = DsmgrIcons.Close,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * Scrollable empty state so pull-to-refresh gestures still work when a list is empty or errored.
 */
@Composable
fun DsmgrEmptyState(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
    }
}

private data class PagerSyncSnapshot(
    val currentPage: Int,
    val settledPage: Int,
    val isScrolling: Boolean,
    val programmaticTarget: Int?,
)

private class PagerSyncTracker(initialPage: Int) {
    var lastObservedSelectedPage: Int = initialPage
    var lastSyncedFromPagerPage: Int? = null
    var pendingExternalTarget: Int? = null
}

/**
 * Bidirectional sync between a [PagerState] and a selected tab index:
 * - Syncs immediately on `currentPage` during user swipes (no `settledPage` lag);
 * - Ignores intermediate pages during multi-tab programmatic animations (`0 -> 2`);
 * - Re-syncs state if a user's finger interrupts an in-flight programmatic animation
 *   without fighting an active drag;
 * - Reconciles `settledPage` whenever the pager comes to rest (`!isScrollInProgress`) so
 *   rapid back-and-forth swipes or pre-recomposition oscillations can never leave the
 *   selected tab permanently out of sync with the visible page.
 */
@Composable
fun BindPagerTabSync(
    pagerState: PagerState,
    selectedPage: Int,
    onPageSelected: (Int) -> Unit,
) {
    val latestSelectedPage by rememberUpdatedState(selectedPage)
    val latestOnPageSelected by rememberUpdatedState(onPageSelected)
    var programmaticTargetPage by remember(pagerState) { mutableStateOf<Int?>(null) }
    val tracker = remember(pagerState) { PagerSyncTracker(selectedPage) }

    // Synchronously mark external tab selections during composition so a concurrent
    // settle emission before LaunchedEffect(pagerState, selectedPage) starts cannot
    // bounce the newly tapped tab back to the old settledPage.
    if (selectedPage != tracker.lastObservedSelectedPage) {
        val isFromPager = tracker.lastSyncedFromPagerPage == selectedPage
        tracker.lastObservedSelectedPage = selectedPage
        tracker.lastSyncedFromPagerPage = null
        if (!isFromPager && selectedPage >= 0 && selectedPage != pagerState.currentPage) {
            tracker.pendingExternalTarget = selectedPage
        } else if (isFromPager) {
            tracker.pendingExternalTarget = null
        }
    }

    LaunchedEffect(pagerState) {
        var lastDispatchedPage = latestSelectedPage
        snapshotFlow {
            PagerSyncSnapshot(
                currentPage = pagerState.currentPage,
                settledPage = pagerState.settledPage,
                isScrolling = pagerState.isScrollInProgress,
                programmaticTarget = programmaticTargetPage,
            )
        }.collect { snap ->
            if (latestSelectedPage < 0) return@collect
            val target = snap.programmaticTarget ?: tracker.pendingExternalTarget
            if (target != null) {
                if (snap.currentPage == target) {
                    lastDispatchedPage = snap.currentPage
                    if (snap.currentPage != latestSelectedPage) {
                        tracker.lastSyncedFromPagerPage = snap.currentPage
                        latestOnPageSelected(snap.currentPage)
                    }
                }
                return@collect
            }
            if (snap.isScrolling) {
                // During active drag/fling, dispatch every currentPage change even if
                // latestSelectedPage hasn't recomposed yet (prevents 0 -> 1 -> 0 drop).
                if (snap.currentPage != lastDispatchedPage || snap.currentPage != latestSelectedPage) {
                    lastDispatchedPage = snap.currentPage
                    tracker.lastSyncedFromPagerPage = snap.currentPage
                    latestOnPageSelected(snap.currentPage)
                }
            } else {
                // At rest, always reconcile against settledPage so pager & tab can never stay desynced.
                if (snap.settledPage != latestSelectedPage || snap.settledPage != lastDispatchedPage) {
                    lastDispatchedPage = snap.settledPage
                    tracker.lastSyncedFromPagerPage = snap.settledPage
                    latestOnPageSelected(snap.settledPage)
                }
            }
        }
    }

    LaunchedEffect(pagerState, selectedPage) {
        if (selectedPage < 0) {
            tracker.pendingExternalTarget = null
            return@LaunchedEffect
        }
        val isExternalSelection = tracker.pendingExternalTarget == selectedPage
        if (!isExternalSelection && pagerState.isScrollInProgress) {
            // Selection came from an ongoing user drag or touch-interruption; never fight the finger.
            return@LaunchedEffect
        }
        val needsScroll = pagerState.currentPage != selectedPage ||
            (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f)
        if (!needsScroll) {
            if (tracker.pendingExternalTarget == selectedPage) {
                tracker.pendingExternalTarget = null
            }
            return@LaunchedEffect
        }
        programmaticTargetPage = selectedPage
        tracker.pendingExternalTarget = null
        try {
            pagerState.animateScrollToPage(selectedPage)
        } catch (e: CancellationException) {
            if (currentCoroutineContext().isActive) {
                // Interrupted by user touch (MutatorMutex), not by a newer selectedPage
                programmaticTargetPage = null
                tracker.pendingExternalTarget = null
                val settled = pagerState.currentPage
                if (settled != latestSelectedPage) {
                    tracker.lastSyncedFromPagerPage = settled
                    latestOnPageSelected(settled)
                }
            } else {
                throw e
            }
        } finally {
            if (programmaticTargetPage == selectedPage) {
                programmaticTargetPage = null
            }
        }
    }
}
