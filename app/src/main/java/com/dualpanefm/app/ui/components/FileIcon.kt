package com.dualpanefm.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dualpanefm.app.model.FileCategory
import com.dualpanefm.app.model.FileItem
import com.dualpanefm.app.ui.theme.LocalPaneColors

@Composable
fun FileTypeBadge(
    item: FileItem,
    modifier: Modifier = Modifier
) {
    val icon = iconForCategory(item.category)
    val isFolder = item.category == FileCategory.FOLDER
    val tint = if (isFolder) {
        MaterialTheme.colorScheme.onSurface
    } else {
        LocalPaneColors.current.subtleText
    }
    val bgColor = if (isFolder) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    }

    if (item.category == FileCategory.IMAGE) {
        val density = LocalDensity.current
        val badgeSize = 36.dp
        val targetEdgePx = with(density) { badgeSize.roundToPx() * 2 }
        Box(
            modifier = modifier
                .size(badgeSize)
                .alpha(if (item.isHidden) 0.65f else 1f)
                .clip(RoundedCornerShape(5.dp))
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            ImageThumbnail(
                item = item,
                targetEdgePx = targetEdgePx,
                modifier = Modifier.matchParentSize()
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .size(26.dp)
            .alpha(if (item.isHidden) 0.65f else 1f)
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

private fun iconForCategory(category: FileCategory): ImageVector = when (category) {
    FileCategory.FOLDER -> Icons.Rounded.Folder
    FileCategory.APK -> Icons.Rounded.Android
    FileCategory.ARCHIVE -> Icons.Rounded.FolderZip
    FileCategory.IMAGE -> Icons.Rounded.Image
    FileCategory.VIDEO -> Icons.Rounded.VideoFile
    FileCategory.AUDIO -> Icons.Rounded.AudioFile
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf
    FileCategory.DOC -> Icons.Rounded.Description
    FileCategory.TEXT -> Icons.Rounded.Description
    FileCategory.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile
}
