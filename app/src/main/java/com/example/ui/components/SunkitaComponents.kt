package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SunkitaColors

/**
 * Official Sunkita brand logo loaded offline from drawable resources.
 */
@Composable
fun SunkitaBrandLogo(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    large: Boolean = false,
) {
    val targetHeight = if (large) 56.dp else height
    Image(
        painter = painterResource(id = R.drawable.sunkita_logo),
        contentDescription = stringResource(R.string.cd_sunkita_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier.height(targetHeight),
    )
}

@Composable
fun OfflineSyncPill(
    isSyncing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dotColor = if (isSyncing) SunkitaColors.semantic.warning else SunkitaColors.semantic.success
    val label = if (isSyncing) stringResource(R.string.syncing_badge) else stringResource(R.string.offline_badge)
    Surface(
        onClick = onClick,
        modifier = modifier
            .testTag("offline_sync_pill"),
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Outlined.Sync,
                contentDescription = stringResource(R.string.cd_sync_status),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun SunkitaTopHeader(
    isSyncing: Boolean,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .clickable(onClick = onLogoClick)
                .testTag("header_logo"),
        ) {
            SunkitaBrandLogo()
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        OfflineSyncPill(isSyncing = isSyncing, onClick = onSyncClick)
    }
}

data class BottomNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

object AppRoutes {
    const val SPLASH = "splash"
    const val HOME = "home"
    const val DIET_PLANS = "diet_plans"
    const val LIBRARY = "library"
    const val SETTINGS = "settings"
    const val NEW_DIET_PLAN = "new_diet_plan"
    const val NEW_TEMPLATE = "new_template"
    const val NEW_RECIPE = "new_recipe"
    const val PDF_PREVIEW = "pdf_preview"
}

val sunkitaNavItems = listOf(
    BottomNavItem(AppRoutes.HOME, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    BottomNavItem(AppRoutes.DIET_PLANS, R.string.nav_diet_plans, Icons.Filled.Person, Icons.Outlined.Person, "nav_diet_plans"),
    BottomNavItem(AppRoutes.LIBRARY, R.string.nav_library, Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_library"),
    BottomNavItem(AppRoutes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
)

@Composable
fun SunkitaBottomNavBar(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
            HorizontalDivider(thickness = 1.dp, color = SunkitaColors.semantic.border)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                sunkitaNavItems.forEach { item ->
                    val selected = currentRoute == item.route
                    val containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(containerColor)
                            .clickable { onNavigate(item.route) }
                            .testTag(item.testTag),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = stringResource(item.labelRes),
                                tint = contentColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(item.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SunkitaNavigationRail(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .width(88.dp)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable { onNavigate(AppRoutes.HOME) }
                        .testTag("rail_brand_mark"),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_sunkita_mark_clean),
                        contentDescription = stringResource(R.string.cd_sunkita_logo),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                sunkitaNavItems.forEach { item ->
                    val selected = currentRoute == item.route
                    val containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(containerColor)
                            .clickable { onNavigate(item.route) }
                            .testTag("rail_${item.testTag}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = stringResource(item.labelRes),
                                tint = contentColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(item.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            VerticalDivider(thickness = 1.dp, color = SunkitaColors.semantic.border)
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(containerColor)
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, RoundedCornerShape(999.dp))
                else Modifier,
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
fun FoodStateBadge(state: String, modifier: Modifier = Modifier) {
    val isRaw = state.equals("RAW", ignoreCase = true)
    val bg = if (isRaw) SunkitaColors.semantic.warningContainer else SunkitaColors.semantic.successContainer
    val fg = if (isRaw) SunkitaColors.semantic.warning else SunkitaColors.semantic.success
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = if (isRaw) "RAW" else "COOKED",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
fun MacroSplitBar(
    carbsPct: Int,
    proteinPct: Int,
    fatPct: Int,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val c = carbsPct.coerceAtLeast(0).toFloat()
    val p = proteinPct.coerceAtLeast(0).toFloat()
    val f = fatPct.coerceAtLeast(0).toFloat()
    val total = (c + p + f).coerceAtLeast(1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(SunkitaColors.semantic.surfaceContainer),
    ) {
        if (c > 0f) {
            Box(
                modifier = Modifier
                    .weight(c / total)
                    .height(height)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        if (p > 0f) {
            Box(
                modifier = Modifier
                    .weight(p / total)
                    .height(height)
                    .background(SunkitaColors.semantic.accent),
            )
        }
        if (f > 0f) {
            Box(
                modifier = Modifier
                    .weight(f / total)
                    .height(height)
                    .background(MaterialTheme.colorScheme.secondary),
            )
        }
    }
}

@Composable
fun MacroDonutRingChart(
    totalKcal: Int,
    carbsG: Double,
    proteinG: Double,
    fatG: Double,
    fibreG: Double,
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    strokeWidth: Dp = 12.dp,
    compact: Boolean = false,
    centerLabel: String = "kcal",
) {
    val trackColor = SunkitaColors.semantic.surfaceContainer
    val carbsColor = MaterialTheme.colorScheme.primary
    val proteinColor = SunkitaColors.semantic.accent
    val fatColor = SunkitaColors.semantic.warning
    val fibreColor = MaterialTheme.colorScheme.outline

    val cKcal = (carbsG * 4.0).toFloat()
    val pKcal = (proteinG * 4.0).toFloat()
    val fKcal = (fatG * 9.0).toFloat()
    val fibKcal = (fibreG * 2.0).toFloat()
    val sum = (cKcal + pKcal + fKcal + fibKcal).coerceAtLeast(1f)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            var start = -90f
            val slices = listOf(
                cKcal to carbsColor,
                pKcal to proteinColor,
                fKcal to fatColor,
                fibKcal to fibreColor,
            )
            slices.forEach { (value, color) ->
                if (value > 0f) {
                    val sweep = (value / sum) * 360f
                    drawArc(
                        color = color,
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt),
                    )
                    start += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "%,d".format(totalKcal),
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = centerLabel,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun MacroEnergySplitBar(
    carbsG: Double,
    proteinG: Double,
    fatG: Double,
    fibreG: Double,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    val carbsColor = MaterialTheme.colorScheme.primary
    val proteinColor = SunkitaColors.semantic.accent
    val fatColor = SunkitaColors.semantic.warning
    val fibreColor = MaterialTheme.colorScheme.outline
    val trackColor = SunkitaColors.semantic.surfaceContainer

    val cKcal = (carbsG * 4.0).toFloat().coerceAtLeast(0f)
    val pKcal = (proteinG * 4.0).toFloat().coerceAtLeast(0f)
    val fKcal = (fatG * 9.0).toFloat().coerceAtLeast(0f)
    val fibKcal = (fibreG * 2.0).toFloat().coerceAtLeast(0f)
    val total = cKcal + pKcal + fKcal + fibKcal

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(trackColor),
    ) {
        if (total <= 0f) {
            Box(modifier = Modifier.fillMaxSize())
        } else {
            if (cKcal > 0f) Box(modifier = Modifier.weight(cKcal).fillMaxHeight().background(carbsColor))
            if (pKcal > 0f) Box(modifier = Modifier.weight(pKcal).fillMaxHeight().background(proteinColor))
            if (fKcal > 0f) Box(modifier = Modifier.weight(fKcal).fillMaxHeight().background(fatColor))
            if (fibKcal > 0f) Box(modifier = Modifier.weight(fibKcal).fillMaxHeight().background(fibreColor))
        }
    }
}

@Composable
fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.border),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}

@Composable
fun SunkitaCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val border = BorderStroke(1.dp, SunkitaColors.semantic.border)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
        ) {
            Box(modifier = Modifier.padding(16.dp)) { content() }
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border,
        ) {
            Box(modifier = Modifier.padding(16.dp)) { content() }
        }
    }
}

@Composable
fun SectionSpacer(dp: Dp = 12.dp) {
    Spacer(modifier = Modifier.height(dp))
}

@Composable
fun HorizontalGap(dp: Dp = 8.dp) {
    Spacer(modifier = Modifier.width(dp))
}
