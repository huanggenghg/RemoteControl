package com.lumostech.autoclick.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import com.lumostech.autoclick.ui.theme.GlassPageBackdrop
import com.lumostech.autoclick.ui.theme.rememberGlassBackdrop
import com.lumostech.autoclick.ui.theme.glassSource
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassPanel
import com.lumostech.autoclick.ui.theme.GlassStatusChip
import com.lumostech.autoclick.ui.theme.GlassStatusTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val NEIGHBOR_PEEK_FRACTION = 0.78f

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

    Box(Modifier.fillMaxSize()) {
        GlassPageBackdrop(Modifier.matchParentSize())
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassActionButton(
                    text = "返回定时任务",
                    onClick = onBack,
                    style = GlassButtonStyle.Secondary,
                    compact = true
                )
                Spacer(Modifier.weight(1f))
                GlassStatusChip(
                    text = "$stepCount 步",
                    tone = GlassStatusTone.Accent,
                    leadingDot = false
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "录制截图",
                    style = MaterialTheme.typography.headlineLarge,
                    color = GlassPalette.Ink,
                    fontWeight = FontWeight.Bold
                )
                val hint = if (stepCount > 1) "滑动切换步骤 · 点按查看全屏" else "点按查看全屏"
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassPalette.InkSecondary
                )
            }
            if (stepCount == 0) {
                PlaceholderTile("没有录制步骤", Modifier.fillMaxWidth())
                return@Column
            }
            BoxWithConstraints(
                Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                val ref = task.screenshotRefs.firstOrNull()
                val ratio = if (ref == null) 9f / 16f else ref.width.toFloat() / ref.height
                val fraction = if (stepCount > 1) NEIGHBOR_PEEK_FRACTION else 1f
                val pageWidth = minOf(maxWidth * fraction, maxHeight * ratio)
                val viewportWidth = pageWidth / fraction
                // Padding reveals the neighbouring pages without separating the two halves of an
                // annotated arrow, so step transitions stay spatially connected.
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.width(viewportWidth).height(pageWidth / ratio),
                    contentPadding = PaddingValues(horizontal = (viewportWidth - pageWidth) / 2),
                    pageSpacing = 14.dp
                ) { page ->
                    ScreenshotTile(
                        task.screenshotRefs.getOrNull(page), page, repository,
                        Modifier.fillMaxSize()
                    ) { expanded = it }
                }
            }
            val footerHint = if (stepCount > 1) "滑动切换步骤 · 点按查看全屏" else "点按查看全屏"
            Row(
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${pager.currentPage + 1} / ${pager.pageCount}",
                    style = MaterialTheme.typography.labelLarge,
                    color = GlassPalette.Ink,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    Modifier
                        .size(3.dp)
                        .clip(CircleShape)
                        .background(GlassPalette.InkTertiary.copy(alpha = 0.55f))
                )
                Text(
                    text = footerHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassPalette.InkSecondary
                )
            }
        }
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
    val backdrop = rememberGlassBackdrop()
    Box(Modifier.fillMaxSize().background(Color(0xFF05070C))) {
        Image(
            bitmap = image,
            contentDescription = "录制截图",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .glassSource(backdrop)
                .background(Color(0xFF05070C))
                .clickable(onClickLabel = "关闭", onClick = onBack)
        )
        Box(
            modifier = Modifier.safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.TopStart
        ) {
            GlassActionButton(
                text = "返回步骤",
                onClick = onBack,
                style = GlassButtonStyle.Overlay,
                backdrop = backdrop,
                compact = true
            )
        }
    }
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
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = modifier
            .padding(vertical = 6.dp)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                clip = false,
                ambientColor = GlassPalette.Shadow.copy(alpha = 0.12f),
                spotColor = GlassPalette.Shadow.copy(alpha = 0.10f)
            )
            .clip(shape)
            .background(GlassPalette.Panel)
            .border(0.8.dp, GlassPalette.Ink.copy(alpha = 0.08f), shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            result == null -> CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = GlassPalette.Accent,
                strokeWidth = 2.6.dp,
                trackColor = GlassPalette.Accent.copy(alpha = 0.16f)
            )
            bitmap == null -> PlaceholderTile("截图文件缺失", Modifier.fillMaxSize())
            else -> Image(
                bitmap = bitmap,
                contentDescription = "第 ${index + 1} 步录制页面",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(onClickLabel = "查看全屏", onClick = { onOpen(bitmap) })
            )
        }
    }
}

@Composable
private fun PlaceholderTile(message: String, modifier: Modifier = Modifier) {
    GlassPanel(
        modifier = modifier.heightIn(min = 160.dp),
        strong = true,
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                text = message,
                color = GlassPalette.InkSecondary,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}
