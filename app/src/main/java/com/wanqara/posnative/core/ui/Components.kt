package com.wanqara.posnative.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanqara.posnative.core.theme.WqColors

/** Web: `components/shared/Fragments/InputLabel.vue` ("Label *"). */
@Composable
fun InputLabel(label: String, isRequired: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = 4.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = WqColors.TextPrimary)
        if (isRequired) Text(" *", fontSize = 13.sp, color = WqColors.ErrorStrong)
    }
}

/** Vuetify `v-text-field variant="outlined"` with an error message below. */
@Composable
fun WqTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    error: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    onDone: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = WqColors.TextSecondary) },
        leadingIcon = leadingIcon?.let { { Icon(it, null, tint = WqColors.TextSecondary) } },
        trailingIcon = trailing,
        isError = error != null,
        supportingText = error?.let { { Text(it, color = WqColors.ErrorStrong, fontSize = 12.sp) } },
        singleLine = true,
        enabled = enabled,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }, onSearch = { onDone?.invoke() }, onGo = { onDone?.invoke() }),
        shape = RoundedCornerShape(6.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = WqColors.InputBorder,
            focusedBorderColor = WqColors.Primary,
            unfocusedContainerColor = WqColors.White,
            focusedContainerColor = WqColors.White,
        ),
    )
}

/**
 * Lightweight outlined box field for dense rows (quantity, amounts). Built on
 * BasicTextField: much cheaper than OutlinedTextField when a list shows dozens.
 */
@Composable
fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    textAlign: TextAlign = TextAlign.End,
    placeholder: String = "",
    readOnly: Boolean = false,
    borderColor: Color = WqColors.InputBorder,
    onDone: (() -> Unit)? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        singleLine = true,
        textStyle = TextStyle(fontSize = 15.sp, color = WqColors.TextPrimary, textAlign = textAlign),
        cursorBrush = SolidColor(WqColors.Primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (readOnly) WqColors.Grey100 else WqColors.White)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp)),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.CenterEnd) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(placeholder, color = WqColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = textAlign)
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { inner() }
            }
        },
    )
}

/** Vuetify `v-btn color="primary"` (elevated/flat). */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 48.dp,
    container: Color = WqColors.Primary,
    content: Color = WqColors.White,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(6.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            // Keep the brand color while loading instead of Material's grey.
            disabledContainerColor = container.copy(alpha = 0.55f),
            disabledContentColor = content,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(20.dp), color = content, strokeWidth = 2.dp)
        } else {
            Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
    }
}

/** Vuetify `variant="tonal" color="primary"`: light blue chip-like button. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = WqColors.Primary,
    background: Color = WqColors.PrimaryLighten5,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (enabled) background else WqColors.Grey100)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (enabled) color else WqColors.TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (enabled) color else WqColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Square icon button (delete / + / edit in the sale panel). */
@Composable
fun SquareIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size * 0.6f))
    }
}

/** Black keyboard-shortcut badge ("F1", "F4") the web shows on buttons. */
@Composable
fun KeyBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(WqColors.Black)
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(text, color = WqColors.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Dot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun CenteredLoader(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = WqColors.Primary)
    }
}
