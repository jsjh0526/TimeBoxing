package dev.jsjh.timebox.feature.pro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** HomeScreen/SettingsScreen 다크 톤과 맞춘 Pro 화면 공통 색·모양. */
internal object ProColors {
    val Background = Color(0xFF121212)
    val Card = Color(0xFF1E1E1E)
    val Border = Color(0xFF2A2A2A)
    val Accent = Color(0xFF8687E7)
    val AccentDark = Color(0xFF6B6BC5)
    val Green = Color(0xFF7AE582)
    val Coral = Color(0xFFFF9680)
    val TextSecondary = Color(0xFF99A1AF)
    val TextTertiary = Color(0xFF6A7282)
    val HeroGradient = Brush.linearGradient(listOf(Accent, AccentDark))
    /** 팝업 배경에 은은하게 까는 테마색: 위쪽은 라벤더, 아래로 갈수록 기본 배경으로 사라진다. */
    val PopupGlow = Brush.verticalGradient(
        0f to Accent.copy(alpha = 0.22f),
        0.45f to AccentDark.copy(alpha = 0.08f),
        1f to Color.Transparent
    )
}

internal val ProCardShape = RoundedCornerShape(16.dp)
internal val ProPopupShape = RoundedCornerShape(20.dp)
internal val ProButtonShape = RoundedCornerShape(10.dp)
internal val ProPillShape = RoundedCornerShape(999.dp)
internal val ProCardBorder = BorderStroke(0.7.dp, ProColors.Border)

@Composable
internal fun ProPrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ProButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = ProColors.Accent,
            contentColor = Color.White,
            disabledContainerColor = ProColors.Border,
            disabledContentColor = ProColors.TextTertiary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(label, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun ProSecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ProButtonShape,
        border = BorderStroke(1.dp, ProColors.Border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White, disabledContentColor = ProColors.TextTertiary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(label, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun ProPill(text: String, container: Color, content: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(ProPillShape).background(container).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = TextStyle(color = content, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** 다크 배경 + 라벤더 강조 버튼으로 통일한 Pro 다이얼로그. */
@Composable
internal fun ProDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ProColors.Card,
        titleContentColor = Color.White,
        textContentColor = ProColors.TextSecondary,
        shape = ProCardShape,
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = ProButtonShape,
                colors = ButtonDefaults.buttonColors(containerColor = ProColors.Accent, contentColor = Color.White)
            ) { Text(confirmLabel, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ButtonDefaults.textButtonColors(contentColor = ProColors.TextSecondary)) {
                Text(dismissLabel)
            }
        }
    )
}
