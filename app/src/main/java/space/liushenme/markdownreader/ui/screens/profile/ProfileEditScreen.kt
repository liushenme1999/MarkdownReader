package space.liushenme.markdownreader.ui.screens.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import space.liushenme.markdownreader.R
import space.liushenme.markdownreader.data.repository.UserProfileRepository
import space.liushenme.markdownreader.ui.components.LiquidGlassAlertDialog
import space.liushenme.markdownreader.ui.components.LiquidGlassSheet
import space.liushenme.markdownreader.ui.components.LiquidGlassSurface
import space.liushenme.markdownreader.ui.components.ProfileStyleTopAppBar
import space.liushenme.markdownreader.ui.components.ShelfStyleTopBarBackground
import space.liushenme.markdownreader.ui.components.shelfStylePageBackground
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens

/**
 * 「编辑个人主页」：头像、昵称、签名集中到这里编辑。
 * 入口是「我的」页顶部资料区（头像 / 昵称 / 签名整块可点）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditScreen(
    navController: NavController,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsState()
    val pageBg = shelfStylePageBackground()
    var showNicknameDialog by remember { mutableStateOf(false) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var showAvatarSheet by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri?.let { viewModel.updateAvatar(it) }
    }
    // 相机返回缩略图即可满足 68dp 头像使用；ACTION_IMAGE_CAPTURE 不要求声明 CAMERA 权限。
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        bitmap?.let { viewModel.updateAvatar(it) }
    }

    Scaffold(
        containerColor = pageBg,
        topBar = {
            ShelfStyleTopBarBackground(pageBg) {
                ProfileStyleTopAppBar(
                    title = stringResource(R.string.profile_edit_title),
                    onNavigateBack = { navController.navigateUp() },
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(pageBg)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = LiquidGlassTokens.CardShape,
                shadowElevation = 10.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    ProfileEditRow(
                        label = stringResource(R.string.profile_edit_avatar_label),
                        onClick = { showAvatarSheet = true },
                    ) {
                        ProfileAvatar(
                            avatarPath = profile.avatarPath,
                            avatarStamp = profile.avatarStamp,
                            size = 52.dp,
                        )
                    }
                    EditRowDivider()
                    ProfileEditRow(
                        label = stringResource(R.string.profile_edit_nickname_label),
                        value = profile.nickname,
                        onClick = { showNicknameDialog = true },
                    )
                    EditRowDivider()
                    ProfileEditRow(
                        label = stringResource(R.string.profile_edit_signature_label),
                        value = profile.signature,
                        valueMaxLines = 3,
                        onClick = { showSignatureDialog = true },
                    )
                }
            }
        }
    }

    if (showNicknameDialog) {
        ProfileTextEditDialog(
            title = stringResource(R.string.profile_edit_nickname_title),
            initialValue = profile.nickname,
            placeholder = stringResource(R.string.profile_default_nickname),
            maxLength = UserProfileRepository.MAX_NICKNAME_LENGTH,
            onDismiss = { showNicknameDialog = false },
            onConfirm = { value ->
                viewModel.setNickname(value)
                showNicknameDialog = false
            },
        )
    }

    if (showSignatureDialog) {
        ProfileTextEditDialog(
            title = stringResource(R.string.profile_edit_signature_title),
            initialValue = profile.signature,
            placeholder = stringResource(R.string.profile_default_signature),
            maxLength = UserProfileRepository.MAX_SIGNATURE_LENGTH,
            singleLine = false,
            onDismiss = { showSignatureDialog = false },
            onConfirm = { value ->
                viewModel.setSignature(value)
                showSignatureDialog = false
            },
        )
    }

    if (showAvatarSheet) {
        AvatarSourceSheet(
            onTakePhoto = {
                showAvatarSheet = false
                cameraLauncher.launch(null)
            },
            onPickFromGallery = {
                showAvatarSheet = false
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onDismiss = { showAvatarSheet = false },
        )
    }
}

@Composable
private fun EditRowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 20.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
    )
}

@Composable
private fun ProfileEditRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    valueMaxLines: Int = 1,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(16.dp))
        if (trailing != null) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd,
            ) {
                trailing()
            }
        } else {
            Text(
                text = value.orEmpty(),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                textAlign = TextAlign.End,
                maxLines = valueMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AvatarSourceSheet(
    onTakePhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit,
) {
    // 轻量底部操作表：不再对编辑页做窗口背景模糊，只留一层淡淡的 scrim 和卡片阴影，
    // 两个选项合成一张玻璃卡片，「取消」单独一枚。
    LiquidGlassSheet(
        onDismissRequest = onDismiss,
        blurBackground = false,
        scrimColor = Color.Black.copy(alpha = 0.10f),
        containerColor = Color.Transparent,
        showDragHandle = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                strong = true,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    AvatarSheetOption(
                        label = stringResource(R.string.profile_edit_take_photo),
                        onClick = onTakePhoto,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                    )
                    AvatarSheetOption(
                        label = stringResource(R.string.profile_edit_pick_from_gallery),
                        onClick = onPickFromGallery,
                    )
                }
            }
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                strong = true,
                shadowElevation = 6.dp,
                onClick = onDismiss,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun AvatarSheetOption(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProfileTextEditDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    maxLength: Int,
    singleLine: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    LiquidGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        text = input.take(maxLength)
                    },
                    placeholder = { Text(placeholder) },
                    singleLine = singleLine,
                    minLines = if (singleLine) 1 else 2,
                    maxLines = if (singleLine) 1 else 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${text.length}/$maxLength",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                    modifier = Modifier.align(Alignment.End),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
