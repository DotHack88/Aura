package com.muse.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.muse.app.data.remote.AvatarRepository
import com.muse.app.data.remote.SuggestionRepository
import com.muse.app.player.AudioQuality
import com.muse.app.player.AudioQualityPref
import com.muse.app.player.PlayerManager
import com.muse.app.ui.settings.SettingsViewModel.Companion.MAX_SUGGESTION_LENGTH
import com.muse.app.util.ImageResize
import kotlinx.coroutines.launch

/**
 * Sezione Impostazioni (Task 4): tre sezioni — Profilo (avatar + cambio/rimozione
 * seam), Qualità audio (selezione single-select applicata al player in tempo
 * reale) e Supporto (invio suggerimento in bottom-sheet).
 *
 * [playerManager] espone il seam `applyAudioQuality`; [audioQualityPref] il
 * valore corrente. [FirebaseSuggestionSink] delega il suggerimento a
 * [SuggestionRepository] su Firestore (Task 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    playerManager: PlayerManager,
    audioQualityPref: AudioQualityPref
) {
    val auth = remember { FirebaseAuth.getInstance() }
    val user = auth.currentUser
    val displayName = user?.displayName
    val email = user?.email

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showSuggestionSheet by remember { mutableStateOf(false) }
    var pendingPhotoPick by remember { mutableStateOf(false) }
    var pickedAvatarUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val vm = remember {
        SettingsViewModel(
            currentQualityProvider = { audioQualityPref.current() },
            applyAudioQuality = { playerManager.applyAudioQuality(it) },
            suggestionSink = FirebaseSuggestionSink(SuggestionRepository()),
            userName = displayName,
            userEmail = email,
            uid = user?.uid,
            avatarUrl = null, // all'apertura viene popolato da refreshAvatar
            onPickAvatar = { pendingPhotoPick = true },
            avatarStore = FirebaseAvatarStore(AvatarRepository.firebase()),
            scope = coroutineScope
        )
    }
    val ui by vm.state.collectAsState()

    // All'apertura ri-letta l'avatar persistito (DoD: "see it persist")
    LaunchedEffect(user?.uid) {
        vm.refreshAvatar()
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        pendingPhotoPick = false
        pickedAvatarUri = uri
    }

    LaunchedEffect(pendingPhotoPick) {
        if (pendingPhotoPick) {
            pendingPhotoPick = false
            photoPicker.launch("image/*")
        }
    }

    // Al ritorno dal picker: ridimensiona + upload (Task 6)
    LaunchedEffect(pickedAvatarUri) {
        pickedAvatarUri?.let { uri ->
            pickedAvatarUri = null
            coroutineScope.launch {
                try {
                    val bytes = ImageResize.uriToResizedJpeg(context, uri)
                    vm.uploadAvatar(bytes)
                } catch (e: Exception) {
                    // Il resize fallisce a livello Android (URI illeggibile): la VM
                    // non fa il resize, quindi segniamo l'errore qui, lato UI.
                    vm.reportAvatarError("Immagine non valida: riprova.")
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Impostazioni", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, contentDescription = "Indietro")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            SectionHeader("Profilo")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    avatarUrl = ui.avatarUrl,
                    initials = vm.avatarInitials,
                    color = Color(vm.avatarColor)
                )
                Spacer(modifier = Modifier.size(16.dp))
                Column {
                    Text(
                        text = displayName ?: email ?: "Non connesso",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!email.isNullOrBlank()) {
                        Text(
                            text = email,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarActionChip("Cambia avatar") {
                    pendingPhotoPick = true
                }
                Spacer(modifier = Modifier.size(12.dp))
                AvatarActionChip("Rimuovi foto") { vm.removeAvatar() }
                if (ui.avatarUploading) {
                    Spacer(modifier = Modifier.weight(1f))
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            if (!ui.avatarError.isNullOrBlank()) {
                Text(
                    text = ui.avatarError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                )
            }

            SectionHeader("Qualità audio")
            AudioQualitySection(selected = ui.selectedQuality) { vm.onQualitySelected(it) }

            SectionHeader("Supporto")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clickable { showSuggestionSheet = true },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Invia un suggerimento",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }

        if (showSuggestionSheet) {
            SuggestionBottomSheet(
                state = ui,
                onDraftChange = vm::updateSuggestionDraft,
                onSubmit = vm::submitSuggestion,
                onDismiss = { showSuggestionSheet = false }
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun ProfileAvatar(
    avatarUrl: String?,
    initials: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center
    ) {
        if (avatarUrl.isNullOrBlank()) {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        } else {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Avatar",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun AvatarActionChip(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
    )
}

@Composable
private fun AudioQualitySection(
    selected: AudioQuality,
    onSelect: (AudioQuality) -> Unit
) {
    val labels = mapOf(
        AudioQuality.AUTOMATIC to "Automatico (Wi-Fi: massima, dati: media)",
        AudioQuality.LOW to "Bassa (64 kbps)",
        AudioQuality.MEDIUM to "Media (128 kbps)",
        AudioQuality.HIGH to "Alta (192 kbps)",
        AudioQuality.MAX to "Massima (senza limite)"
    )
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        AudioQuality.entries.forEach { q ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(q) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = labels.getValue(q),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                if (selected == q) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selezionato",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestionBottomSheet(
    state: SettingsUiState,
    onDraftChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                text = "Invia un suggerimento",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.suggestionDraft,
                onValueChange = onDraftChange,
                modifier = Modifier.fillMaxWidth(),
                maxLines = 6,
                placeholder = { Text("Cosa potremmo migliorare?") },
                label = { Text("Il tuo suggerimento") }
            )
            val len = state.suggestionDraft.length
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$len/$MAX_SUGGESTION_LENGTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (len > MAX_SUGGESTION_LENGTH) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f)
                )
                if (state.suggestionSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                } else {
                    androidx.compose.material3.Button(
                        onClick = onSubmit,
                        enabled = !state.suggestionSubmitting
                    ) {
                        Text("Invia")
                    }
                }
            }
            when {
                state.suggestionError != null -> Text(
                    state.suggestionError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                    textAlign = TextAlign.End
                )

                state.suggestionSent -> Text(
                    "Grazie! Il tuo suggerimento è stato inviato.",
                    color = Color(0xFF4CAF50),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                    textAlign = TextAlign.End
                )

                else -> {}
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
