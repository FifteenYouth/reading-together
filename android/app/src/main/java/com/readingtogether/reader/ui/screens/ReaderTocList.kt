package com.readingtogether.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.readingtogether.reader.reader.engine.PaperTheme
import com.readingtogether.reader.reader.parser.ReaderDocument
import com.readingtogether.reader.reader.parser.TocNode
import com.readingtogether.reader.ui.components.ChevronRightIcon
import com.readingtogether.reader.ui.theme.VresoSans

/** Editorial table of contents: one quiet card, explicit hierarchy rather than a forest of rules. */
@Composable
internal fun ReaderTocList(
    doc: ReaderDocument,
    currentChapterIdx: Int,
    noteCountByChapter: Map<Int, Int>,
    paper: PaperTheme,
    onSelectChapter: (Int) -> Unit,
    modifier: Modifier = Modifier,
    nodes: List<TocNode> = doc.resolvedTocNodes(),
    currentOffset: Int = 0,
    onReadAt: (Int, Int) -> Unit = { index, _ -> onSelectChapter(index) }
) {
    val parents = remember(nodes) {
        nodes.indices.filterTo(mutableSetOf()) { i ->
            i < nodes.lastIndex && nodes[i + 1].depth > nodes[i].depth
        }
    }
    val activeIndex = remember(nodes, currentChapterIdx, currentOffset) {
        nodes.indices.filter { !nodes[it].isSectionOnly && nodes[it].chapterIndex == currentChapterIdx &&
            nodes[it].charOffset <= currentOffset }.maxByOrNull { nodes[it].charOffset } ?: -1
    }
    // Open only the branch containing the real current chapter. Other volumes are collapsed,
    // so long chapter trees remain navigable at first opening.
    val initiallyOpen = remember(nodes, parents, activeIndex) {
        buildSet {
            if (activeIndex >= 0) {
                if (activeIndex in parents) add(activeIndex)
                var depth = nodes[activeIndex].depth
                for (i in activeIndex - 1 downTo 0) {
                    if (nodes[i].depth < depth) {
                        if (i in parents) add(i)
                        depth = nodes[i].depth
                    }
                }
            }
        }
    }
    var expanded by remember(doc.bookId, nodes, activeIndex) { mutableStateOf(initiallyOpen) }
    fun toggle(i: Int) {
        expanded = if (i in expanded) expanded - i else expanded + i
    }
    val visible = remember(nodes, parents, expanded) {
        buildList {
            var hiddenParentDepth: Int? = null
            nodes.forEachIndexed { i, node ->
                val hiddenDepth = hiddenParentDepth
                if (hiddenDepth != null && node.depth > hiddenDepth) return@forEachIndexed
                hiddenParentDepth = null
                add(i)
                if (i in parents && i !in expanded) hiddenParentDepth = node.depth
            }
        }
    }
    // Include the nearest preceding row, so entering halfway through a book shows context.
    val openingIndex = remember(doc.bookId, activeIndex) { (visible.indexOf(activeIndex) - 1).coerceAtLeast(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = openingIndex)
    val hierarchical = parents.isNotEmpty() || nodes.any { it.depth > 0 }

    if (visible.isEmpty()) {
        ReaderDrawerEmpty("暂无目录", "正文仍可正常阅读", paper, modifier)
        return
    }

    val minDepth = remember(nodes) { nodes.minOfOrNull { it.depth } ?: 0 }
    val volumeForIndex = remember(nodes, hierarchical, minDepth) {
        var root = 0
        IntArray(nodes.size) { i ->
            if (hierarchical && nodes[i].depth <= minDepth) root = i
            if (hierarchical) root else 0
        }
    }
    val childCounts = remember(nodes, parents) {
        val counts = IntArray(nodes.size)
        val stack = mutableListOf<Int>()
        nodes.forEachIndexed { i, node ->
            while (stack.isNotEmpty() && nodes[stack.last()].depth >= node.depth) stack.removeAt(stack.lastIndex)
            if (!node.isSectionOnly) for (parent in stack) counts[parent]++
            if (i in parents) stack.add(i)
        }
        counts
    }
    var locateRequest by remember(doc.bookId) { mutableIntStateOf(0) }
    LaunchedEffect(locateRequest) {
        if (locateRequest > 0 && activeIndex >= 0) {
            val target = visible.indexOf(activeIndex)
            if (target >= 0) listState.animateScrollToItem((target - 1).coerceAtLeast(0))
        }
    }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 19.dp, end = 12.dp, top = 5.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("全书目录", color = paper.mutedColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("${doc.chapters.size} 章", color = paper.textColor, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            if (activeIndex >= 0) {
                Box(Modifier.clip(CircleShape).background(paper.titleAccentColor.copy(alpha = .09f))
                    .border(.65.dp, paper.titleAccentColor.copy(alpha = .16f), CircleShape)) {
                    ReaderTextAction("定位当前", paper, {
                        expanded = expanded + initiallyOpen
                        locateRequest++
                    })
                }
            }
        }
        // Each actual volume is an unbroken rounded card. Rows remain lazy even for very
        // long books, and no artificial volume labels are generated for a genuinely flat TOC.
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).padding(horizontal = 12.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = 14.dp)
        ) {
            itemsIndexed(visible, key = { _, i -> i }) { index, i ->
                val node = nodes[i]
                val active = i == activeIndex
                val parent = i in parents
                val first = index == 0 || volumeForIndex[visible[index - 1]] != volumeForIndex[i]
                val last = index == visible.lastIndex || volumeForIndex[visible[index + 1]] != volumeForIndex[i]
                val topRadius = if (first) 17.dp else 0.dp
                val bottomRadius = if (last) 17.dp else 0.dp
                val shape = RoundedCornerShape(topStart = topRadius, topEnd = topRadius, bottomStart = bottomRadius, bottomEnd = bottomRadius)
                val rootHeading = hierarchical && first && parent
                Column(Modifier.fillMaxWidth().padding(top = if (first && index > 0) 9.dp else 0.dp)
                    .clip(shape).background(paper.popoverBgColor.copy(alpha = .98f))) {
                    if (!first && (!hierarchical || node.depth == minDepth)) {
                        HorizontalDivider(Modifier.padding(horizontal = 13.dp), .5.dp, paper.dividerColor.copy(alpha = paper.dividerColor.alpha * .65f))
                    }
                    ReaderTocRow(
                        node = node, parent = parent, expanded = i in expanded, active = active,
                        rootHeading = rootHeading, childCount = if (parent) childCounts[i] else 0,
                        count = if (node.isSectionOnly) 0 else (noteCountByChapter[node.chapterIndex] ?: 0),
                        paper = paper, onToggle = { toggle(i) }, onSelect = { onReadAt(node.chapterIndex, node.charOffset) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderTocRow(
    node: TocNode,
    parent: Boolean,
    expanded: Boolean,
    active: Boolean,
    rootHeading: Boolean,
    childCount: Int,
    count: Int,
    paper: PaperTheme,
    onToggle: () -> Unit,
    onSelect: () -> Unit
) {
    val accent = paper.titleAccentColor
    val disclosureOnly = parent && node.isSectionOnly
    val indent = (node.depth.coerceIn(0, 4) * 9).dp
    val tint = if (active) accent else paper.textColor
    val titleWeight = if (active || parent || node.isSectionOnly) FontWeight.SemiBold else FontWeight.Normal
    val disclosureLabel = if (expanded) "折叠${node.title}" else "展开${node.title}"

    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp).clip(RoundedCornerShape(8.dp))
            .background(when {
                active -> accent.copy(alpha = .10f)
                rootHeading -> paper.dividerColor.copy(alpha = paper.dividerColor.alpha * .24f)
                else -> Color.Transparent
            })
            .heightIn(min = 44.dp)
            .then(if (disclosureOnly) Modifier.clickable(role = Role.Button, onClick = onToggle)
                .semantics { contentDescription = disclosureLabel; heading() } else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 44.dp)
                .then(if (node.isSectionOnly) Modifier else Modifier.clickable(role = Role.Button, onClick = onSelect))
                .semantics {
                    if (node.isSectionOnly && !disclosureOnly) heading()
                    if (!node.isSectionOnly) selected = active
                }
                .padding(start = 10.dp + indent, end = if (parent) 0.dp else 10.dp, top = 7.dp, bottom = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = node.title,
                color = tint,
                fontSize = if (rootHeading) 16.sp else if (parent || node.isSectionOnly) 14.5.sp else 14.sp,
                lineHeight = 20.sp,
                fontWeight = titleWeight,
                fontFamily = VresoSans,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (count > 0) Text(count.toString(), color = paper.mutedColor, fontSize = 11.sp)
            if (parent && childCount > 0 && node.isSectionOnly) {
                Text("$childCount 项", color = paper.mutedColor, fontSize = 11.sp, maxLines = 1)
            }
            if (active && !parent) {
                Text("在读", color = accent, fontSize = 11.sp, maxLines = 1, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(CircleShape).background(accent.copy(alpha = .10f)).padding(horizontal = 6.dp, vertical = 3.dp))
            }
        }
        if (parent) {
            val icon = @Composable {
                ChevronRightIcon(
                    tint = if (active) accent else paper.mutedColor,
                    size = 13.dp,
                    modifier = Modifier.rotate(if (expanded) 90f else 0f)
                )
            }
            if (disclosureOnly) {
                // The full section row (including this 44dp affordance) is one accessible
                // disclosure action. Only navigable parent chapters need a separate action.
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { icon() }
            } else {
                ReaderIconAction(disclosureLabel, onToggle) { icon() }
            }
        }
    }
}

/** Rounded recessed segmented rail. The selected segment is a real raised paper surface. */
@Composable
internal fun ReaderLibraryTabs(options: List<String>, current: Int, paper: PaperTheme, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(19.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
        .clip(shape).background(paper.dividerColor.copy(alpha = paper.dividerColor.alpha * .68f))
        .border(.65.dp, paper.dividerColor, shape).padding(3.dp).selectableGroup()) {
        options.forEachIndexed { index, label ->
            val active = current == index
            val selectedShape = RoundedCornerShape(16.dp)
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp)
                    .then(if (active) Modifier.shadow(1.5.dp, selectedShape).clip(selectedShape)
                        .background(paper.popoverBgColor.copy(alpha = .99f)).border(.55.dp, paper.popoverBorderColor, selectedShape)
                    else Modifier.clip(selectedShape))
                    .selectable(active, role = Role.Tab) { onSelect(index) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (active) paper.titleAccentColor else paper.mutedColor, fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ReaderDrawerEmpty(title: String, explanation: String, paper: PaperTheme, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = paper.textColor)
        Spacer(Modifier.height(6.dp))
        Text(explanation, fontSize = 13.sp, lineHeight = 19.sp, color = paper.mutedColor)
    }
}
