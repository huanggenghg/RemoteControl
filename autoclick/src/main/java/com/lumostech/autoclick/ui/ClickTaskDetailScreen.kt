package com.lumostech.autoclick.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ClickTaskDetailScreen(
    task: ClickTask,
    repository: ClickScreenshotRepository,
    onBack: () -> Unit,
    onOpenImage: (ClickScreenshotRef) -> Unit
) {
    val pageCount = (task.points.size - 1).coerceAtLeast(1)
    var page by remember(task.id) { mutableIntStateOf(0) }
    var dragDistance = 0f
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("\u8fd4\u56de\u5b9a\u65f6\u4efb\u52a1") }
            Text("\u5f55\u5236\u622a\u56fe \u00b7 ${task.points.size} \u6b65", style = MaterialTheme.typography.titleLarge)
        }
        if (task.points.isEmpty()) {
            PlaceholderTile("\u6ca1\u6709\u5f55\u5236\u6b65\u9aa4")
        } else {
            Row(Modifier.fillMaxWidth().weight(1f).pointerInput(pageCount) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragDistance < -48f) page = (page + 1).coerceAtMost(pageCount - 1)
                        if (dragDistance > 48f) page = (page - 1).coerceAtLeast(0)
                        dragDistance = 0f
                    },
                    onHorizontalDrag = { change, amount -> dragDistance += amount; change.consume() }
                )
            }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ScreenshotTile(task.screenshotRefs.getOrNull(page), page, repository,
                    Modifier.weight(1f), onOpenImage)
                if (task.points.size > 1) ScreenshotTile(task.screenshotRefs.getOrNull(page + 1), page + 1, repository,
                    Modifier.weight(1f), onOpenImage)
            }
            Text(if (task.points.size == 1) "1 / 1" else
                "${page + 1} / $pageCount   \u00b7   \u6ed1\u52a8\u5207\u6362\u76f8\u90bb\u6b65\u9aa4",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
fun FullScreenClickScreenshot(
    ref: ClickScreenshotRef,
    repository: ClickScreenshotRepository,
    onBack: () -> Unit
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
        ScreenshotTile(ref, 0, repository, Modifier.fillMaxSize(), onOpen = {})
        TextButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) { Text("\u5173\u95ed") }
    }
}

@Composable
private fun ScreenshotTile(
    ref: ClickScreenshotRef?,
    index: Int,
    repository: ClickScreenshotRepository,
    modifier: Modifier,
    onOpen: (ClickScreenshotRef) -> Unit
) {
    // Compose can keep a painter in a recorded display list briefly after this state is replaced.
    // Let the bitmap be reclaimed naturally instead of recycling it while a draw may still use it.
    val bitmapState by produceState<ImageBitmap?>(null, ref) {
        value = if (ref == null) null else withContext(Dispatchers.IO) {
            runCatching { repository.load(ref)?.asImageBitmap() }.getOrNull()
        }
    }
    if (bitmapState != null && ref != null) {
        Image(bitmap = bitmapState!!, contentDescription = "\u7b2c ${index + 1} \u6b65\u5f55\u5236\u9875\u9762",
            contentScale = ContentScale.Fit, modifier = modifier.border(1.dp,
                MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .clickable { onOpen(ref) })
    } else PlaceholderTile(if (ref == null) "\u7b2c ${index + 1} \u6b65\u6ca1\u6709\u622a\u56fe" else "\u622a\u56fe\u6587\u4ef6\u7f3a\u5931",
        modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)))
}

@Composable
private fun PlaceholderTile(message: String, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth().heightIn(min = 180.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

