package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RuleActionMode
import com.example.data.RuleTargetType
import com.example.data.ScreenRuleEntity
import com.example.service.AccessibilityStatusHelper
import com.example.ui.theme.EmeraldActive

@Composable
fun DashboardScreen(
    rules: List<ScreenRuleEntity>,
    isAccessibilityEnabled: Boolean,
    isMasterPatchingEnabled: Boolean,
    isVolumeShortcutEnabled: Boolean,
    isAutoDoubleClickEnabled: Boolean,
    onToggleMasterPatching: (Boolean) -> Unit,
    onToggleVolumeShortcut: (Boolean) -> Unit,
    onToggleAutoDoubleClick: (Boolean) -> Unit,
    onOpenBrowserTab: () -> Unit,
    onOpenSavedTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appRulesCount = rules.count { it.targetType == RuleTargetType.APP && it.isEnabled }
    val webRulesCount = rules.count { it.targetType == RuleTargetType.WEB && it.isEnabled }
    val hiddenCount = rules.count { it.actionMode == RuleActionMode.HIDE && it.isEnabled }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeroBannerCard(
                    isServiceActive = isAccessibilityEnabled,
                    onOpenAccessibilitySettings = {
                        AccessibilityStatusHelper.openAccessibilitySettings(context)
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatTile(
                        title = "Ilovalar",
                        value = appRulesCount.toString(),
                        icon = Icons.Rounded.Apps,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSavedTab
                    )
                    StatTile(
                        title = "Saytlar",
                        value = webRulesCount.toString(),
                        icon = Icons.Rounded.Language,
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSavedTab
                    )
                    StatTile(
                        title = "Yashirilgan",
                        value = hiddenCount.toString(),
                        icon = Icons.Rounded.VisibilityOff,
                        accent = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenSavedTab
                    )
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "Orqa fon boshqaruvi (Yashirin rejim)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.Layers,
                            title = "Oʻzgarishlarni qoʻllash",
                            subtitle = "Saqlangan matn va rasmlarni aniq oʻlcham va fon rangi bilan koʻrsatish",
                            checked = isMasterPatchingEnabled,
                            onCheckedChange = onToggleMasterPatching,
                            testTag = "toggle_master_patching"
                        )

                        SettingToggleRow(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            title = "Yashirin tezkor tugma (Ovoz +/−)",
                            subtitle = "Ekranda tugma chiqmaydi: Ovoz + va − tugmalarini 1.5s birga bosib turing",
                            checked = isVolumeShortcutEnabled,
                            onCheckedChange = onToggleVolumeShortcut,
                            testTag = "toggle_volume_shortcut"
                        )

                        SettingToggleRow(
                            icon = Icons.Rounded.TouchApp,
                            title = "2× bosishni avtomatik sezish",
                            subtitle = "Bosiladigan elementlarga 2 marta bosilganda darhol tahlilni ochish",
                            checked = isAutoDoubleClickEnabled,
                            onCheckedChange = onToggleAutoDoubleClick,
                            testTag = "toggle_auto_double_click"
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                            MaterialTheme.shapes.large
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Yashirin tahlil qanday ishlaydi?",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        HowItWorksRow(
                            step = "1",
                            text = "Ekranda hech qanday suzuvchi tugma boʻlmaydi. Brauzerda 3 barmoq bilan 2 soniya bosib tahlilni oching/yoping."
                        )
                        HowItWorksRow(
                            step = "2",
                            text = "Boshqa ilovalarda yuqori tezkor paneldagi «Ekran Tahlil» tugmasi yoki Ovoz +/− ni 1.5s bosish bilan oching; yopish uchun 3 barmoq bilan 2 soniya bosing."
                        )
                        HowItWorksRow(
                            step = "3",
                            text = "Matn yoki rasmga 2× bossangiz faqat oʻsha elementning aniq oʻlchami va rangiga mos holda oʻzgaradi (qoʻshni rasm va belgilarga tegmaydi)."
                        )

                        FilledTonalButton(
                            onClick = onOpenBrowserTab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("dashboard_open_browser_button")
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Veb va Mini-App Brauzerni ochish")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBannerCard(
    isServiceActive: Boolean,
    onOpenAccessibilitySettings: () -> Unit
) {
    val badgeColor by animateColorAsState(
        targetValue = if (isServiceActive) EmeraldActive else MaterialTheme.colorScheme.error,
        label = "serviceBadgeColor"
    )

    Card(
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isServiceActive) EmeraldActive.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline,
                MaterialTheme.shapes.extraLarge
            )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_inspector_hero_1796320374362),
                contentDescription = "Ekran tahlili fon tasviri",
                contentScale = ContentScale.Crop,
                alpha = 0.28f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = if (isServiceActive) {
                            "ORQA FON XIZMATI FAOL"
                        } else {
                            "ORQA FON XIZMATI OʻCHIRILGAN"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (isServiceActive) {
                        "Yashirin kuzatuv ishlamoqda"
                    } else {
                        "Tizim boʻylab tahlilni yoqing"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = if (isServiceActive) {
                        "Ekranda ortiqcha tugmalarsiz, saqlangan elementlar aniq oʻlcham va fon rangi bilan yangilanadi."
                    } else {
                        "Telegram, mini-app va boshqa ilovalarni orqa fonda kuzatish uchun Maxsus imkoniyatlar ruxsatini yoqing."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onOpenAccessibilitySettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isServiceActive) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = if (isServiceActive) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onPrimary
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_accessibility_settings_button")
                ) {
                    Icon(
                        imageVector = if (isServiceActive) Icons.Rounded.CheckCircle else Icons.Rounded.AccessibilityNew,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isServiceActive) {
                            "Xizmat sozlamalarini koʻrish"
                        } else {
                            "Orqa fon xizmatini yoqish"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = modifier.border(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
            MaterialTheme.shapes.medium
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun HowItWorksRow(step: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }
}
