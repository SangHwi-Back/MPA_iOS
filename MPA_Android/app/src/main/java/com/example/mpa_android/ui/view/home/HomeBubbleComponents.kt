package com.example.mpa_android.ui.view.home

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mpa_android.model.HomePrinciple
import com.example.mpa_android.model.Journal
import com.example.mpa_android.ui.TestTags
import com.example.mpa_android.ui.theme.MPAColor
import com.example.mpa_android.viewmodel.HomeViewModel

private val principleColors = listOf(
    MPAColor.PRINCIPLE_1, MPAColor.PRINCIPLE_2, MPAColor.PRINCIPLE_3, MPAColor.PRINCIPLE_4, MPAColor.PRINCIPLE_5,
)

@Composable
private fun principleColor(stage: Int): Color = principleColors[stage.coerceIn(0, principleColors.lastIndex)].color()

/** Slot centers (fractions) for the 1st…5th largest bubble, from the design. */
private val bubbleSlots = listOf(
    0.50f to 0.55f, 0.22f to 0.33f, 0.80f to 0.22f, 0.27f to 0.78f, 0.75f to 0.80f,
)

@Composable
fun BubbleCloud(principles: List<HomePrinciple>, onOpenEntry: (Journal) -> Unit) {
    val ordered = principles.sortedByDescending { it.count }.take(bubbleSlots.size)
    val maxCount = ordered.firstOrNull()?.count ?: 1
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(BUBBLE_AREA_HEIGHT),
    ) {
        ordered.forEachIndexed { index, principle ->
            val diameter = HomeViewModel.bubbleDiameter(principle.count, maxCount).dp
            val (fx, fy) = bubbleSlots[index]
            val x = (maxWidth * fx - diameter / 2).coerceIn(0.dp, maxWidth - diameter)
            val y = (maxHeight * fy - diameter / 2).coerceIn(0.dp, maxHeight - diameter)
            val rise by animateFloatAsState(
                targetValue = if (appeared) 0f else 40f,
                animationSpec = spring(dampingRatio = 0.7f),
                label = "bubbleRise",
            )
            PrincipleBubble(
                principle = principle,
                diameter = diameter,
                onOpenEntry = onOpenEntry,
                modifier = Modifier.offset(x = x, y = y + rise.dp),
            )
        }
    }
}

/** Tap opens a DropdownMenu anchored to the bubble: no blur or dim, focus ring on the bubble (3.8). */
@Composable
fun PrincipleBubble(
    principle: HomePrinciple,
    diameter: Dp,
    onOpenEntry: (Journal) -> Unit,
    modifier: Modifier = Modifier.Companion,
) {
    var expanded by remember { mutableStateOf(false) }
    val view = LocalView.current
    val stageText = if (principle.stage == 0) "최근" else "${principle.stage + 1}단계"
    Box(modifier) {
        Box(
            modifier = Modifier
                .testTag(TestTags.Home.principlesBubble(principle.name))
                .size(diameter + 12.dp)
                .then(
                    if (expanded) Modifier.border(
                        2.dp,
                        MPAColor.BRAND_PRIMARY.color(),
                        CircleShape
                    ) else Modifier.Companion
                )
                .padding(6.dp)
                .clip(CircleShape)
                .background(principleColor(principle.stage))
                .clickable(role = Role.Button) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    expanded = true
                }
                .semantics {
                    contentDescription =
                        "원칙: ${principle.name}, $stageText, ${principle.count}개 일기에서 등장, 두 번 탭하여 관련 일기 보기"
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                principle.name,
                fontSize = if (diameter > 100.dp) 22.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                color = MPAColor.ON_PRINCIPLE.color(),
                maxLines = 1,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = MPAColor.SURFACE.color(),
            offset = DpOffset(0.dp, 4.dp),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(
                    principle.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MPAColor.TEXT_PRIMARY.color()
                )
                Text(
                    "${principle.count}개의 일기에서 발견",
                    fontSize = 14.sp,
                    color = MPAColor.TEXT_SECONDARY.color()
                )
            }
            HorizontalDivider(color = MPAColor.HAIRLINE.color())
            principle.related.forEach { entry ->
                DropdownMenuItem(
                    modifier = Modifier.heightIn(min = 56.dp),
                    text = {
                        Column {
                            Text(
                                entry.displayTitle,
                                fontSize = 16.sp,
                                color = MPAColor.TEXT_PRIMARY.color(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                HomeViewModel.dateLine(entry.day),
                                fontSize = 13.sp,
                                color = MPAColor.TEXT_SECONDARY.color()
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onOpenEntry(entry)
                    },
                )
            }
        }
    }
}

/** 3.10 "최근 ● … ● 오래됨 · 크기 = 등장 빈도". */
@Composable
fun BubbleLegend(modifier: Modifier = Modifier.Companion) {
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "색은 최근부터 오래된 순, 크기는 등장 빈도"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val style = MPAColor.TEXT_SECONDARY.color()
        Text("최근", fontSize = 13.sp, color = style)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            principleColors.forEach {
                Box(
                    Modifier.size(10.dp).clip(CircleShape).background(it.color())
                )
            }
        }
        Text("오래됨", fontSize = 13.sp, color = style)
        Text("·", fontSize = 13.sp, color = MPAColor.TEXT_TERTIARY.color())
        Text("크기 = 등장 빈도", fontSize = 13.sp, color = style)
    }
}