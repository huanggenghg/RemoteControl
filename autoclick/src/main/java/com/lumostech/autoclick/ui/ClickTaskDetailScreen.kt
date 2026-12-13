package com.lumostech.autoclick.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CURRENT_PAGE_FRACTION = 0.76f

@Composable
fun ClickTaskDetailScreen(
    task: ClickTask,
    repository: ClickScreenshotRepository,
    onBack: () -> Unit
) {
    val stepCount = task.points.size
    val pager = rememberPagerState { stepCount }
    var expanded by remember(task.id) { mutableStateOf<ImageBitmap?>(null) }
    BackHandler {
        if (expanded != null) expanded = null else onBack()
    }
    expanded?.let { image ->
        FullScreenClickScreenshot(image) { expanded = null }
        return
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("返回定时任务") }
            Text("录制截图 · $stepCount 步", style = MaterialTheme.typography.titleLarge)
        }
        if (stepCount == 0) {
            PlaceholderTile("没有录制步骤")
            return@Column
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val ref = task.screenshotRefs.firstOrNull()
            val ratio = if (ref == null) 9f / 16f else ref.width.toFloat() / ref.height
            val fraction = if (stepCount > 1) CURRENT_PAGE_FRACTION else 1f
            val pageWidth = minOf(maxWidth * fraction, maxHeight * ratio)
            val viewportWidth = pageWidth / fraction
            // Padding reveals the neighboring pages without separating the two halves of an arrow.
            HorizontalPager(
                state = pager,
                modifier = Modifier.width(viewportWidth).height(pageWidth / ratio),
                contentPadding = PaddingValues(horizontal = (viewportWidth - pageWidth) / 2)
            ) { page ->
                ScreenshotTile(task.screenshotRefs.getOrNull(page), page, repository,
                    Modifier.fillMaxSize()) { expanded = it }
            }
        }
        val hint = if (stepCount > 1) "滑动切换步骤 · 点按查看全屏" else "点按查看全屏"
        Text("${pager.currentPage + 1} / ${pager.pageCount}   ·   $hint",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun FullScreenClickScreenshot(image: ImageBitmap, onBack: () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    Image(bitmap = image, contentDescription = "录制截图", contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize().background(Color.Black).clickable(onClickLabel = "关闭", onClick = onBack))
}

@Composable
private fun ScreenshotTile(
    ref: ClickScreenshotRef?,
    index: Int,
    repository: ClickScreenshotRepository,
    modifier: Modifier,
    onOpen: (ImageBitmap) -> Unit
) {
    if (ref == null) {
        PlaceholderTile("第 ${index + 1} 步没有截图", modifier)
        return
    }
    // The preview and the fullscreen view share the bitmap. Compose may still draw it after disposal.
    val result by produceState<Result<ImageBitmap>?>(null, ref) {
        value = withContext(Dispatchers.IO) {
            runCatching { requireNotNull(repository.load(ref)).asImageBitmap() }
        }
    }
    val bitmap = result?.getOrNull()
    when {
        result == null -> Box(modifier)
        bitmap == null -> PlaceholderTile("截图文件缺失", modifier)
        else -> Image(bitmap = bitmap, contentDescription = "第 ${index + 1} 步录制页面",
            contentScale = ContentScale.FillBounds, modifier = modifier.clickable { onOpen(bitmap) })
    }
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

