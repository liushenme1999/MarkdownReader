package space.liushenme.markdownreader.ui.screens.profile

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import space.liushenme.markdownreader.ui.components.LiquidGlassAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.navigation.AppRoutes
import space.liushenme.markdownreader.ui.components.ReaderSettingsGroupCard
import space.liushenme.markdownreader.ui.components.ReaderSettingsIconCaptionRow
import space.liushenme.markdownreader.ui.components.SettingsIconBadge
import space.liushenme.markdownreader.ui.components.ReaderSettingsSectionTitle
import space.liushenme.markdownreader.ui.components.ProfileStyleTopAppBar
import space.liushenme.markdownreader.ui.components.ShelfStyleTopBarBackground
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground

@Composable
fun BackupRestoreScreen(
    navController: NavController,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val pageBg = shelfStylePageBackground()
    val context = LocalContext.current
    val resources = LocalResources.current
    val config by viewModel.config.collectAsState()
    val busy by viewModel.busy.collectAsState()
    val events by viewModel.events.collectAsState()
    val restoreCandidates by viewModel.restoreCandidates.collectAsState()

    var url by remember(config.url) { mutableStateOf(config.url) }
    var account by remember(config.account) { mutableStateOf(config.account) }
    var password by remember(config.password) { mutableStateOf(config.password) }
    var dir by remember(config.dir) { mutableStateOf(config.dir) }
    var deviceName by remember(config.deviceName) { mutableStateOf(config.deviceName) }
    var passwordVisible by remember { mutableStateOf(false) }
    var missingContentCount by remember { mutableStateOf(0) }

    LaunchedEffect(events) {
        val e = events ?: return@LaunchedEffect
        val text = when (e) {
            is BackupUiEvent.BackupSuccess -> backupSuccessText(resources, e)
            is BackupUiEvent.BackupFailed ->
                resources.getString(R.string.backup_toast_backup_failed, e.detail)
            BackupUiEvent.RestoreListEmpty ->
                resources.getString(R.string.backup_toast_restore_list_empty)
            is BackupUiEvent.RestoreListFailed ->
                resources.getString(R.string.backup_toast_restore_list_failed, e.detail)
            is BackupUiEvent.RestoreSuccess -> restoreSuccessText(resources, e)
            is BackupUiEvent.RestoreFailed ->
                resources.getString(R.string.backup_toast_restore_failed, e.detail)
        }
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        // 恢复后仍有书缺正文：给一次「立即补齐」的机会，而不是让用户回书架逐本打开。
        if (e is BackupUiEvent.RestoreSuccess && e.contentFailed > 0) {
            missingContentCount = e.contentFailed
        }
        viewModel.clearEvent()
    }

    if (restoreCandidates != null) {
        LiquidGlassAlertDialog(
            onDismissRequest = { if (!busy) viewModel.dismissRestoreDialog() },
            title = { Text(stringResource(R.string.backup_restore_pick_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    restoreCandidates!!.forEach { name ->
                        Text(
                            text = name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy) { viewModel.restore(name) }
                                .padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissRestoreDialog() }, enabled = !busy) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (missingContentCount > 0) {
        LiquidGlassAlertDialog(
            onDismissRequest = { if (!busy) missingContentCount = 0 },
            title = { Text(stringResource(R.string.backup_missing_content_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_missing_content_message,
                        missingContentCount,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        missingContentCount = 0
                        viewModel.retryMissingContents(url, account, password, dir, deviceName)
                    },
                    enabled = !busy,
                ) {
                    Text(stringResource(R.string.backup_missing_content_retry))
                }
            },
            dismissButton = {
                TextButton(onClick = { missingContentCount = 0 }, enabled = !busy) {
                    Text(stringResource(R.string.backup_missing_content_later))
                }
            },
        )
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            ShelfStyleTopBarBackground(pageBg) {
                ProfileStyleTopAppBar(
                    title = stringResource(R.string.backup_restore_title),
                    onNavigateBack = { navController.navigateUp() },
                    actions = {
                        IconButton(
                            onClick = { navController.navigate(AppRoutes.BACKUP_HELP) },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = stringResource(R.string.backup_help_cd),
                            )
                        }
                    },
                )
            }
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pageBg)
                .padding(paddingValues),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // 图形化说明：三步各用一个图标，替代原来的整段文字提示。
                ReaderSettingsIconCaptionRow(
                    items = listOf(
                        Icons.Default.CloudUpload to stringResource(R.string.backup_step_backup),
                        Icons.Default.CloudDownload to stringResource(R.string.backup_step_restore),
                        Icons.Default.AutoAwesome to stringResource(R.string.backup_step_auto),
                    ),
                )

                Column {
                    ReaderSettingsSectionTitle(
                        title = stringResource(R.string.backup_webdav_section),
                    )
                    ReaderSettingsGroupCard {
                        BackupTextField(
                            label = stringResource(R.string.backup_webdav_url),
                            value = url,
                            onValueChange = { url = it },
                            onFocusLostOrDone = { viewModel.setUrl(url) },
                            enabled = !busy,
                            singleLine = true,
                        )
                        BackupTextField(
                            label = stringResource(R.string.backup_webdav_account),
                            value = account,
                            onValueChange = { account = it },
                            onFocusLostOrDone = { viewModel.setAccount(account) },
                            enabled = !busy,
                            singleLine = true,
                        )
                        BackupTextField(
                            label = stringResource(R.string.backup_webdav_password),
                            value = password,
                            onValueChange = { password = it },
                            onFocusLostOrDone = { viewModel.setPassword(password) },
                            enabled = !busy,
                            singleLine = true,
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardType = KeyboardType.Password,
                            trailing = {
                                TextButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Text(
                                        if (passwordVisible) {
                                            stringResource(R.string.backup_password_hide)
                                        } else {
                                            stringResource(R.string.backup_password_show)
                                        },
                                    )
                                }
                            },
                        )
                        BackupTextField(
                            label = stringResource(R.string.backup_webdav_dir),
                            value = dir,
                            onValueChange = { dir = it },
                            onFocusLostOrDone = { viewModel.setDir(dir) },
                            enabled = !busy,
                            singleLine = true,
                        )
                        BackupTextField(
                            label = stringResource(R.string.backup_webdav_device_name),
                            value = deviceName,
                            onValueChange = { deviceName = it },
                            onFocusLostOrDone = { viewModel.setDeviceName(deviceName) },
                            enabled = !busy,
                            singleLine = true,
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.backup_only_latest_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.backup_only_latest_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                )
                            }
                            Switch(
                                checked = config.onlyLatestBackup,
                                onCheckedChange = { viewModel.setOnlyLatestBackup(it) },
                                enabled = !busy,
                            )
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.backup_auto_check_title),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.backup_auto_check_summary),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                )
                            }
                            Switch(
                                checked = config.autoCheckNewBackup,
                                onCheckedChange = { viewModel.setAutoCheckNewBackup(it) },
                                enabled = !busy,
                            )
                        }
                    }
                }

                Column {
                    ReaderSettingsSectionTitle(
                        title = stringResource(R.string.backup_actions_section),
                    )
                    // 上次备份时间：两个按钮合并后用户更需要一个「上次备份成功于何时」的锚点。
                    Text(
                        text = lastBackupText(resources, config.lastBackupTime),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                    ReaderSettingsGroupCard {
                        BackupActionRow(
                            icon = Icons.Default.CloudUpload,
                            title = stringResource(R.string.backup_action_backup),
                            subtitle = stringResource(R.string.backup_action_backup_summary),
                            enabled = !busy,
                            onClick = {
                                viewModel.backupNow(url, account, password, dir, deviceName)
                            },
                        )
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        )
                        BackupActionRow(
                            icon = Icons.Default.CloudDownload,
                            title = stringResource(R.string.backup_action_restore),
                            subtitle = stringResource(R.string.backup_action_restore_summary),
                            enabled = !busy,
                            onClick = {
                                viewModel.prepareRestore(url, account, password, dir, deviceName)
                            },
                        )
                    }
                }
            }

            if (busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(48.dp))
                }
            }
        }
    }
}

@Composable
private fun BackupTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onFocusLostOrDone: () -> Unit,
    enabled: Boolean,
    singleLine: Boolean,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        label = { Text(label) },
        enabled = enabled,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        trailingIcon = trailing,
    )
    LaunchedEffect(value) {
        delay(400)
        onFocusLostOrDone()
    }
}

@Composable
private fun BackupActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(
            icon = icon,
            modifier = Modifier.alpha(if (enabled) 1f else 0.38f),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
    }
}

/** 备份完成文案：元数据成功即成功，正文补齐结果作为补充说明。 */
private fun backupSuccessText(
    resources: android.content.res.Resources,
    event: BackupUiEvent.BackupSuccess,
): String {
    val content = event.contentResult
    return when {
        content == null && event.contentError == null ->
            resources.getString(R.string.backup_toast_backup_success, event.fileName)
        content == null ->
            resources.getString(
                R.string.backup_toast_backup_success_content_failed,
                event.fileName,
                event.contentError.orEmpty(),
            )
        content.failed == 0 && content.skipped == 0 ->
            resources.getString(
                R.string.backup_toast_backup_success_with_content,
                event.fileName,
                content.success,
            )
        content.failed == 0 ->
            resources.getString(
                R.string.backup_toast_backup_success_with_content,
                event.fileName,
                content.success,
            )
        else ->
            resources.getString(
                R.string.backup_toast_backup_success_content_partial,
                event.fileName,
                content.success,
                content.failed,
            )
    }
}

/** 恢复完成文案：区分「仅元数据」与「含正文」两种情况。 */
private fun restoreSuccessText(
    resources: android.content.res.Resources,
    event: BackupUiEvent.RestoreSuccess,
): String = when {
    event.contentFetched > 0 && event.contentFailed == 0 ->
        resources.getString(
            R.string.backup_toast_restore_success_with_content,
            event.contentFetched,
        )
    event.contentFetched > 0 ->
        resources.getString(
            R.string.backup_toast_restore_success_content_partial,
            event.contentFetched,
            event.contentFailed,
        )
    event.contentFailed > 0 ->
        resources.getString(
            R.string.backup_toast_restore_success_content_missing,
            event.contentFailed,
        )
    else -> resources.getString(R.string.backup_toast_restore_success)
}

/** 「最近备份：2026-12-13 13:21」/「尚未备份」。 */
private fun lastBackupText(
    resources: android.content.res.Resources,
    lastBackupTime: Long,
): String {
    if (lastBackupTime <= 0L) {
        return resources.getString(R.string.backup_last_backup_never)
    }
    val formatter = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
    return resources.getString(
        R.string.backup_last_backup_at,
        formatter.format(java.util.Date(lastBackupTime)),
    )
}
