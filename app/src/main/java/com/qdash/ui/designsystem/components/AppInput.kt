package com.qdash.ui.designsystem.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.ui.designsystem.tokens.ShapeTokens

@Composable
fun AppInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    error: String? = null,
    helperText: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    shape: RoundedCornerShape = ShapeTokens.Md
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isError = error != null
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val containerFill = colorScheme.surfaceContainer

    val labelStyle = remember(typography.labelMedium) {
        typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp
        )
    }
    val textStyle = remember(typography.bodyMedium) {
        typography.bodyMedium.copy(
            textAlign = TextAlign.Start,
            textDirection = TextDirection.ContentOrRtl
        )
    }
    val supportingStyle = remember(typography.labelSmall) {
        typography.labelSmall.copy(fontSize = 11.sp)
    }
    val placeholderColor = remember(colorScheme.onSurfaceVariant) {
        colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    }
    val placeholderContent: (@Composable () -> Unit)? = remember(placeholder, placeholderColor) {
        placeholder?.let { text ->
            {
                Text(
                    text = text,
                    color = placeholderColor,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (label != null) {
            Text(
                text = label,
                style = labelStyle,
                color = if (isError) colorScheme.error else colorScheme.onSurface,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            )
        }

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = textStyle,
            placeholder = placeholderContent,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            isError = isError,
            singleLine = singleLine,
            maxLines = maxLines,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            shape = shape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = containerFill,
                unfocusedContainerColor = containerFill.copy(alpha = 0.85f),
                disabledContainerColor = containerFill.copy(alpha = 0.45f),
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outline,
                errorBorderColor = colorScheme.error,
                focusedLabelColor = colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface
            ),
            interactionSource = interactionSource
        )

        if (isError) {
            Text(
                text = error!!,
                style = supportingStyle,
                color = colorScheme.error,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        } else if (helperText != null) {
            Text(
                text = helperText,
                style = supportingStyle,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }
    }
}
