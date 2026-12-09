package com.sharjeel.wtmp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sharjeel.wtmp.R

sealed class NavigationIcon {
    data class Vector(val imageVector: ImageVector) : NavigationIcon()
    data class Drawable(val resId: Int) : NavigationIcon()
}

data class NavDockItem(
    val route: String,
    val title: String,
    val icon: NavigationIcon,
    val badgeCount: Int? = null
)

fun createDockItems(activityBadgeCount: Int = 0): List<NavDockItem> {
    return listOf(
        NavDockItem("dashboard", "Home", NavigationIcon.Drawable(R.drawable.home_icon_silhouette_svgrepo_com)),
        NavDockItem("history", "Activity", NavigationIcon.Vector(Icons.AutoMirrored.Filled.List), badgeCount = if (activityBadgeCount > 0) activityBadgeCount else null),
        NavDockItem("stats", "Photos", NavigationIcon.Vector(Icons.Default.Collections)),
        NavDockItem("settings", "Settings", NavigationIcon.Drawable(R.drawable.setting_icon))
    )
}

@Composable
fun FloatingBottomNavBar(
    currentRoute: String,
    onRouteSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    activityBadgeCount: Int = 0
) {
    val isDark = isSystemInDarkTheme()
    val dockBg = if (isDark) Color(0xFF1E293B).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f)
    val activeTint = Color(0xFF059669)
    val dockItems = createDockItems(activityBadgeCount)

    Box(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(32.dp),
                ambientColor = activeTint.copy(alpha = 0.2f),
                spotColor = activeTint.copy(alpha = 0.3f)
            )
            .clip(RoundedCornerShape(32.dp))
            .background(dockBg)
            .border(
                width = 1.dp,
                brush = Brush.horizontalGradient(
                    listOf(
                        activeTint.copy(alpha = 0.3f),
                        Color.White.copy(alpha = 0.1f)
                    )
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockItems.forEach { item ->
                val isSelected = currentRoute.startsWith(item.route)
                val itemTint = if (isSelected) activeTint else Color(0xFF94A3B8)

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onRouteSelected(item.route) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        when (val navIcon = item.icon) {
                            is NavigationIcon.Vector -> {
                                Icon(
                                    imageVector = navIcon.imageVector,
                                    contentDescription = item.title,
                                    tint = itemTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            is NavigationIcon.Drawable -> {
                                Icon(
                                    painter = painterResource(id = navIcon.resId),
                                    contentDescription = item.title,
                                    tint = itemTint,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        if (item.badgeCount != null && item.badgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 8.dp, y = (-4).dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF3B30)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${item.badgeCount}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        color = itemTint
                    )
                }
            }
        }
    }
}
