package space.liushenme.markdownreader.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WrapText
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.data.repository.ReadingFormatProfile
import space.liushenme.markdownreader.markdown.CodeHighlightTheme
import space.liushenme.markdownreader.model.ReaderPageTurnMode
import space.liushenme.markdownreader.ui.components.CodeHighlightThemeGrid
import space.liushenme.markdownreader.ui.components.ReaderPageTurnModeOption
import space.liushenme.markdownreader.ui.components.ReaderSettingsChoiceOption
import space.liushenme.markdownreader.ui.components.ReaderSettingsGroupCard
import space.liushenme.markdownreader.ui.components.ReaderSettingsIconCaptionRow
import space.liushenme.markdownreader.ui.components.ReaderSettingsSectionTitle
import space.liushenme.markdownreader.ui.components.ReaderSettingsSwitchRow
import space.liushenme.markdownreader.ui.components.ReaderWideSliderRow
import space.liushenme.markdownreader.ui.components.ReadingStyleSettingsBlock
import space.liushenme.markdownreader.ui.components.ProfileStyleTopAppBar
import space.liushenme.markdownreader.ui.components.ShelfStyleTopBarBackground
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground
import kotlin.math.roundToInt

@Composable
fun ReadingSettingsScreen(
    navController: NavController,
    viewModel: ReadingSettingsViewModel = hiltViewModel(),
) {
    val pageBg = shelfStylePageBackground()
    val styleState by viewModel.readingStyleState.collectAsState()
    val fontSize by viewModel.fontSize.collectAsState()
    val readerPaddingDp by viewModel.readerPaddingDp.collectAsState()
    val lineSpacing by viewModel.readerLineSpacingMultiplier.collectAsState()
    val codeBlockWrap by viewModel.codeBlockWrap.collectAsState()
    val codeLineNumbers by viewModel.codeLineNumbers.collectAsState()
    val codeHighlightTheme by viewModel.codeHighlightTheme.collectAsState()
    val hideSystemBars by viewModel.hideSystemBars.collectAsState()
    val showTocInLandscape by viewModel.showTocInLandscape.collectAsState()
    val pageTurnMode by viewModel.pageTurnMode.collectAsState()
    val activeProfile by viewModel.activeProfile.collectAsState()
    val pageTurnModes = ReaderPageTurnMode.selectableModesFor(activeProfile)

    Scaffold(
        containerColor = pageBg,
        topBar = {
            ShelfStyleTopBarBackground(pageBg) {
                ProfileStyleTopAppBar(
                    title = stringResource(R.string.reading_settings_title),
                    onNavigateBack = { navController.navigateUp() },
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ReaderSettingsIconCaptionRow(
                items = listOf(
                    Icons.Default.Sync to stringResource(R.string.reading_settings_icon_sync),
                    Icons.Default.Bookmarks to stringResource(R.string.reading_settings_icon_formats),
                ),
            )

            // 格式档位切换：不同文件格式各自一套阅读样式。
            ReaderSettingsFormatTabs(
                active = activeProfile,
                onSelect = viewModel::selectProfile,
            )

            Column {
                ReaderSettingsSectionTitle(stringResource(R.string.reading_settings_section_reading_theme))
                ReaderSettingsGroupCard {
                    ReadingStyleSettingsBlock(
                        styleState = styleState,
                        onSelect = viewModel::selectReadingStyle,
                        onAdd = viewModel::addReadingStyle,
                        onUpdate = viewModel::updateReadingStyle,
                        onDelete = viewModel::deleteReadingStyle,
                        onResetAll = viewModel::resetAllReadingStyles,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }

            if (activeProfile.usesCodeStyle) Column {
                ReaderSettingsSectionTitle(
                    stringResource(R.string.reading_settings_section_code_appearance),
                )
                ReaderSettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CodeHighlightThemeGrid(
                            themes = CodeHighlightTheme.all,
                            selected = codeHighlightTheme,
                            onSelect = viewModel::setCodeHighlightTheme,
                        )
                        ReaderSettingsSwitchRow(
                            icon = Icons.Default.FormatListNumbered,
                            title = stringResource(R.string.reader_code_line_numbers),
                            summary = stringResource(R.string.reader_code_line_numbers_summary),
                            checked = codeLineNumbers,
                            onCheckedChange = viewModel::setCodeLineNumbers,
                        )
                        ReaderSettingsSwitchRow(
                            icon = Icons.Default.WrapText,
                            title = stringResource(R.string.reader_code_block_wrap),
                            summary = stringResource(R.string.reader_code_block_wrap_summary),
                            checked = codeBlockWrap,
                            onCheckedChange = viewModel::setCodeBlockWrap,
                        )
                    }
                }
            }

            if (activeProfile.usesTypography) Column {
                ReaderSettingsSectionTitle(stringResource(R.string.reading_settings_section_typography))
                ReaderSettingsGroupCard {
                    ReaderWideSliderRow(
                        label = stringResource(R.string.reader_font_size),
                        valueText = "${fontSize} sp",
                        value = fontSize.toFloat(),
                        onValueChange = { v ->
                            viewModel.setFontSize(v.roundToInt().coerceIn(10, 40))
                        },
                        valueRange = 10f..40f,
                        steps = 29,
                        showDividerBelow = true,
                    )
                    ReaderWideSliderRow(
                        label = stringResource(R.string.reader_page_margin),
                        valueText = "${readerPaddingDp} dp",
                        value = readerPaddingDp.toFloat(),
                        onValueChange = { v ->
                            viewModel.setReaderPaddingDp(v.roundToInt().coerceIn(8, 56))
                        },
                        valueRange = 8f..56f,
                        steps = 47,
                        showDividerBelow = true,
                    )
                    ReaderWideSliderRow(
                        label = stringResource(R.string.reader_line_spacing),
                        valueText = stringResource(R.string.reader_line_spacing_value, lineSpacing),
                        value = lineSpacing,
                        onValueChange = viewModel::setReaderLineSpacingMultiplier,
                        valueRange = 1f..2.5f,
                        steps = 29,
                        showDividerBelow = true,
                    )
                }
            }

            Column {
                ReaderSettingsSectionTitle(stringResource(R.string.reading_settings_section_display))
                ReaderSettingsGroupCard {
                    ReaderSettingsSwitchRow(
                        icon = Icons.Default.Fullscreen,
                        title = stringResource(R.string.reader_hide_system_bars),
                        summary = stringResource(R.string.reader_hide_system_bars_summary_short),
                        checked = hideSystemBars,
                        onCheckedChange = viewModel::setHideSystemBars,
                    )
                    ReaderSettingsSwitchRow(
                        icon = Icons.Default.ScreenRotation,
                        title = stringResource(R.string.reader_show_toc_in_landscape),
                        summary = stringResource(R.string.reader_show_toc_in_landscape_summary_short),
                        checked = showTocInLandscape,
                        onCheckedChange = viewModel::setShowTocInLandscape,
                    )
                }
            }

            Column {
                ReaderSettingsSectionTitle(stringResource(R.string.reading_settings_section_page_turn))
                ReaderSettingsGroupCard {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pageTurnModes.forEachIndexed { index, mode ->
                            ReaderPageTurnModeOption(
                                mode = mode,
                                selected = mode == pageTurnMode,
                                onClick = { viewModel.setPageTurnMode(mode) },
                                showDividerBelow = index < pageTurnModes.lastIndex,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 阅读样式格式档位切换（Markdown / 文本 / HTML / PDF / 代码）。 */
@Composable
private fun ReaderSettingsFormatTabs(
    active: ReadingFormatProfile,
    onSelect: (ReadingFormatProfile) -> Unit,
) {
    Column {
        ReaderSettingsSectionTitle(stringResource(R.string.reading_settings_section_format))
        ReaderSettingsGroupCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReadingFormatProfile.entries.forEach { profile ->
                    val selected = profile == active
                    FilterChip(
                        selected = selected,
                        onClick = { onSelect(profile) },
                        label = { Text(stringResource(profile.labelRes)) },
                    )
                }
            }
        }
    }
}
