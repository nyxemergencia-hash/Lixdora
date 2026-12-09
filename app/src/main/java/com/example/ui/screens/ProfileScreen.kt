package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.data.local.db.LocalProfileEntity
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OrchidPink
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextSecondary
import java.io.File

private data class AvatarPreset(
    val token: String,
    val label: String,
    val icon: ImageVector,
    val startColor: Color,
    val endColor: Color
)

private val AVATAR_PRESETS = listOf(
    AvatarPreset("preset:violet_moon", "Luna", Icons.Rounded.NightsStay, ElectricViolet, DeepVioletContainer),
    AvatarPreset("preset:sakura_star", "Estrella", Icons.Rounded.Star, OrchidPink, ElectricViolet),
    AvatarPreset("preset:neon_spark", "Destello", Icons.Rounded.AutoAwesome, NeonVioletGlow, DeepVioletContainer),
    AvatarPreset("preset:purple_heart", "Dorama", Icons.Rounded.Favorite, OrchidPink, DeepVioletContainer)
)

@Composable
fun ProfileScreen(
    activeProfile: LocalProfileEntity?,
    localAvatarFile: File?,
    watchlistCount: Int,
    historyCount: Int,
    isSavingProfile: Boolean,
    preferredAudio: String,
    isCheckingUpdate: Boolean,
    updateCheckNotice: String?,
    releasesPageUrl: String? = null,
    onPreferredAudioChange: (String) -> Unit,
    onSaveProfile: (displayName: String, selectedPhotoToken: String?, pickedImageUri: Uri?) -> Unit,
    onOpenBackup: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val context = LocalContext.current

    var isEditingProfile by remember { mutableStateOf(false) }

    val activeDisplayName = activeProfile?.displayName?.takeIf { it.isNotBlank() } ?: "Mi Perfil"
    val activePhotoToken = activeProfile?.avatarToken

    var draftName by remember(activeDisplayName) { mutableStateOf(activeDisplayName) }
    var draftPhotoToken by remember(activePhotoToken) { mutableStateOf(activePhotoToken) }
    var draftPickedUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(isEditingProfile) {
        if (isEditingProfile) {
            draftName = activeDisplayName
            draftPhotoToken = activePhotoToken
            draftPickedUri = null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            draftPickedUri = uri
            draftPhotoToken = "local:avatar"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Perfil y configuración",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(18.dp))

        // Tarjeta principal del perfil local
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = PlumSurface,
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clickable(enabled = activeProfile != null) {
                                isEditingProfile = !isEditingProfile
                            }
                    ) {
                        ProfileAvatarView(
                            displayName = activeDisplayName,
                            photoToken = if (isEditingProfile) draftPhotoToken else activePhotoToken,
                            localAvatarFile = localAvatarFile,
                            previewUri = if (isEditingProfile) draftPickedUri else null,
                            size = 64.dp
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp),
                            shape = CircleShape,
                            color = ElectricViolet,
                            border = BorderStroke(1.5.dp, ObsidianBlack)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Cambiar foto",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDisplayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Perfil local permanente • Sin cuentas externas",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DeepVioletContainer,
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .clickable { isEditingProfile = !isEditingProfile }
                            .testTag("profile_edit_toggle_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Editar perfil",
                                tint = SoftLavender,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEditingProfile) "Cerrar" else "Editar",
                                style = MaterialTheme.typography.labelMedium,
                                color = SoftLavender
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = isEditingProfile) {
                    Column(modifier = Modifier.padding(top = 16.dp)) {
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = { if (it.length <= 40) draftName = it },
                            singleLine = true,
                            label = { Text("Tu nombre en Lixdora") },
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ObsidianBlack,
                                unfocusedContainerColor = ObsidianBlack,
                                focusedBorderColor = ElectricViolet,
                                unfocusedBorderColor = PlumBorder,
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = SoftLavender,
                                unfocusedLabelColor = TextSecondary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_name_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = "Fotografía de perfil",
                            style = MaterialTheme.typography.labelLarge,
                            color = SoftLavender
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ElectricViolet),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ObsidianBlack,
                                contentColor = SoftLavender
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("profile_pick_photo_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Elegir foto desde tu galería")
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AVATAR_PRESETS.forEach { preset ->
                                val selected = draftPhotoToken == preset.token && draftPickedUri == null
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            draftPickedUri = null
                                            draftPhotoToken = preset.token
                                        }
                                        .testTag("profile_preset_${preset.token}"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) DeepVioletContainer else ObsidianBlack,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) ElectricViolet else PlumBorder
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(preset.startColor, preset.endColor)
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = preset.icon,
                                                contentDescription = preset.label,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) SoftLavender else TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = {
                                val clean = draftName.trim()
                                if (clean.length >= 2) {
                                    onSaveProfile(clean, draftPhotoToken, draftPickedUri)
                                    isEditingProfile = false
                                }
                            },
                            enabled = !isSavingProfile && draftName.trim().length >= 2,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricViolet,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_save_button")
                        ) {
                            if (isSavingProfile) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Guardar cambios de perfil")
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Preferencias de reproducción
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = PlumSurface,
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = NeonVioletGlow
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Idioma preferido",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("sub" to "Idioma Original (Sub)", "lat" to "Español").forEach { (key, label) ->
                        val selected = preferredAudio == key
                        FilterChip(
                            selected = selected,
                            onClick = { onPreferredAudioChange(key) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepVioletContainer,
                                selectedLabelColor = SoftLavender,
                                containerColor = ObsidianBlack,
                                labelColor = TextSecondary
                            ),
                            border = BorderStroke(1.dp, if (selected) ElectricViolet else PlumBorder)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Botón especial compacto que abre la pantalla dedicada de Respaldo de datos
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenBackup)
                .testTag("profile_open_backup_button"),
            shape = RoundedCornerShape(18.dp),
            color = DeepVioletContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(42.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = ElectricViolet.copy(alpha = 0.24f),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Backup,
                            contentDescription = "Respaldo de datos",
                            tint = NeonVioletGlow,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Respaldo de datos",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "$watchlistCount en lista • $historyCount en historial • Exportar o importar",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLavender,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Abrir respaldos",
                    tint = SoftLavender
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Versión actual y búsqueda de actualizaciones sin desinstalar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = PlumSurface,
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = NeonVioletGlow
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Actualizaciones de Lixdora",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = "Versión v${BuildConfig.VERSION_NAME} (Compilación ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftLavender
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        enabled = !isCheckingUpdate,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = DeepVioletContainer.copy(alpha = 0.4f),
                            contentColor = SoftLavender
                        ),
                        modifier = Modifier.testTag("profile_check_update_button")
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = SoftLavender,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Buscar")
                        }
                    }
                }
                if (!updateCheckNotice.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = updateCheckNotice,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Las nuevas versiones se instalan encima sin desinstalar ni borrar tus datos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (!releasesPageUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releasesPageUrl)))
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, PlumBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_open_releases_button")
                    ) {
                        Text(
                            text = "Abrir página de descargas en GitHub",
                            color = SoftLavender
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = PlumSurface,
            border = BorderStroke(1.dp, PlumBorder)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = SuccessMint
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Bloqueador de anuncios integrado",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "Reproducción limpia dentro de Lixdora sin ventanas emergentes ni apps externas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = DeepVioletContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.65f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = NeonVioletGlow
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Sobre Lixdora • lilyx",
                        style = MaterialTheme.typography.titleMedium,
                        color = SoftLavender
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Esta app está hecha por lilyx. Aún está en mantenimiento, ¡espero les guste! Y si quieren donar para seguir haciendo más apps:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://ko-fi.com/lilyx829"))
                        runCatching { context.startActivity(intent) }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricViolet,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_kofi_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalCafe,
                        contentDescription = "Ko-fi de lilyx"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Apoyar en Ko-fi (ko-fi.com/lilyx829)")
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileAvatarView(
    displayName: String,
    photoToken: String?,
    localAvatarFile: File?,
    previewUri: Uri?,
    size: Dp
) {
    val preset = AVATAR_PRESETS.firstOrNull { it.token == photoToken }
    val validFile = remember(localAvatarFile) { localAvatarFile?.takeIf { it.exists() } }

    when {
        previewUri != null -> {
            AsyncImage(
                model = previewUri,
                contentDescription = "Vista previa de avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }

        preset != null -> {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(preset.startColor, preset.endColor))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = preset.icon,
                    contentDescription = preset.label,
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.52f)
                )
            }
        }

        photoToken == "local:avatar" && validFile != null -> {
            AsyncImage(
                model = validFile,
                contentDescription = "Foto de perfil local",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }

        else -> {
            val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "L"
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(ElectricViolet, DeepVioletContainer))),
                contentAlignment = Alignment.Center
            ) {
                if (displayName.isNotBlank()) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = SoftLavender,
                        modifier = Modifier.size(size * 0.52f)
                    )
                }
            }
        }
    }
}
