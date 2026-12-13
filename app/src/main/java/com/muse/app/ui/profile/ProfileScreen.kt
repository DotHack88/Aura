package com.muse.app.ui.profile

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.firebase.auth.FirebaseAuth
import com.muse.app.data.remote.FirestoreSyncService
import com.muse.app.data.remote.GoogleSignHelper
import com.muse.app.ui.components.MuseThumbnail
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    syncService: FirestoreSyncService,
    musicRepository: com.muse.app.data.repository.MusicRepository,
    onNavigateToStats: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val auth = remember { FirebaseAuth.getInstance() }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    var errorMessage by remember { mutableStateOf<String?>(null) }
    var syncInfo by remember { mutableStateOf<String?>(null) }
    var isSigningIn by remember { mutableStateOf(false) }

    // Login email/password (Task 9): la VM è pura (seam [FirebaseProfileAuthPort])
    // e lo screen ne osserva solo lo [AuthUiState]; i campi email/password sono
    // locali alla card. `registerMode` commuta tra accesso e registrazione.
    val authScope = rememberCoroutineScope()
    val profileVm = remember { ProfileViewModel(FirebaseProfileAuthPort(), authScope) }
    val authUi by profileVm.state.collectAsState()
    var emailDraft by remember { mutableStateOf("") }
    var passwordDraft by remember { mutableStateOf("") }
    var registerMode by remember { mutableStateOf(false) }

    // Tiene [currentUser] allineato a Firebase (cattura sia il login Google
    // che email/password senza dover aggiornarlo a mano dopo ogni successo).
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { _ ->
            currentUser = auth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val googleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isSigningIn = false
        // Annullamento esplicito dell'utente: nessun errore visibile (spec: cancel = silenzio)
        if (result.resultCode == GoogleSignHelper.RESULT_CANCELED) {
            return@rememberLauncherForActivityResult
        }
        val data = result.data
        if (data == null) {
            val msg = GoogleSignHelper.resultMessage(result.resultCode, hasAccount = false)
            msg?.let { errorMessage = it }
            return@rememberLauncherForActivityResult
        }
        GoogleSignIn.getSignedInAccountFromIntent(data)
            .addOnSuccessListener { account ->
                val idToken = account?.idToken
                if (idToken.isNullOrBlank()) {
                    errorMessage = "Google non ha restituito un ID token: riprova."
                    return@addOnSuccessListener
                }
                coroutineScope.launch {
                    try {
                        currentUser = GoogleSignHelper.completeFbAuth(idToken)
                    } catch (e: Exception) {
                        errorMessage = "Errore nel login con Google: riprova."
                    }
                }
            }
            .addOnFailureListener {
                // Dopo la guard cancel, un failure è un errore vero (rete, developer, …)
                val msg = GoogleSignHelper.resultMessage(result.resultCode, hasAccount = false)
                errorMessage = msg ?: "Errore nel login con Google: riprova."
            }
    }

    val topPlayedTracks by musicRepository.getTopPlayedTracks(10).collectAsState(initial = emptyList<com.muse.app.domain.model.Track>())

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            try {
                // Esegue subito il pull al login/avvio
                musicRepository.syncBidirectional()
                
                val lastPlayback = syncService.getLastPlayback()
                if (lastPlayback != null) {
                    val title = lastPlayback["title"] as? String ?: ""
                    val pos = (lastPlayback["positionMs"] as? Long) ?: 0L
                    syncInfo = "Sincronizzato e pronto. Ultimo brano: \"$title\""
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 120.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Text(
            text = "Profilo & Sincronizzazione",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(bottom = 24.dp)
        )

        // Impostazioni (Task 4): sempre visibile, anche non loggato
        OutlinedButton(
            onClick = onNavigateToSettings,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Settings, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Impostazioni")
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (currentUser != null) {
            // Profilo Utente Connesso
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = currentUser?.email ?: "Utente Muse",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CloudSync,
                    contentDescription = null,
                    tint = Color.Green,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Sincronizzazione Cloud Attiva",
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.Green)
                )
            }

            syncInfo?.let {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }


            var isSyncing by remember { mutableStateOf(false) }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onNavigateToStats,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFD700))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Le mie Statistiche (Aura Stats)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    coroutineScope.launch {
                        isSyncing = true
                        try {
                            musicRepository.syncBidirectional()
                            syncInfo = "Sincronizzazione completata (Preferiti, Playlist, Statistiche)."
                        } catch (e: Exception) {
                            syncInfo = "Errore durante la sincronizzazione."
                        } finally {
                            isSyncing = false
                        }
                    }
                },
                enabled = !isSyncing,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isSyncing) "Sincronizzazione..." else "Sincronizza Ora")
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    auth.signOut()
                    currentUser = null
                    syncInfo = null
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Default.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Disconnetti")
            }

        } else {
            // Login: email/password (Task 9, via [ProfileViewModel]) + Google (mantenuto)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Accedi a Muse",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Accedi con il tuo account Google per avere gli stessi preferiti e playlist della web su ogni dispositivo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Form email/password (Task 9)
                    OutlinedTextField(
                        value = emailDraft,
                        onValueChange = { emailDraft = it },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !authUi.isBusy
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = passwordDraft,
                        onValueChange = { passwordDraft = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !authUi.isBusy
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            if (registerMode) profileVm.emailRegister(emailDraft, passwordDraft)
                            else profileVm.emailLogin(emailDraft, passwordDraft)
                        },
                        enabled = !authUi.isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        if (authUi.isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(if (registerMode) "Registrati" else "Accedi")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (registerMode) "Hai già un account? Accedi" else "Registrazione",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { registerMode = !registerMode }
                        )
                        Text(
                            text = "Password dimenticata?",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { profileVm.forgotPassword(emailDraft) }
                        )
                    }

                    authUi.error?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }

                    if (authUi.isResetSent) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Ti abbiamo inviato una email di ripristino.", color = Color.Green, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = {
                            errorMessage = null
                            isSigningIn = true
                            val options = GoogleSignHelper.buildOptions(context)
                            val client = GoogleSignIn.getClient(context, options)
                            googleLauncher.launch(client.signInIntent)
                        },
                        enabled = !isSigningIn,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.5f),
                            disabledContentColor = Color.Black.copy(alpha = 0.5f)
                        )
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.Black,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Accedi con Google")
                    }

                    errorMessage?.let {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
            }
        }

        // Sezione Statistiche di Ascolto
        if (topPlayedTracks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "I tuoi brani più ascoltati",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            topPlayedTracks.forEachIndexed { index, track: com.muse.app.domain.model.Track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.width(24.dp)
                    )
                    MuseThumbnail(
                        url = track.thumbnailUrl,
                        contentDescription = track.title,
                        size = 48.dp
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
    }
}
