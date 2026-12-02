package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.VoxelSculptService
import com.example.app.configureAppCheck
import com.example.audio.VoxelSoundEngine
import com.example.data.IslandRepository
import com.example.model.CameraMode
import com.example.render.VoxelWorldCanvas
import com.example.render.VoxelWorldRenderer
import com.example.ui.AuthScreen
import com.example.ui.BottomExploreAndBuildDock
import com.example.ui.BuilderPhase
import com.example.ui.CharacterDialog
import com.example.ui.CreationInspectionCard
import com.example.ui.GeminIslandViewModel
import com.example.ui.TopIslandToolbar
import com.example.ui.UiState
import com.example.ui.WalkControlsOverlay
import com.example.ui.WorldToastBanner
import com.example.ui.signOutUser
import com.example.ui.theme.GeminIslandTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge and render Compose UI
        enableEdgeToEdge()
        setContent {
            GeminIslandTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName ?: "Explorer"
        key(uid) {
            GeminIslandScreen(
                currentUserId = uid,
                initialDisplayName = displayName
            )
        }
    }
}

@Composable
fun GeminIslandScreen(
    currentUserId: String,
    initialDisplayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: GeminIslandViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GeminIslandViewModel(
                    repository = IslandRepository(db),
                    sculptService = VoxelSculptService(),
                    soundEngine = VoxelSoundEngine(),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName
                )
            }
        }
    )

    val creationsState by viewModel.creationsState.collectAsStateWithLifecycle()
    val blocksState by viewModel.blocksState.collectAsStateWithLifecycle()
    val explorersState by viewModel.explorersState.collectAsStateWithLifecycle()
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()

    val cameraMode by viewModel.cameraMode.collectAsStateWithLifecycle()
    val compassYaw by viewModel.compassYaw.collectAsStateWithLifecycle()
    val builderPhase by viewModel.builderPhase.collectAsStateWithLifecycle()
    val spotX by viewModel.spotX.collectAsStateWithLifecycle()
    val spotZ by viewModel.spotZ.collectAsStateWithLifecycle()
    val promptText by viewModel.promptText.collectAsStateWithLifecycle()
    val selectedPhoto by viewModel.selectedPhoto.collectAsStateWithLifecycle()
    val formError by viewModel.formError.collectAsStateWithLifecycle()
    val selectedCreation by viewModel.selectedCreation.collectAsStateWithLifecycle()
    val readyCreation by viewModel.readyCreation.collectAsStateWithLifecycle()
    val selectedHotbarSlot by viewModel.selectedHotbarIndex.collectAsStateWithLifecycle()
    val sfxEnabled by viewModel.sfxEnabled.collectAsStateWithLifecycle()
    val walkTarget by viewModel.walkTarget.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val showCharacterDialog by viewModel.showCharacterDialog.collectAsStateWithLifecycle()

    val creations = (creationsState as? UiState.Success)?.data.orEmpty()
    val blocks = (blocksState as? UiState.Success)?.data.orEmpty()
    val explorers = (explorersState as? UiState.Success)?.data.orEmpty()
    val myProfile = (profileState as? UiState.Success)?.data
    val localAvatar = viewModel.effectiveAvatar()

    // Surface Firestore stream errors as toast if any occur
    val streamError = (creationsState as? UiState.Error)?.message
        ?: (blocksState as? UiState.Error)?.message
        ?: (explorersState as? UiState.Error)?.message

    val renderer = remember(currentUserId) {
        VoxelWorldRenderer(
            onCreationTapped = { tapped -> viewModel.selectCreation(tapped) },
            onSpotPicked = { x, z -> viewModel.onSpotPicked(x, z) },
            onCameraYawChanged = { yaw -> viewModel.updateCompassYaw(yaw) },
            onWalkTargetChanged = { hit -> viewModel.updateWalkTarget(hit) },
            onPlayerMoved = { x, y, z, yaw -> viewModel.syncExplorerPresence(x, y, z, yaw) }
        )
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = decodeScaledBitmap(context, uri, maxDimension = 768)
                if (bmp != null) {
                    viewModel.setSelectedPhoto(bmp)
                } else {
                    viewModel.showToast("Could not load selected photo")
                }
            }
        }
    }

    // Back handling for Walk Mode, Builder, or Creation inspection
    BackHandler(
        enabled = cameraMode == CameraMode.WALK ||
            builderPhase != BuilderPhase.COLLAPSED ||
            selectedCreation != null
    ) {
        when {
            selectedCreation != null -> viewModel.selectCreation(null)
            builderPhase == BuilderPhase.PICKING_SPOT -> viewModel.cancelPickSpot()
            builderPhase == BuilderPhase.COMPOSING -> viewModel.closeBuilder()
            cameraMode == CameraMode.WALK -> viewModel.setCameraMode(CameraMode.PAN)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 3D Sunlit Voxel World Canvas
        VoxelWorldCanvas(
            modifier = Modifier.fillMaxSize(),
            renderer = renderer,
            cameraMode = cameraMode,
            isPickingSpot = builderPhase == BuilderPhase.PICKING_SPOT,
            spotX = spotX,
            spotZ = spotZ,
            selectedCreationId = selectedCreation?.id,
            currentUserId = currentUserId,
            creations = creations,
            blocks = blocks,
            explorers = explorers,
            localAvatar = localAvatar
        )

        // Top Camera & Character Toolbar
        TopIslandToolbar(
            cameraMode = cameraMode,
            compassYaw = compassYaw,
            shirtColorHex = myProfile?.shirtColor ?: localAvatar.shirtColor,
            onlineCount = explorers.size.coerceAtLeast(1),
            onSelectMode = { mode -> viewModel.setCameraMode(mode) },
            onRecentre = { renderer.recentre() },
            onOpenCharacter = { viewModel.openCharacterDialog() },
            modifier = Modifier.align(Alignment.TopStart)
        )

        // Toast or Stream Error Banner
        WorldToastBanner(
            message = toastMessage ?: streamError,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 68.dp, start = 16.dp, end = 16.dp)
        )

        // Selected Creation Inspection Card
        val inspected = selectedCreation
        if (inspected != null && cameraMode != CameraMode.WALK) {
            CreationInspectionCard(
                creation = inspected,
                isOwner = inspected.userId == currentUserId,
                onFlyTo = {
                    renderer.flyTo(inspected.worldX.toFloat(), inspected.worldZ.toFloat())
                },
                onDelete = { viewModel.deleteCreation(inspected) },
                onDismiss = { viewModel.selectCreation(null) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp)
            )
        }

        // Bottom HUD: Walk Mode vs Explore & Build Mode
        if (cameraMode == CameraMode.WALK) {
            WalkControlsOverlay(
                selectedSlot = selectedHotbarSlot,
                sfxEnabled = sfxEnabled,
                canBreakTarget = walkTarget?.hitOwnBlock == true,
                onJoystickMove = { strafe, fwd -> renderer.setJoystickVector(strafe, fwd) },
                onSelectSlot = { idx -> viewModel.selectHotbarSlot(idx) },
                onPlaceBlock = { viewModel.placeBlockAtCrosshair() },
                onBreakBlock = { viewModel.breakBlockAtCrosshair() },
                onToggleSfx = { viewModel.toggleSfx() },
                onExitWalk = { viewModel.setCameraMode(CameraMode.PAN) }
            )
        } else {
            val myCreations = creations.filter { it.userId == currentUserId }
            BottomExploreAndBuildDock(
                builderPhase = builderPhase,
                promptText = promptText,
                selectedPhoto = selectedPhoto,
                formError = formError,
                readyCreationTitle = readyCreation?.title,
                hasOwnCreation = myCreations.isNotEmpty(),
                onAddClick = { viewModel.startPickSpot() },
                onCancelPickSpot = { viewModel.cancelPickSpot() },
                onMoveSpot = { viewModel.reopenMoveSpot() },
                onCloseBuilder = { viewModel.closeBuilder() },
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClearPhoto = { viewModel.setSelectedPhoto(null) },
                onPromptChange = { viewModel.updatePrompt(it) },
                onBuildClick = { viewModel.buildCreation() },
                onFlyToReady = {
                    val ready = readyCreation
                    if (ready != null) {
                        renderer.flyTo(ready.worldX.toFloat(), ready.worldZ.toFloat())
                        viewModel.selectCreation(ready)
                    }
                    viewModel.clearReadyBanner()
                },
                onLocateMine = {
                    val mine = myCreations.lastOrNull()
                    if (mine != null) {
                        renderer.flyTo(mine.worldX.toFloat(), mine.worldZ.toFloat())
                        viewModel.selectCreation(mine)
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (showCharacterDialog) {
            CharacterDialog(
                initialAvatar = localAvatar,
                onDismiss = { viewModel.closeCharacterDialog() },
                onSave = { name, shirt, skin, hair, hat ->
                    viewModel.saveCharacter(name, shirt, skin, hair, hat)
                },
                onSignOut = {
                    viewModel.closeCharacterDialog()
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope,
                        beforeSignOut = { viewModel.cleanupBeforeSignOut() }
                    )
                }
            )
        }
    }
}

private suspend fun decodeScaledBitmap(
    context: android.content.Context,
    uri: Uri,
    maxDimension: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
            val largest = max(raw.width, raw.height)
            if (largest <= maxDimension) {
                raw
            } else {
                val scale = maxDimension.toFloat() / largest.toFloat()
                val w = (raw.width * scale).toInt().coerceAtLeast(1)
                val h = (raw.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, w, h, true).also {
                    if (it != raw) raw.recycle()
                }
            }
        }
    }.getOrNull()
}
