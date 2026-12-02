package com.example.ui

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.VoxelSculptService
import com.example.audio.VoxelSoundEngine
import com.example.data.IslandRepository
import com.example.model.BlockType
import com.example.model.CameraMode
import com.example.model.HatStyle
import com.example.model.IslandBlock
import com.example.model.IslandCreation
import com.example.model.IslandExplorer
import com.example.model.UserProfile
import com.example.render.RaycastBlockTarget
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class BuilderPhase {
    COLLAPSED,
    PICKING_SPOT,
    COMPOSING,
    BUILDING,
    READY
}

class GeminIslandViewModel(
    private val repository: IslandRepository,
    private val sculptService: VoxelSculptService,
    val soundEngine: VoxelSoundEngine,
    val currentUserId: String,
    initialDisplayName: String
) : ViewModel() {

    private val defaultDisplayName = initialDisplayName.trim().take(30).ifEmpty { "Explorer" }

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null) {
                soundEngine.enabled = profile.sfxEnabled
            }
            UiState.Success(profile)
        }
        .catch { error -> emit(mapFlowError("user profile", error)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val creationsState: StateFlow<UiState<List<IslandCreation>>> = repository.observeCreations(currentUserId)
        .map<List<IslandCreation>, UiState<List<IslandCreation>>> { UiState.Success(it) }
        .catch { error -> emit(mapFlowError("island creations", error)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val blocksState: StateFlow<UiState<List<IslandBlock>>> = repository.observeBlocks(currentUserId)
        .map<List<IslandBlock>, UiState<List<IslandBlock>>> { UiState.Success(it) }
        .catch { error -> emit(mapFlowError("island blocks", error)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    val explorersState: StateFlow<UiState<List<IslandExplorer>>> = repository.observeExplorers(currentUserId)
        .map<List<IslandExplorer>, UiState<List<IslandExplorer>>> { UiState.Success(it) }
        .catch { error -> emit(mapFlowError("explorers", error)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val _cameraMode = MutableStateFlow(CameraMode.PAN)
    val cameraMode: StateFlow<CameraMode> = _cameraMode.asStateFlow()

    private val _compassYaw = MutableStateFlow(35f)
    val compassYaw: StateFlow<Float> = _compassYaw.asStateFlow()

    private val _builderPhase = MutableStateFlow(BuilderPhase.COLLAPSED)
    val builderPhase: StateFlow<BuilderPhase> = _builderPhase.asStateFlow()

    private val _spotX = MutableStateFlow(0f)
    val spotX: StateFlow<Float> = _spotX.asStateFlow()

    private val _spotZ = MutableStateFlow(0f)
    val spotZ: StateFlow<Float> = _spotZ.asStateFlow()

    private val _promptText = MutableStateFlow("")
    val promptText: StateFlow<String> = _promptText.asStateFlow()

    private val _selectedPhoto = MutableStateFlow<Bitmap?>(null)
    val selectedPhoto: StateFlow<Bitmap?> = _selectedPhoto.asStateFlow()

    private val _formError = MutableStateFlow<String?>(null)
    val formError: StateFlow<String?> = _formError.asStateFlow()

    private val _selectedCreation = MutableStateFlow<IslandCreation?>(null)
    val selectedCreation: StateFlow<IslandCreation?> = _selectedCreation.asStateFlow()

    private val _readyCreation = MutableStateFlow<IslandCreation?>(null)
    val readyCreation: StateFlow<IslandCreation?> = _readyCreation.asStateFlow()

    private val _selectedHotbarIndex = MutableStateFlow(0)
    val selectedHotbarIndex: StateFlow<Int> = _selectedHotbarIndex.asStateFlow()

    private val _sfxEnabled = MutableStateFlow(true)
    val sfxEnabled: StateFlow<Boolean> = _sfxEnabled.asStateFlow()

    private val _walkTarget = MutableStateFlow<RaycastBlockTarget?>(null)
    val walkTarget: StateFlow<RaycastBlockTarget?> = _walkTarget.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _showCharacterDialog = MutableStateFlow(false)
    val showCharacterDialog: StateFlow<Boolean> = _showCharacterDialog.asStateFlow()

    private var lastPosX = 0f
    private var lastPosY = 0.5f
    private var lastPosZ = 6f
    private var lastYaw = 0f
    private var profileBootstrapped = false

    init {
        viewModelScope.launch {
            userProfileState.collect { state ->
                if (state is UiState.Success) {
                    val p = state.data
                    if (p != null) {
                        _sfxEnabled.value = p.sfxEnabled
                        soundEngine.enabled = p.sfxEnabled
                    } else if (!profileBootstrapped) {
                        profileBootstrapped = true
                        repository.saveUserProfile(
                            userId = currentUserId,
                            displayName = defaultDisplayName,
                            shirtColor = "#1E8E5A",
                            skinColor = "#F1C27D",
                            hairColor = "#3B2F2F",
                            hatStyle = HatStyle.CAP.key,
                            sfxEnabled = true
                        )
                    }
                }
            }
        }
    }

    fun effectiveAvatar(): IslandExplorer {
        val p = (userProfileState.value as? UiState.Success)?.data
        return IslandExplorer(
            id = currentUserId,
            userId = currentUserId,
            visibility = "public",
            displayName = p?.displayName ?: defaultDisplayName,
            posX = lastPosX.toDouble(),
            posY = lastPosY.toDouble(),
            posZ = lastPosZ.toDouble(),
            yaw = lastYaw.toDouble(),
            shirtColor = p?.shirtColor ?: "#1E8E5A",
            skinColor = p?.skinColor ?: "#F1C27D",
            hairColor = p?.hairColor ?: "#3B2F2F",
            hatStyle = p?.hatStyle ?: HatStyle.CAP.key
        )
    }

    fun setCameraMode(mode: CameraMode) {
        _cameraMode.value = mode
        if (mode == CameraMode.WALK && _builderPhase.value == BuilderPhase.PICKING_SPOT) {
            _builderPhase.value = BuilderPhase.COLLAPSED
        }
        soundEngine.playTap()
    }

    fun updateCompassYaw(yaw: Float) {
        _compassYaw.value = yaw
    }

    fun updateWalkTarget(target: RaycastBlockTarget?) {
        _walkTarget.value = target
    }

    fun syncExplorerPresence(x: Float, y: Float, z: Float, yaw: Float) {
        lastPosX = x
        lastPosY = y
        lastPosZ = z
        lastYaw = yaw
        val avatar = effectiveAvatar()
        viewModelScope.launch {
            repository.upsertExplorerPresence(
                userId = currentUserId,
                displayName = avatar.displayName,
                posX = x.toDouble(),
                posY = y.toDouble(),
                posZ = z.toDouble(),
                yaw = yaw.toDouble(),
                shirtColor = avatar.shirtColor,
                skinColor = avatar.skinColor,
                hairColor = avatar.hairColor,
                hatStyle = avatar.hatStyle
            )
        }
    }

    fun startPickSpot() {
        _selectedCreation.value = null
        if (_cameraMode.value == CameraMode.WALK) {
            _cameraMode.value = CameraMode.PAN
        }
        _builderPhase.value = BuilderPhase.PICKING_SPOT
        _formError.value = null
        soundEngine.playTap()
    }

    fun cancelPickSpot() {
        _builderPhase.value = BuilderPhase.COLLAPSED
        soundEngine.playTap()
    }

    fun onSpotPicked(x: Float, z: Float) {
        _spotX.value = x
        _spotZ.value = z
        _builderPhase.value = BuilderPhase.COMPOSING
        soundEngine.playTap()
    }

    fun reopenMoveSpot() {
        _builderPhase.value = BuilderPhase.PICKING_SPOT
        soundEngine.playTap()
    }

    fun closeBuilder() {
        _builderPhase.value = BuilderPhase.COLLAPSED
        _formError.value = null
        soundEngine.playTap()
    }

    fun updatePrompt(value: String) {
        _promptText.value = value.take(480)
        _formError.value = null
    }

    fun setSelectedPhoto(bitmap: Bitmap?) {
        _selectedPhoto.value = bitmap
        _formError.value = null
    }

    fun selectCreation(creation: IslandCreation?) {
        _selectedCreation.value = creation
        if (creation != null) {
            soundEngine.playTap()
        }
    }

    fun buildCreation() {
        val prompt = _promptText.value.trim()
        val photo = _selectedPhoto.value
        if (prompt.isEmpty() && photo == null) {
            _formError.value = "Describe what to build or attach a photo."
            return
        }

        _formError.value = null
        _builderPhase.value = BuilderPhase.BUILDING
        val targetX = _spotX.value.toDouble()
        val targetZ = _spotZ.value.toDouble()
        val creatorName = effectiveAvatar().displayName

        viewModelScope.launch {
            val sculpted = sculptService.sculptCreation(prompt, photo)
            sculpted.onSuccess { result ->
                val saveRes = repository.createCreation(
                    creatorName = creatorName,
                    title = result.title,
                    prompt = prompt.ifEmpty { "Sculpted from photo" },
                    worldX = targetX,
                    worldZ = targetZ,
                    animStyle = result.animStyle.key,
                    statusText = result.statusText,
                    voxels = result.encodedVoxels
                )
                saveRes.onSuccess { createdId ->
                    soundEngine.playSculptReady()
                    _promptText.value = ""
                    _selectedPhoto.value = null
                    _readyCreation.value = IslandCreation(
                        id = createdId,
                        userId = currentUserId,
                        creatorName = creatorName,
                        title = result.title,
                        prompt = prompt,
                        worldX = targetX,
                        worldZ = targetZ,
                        animStyle = result.animStyle.key,
                        statusText = result.statusText,
                        voxels = result.encodedVoxels
                    )
                    _builderPhase.value = BuilderPhase.READY
                    showToast("${result.title} landed on the island!")
                }.onFailure { err ->
                    _builderPhase.value = BuilderPhase.COMPOSING
                    _formError.value = err.localizedMessage ?: "Failed to save creation."
                }
            }.onFailure { err ->
                _builderPhase.value = BuilderPhase.COMPOSING
                _formError.value = err.localizedMessage ?: "Gemini could not sculpt that creation."
            }
        }
    }

    fun clearReadyBanner() {
        _readyCreation.value = null
        _builderPhase.value = BuilderPhase.COLLAPSED
    }

    fun deleteCreation(creation: IslandCreation) {
        if (creation.userId != currentUserId) return
        viewModelScope.launch {
            repository.deleteCreation(creation.id)
                .onSuccess {
                    if (_selectedCreation.value?.id == creation.id) {
                        _selectedCreation.value = null
                    }
                    showToast("Removed ${creation.title}")
                }
                .onFailure { err ->
                    showToast(err.localizedMessage ?: "Could not delete creation")
                }
        }
    }

    fun selectHotbarSlot(index: Int) {
        _selectedHotbarIndex.value = index.coerceIn(0, BlockType.entries.lastIndex)
        soundEngine.playTap()
    }

    fun toggleSfx() {
        val next = !_sfxEnabled.value
        _sfxEnabled.value = next
        soundEngine.enabled = next
        if (next) soundEngine.playTap()
        val avatar = effectiveAvatar()
        viewModelScope.launch {
            repository.saveUserProfile(
                userId = currentUserId,
                displayName = avatar.displayName,
                shirtColor = avatar.shirtColor,
                skinColor = avatar.skinColor,
                hairColor = avatar.hairColor,
                hatStyle = avatar.hatStyle,
                sfxEnabled = next
            )
        }
    }

    fun placeBlockAtCrosshair() {
        val hit = _walkTarget.value ?: run {
            showToast("Aim at the ground or a block to place")
            return
        }
        val blockType = BlockType.entries[_selectedHotbarIndex.value]
        viewModelScope.launch {
            repository.placeBlock(hit.placeX, hit.placeY, hit.placeZ, blockType)
                .onSuccess {
                    soundEngine.playPlaceBlock()
                }
                .onFailure { err ->
                    showToast(err.localizedMessage ?: "Could not place block here")
                }
        }
    }

    fun breakBlockAtCrosshair() {
        val hit = _walkTarget.value
        val blockId = hit?.hitBlockId
        if (blockId == null) {
            showToast("Aim at a placed block to break")
            return
        }
        if (!hit.hitOwnBlock) {
            showToast("You can only break blocks you placed")
            return
        }
        viewModelScope.launch {
            repository.removeBlock(blockId)
                .onSuccess {
                    soundEngine.playBreakBlock()
                }
                .onFailure { err ->
                    showToast(err.localizedMessage ?: "Could not break block")
                }
        }
    }

    fun openCharacterDialog() {
        _showCharacterDialog.value = true
        soundEngine.playTap()
    }

    fun closeCharacterDialog() {
        _showCharacterDialog.value = false
    }

    fun saveCharacter(
        displayName: String,
        shirtColor: String,
        skinColor: String,
        hairColor: String,
        hatStyle: HatStyle
    ) {
        val cleanName = displayName.trim().take(30).ifEmpty { "Explorer" }
        val currentSfx = _sfxEnabled.value
        viewModelScope.launch {
            repository.saveUserProfile(
                userId = currentUserId,
                displayName = cleanName,
                shirtColor = shirtColor,
                skinColor = skinColor,
                hairColor = hairColor,
                hatStyle = hatStyle.key,
                sfxEnabled = currentSfx
            ).onSuccess {
                repository.upsertExplorerPresence(
                    userId = currentUserId,
                    displayName = cleanName,
                    posX = lastPosX.toDouble(),
                    posY = lastPosY.toDouble(),
                    posZ = lastPosZ.toDouble(),
                    yaw = lastYaw.toDouble(),
                    shirtColor = shirtColor,
                    skinColor = skinColor,
                    hairColor = hairColor,
                    hatStyle = hatStyle.key
                )
                _showCharacterDialog.value = false
                showToast("Explorer updated!")
            }.onFailure { err ->
                showToast(err.localizedMessage ?: "Failed to save avatar")
            }
        }
    }

    suspend fun cleanupBeforeSignOut() {
        repository.removeExplorerPresence(currentUserId)
    }

    fun showToast(message: String) {
        _toastMessage.value = message
        viewModelScope.launch {
            delay(3200L)
            if (_toastMessage.value == message) {
                _toastMessage.value = null
            }
        }
    }

    private fun <T> mapFlowError(label: String, error: Throwable): UiState<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $label", rootError)
        return UiState.Error(rootError.message ?: "Failed to observe $label")
    }

    private companion object {
        const val TAG = "GeminIslandVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
