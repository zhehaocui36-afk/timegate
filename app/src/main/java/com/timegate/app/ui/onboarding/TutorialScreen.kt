package com.timegate.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.timegate.app.ui.components.TgButton
import com.timegate.app.ui.theme.TimeGateTheme

/** 教程 3 屏之一。 */
data class TutorialPage(
    val mark: String?,
    val title: String,
    val body: String,
)

/** 教程 3 屏文案（R-10：教程必须先于选应用，每屏只有「下一步」，无「跳过」）。 */
val TutorialPages: List<TutorialPage> = listOf(
    TutorialPage(
        mark = "闸",
        title = "打开之前，先想一下。",
        body = "每次打开受管应用，先问你三件事：用多久、为什么打开、放下它你能先去做什么。",
    ),
    TutorialPage(
        mark = null,
        title = "只做觉察，不做监督。",
        body = "所有数据只存在这台设备上。不联网、不上传、不需要账号。",
    ),
    TutorialPage(
        mark = null,
        title = "接下来，请你授权。",
        body = "需要 5 项必需 + 2 项可选能力，逐项跳到系统设置页开启。缺必需项不能继续，缺可选项会告诉你后果。",
    ),
)

@Composable
fun TutorialScreen(
    page: TutorialPage,
    index: Int,
    onNext: () -> Unit,
) {
    val colors = TimeGateTheme.colors
    val type = TimeGateTheme.type
    val shapes = TimeGateTheme.shapes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(horizontal = 24.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            if (page.mark != null) {
                Text(text = page.mark, color = colors.textPrimary, fontSize = type.numRing)
                Spacer(modifier = Modifier.height(10.dp))
            }
            Text(text = page.title, color = colors.textPrimary, fontSize = type.displayMedium)
            Spacer(modifier = Modifier.height(14.dp))
            Text(text = page.body, color = colors.textPrimary, fontSize = type.bodyMedium)
        }

        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                TutorialPages.indices.forEach { i ->
                    val active = i == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(6.dp)
                            .background(if (active) colors.tintOn else colors.surface3, shapes.full),
                    )
                }
            }
            TgButton(text = "下一步", onClick = onNext)
        }
    }
}
