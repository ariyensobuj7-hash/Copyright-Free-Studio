package com.cfsstudio.videoeditor

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Hero() {
    val glow by rememberInfiniteTransition(label = "glow").animateFloat(
        0.85f, 1.15f, infiniteRepeatable(tween(2200), RepeatMode.Reverse), label = "size"
    )
    Box(
        Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0B1F5C), Color(0xFF1565D8), Color(0xFF7B3FF2))))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.8f, size.height * 0.42f)
            drawCircle(Color.White.copy(alpha = 0.10f), size.height * 0.42f * glow, center)
            drawCircle(Color.White.copy(alpha = 0.18f), size.height * 0.27f, center)
            val r = size.height * 0.13f
            drawPath(Path().apply {
                moveTo(center.x - r * 0.6f, center.y - r)
                lineTo(center.x + r, center.y)
                lineTo(center.x - r * 0.6f, center.y + r)
                close()
            }, Color.White)
            val w = size.width / 12
            repeat(12) {
                drawRoundRect(
                    Color.White.copy(alpha = 0.22f), Offset(it * w + w * 0.2f, size.height * 0.86f),
                    Size(w * 0.6f, size.height * 0.08f), CornerRadius(6f)
                )
            }
        }
        Column(Modifier.align(Alignment.CenterStart).padding(22.dp)) {
            Text("CFS Studio", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
            Text("Copyright Free Studio", color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("Create. Edit. Export.", color = Color(0xFFBFD7FF))
        }
    }
}

@Composable
fun FeatureCard(icon: String, title: String, note: String, colors: List<Color>, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(colors))
            .clickable(onClick = onClick).padding(18.dp)
    ) {
        Text(icon, fontSize = 30.sp, color = Color.White)
        Text(title, color = Color.White, fontWeight = FontWeight.Bold)
        Text(note, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall)
    }
}
