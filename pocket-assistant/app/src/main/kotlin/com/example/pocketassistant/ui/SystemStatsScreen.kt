package com.example.pocketassistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pocketassistant.data.ProcessItem
import com.example.pocketassistant.data.SystemMetrics
import com.example.pocketassistant.data.SystemProcessesResponse

@Composable
fun SystemStatsScreen(
    stats: SystemProcessesResponse?,
    onRefresh: () -> Unit
) {
    val metrics = stats?.metrics
    val activeTask = stats?.active_task
    val workspace = stats?.workspace
    val processes = stats?.processes ?: emptyList()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SYSTEM TELEMETRY",
                color = Color(0xFF00FFC2),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh Telemetry",
                    tint = Color(0xFF00FFC2)
                )
            }
        }

        if (stats == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color(0xFF00FFC2))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Loading host telemetry...",
                        color = Color.Gray,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            if (metrics != null) {
                // High-tech metrics section
                MetricsGrid(metrics)
                Spacer(modifier = Modifier.height(20.dp))
            }

            // Active Task & Workspace Section
            TaskWorkspaceSection(activeTask, workspace)

            Spacer(modifier = Modifier.height(20.dp))

            // Processes Section
            Text(
                text = "ACTIVE PROCESSES",
                color = Color(0xFF00FFC2),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(processes) { process ->
                    ProcessRow(process)
                }
            }
        }
    }
}

@Composable
fun MetricsGrid(metrics: SystemMetrics) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MetricBar(
            label = "CPU",
            value = metrics.cpu_usage,
            total = 100f,
            unit = "%",
            color = Color(0xFF00FFC2)
        )
        MetricBar(
            label = "RAM",
            value = metrics.ram_used_gb,
            total = metrics.ram_total_gb,
            unit = "GB",
            color = Color(0xFF00A3FF)
        )
        MetricBar(
            label = "VRAM",
            value = metrics.vram_used_gb,
            total = metrics.vram_total_gb,
            unit = "GB",
            color = Color(0xFFD400FF)
        )
    }
}

@Composable
fun MetricBar(label: String, value: Float, total: Float, unit: String, color: Color) {
    val progress = if (total > 0f) (value / total).coerceIn(0f, 1f) else 0f
    val percentage = (progress * 100).toInt()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(
                text = "${String.format("%.2f", value)} / ${String.format("%.2f", total)} $unit ($percentage%)",
                color = Color.LightGray,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(Color(0xFF1A1F26), RoundedCornerShape(4.dp)),
            color = color,
            trackColor = Color(0xFF1A1F26),
            strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
fun TaskWorkspaceSection(activeTask: com.example.pocketassistant.data.ActiveTaskInfo?, workspace: com.example.pocketassistant.data.WorkspaceInfo?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A1F26), Color(0xFF12161C))
                ),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(16.dp)
    ) {
        Text(
            text = "SYSTEM CONTEXT",
            color = Color(0xFF00FFC2),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        Text(
            text = "Workspace: ${workspace?.name ?: "N/A"}",
            color = Color.White,
            fontSize = 16.sp,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = "${workspace?.path ?: "N/A"}",
            color = Color.Gray,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (activeTask != null && activeTask.is_running) {
            Text(
                text = "Active Task: ${activeTask.current_agent}",
                color = Color(0xFF00A3FF),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                text = activeTask.prompt,
                color = Color.LightGray,
                fontSize = 13.sp,
                maxLines = 2,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Text(
                text = "Step: ${activeTask.active_step} | Tool: ${activeTask.active_tool}",
                color = Color.Gray,
                fontSize = 11.sp
            )
        } else {
            Text(
                text = "No active task running",
                color = Color.Gray,
                fontSize = 14.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
fun ProcessRow(process: ProcessItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1F26), RoundedCornerShape(8.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconGlyph = when (process.icon?.lowercase()) {
            "lan" -> "🌐"
            "route" -> "🔀"
            "memory" -> "🧠"
            "terminal" -> "💻"
            null, "" -> "⚙️"
            else -> process.icon
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    if (process.status == "running") Color(0xFF00FFC2).copy(alpha = 0.2f) else Color.Gray.copy(alpha = 0.2f),
                    RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = iconGlyph,
                fontSize = 20.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = process.name, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
            Text(
                text = "${process.type} • ${process.status}",
                color = Color.Gray,
                fontSize = 12.sp
            )
        }
        if (process.port != null) {
            Text(
                text = "Port ${process.port}",
                color = Color(0xFF00A3FF),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
