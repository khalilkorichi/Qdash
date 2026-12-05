package com.qdash.presentation.templates.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.ui.designsystem.components.AppBottomSheet

private val DEFAULT_EMOJIS = listOf(
    "☕", "🥖", "🍔", "🍕", "🚗", "⛽", "🚌", "🛒", "🛍️", "🏠",
    "💡", "🌐", "📱", "💊", "💸", "💰", "🏦", "📈", "📉", "🎓",
    "🎁", "✈️", "💈", "🥩", "🍩", "⚡", "💻", "🎬", "🎮", "🛠️",
    "🔑", "❤️", "📦", "🧾", "🔄"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiIconPicker(
    selectedEmoji: String,
    onEmojiSelected: (String) -> Unit,
    onDismissRequest: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary

    AppBottomSheet(
        onDismissRequest = onDismissRequest,
        title = "اختر رمز القالب",
        subtitle = "اختر رمزاً تعبيرياً يسهل تمييز القالب به بسرعة"
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(5),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
        ) {
            items(DEFAULT_EMOJIS, key = { it }) { emoji ->
                val isSelected = emoji == selectedEmoji
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) primaryColor.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) primaryColor else Color.Transparent,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onEmojiSelected(emoji)
                            onDismissRequest()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
