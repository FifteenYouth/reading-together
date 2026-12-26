package com.readingtogether.reader.ui.screens

import com.readingtogether.reader.ui.theme.VresoSans
import android.os.Build
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.LazyListState
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.MochiGlassSurface
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.reader.engine.PaperTheme
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * The page is the primary surface. The reader's controls take their ink and glass from
 * the current paper (not the app theme, which can be different). The solid underlay
 * is also usable when live blur is unavailable.
 */
internal fun readerMaterial(paper: PaperTheme, panel: Boolean = true) = HazeStyle(
    backgroundColor = paper.bgColor,
    tint = HazeTint(paper.popoverBgColor.copy(alpha = if (panel) .76f else .38f)),
    blurRadius = if (panel) 28.dp else 16.dp,
    noiseFactor = 0f
)

internal fun Modifier.readerGlass(paper: PaperTheme, haze: HazeState, shape: Shape, panel: Boolean = true): Modifier =
    shadow(if (panel) 10.dp else 5.dp, shape, ambientColor = Color.Black.copy(alpha = if (paper.isDark) .25f else .07f),
        spotColor = Color.Black.copy(alpha = if (paper.isDark) .35f else .09f))
        .clip(shape)
        .hazeEffect(state = haze, style = readerMaterial(paper, panel))
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (paper.isDark) .075f else .33f), Color.Transparent)))
        .border(1.dp, Brush.linearGradient(
            0f to Color.White.copy(alpha = if (paper.isDark) .45f else .98f),
            .28f to Color.White.copy(alpha = if (paper.isDark) .05f else .28f),
            .72f to paper.popoverBorderColor,
            1f to Color.White.copy(alpha = if (paper.isDark) .24f else .9f)
        ), shape)

/**
 * A real optically sampled chrome lens. The caller owns the single page backdrop and only
 * attaches it while standalone chrome is visible. Older Android and other overlays sample
 * the already-existing Haze source instead of causing a second capture.
 */
@Composable
internal fun ReaderOpticSurface(
    paper: PaperTheme,
    haze: HazeState,
    backdrop: MochiBackdrop?,
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    frosted: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius)
    val material = remember(paper, frosted) {
        MochiGlass(
            style = if (frosted) MochiGlassStyle.Frosted else MochiGlassStyle.Regular,
            adaptive = false,
            tint = paper.popoverBgColor.copy(alpha = if (frosted) .18f else .05f),
            fallback = paper.popoverBgColor.copy(alpha = .94f)
        )
    }
    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        MochiGlassSurface(
            modifier = modifier.shadow(2.dp, shape, clip = false,
                ambientColor = Color.Black.copy(alpha = .06f), spotColor = Color.Black.copy(alpha = .09f))
                .border(.6.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = if (paper.isDark) .22f else .90f),
                    paper.popoverBorderColor, Color.White.copy(alpha = if (paper.isDark) .13f else .68f))), shape)
                .readerSurfaceInput(),
            material = material,
            backdrop = backdrop,
            cornerRadius = radius,
            contentAlignment = Alignment.Center,
            content = content
        )
    } else {
        Box(modifier.readerGlass(paper, haze, shape, panel = frosted).readerSurfaceInput(),
            contentAlignment = Alignment.Center, content = content)
    }
}

/** An inset page of index entries; a single material, not one capsule per row. */
internal fun Modifier.readerIndexSurface(paper: PaperTheme): Modifier {
    val shape = RoundedCornerShape(17.dp)
    return shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = .05f), spotColor = Color.Black.copy(alpha = .09f))
        .clip(shape).background(paper.popoverBgColor.copy(alpha = .98f))
        .border(.7.dp, paper.dividerColor, shape)
}

/** Block taps from falling through to the page without creating a fake TalkBack button. */
internal fun Modifier.readerSurfaceInput(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
internal fun ReaderHandle(paper: PaperTheme, modifier: Modifier = Modifier) {
    Box(modifier.width(28.dp).height(3.dp).clip(CircleShape).background(paper.textColor.copy(alpha = .21f)))
}

@Composable
internal fun ReaderIconAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    Box(
        modifier = modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { icon() }
}

@Composable
internal fun ReaderRaisedIconAction(
    label: String,
    paper: PaperTheme,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    icon: @Composable () -> Unit
) {
    ReaderIconAction(label, onClick, modifier) {
        Box(
            Modifier.size(34.dp).shadow(1.dp, CircleShape).clip(CircleShape)
                .background(if (active) paper.titleAccentColor.copy(alpha = .15f) else paper.popoverBgColor.copy(alpha = .87f))
                .border(.6.dp, paper.dividerColor, CircleShape),
            contentAlignment = Alignment.Center
        ) { icon() }
    }
}

@Composable
internal fun ReaderTextAction(label: String, paper: PaperTheme, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) paper.titleAccentColor else paper.mutedColor, fontSize = 13.sp,
            fontFamily = VresoSans, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ReaderHeading(title: String, paper: PaperTheme, onDone: () -> Unit, doneLabel: String = "完成") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f).semantics { heading() }, color = paper.textColor,
            fontSize = 19.sp, lineHeight = 25.sp, fontFamily = VresoSans, fontWeight = FontWeight.SemiBold)
        Box(Modifier.clip(CircleShape).background(paper.titleAccentColor.copy(alpha = .10f))
            .border(.6.dp, paper.titleAccentColor.copy(alpha = .15f), CircleShape)) {
            ReaderTextAction(doneLabel, paper, onDone)
        }
    }
}

@Composable
internal fun ReaderSectionLabel(title: String, paper: PaperTheme) {
    Text(title, color = paper.textColor, fontFamily = VresoSans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { heading() })
}

@Composable
internal fun ReaderInspector(
    title: String,
    paper: PaperTheme,
    haze: HazeState,
    onDone: () -> Unit,
    navigation: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val configuration = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    // Settings are an actual half-height reader sheet, not a nearly full
    // screen dialog. Respect the available window (landscape, split screen,
    // keyboard) and keep the controls scrollable at larger text sizes.
    BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxWidth().imePadding()) {
        val available = if (maxHeight == Dp.Infinity) configuration.screenHeightDp.dp else maxHeight
        val compact = navigation != null
        val maximumHeight = if (compact) {
            (available * .51f).coerceIn(minOf(available, 218.dp), minOf(available, 430.dp))
        } else minOf(available, 560.dp)
        val oneLineHeader = compact && maxWidth >= 300.dp && fontScale <= 1.30f
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 4.dp)
                .heightIn(max = (maximumHeight - 8.dp).coerceAtLeast(1.dp))
                .readerGlass(paper, haze, RoundedCornerShape(18.dp)).readerSurfaceInput()
                .semantics { paneTitle = title }
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            ReaderHandle(paper, Modifier.align(Alignment.CenterHorizontally))
            if (oneLineHeader && navigation != null) {
                // One compact editing toolbar: title, actual segmented tabs,
                // and a full-size accessible Done target.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(title, color = paper.textColor, fontFamily = VresoSans, fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { navigation() }
                    Box(Modifier.sizeIn(minWidth = 44.dp, minHeight = 44.dp)
                        .clickable(role = Role.Button, onClick = onDone), contentAlignment = Alignment.Center) {
                        Box(Modifier.clip(RoundedCornerShape(9.dp))
                            .background(paper.titleAccentColor.copy(alpha = .13f))
                            .padding(horizontal = 7.dp, vertical = 5.dp)) {
                            Text("完成", color = paper.titleAccentColor, fontFamily = VresoSans,
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                ReaderHeading(title, paper, onDone)
                navigation?.invoke()
            }
            HorizontalDivider(thickness = .5.dp, color = paper.dividerColor)
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(vertical = if (compact) 5.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp),
                content = content
            )
        }
    }
}

@Composable
internal fun ReaderModal(
    title: String,
    paper: PaperTheme,
    haze: HazeState,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = if (paper.isDark) .38f else .22f))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } })
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).heightIn(max = 620.dp)
                .readerGlass(paper, haze, RoundedCornerShape(26.dp))
                .readerSurfaceInput().semantics { paneTitle = title }
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            ReaderHandle(paper, Modifier.align(Alignment.CenterHorizontally))
            content()
        }
    }
}

@Composable
internal fun ReaderCitation(quote: String, source: String, paper: PaperTheme) {
    Row(Modifier.fillMaxWidth().readerIndexSurface(paper).padding(horizontal = 12.dp, vertical = 10.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(2.dp).fillMaxHeight().clip(CircleShape).background(paper.titleAccentColor.copy(alpha = .48f)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(quote, color = paper.textColor, fontFamily = VresoSans, fontSize = 15.sp, lineHeight = 23.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
            if (source.isNotBlank()) Text(source, color = paper.mutedColor, fontFamily = VresoSans, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// Loading placeholders and decoded pages have different heights. A remeasure alone
// must never move the saved position. Track the page under the viewport while scrolling.
internal fun LazyListState.scrollingPage(): Int? {
    if (!isScrollInProgress) return null
    val layout = layoutInfo
    val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
    return when {
        !canScrollBackward -> 0
        !canScrollForward -> layout.totalItemsCount - 1
        else -> layout.visibleItemsInfo.lastOrNull { it.offset <= center }?.index
    }
}

@Composable
internal fun FixedPageControls(
    current: Int,
    total: Int,
    paper: PaperTheme,
    haze: HazeState,
    backdrop: MochiBackdrop?,
    onSeek: (Int) -> Unit,
    tools: @Composable ColumnScope.() -> Unit
) {
    var draft by remember(current) { mutableStateOf<Float?>(null) }
    val page = draft?.roundToInt() ?: current
    ReaderOpticSurface(paper, haze, backdrop, Modifier.navigationBarsPadding().widthIn(max = 540.dp)
        .fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), radius = 28.dp, frosted = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("第 ${page + 1} / $total 页", color = paper.textColor, fontSize = 13.sp,
                    fontWeight = FontWeight.Medium, fontFamily = VresoSans)
                Text(java.lang.String.format(java.util.Locale.US, "%.1f%%", (page + 1) * 100f / total),
                    color = paper.titleAccentColor, fontSize = 12.sp, fontFamily = VresoSans)
            }
            if (total > 1) {
                ReaderMochiSlider(
                    value = draft ?: current.toFloat(), onValueChange = { draft = it },
                    valueRange = 0f..(total - 1).toFloat(), paper = paper, keyboardStep = 1f,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "阅读进度" },
                    onValueChangeFinished = {
                        val target = draft?.roundToInt()
                        draft = null
                        if (target != null && target != current) onSeek(target)
                    }
                )
            }
            tools()
        }
    }
}
