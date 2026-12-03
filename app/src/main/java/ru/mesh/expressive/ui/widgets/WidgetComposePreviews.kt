package ru.mesh.expressive.ui.widgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mesh.expressive.ui.theme.MeshExpressiveTheme
import java.util.Locale

/**
 * Design gallery for the six Glance widgets. Glance content cannot be rendered
 * by the regular Compose preview, so this file mirrors the widget layouts with
 * the same demo snapshot and M3 tokens.
 */

@Preview(name = "Widgets light", showBackground = true, widthDp = 420, heightDp = 1100)
@Composable
fun WidgetsGalleryLightPreview() {
    MeshExpressiveTheme(darkTheme = false, dynamicColor = false) {
        WidgetsGallery(isDark = false)
    }
}

@Preview(name = "Widgets dark", showBackground = true, widthDp = 420, heightDp = 1100)
@Composable
fun WidgetsGalleryDarkPreview() {
    MeshExpressiveTheme(darkTheme = true, dynamicColor = false) {
        WidgetsGallery(isDark = true)
    }
}

@Composable
private fun WidgetsGallery(isDark: Boolean) {
    val snapshot = remember { WidgetSnapshot.demo() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        GalleryLabel("Сводка дня")
        DashboardPreviewCard(snapshot)

        GalleryLabel("Расписание")
        SchedulePreviewCard(snapshot)

        GalleryLabel("Домашние задания")
        HomeworkPreviewCard(snapshot)

        GalleryLabel("Оценки")
        MarksPreviewCard(snapshot)

        GalleryLabel("Таймер урока")
        CountdownPreviewCard(snapshot)

        GalleryLabel("Карусель")
        CarouselPreviewCard(snapshot)
    }
}

@Composable
private fun GalleryLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun PreviewCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

@Composable
private fun DashboardPreviewCard(snapshot: WidgetSnapshot) {
    val focus = snapshot.schedule.currentLesson ?: snapshot.schedule.nextLesson
    PreviewCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${snapshot.studentName} · ${snapshot.className}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Обновлено в ${snapshot.updatedAtTime}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "GPA ${formatGpa(snapshot.gpa)}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PreviewTile("Урок", focus?.subject ?: "Нет", Modifier.weight(1f))
            PreviewTile("ДЗ", "${snapshot.tomorrowPendingCount}", Modifier.weight(1f))
            PreviewTile("Оценки", "${snapshot.recentMarks.size}", Modifier.weight(1f))
        }
    }
}

@Composable
private fun SchedulePreviewCard(snapshot: WidgetSnapshot) {
    PreviewCard {
        Text("Расписание", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        snapshot.schedule.lessonsList.take(3).forEach { lesson ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${lesson.lessonNumber}.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = lesson.subject,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${lesson.startTime}–${lesson.endTime}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeworkPreviewCard(snapshot: WidgetSnapshot) {
    PreviewCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "ДЗ ${snapshot.tomorrowDayTitle}",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Surface(shape = RoundedCornerShape(99.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                Text(
                    text = "${snapshot.tomorrowPendingCount}",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
        snapshot.tomorrowPendingHomeworks.take(3).forEach { hw ->
            Column {
                Text(hw.subject, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    hw.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MarksPreviewCard(snapshot: WidgetSnapshot) {
    PreviewCard {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(snapshot.activePeriodTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(formatGpa(snapshot.gpa), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Text(
                "${snapshot.subjects.size} предм.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        snapshot.subjects.take(3).forEach { subject ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    subject.subject,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    formatGpa(subject.getEffectiveAverage(snapshot.showWeightedGpa)),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CountdownPreviewCard(snapshot: WidgetSnapshot) {
    val status = snapshot.schedule
    PreviewCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${status.minutesLeft}м",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = status.currentLesson?.subject ?: status.nextLesson?.subject ?: "Уроки окончены",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = status.phaseLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CarouselPreviewCard(snapshot: WidgetSnapshot) {
    val focus = snapshot.schedule.currentLesson ?: snapshot.schedule.nextLesson
    PreviewCard {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PreviewTile(
                label = "Урок",
                value = focus?.subject ?: "Нет",
                modifier = Modifier.weight(1f)
            )
            PreviewTile(
                label = snapshot.activePeriodTitle,
                value = formatGpa(snapshot.gpa),
                modifier = Modifier.weight(1f)
            )
            PreviewTile(
                label = "ДЗ",
                value = "${snapshot.tomorrowPendingCount}",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PreviewTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatGpa(value: Double): String =
    if (value > 0.0) String.format(Locale.US, "%.2f", value) else "—"
