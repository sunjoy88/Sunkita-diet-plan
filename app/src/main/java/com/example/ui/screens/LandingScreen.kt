package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DietPlanEntity
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors

private data class PillarItem(
    val icon: ImageVector,
    val title: String,
    val description: String,
)

@Composable
fun LandingScreen(
    recentPlan: DietPlanEntity?,
    isSyncing: Boolean,
    onNewDietPlan: () -> Unit,
    onOpenLibrary: () -> Unit,
    onResumePlan: (Long) -> Unit,
    onOpenSyncSettings: () -> Unit,
) {
    val pillars = remember {
        listOf(
            PillarItem(
                icon = Icons.Outlined.Storage,
                title = "IFCT & INDB",
                description = "14,820+ Indian & global foods with strict RAW vs COOKED separation.",
            ),
            PillarItem(
                icon = Icons.Outlined.VerifiedUser,
                title = "Guardrails",
                description = "Auto-flags Asian Indian BMI cutoffs and lab-diet conflicts.",
            ),
            PillarItem(
                icon = Icons.Outlined.Description,
                title = "Export",
                description = "One-tap patient-ready PDF with lab privacy controls.",
            ),
        )
    }

    val listState = rememberLazyListState()
    val activeDot by remember {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex
            val offset = listState.firstVisibleItemScrollOffset
            if (offset > 220 && first < pillars.lastIndex) first + 1 else first
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            subtitle = stringResource(R.string.brand_tagline),
            onLogoClick = {},
            onSyncClick = onOpenSyncSettings,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Copy
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Core Clinical Pillars Carousel
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(
                    state = listState,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(end = 16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(pillars) { _, pillar ->
                        Surface(
                            modifier = Modifier.width(268.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = pillar.icon,
                                        contentDescription = pillar.title,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = pillar.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = pillar.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Carousel Dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(pillars.size) { index ->
                        val isActive = index == activeDot
                        val dotWidth by animateDpAsState(if (isActive) 20.dp else 6.dp, label = "dot_w")
                        val dotColor by animateColorAsState(
                            if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            label = "dot_c",
                        )
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .height(6.dp)
                                .width(dotWidth)
                                .clip(RoundedCornerShape(999.dp))
                                .background(dotColor),
                        )
                    }
                }
            }

            // Primary & Secondary CTAs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onNewDietPlan,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_new_diet_plan_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.cta_new_diet_plan),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(18.dp),
                    )
                }

                OutlinedButton(
                    onClick = onOpenLibrary,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("home_library_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.cta_library),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Recent Patient Resume Card
            if (recentPlan != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SunkitaColors.semantic.surfaceContainer,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recent_patient_card"),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.label_recent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${recentPlan.patientName} · ${recentPlan.opdId}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val shortConds = recentPlan.conditionsCsv
                                .replace("Diabetes", "DM")
                                .replace("Hypertension", "HTN")
                                .replace(",", " + ")
                            Text(
                                text = "%,d kcal · %s".format(recentPlan.targetKcal, shortConds),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            onClick = { onResumePlan(recentPlan.id) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier.testTag("home_resume_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.cta_resume),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
