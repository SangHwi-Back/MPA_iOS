package com.example.mpa_android.ui.view.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.R
import com.example.mpa_android.model.AIEngine
import com.example.mpa_android.model.HomeAIStatus
import com.example.mpa_android.model.HomeSamples
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.HomeUiState

// ── 3.14 첫 실행 ───────────────────────────────────────────────────────

/** No in-screen button on Android: the "첫 일기 쓰기" FAB does it (3.14). */
@Composable
fun HomeFirstRun(state: HomeUiState, actions: HomeActions) {
    Column(
        Modifier.testTag(TestTags.Home.EMPTY).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_empty_journal),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.padding(vertical = 16.dp).size(200.dp),
        )
        Text(
            "첫 일기를 써보세요",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = MPAColor.TEXT_PRIMARY.color()
        )
        Text(
            "몇 줄이면 충분해요. 일기가 쌓이면\n그 안에서 나만의 원칙을 찾아드릴게요.",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            textAlign = TextAlign.Center,
            color = MPAColor.TEXT_SECONDARY.color(),
            modifier = Modifier.padding(top = 10.dp),
        )
        Column(
            Modifier.fillMaxWidth().padding(top = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "이런 질문으로 시작해 보세요",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MPAColor.TEXT_SECONDARY.color()
            )
            HomeSamples.exampleQuestions.forEachIndexed { index, question ->
                Row(
                    modifier = Modifier
                        .testTag(TestTags.Home.emptyExample(index + 1))
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MPAColor.SURFACE.color())
                        .border(
                            1.dp,
                            MPAColor.HAIRLINE.color(),
                            androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                        )
                        .clickable { actions.onWrite(null, question) }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        question,
                        fontSize = 16.sp,
                        color = MPAColor.TEXT_PRIMARY.color(),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MPAColor.TEXT_TERTIARY.color(),
                    )
                }
            }
        }
        val privacy = when (val status = state.aiStatus) {
            is HomeAIStatus.Unavailable -> null
            else -> if (status.engine?.isOnDevice == true) "모든 분석은 이 기기 안에서 이루어져요"
            else "요약·키워드만 ${if (status.engine == AIEngine.OPENAI_API_KEY) "OpenAI" else "Gemini"}(내 키)로 전송돼요"
        }
        if (privacy != null) {
            Row(
                Modifier.testTag(TestTags.Home.PRIVACY_NOTE).padding(top = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_settings_lock),
                    contentDescription = null,
                    tint = MPAColor.TEXT_SECONDARY.color(),
                    modifier = Modifier.size(16.dp),
                )
                Text(privacy, fontSize = 14.sp, color = MPAColor.TEXT_SECONDARY.color())
            }
        }
    }
}