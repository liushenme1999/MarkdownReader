package space.liushenme.markdownreader.ui.screens.statistics

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.data.local.entity.BookEntity
import space.liushenme.markdownreader.data.local.entity.isFinishedReading
import space.liushenme.markdownreader.data.repository.ReadingTrendAggregator
import space.liushenme.markdownreader.ui.components.LiquidGlassSurface
import space.liushenme.markdownreader.ui.components.SettingsIconBadge
import space.liushenme.markdownreader.ui.components.ShelfStyleTopBarBackground
import space.liushenme.markdownreader.ui.components.ProfileStyleTopAppBar
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground
import space.liushenme.markdownreader.ui.theme.MarkdownReaderTheme
import space.liushenme.markdownreader.ui.theme.BookCoverColors
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    navController: NavController,
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val stats by viewModel.statistics.collectAsState()
    val readingTrend by viewModel.readingTrend.collectAsState()
    val books by viewModel.books.collectAsState()

    val pageBg = shelfStylePageBackground()

    Scaffold(
        containerColor = pageBg,
        topBar = {
            ShelfStyleTopBarBackground(pageBg) {
                ProfileStyleTopAppBar(
                    title = stringResource(R.string.statistics_title),
                    onNavigateBack = { navController.navigateUp() }
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { StatisticsOverview(stats) }
            item { WeeklyReadingGoalCard(readingTrend) }
            item { ReadingTrendCard(readingTrend) }
            item { RecentlyReadBooks(books, navController) }
        }
    }
}

@Composable
private fun StatisticsGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = LiquidGlassTokens.CardShape,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.padding(20.dp), content = content)
    }
}

@Composable
private fun StatisticsSectionHeader(
    icon: ImageVector,
    title: String,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon = icon)
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.invoke()
    }
}

@Composable
private fun StatisticsOverview(stats: ReadingStatistics) {
    val items = listOf(
        Triple(
            Icons.AutoMirrored.Filled.MenuBook,
            "${stats.totalBooks}",
            stringResource(R.string.statistics_total_books),
        ),
        Triple(
            Icons.Default.CheckCircle,
            "${stats.finishedBooks}",
            stringResource(R.string.statistics_finished_books),
        ),
        Triple(
            Icons.Default.Schedule,
            formatReadDuration(stats.totalReadMinutes),
            stringResource(R.string.statistics_reading_duration),
        ),
        Triple(
            Icons.Default.TextFields,
            formatNumber(stats.totalReadChars),
            stringResource(R.string.statistics_reading_chars),
        ),
        Triple(
            Icons.Default.Bookmark,
            "${stats.totalBookmarks}",
            stringResource(R.string.statistics_bookmarks_count),
        ),
        Triple(
            Icons.Default.Highlight,
            "${stats.totalHighlights}",
            stringResource(R.string.statistics_highlights_count),
        ),
    )
    StatisticsGlassCard {
        StatisticsSectionHeader(
            icon = Icons.Default.Insights,
            title = stringResource(R.string.statistics_overview),
        )
        Spacer(modifier = Modifier.height(16.dp))
        items.chunked(3).forEachIndexed { rowIndex, row ->
            if (rowIndex > 0) {
                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                Spacer(modifier = Modifier.height(14.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                row.forEachIndexed { index, (icon, value, label) ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(56.dp)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
                        )
                    }
                    StatItem(
                        icon = icon,
                        value = value,
                        label = label,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatItem(
    icon: ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val valueSize = when {
        value.length >= 8 -> 15.sp
        value.length >= 6 -> 17.sp
        else -> 20.sp
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = valueSize,
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WeeklyReadingGoalCard(trend: List<DailyReading>) {
    val goalMinutesPerDay = ReadingTrendAggregator.WEEKLY_GOAL_MINUTES
    val goalDays = trend.size.coerceAtLeast(1)
    val dayCompletions = trend.map { it.minutes >= goalMinutesPerDay }
    val completedDays = dayCompletions.count { it }
    val progress = completedDays.toFloat() / goalDays

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 800, easing = EaseOutCubic),
        label = "goalProgress",
    )

    StatisticsGlassCard {
        StatisticsSectionHeader(
            icon = Icons.Default.Flag,
            title = stringResource(R.string.statistics_weekly_goal),
            trailing = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ) {
                    Text(
                        text = stringResource(
                            R.string.statistics_weekly_goal_progress,
                            completedDays,
                            goalDays,
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            },
        )
        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            trend.forEachIndexed { index, day ->
                val isCompleted = dayCompletions.getOrElse(index) { false }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .background(
                                color = if (isCompleted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isCompleted) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = day.dayOfWeek,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        color = if (isCompleted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadingTrendCard(trend: List<DailyReading>) {
    val hasReadingData = trend.any { it.minutes > 0 }
    val avgMinutes = if (hasReadingData) trend.map { it.minutes }.average().toInt() else 0

    StatisticsGlassCard {
        StatisticsSectionHeader(
            icon = Icons.Default.ShowChart,
            title = stringResource(R.string.statistics_weekly_trend),
            trailing = {
                if (hasReadingData && avgMinutes > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = stringResource(R.string.statistics_avg_minutes, avgMinutes),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.tertiary,
                            ),
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            },
        )
        Spacer(modifier = Modifier.height(16.dp))

        if (trend.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyTrendIllustration()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.statistics_no_data),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    )
                    Text(
                        stringResource(R.string.statistics_no_data_chart_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    )
                }
            }
        } else {
            val maxMinutes = trend.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
            val avgMinutesFloat = trend.map { it.minutes }.average().toFloat()
            val chartHeight = 140.dp
            val minuteLabelHeight = 16.dp
            val barAreaHeight = chartHeight - minuteLabelHeight

            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        trend.forEach { day ->
                            val heightFraction = if (day.minutes <= 0) {
                                0.06f
                            } else {
                                (day.minutes.toFloat() / maxMinutes).coerceIn(0.12f, 1f)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (day.minutes > 0) {
                                    Text(
                                        text = "${day.minutes}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.height(minuteLabelHeight),
                                    )
                                } else {
                                    Spacer(modifier = Modifier.height(minuteLabelHeight))
                                }
                                Box(
                                    modifier = Modifier
                                        .width(18.dp)
                                        .height(barAreaHeight * heightFraction)
                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                        .background(
                                            if (day.minutes > 0) {
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                                        MaterialTheme.colorScheme.primary,
                                                    ),
                                                )
                                            } else {
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                        MaterialTheme.colorScheme.surfaceVariant,
                                                    ),
                                                )
                                            },
                                        ),
                                )
                            }
                        }
                    }

                    if (hasReadingData && avgMinutesFloat > 0) {
                        val avgFraction = (avgMinutesFloat / maxMinutes).coerceIn(0f, 1f)
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val lineHeightPx = with(density) {
                            chartHeight.toPx() - minuteLabelHeight.toPx() -
                                barAreaHeight.toPx() * avgFraction
                        }
                        val refLineColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawLine(
                                color = refLineColor,
                                start = Offset(0f, lineHeightPx),
                                end = Offset(size.width, lineHeightPx),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(
                                    intervals = floatArrayOf(8.dp.toPx(), 6.dp.toPx()),
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    trend.forEach { day ->
                        Text(
                            text = day.dayOfWeek,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            color = MaterialTheme.colorScheme.onSurface.copy(
                                alpha = if (day.minutes > 0) 0.85f else 0.45f,
                            ),
                        )
                    }
                }

                if (!hasReadingData) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.statistics_trend_empty_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyTrendIllustration() {
    val bookPaper = MaterialTheme.colorScheme.surfaceVariant
    val bookSpine = MaterialTheme.colorScheme.outlineVariant
    val bookLine = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    Canvas(modifier = Modifier.size(80.dp)) {
        drawRoundRect(
            color = bookPaper,
            topLeft = Offset(size.width * 0.15f, size.height * 0.2f),
            size = Size(size.width * 0.7f, size.height * 0.65f),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawRoundRect(
            color = bookSpine,
            topLeft = Offset(size.width * 0.15f, size.height * 0.2f),
            size = Size(size.width * 0.1f, size.height * 0.65f),
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        for (i in 1..3) {
            val lineY = size.height * (0.35f + i * 0.12f)
            drawLine(
                color = bookLine,
                start = Offset(size.width * 0.32f, lineY),
                end = Offset(size.width * 0.75f, lineY),
                strokeWidth = 2.dp.toPx(),
            )
        }
    }
}

@Composable
private fun RecentlyReadBooks(books: List<BookEntity>, navController: NavController) {
    StatisticsGlassCard {
        StatisticsSectionHeader(
            icon = Icons.Default.History,
            title = stringResource(R.string.statistics_recent_reading),
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (books.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.statistics_no_recent_records),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                )
            }
        } else {
            val displayed = books.take(5)
            displayed.forEachIndexed { index, book ->
                BookProgressItem(book) {
                    navController.navigate(space.liushenme.markdownreader.navigation.AppRoutes.reader(book.id))
                }
                if (index < displayed.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 64.dp, top = 8.dp, bottom = 8.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookProgressItem(book: BookEntity, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val coverColor = BookCoverColors[book.coverColor % BookCoverColors.size]

        Box(
            modifier = Modifier
                .size(44.dp, 58.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(coverColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = book.title.firstOrNull()?.toString() ?: "书",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                ),
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!book.author.isNullOrEmpty()) {
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(5.dp))
            LinearProgressIndicator(
                progress = { book.readingProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (book.isFinishedReading()) {
                    stringResource(R.string.bookshelf_finished)
                } else {
                    "${(book.readingProgress * 100).toInt()}%"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = stringResource(R.string.statistics_open_reading_cd),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun formatNumber(number: Int): String {
    return when {
        number >= 10000 -> stringResource(R.string.format_number_wan, number / 10000)
        number >= 1000 -> "${number / 1000}k"
        else -> number.toString()
    }
}

@Composable
private fun formatReadDuration(totalMinutes: Int): String {
    val minutes = totalMinutes.coerceAtLeast(0)
    if (minutes < 60) {
        return stringResource(R.string.duration_minutes_only, minutes)
    }
    val hours = minutes / 60
    val rem = minutes % 60
    return if (rem == 0) {
        stringResource(R.string.duration_hours_only, hours)
    } else {
        stringResource(R.string.duration_hours_and_minutes, hours, rem)
    }
}

// 数据类
data class ReadingStatistics(
    val totalBooks: Int = 0,
    val finishedBooks: Int = 0,
    /** 累计阅读分钟数（优先来自 reading_progress，否则按进度估算）。 */
    val totalReadMinutes: Int = 0,
    val totalReadChars: Int = 0,
    val totalBookmarks: Int = 0,
    val totalHighlights: Int = 0
)

data class DailyReading(
    val dayOfWeek: String,
    val minutes: Int
)

private fun statisticsPreviewStats(): ReadingStatistics = ReadingStatistics(
    totalBooks = 12,
    finishedBooks = 4,
    totalReadMinutes = 36 * 60,
    totalReadChars = 1_250_000,
    totalBookmarks = 28,
    totalHighlights = 56
)

private fun statisticsPreviewTrend(): List<DailyReading> = listOf(
    DailyReading("一", 25),
    DailyReading("二", 10),
    DailyReading("三", 45),
    DailyReading("四", 0),
    DailyReading("五", 30),
    DailyReading("六", 60),
    DailyReading("日", 15),
)

private fun statisticsPreviewRecentBooks(): List<BookEntity> {
    val now = java.util.Date()
    return listOf(
        BookEntity(
            id = 1L,
            title = "活着",
            author = "余华",
            filePath = "/preview/1.txt",
            lastReadTime = now,
            readingProgress = 0.12f,
            coverColor = 2,
        ),
        BookEntity(
            id = 2L,
            title = "Markdown 测试",
            author = null,
            filePath = "/preview/2.md",
            lastReadTime = now,
            readingProgress = 0.59f,
            coverColor = 4,
        ),
    )
}

/** 仅用于 @Preview：不依赖 Hilt / Activity。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatisticsScreenPreviewImpl(navController: NavController) {
    val stats = remember { statisticsPreviewStats() }
    val trend = remember { statisticsPreviewTrend() }
    val books = remember { statisticsPreviewRecentBooks() }

    val pageBg = shelfStylePageBackground()

    Scaffold(
        containerColor = pageBg,
        topBar = {
            ShelfStyleTopBarBackground(pageBg) {
                ProfileStyleTopAppBar(
                    title = stringResource(R.string.statistics_title),
                    onNavigateBack = { navController.navigateUp() }
                )
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { StatisticsOverview(stats) }
            item { WeeklyReadingGoalCard(trend) }
            item { ReadingTrendCard(trend) }
            item { RecentlyReadBooks(books, navController) }
        }
    }
}

@Preview(showBackground = true, name = "阅读统计")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatisticsScreenPreview() {
    MarkdownReaderTheme {
        StatisticsScreenPreviewImpl(navController = rememberNavController())
    }
}
