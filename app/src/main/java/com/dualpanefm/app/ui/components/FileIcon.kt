package com.dualpanefm.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dualpanefm.app.model.FileCategory
import com.dualpanefm.app.model.FileItem

@Composable
fun FileTypeBadge(
    item: FileItem,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    if (selected) {
        Box(
            modifier = modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
        return
    }

    val (icon, tint) = iconAndTint(item.category)
    val bgAlpha = if (item.category == FileCategory.FOLDER) 0.16f else 0.12f

    Box(
        modifier = modifier
            .size(26.dp)
            .alpha(if (item.isHidden) 0.65f else 1f)
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = bgAlpha)),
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

private fun iconAndTint(category: FileCategory): Pair<ImageVector, Color> = when (category) {
    FileCategory.FOLDER -> Icons.Rounded.Folder to Color(0xFFD97706)
    FileCategory.APK -> Icons.Rounded.Android to Color(0xFF16A34A)
    FileCategory.ARCHIVE -> Icons.Rounded.FolderZip to Color(0xFF9333EA)
    FileCategory.IMAGE -> Icons.Rounded.Image to Color(0xFF0891B2)
    FileCategory.VIDEO -> Icons.Rounded.VideoFile to Color(0xFFEA580C)
    FileCategory.AUDIO -> Icons.Rounded.AudioFile to Color(0xFFDB2777)
    FileCategory.PDF -> Icons.Rounded.PictureAsPdf to Color(0xFFDC2626)
    FileCategory.DOC -> Icons.Rounded.Description to Color(0xFF2563EB)
    FileCategory.TEXT -> Icons.Rounded.Description to Color(0xFF0D9488)
    FileCategory.OTHER -> Icons.AutoMirrored.Rounded.InsertDriveFile to Color(0xFF64748B)
}
