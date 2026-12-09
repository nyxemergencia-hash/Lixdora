package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.local.backup.BackupFormat
import com.example.data.local.backup.ImportMode
import com.example.data.local.backup.LixdoraBackupManager
import com.example.data.local.backup.ParsedLixdoraBackup
import com.example.data.local.db.LocalProfileEntity
import com.example.ui.theme.DeepVioletContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonVioletGlow
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlumBorder
import com.example.ui.theme.PlumSurface
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SuccessMint
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    activeProfile: LocalProfileEntity?,
    watchlistCount: Int,
    historyCount: Int,
    activityLogCount: Int,
    isBackupBusy: Boolean,
    pendingImportPreview: ParsedLixdoraBackup?,
    onBack: () -> Unit,
    onExportToUri: (Uri, BackupFormat) -> Unit,
    onExportToDownloads: (BackupFormat) -> Unit,
    onSelectBackupForImport: (Uri) -> Unit,
    onConfirmImportBackup: (ImportMode) -> Unit,
    onDismissImportPreview: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var selectedBackupFormat by remember { mutableStateOf(BackupFormat.JSON) }
    var confirmOverwriteModal by remember { mutableStateOf(false) }

    LaunchedEffect(pendingImportPreview) {
        if (pendingImportPreview == null) {
            confirmOverwriteModal = false
        }
    }

    val createJsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportToUri(uri, BackupFormat.JSON)
        }
    }

    val createZipBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportToUri(uri, BackupFormat.ZIP)
        }
    }

    val openBackupContract = remember {
        object : ActivityResultContracts.OpenDocument() {
            override fun createIntent(context: Context, input: Array<String>): Intent {
                return super.createIntent(context, input).also {
                    LixdoraBackupManager.applyDownloadsInitialUri(it)
                }
            }
        }
    }
    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = openBackupContract
    ) { uri ->
        if (uri != null) {
            onSelectBackupForImport(uri)
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Respaldo de datos",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("backup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver a Perfil",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MidnightSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("data_backup_section")
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = DeepVioletContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = SuccessMint
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Tu perfil se guarda automáticamente en el dispositivo, en Auto Backup de Android y en Descargas/Lixdora/${LixdoraBackupManager.AUTO_BACKUP_FILE_NAME}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLavender
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Identificador único UUID + resumen de datos
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = PlumSurface,
                border = BorderStroke(1.dp, PlumBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val profileUuid = activeProfile?.id ?: "Generando…"
                    Text(
                        text = "Identificador único del perfil (UUID)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianBlack,
                        border = BorderStroke(1.dp, PlumBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = profileUuid,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = SoftLavender,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("profile_uuid_text")
                            )
                            IconButton(
                                onClick = {
                                    if (activeProfile != null) {
                                        clipboardManager.setText(AnnotatedString(activeProfile.id))
                                        onShowMessage("Identificador copiado al portapapeles")
                                    }
                                },
                                modifier = Modifier.testTag("profile_copy_uuid_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copiar identificador del perfil",
                                    tint = NeonVioletGlow
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Contenido actual: $watchlistCount en Mi Lista • $historyCount en historial • $activityLogCount actividades",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Exportar respaldo
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = PlumSurface,
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Backup,
                            contentDescription = null,
                            tint = NeonVioletGlow
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Exportar copia de seguridad",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Guarda tu perfil, historial y lista en un archivo para restaurarlo en otro teléfono o tras reinstalar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(
                            BackupFormat.JSON to "Archivo JSON",
                            BackupFormat.ZIP to "Archivo ZIP (con foto)"
                        ).forEach { (fmt, label) ->
                            val selected = selectedBackupFormat == fmt
                            FilterChip(
                                selected = selected,
                                onClick = { selectedBackupFormat = fmt },
                                label = { Text(label) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (fmt == BackupFormat.ZIP) Icons.Rounded.FolderZip else Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepVioletContainer,
                                    selectedLabelColor = SoftLavender,
                                    selectedLeadingIconColor = SoftLavender,
                                    containerColor = ObsidianBlack,
                                    labelColor = TextSecondary
                                ),
                                border = BorderStroke(1.dp, if (selected) ElectricViolet else PlumBorder)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            val suggested = LixdoraBackupManager.suggestedFileName(selectedBackupFormat)
                            if (selectedBackupFormat == BackupFormat.ZIP) {
                                createZipBackupLauncher.launch(suggested)
                            } else {
                                createJsonBackupLauncher.launch(suggested)
                            }
                        },
                        enabled = !isBackupBusy && activeProfile != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("backup_export_button")
                    ) {
                        if (isBackupBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Elegir carpeta y exportar (${selectedBackupFormat.name})")
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { onExportToDownloads(selectedBackupFormat) },
                            enabled = !isBackupBusy && activeProfile != null,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, PlumBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = ObsidianBlack,
                                contentColor = SoftLavender
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .testTag("backup_quick_downloads_button")
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Guardar copia directa en Descargas/Lixdora")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Importar respaldo
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = PlumSurface,
                border = BorderStroke(1.dp, PlumBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = SoftLavender
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Restaurar o fusionar respaldo",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Selecciona un respaldo .json o .zip previo. Podrás elegir entre fusionar los datos o reemplazar tu perfil actual.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            openBackupLauncher.launch(
                                arrayOf("application/json", "application/zip", "application/octet-stream", "*/*")
                            )
                        },
                        enabled = !isBackupBusy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricViolet),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = DeepVioletContainer.copy(alpha = 0.4f),
                            contentColor = SoftLavender
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("backup_import_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Importar respaldo (.json o .zip)")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (pendingImportPreview != null) {
        val dateFormatted = remember(pendingImportPreview.exportedAtEpochMs) {
            SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(Date(pendingImportPreview.exportedAtEpochMs))
        }

        if (!confirmOverwriteModal) {
            AlertDialog(
                onDismissRequest = onDismissImportPreview,
                containerColor = PlumSurface,
                titleContentColor = Color.White,
                textContentColor = SoftLavender,
                title = { Text("Respaldo validado") },
                text = {
                    Column {
                        Text(
                            text = "Perfil: ${pendingImportPreview.profile.displayName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "UUID original: ${pendingImportPreview.profile.id}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = SoftLavender
                        )
                        Text(
                            text = "Fecha: $dateFormatted",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "• ${pendingImportPreview.watchlist.size} doramas/películas guardados\n• ${pendingImportPreview.watchHistory.size} en historial de progreso\n• ${pendingImportPreview.activityLogs.size} eventos de actividad",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = { onConfirmImportBackup(ImportMode.MERGE) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_merge_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fusionar datos (sin borrar lo actual)")
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = { confirmOverwriteModal = true },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_replace_button")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reemplazar perfil actual")
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onDismissImportPreview) {
                        Text("Cancelar", color = TextSecondary)
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { confirmOverwriteModal = false },
                containerColor = PlumSurface,
                titleContentColor = Color.White,
                textContentColor = SoftLavender,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("¿Reemplazar el perfil actual?") },
                text = {
                    Text(
                        text = "Esta acción sobrescribirá tu lista e historial actual con los datos del respaldo y restaurará el identificador original (${pendingImportPreview.profile.id.take(8)}…).",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            confirmOverwriteModal = false
                            onConfirmImportBackup(ImportMode.REPLACE)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("confirm_overwrite_button")
                    ) {
                        Text("Sí, reemplazar", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmOverwriteModal = false }) {
                        Text("Volver", color = TextSecondary)
                    }
                }
            )
        }
    }
}
