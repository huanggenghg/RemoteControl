package com.lumostech.autoclick

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumostech.autoclick.ui.theme.GlassPageBackdrop
import com.lumostech.autoclick.ui.theme.AutoclickTheme
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassInset
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassPanel

/** All information is bundled locally and can be read before granting permissions. */
class LocalInfoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val privacy = intent.getStringExtra(DOCUMENT) != GUIDE
        val title = if (privacy) "隐私与权限说明" else "使用指南"
        val raw = if (privacy) R.raw.privacy_policy else R.raw.user_guide
        val document = resources.openRawResource(raw).bufferedReader(Charsets.UTF_8).use { it.readText() }
        setContent {
            AutoclickTheme {
                val scroll = rememberScrollState()
                val publisher = remember { getString(R.string.autoclick_publisher) }
                val email = remember { getString(R.string.autoclick_support_email) }
                Box(Modifier.fillMaxSize()) {
                    GlassPageBackdrop(Modifier.matchParentSize())
                    Box(
                        Modifier.fillMaxSize().safeDrawingPadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassActionButton(
                                    text = "返回",
                                    onClick = ::finish,
                                    style = GlassButtonStyle.Secondary,
                                    compact = true
                                )
                                Spacer(Modifier.weight(1f))
                                GlassActionButton(
                                    text = if (privacy) "使用指南" else "隐私与权限",
                                    onClick = {
                                        startActivity(intent(this@LocalInfoActivity, guide = privacy))
                                        finish()
                                    },
                                    style = GlassButtonStyle.Secondary,
                                    compact = true
                                )
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(scroll)
                                    .padding(top = 18.dp, bottom = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Column(
                                    Modifier.padding(horizontal = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = GlassPalette.Ink,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "AutoClick ${BuildConfig.VERSION_NAME} · 纯离线版",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = GlassPalette.InkSecondary
                                    )
                                }
                                if (privacy) {
                                    GlassInset(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = "开发者：$publisher\n反馈邮箱：$email",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = GlassPalette.InkSecondary
                                        )
                                    }
                                }
                                GlassPanel(
                                    modifier = Modifier.fillMaxWidth(),
                                    strong = true,
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
                                ) {
                                    Text(
                                        text = document,
                                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 28.sp),
                                        color = GlassPalette.Ink
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val DOCUMENT = "document"
        private const val GUIDE = "guide"
        fun intent(context: Context, guide: Boolean = false): Intent =
            Intent(context, LocalInfoActivity::class.java).putExtra(DOCUMENT, if (guide) GUIDE else "privacy")
    }
}
