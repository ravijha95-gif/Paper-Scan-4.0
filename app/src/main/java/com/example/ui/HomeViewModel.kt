package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.DocumentEntity
import com.example.data.DocumentPageEntity
import com.example.data.DocumentWithPages
import com.example.processor.Corners
import com.example.processor.DocumentProcessor
import com.example.processor.ManualAdjustments
import com.example.processor.PdfManager
import com.example.processor.PdfPageSize
import com.example.processor.PdfQuality
import com.example.sync.DriveAuthExpiredException
import com.example.sync.DriveSyncPreferences
import com.example.sync.DriveSyncSettings
import com.example.sync.GoogleDriveSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DriveSyncUiState(
    val isSyncing: Boolean = false,
    val completedItems: Int = 0,
    val totalItems: Int = 0,
    val progressMessage: String? = null,
    val errorMessage: String? = null,
    val needsReauth: Boolean = false
)

sealed interface AppScreen {
    object Home : AppScreen
    object DriveSync : AppScreen
    data class Camera(val isBatch: Boolean = false, val targetDocumentId: Long? = null) : AppScreen
    data class Crop(
        val originalImagePath: String,
        val targetDocumentId: Long? = null,
        val pageId: Long? = null,
        val isBatchRemaining: Boolean = false
    ) : AppScreen
    data class Enhance(
        val croppedBitmap: Bitmap,
        val originalImagePath: String,
        val targetDocumentId: Long? = null,
        val pageId: Long? = null,
        val corners: Corners,
        val isBatchRemaining: Boolean = false
    ) : AppScreen
    data class DocumentDetail(val documentId: Long) : AppScreen
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getDatabase(application)
    private val dao = db.documentDao()
    private val drivePrefs = DriveSyncPreferences(application)

    private val _driveSyncState = MutableStateFlow(DriveSyncUiState())
    val driveSyncState: StateFlow<DriveSyncUiState> = _driveSyncState.asStateFlow()

    val driveSettings: StateFlow<DriveSyncSettings> = drivePrefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DriveSyncSettings())

    val allDocumentsUnfiltered: StateFlow<List<DocumentEntity>> = dao.getAllDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            dao.resetStuckSyncingDocuments()
        }
    }

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Home)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeDocumentId = MutableStateFlow<Long?>(null)
    val activeDocumentId: StateFlow<Long?> = _activeDocumentId.asStateFlow()

    private val _activeDocumentWithPages = MutableStateFlow<DocumentWithPages?>(null)
    val activeDocumentWithPages: StateFlow<DocumentWithPages?> = _activeDocumentWithPages.asStateFlow()

    private val _batchQueue = MutableStateFlow<List<String>>(emptyList())
    val batchQueue: StateFlow<List<String>> = _batchQueue.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Filtered documents list based on search query
    val documents: StateFlow<List<DocumentEntity>> = dao.getAllDocuments()
        .combine(_searchQuery) { list, query ->
            if (query.isBlank()) list
            else list.filter { it.title.contains(query, ignoreCase = true) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
        if (screen is AppScreen.DocumentDetail) {
            _activeDocumentId.value = screen.documentId
            loadDocument(screen.documentId)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private var documentCollectJob: kotlinx.coroutines.Job? = null

    fun loadDocument(documentId: Long) {
        _activeDocumentId.value = documentId
        documentCollectJob?.cancel()
        documentCollectJob = viewModelScope.launch {
            dao.getDocumentWithPages(documentId).collect {
                _activeDocumentWithPages.value = it
            }
        }
    }

    /**
     * Called when Camera captures a new photo.
     * Normalizes EXIF orientation and aligns aspect ratio with the visible preview viewport
     * before proceeding to batch queue or perspective crop.
     */
    fun onPhotoCaptured(
        path: String,
        isBatch: Boolean,
        targetDocumentId: Long?,
        previewAspectRatio: Float? = null
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val normalizedPath = DocumentProcessor.normalizeCapturedImageFile(
                path = path,
                targetAspectRatio = previewAspectRatio
            )
            _isLoading.value = false
            if (isBatch) {
                _batchQueue.value = _batchQueue.value + normalizedPath
            } else {
                _currentScreen.value = AppScreen.Crop(
                    originalImagePath = normalizedPath,
                    targetDocumentId = targetDocumentId,
                    isBatchRemaining = false
                )
            }
        }
    }

    /**
     * Finish batch capturing and proceed to crop first queued page.
     */
    fun finishBatchCapturing(targetDocumentId: Long?) {
        val queue = _batchQueue.value
        if (queue.isNotEmpty()) {
            val first = queue.first()
            _batchQueue.value = queue.drop(1)
            _currentScreen.value = AppScreen.Crop(
                originalImagePath = first,
                targetDocumentId = targetDocumentId,
                isBatchRemaining = _batchQueue.value.isNotEmpty()
            )
        } else {
            _currentScreen.value = AppScreen.Home
        }
    }

    /**
     * Import multiple files or documents (PDFs, images) from device storage or system pickers.
     * Supports multi-page PDFs, JPEGs, PNGs, etc.
     */
    fun onFilesImported(uris: List<Uri>, targetDocumentId: Long? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isLoading.value = true
            val context = getApplication<Application>()
            val paths = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                for ((fileIdx, uri) in uris.withIndex()) {
                    val bitmaps = DocumentProcessor.loadBitmapsFromUri(context, uri)
                    for ((pageIdx, bmp) in bitmaps.withIndex()) {
                        val filename = "import_${System.currentTimeMillis()}_${fileIdx}_$pageIdx.jpg"
                        val path = DocumentProcessor.saveBitmapToFile(context, bmp, filename, quality = 98)
                        paths.add(path)
                        bmp.recycle()
                    }
                }
            }

            _isLoading.value = false
            if (paths.isNotEmpty()) {
                val first = paths.first()
                _batchQueue.value = paths.drop(1)
                _currentScreen.value = AppScreen.Crop(
                    originalImagePath = first,
                    targetDocumentId = targetDocumentId,
                    isBatchRemaining = _batchQueue.value.isNotEmpty()
                )
                _statusMessage.value = "Imported ${paths.size} page(s) successfully"
            } else {
                _statusMessage.value = "Unable to read the selected file(s). Please choose valid images or PDF documents."
            }
        }
    }

    /**
     * Import multiple images from Android Photo Picker (delegates to unified onFilesImported).
     */
    fun onPhotosImported(uris: List<Uri>, targetDocumentId: Long? = null) {
        onFilesImported(uris, targetDocumentId)
    }

    /**
     * Create and import a sample invoice document for testing/instant preview.
     */
    fun importSampleDocument(targetDocumentId: Long? = null) {
        viewModelScope.launch {
            _isLoading.value = true
            val context = getApplication<Application>()
            val sampleBmp = DocumentProcessor.createSampleDocumentBitmap()
            val filename = "sample_${System.currentTimeMillis()}.jpg"
            val path = DocumentProcessor.saveBitmapToFile(context, sampleBmp, filename, quality = 98)
            sampleBmp.recycle()

            _isLoading.value = false
            _currentScreen.value = AppScreen.Crop(
                originalImagePath = path,
                targetDocumentId = targetDocumentId,
                isBatchRemaining = false
            )
        }
    }

    /**
     * Perspective crop completed, move to Enhance filter screen.
     */
    fun onCropCompleted(
        originalPath: String,
        corners: Corners,
        targetDocumentId: Long?,
        pageId: Long?,
        isBatchRemaining: Boolean
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val originalBmp = DocumentProcessor.loadBitmapFromFile(originalPath)
                if (originalBmp != null) {
                    val warped = withContext(Dispatchers.Default) {
                        DocumentProcessor.warpPerspective(originalBmp, corners)
                    }
                    originalBmp.recycle()
                    _isLoading.value = false
                    _currentScreen.value = AppScreen.Enhance(
                        croppedBitmap = warped,
                        originalImagePath = originalPath,
                        targetDocumentId = targetDocumentId,
                        pageId = pageId,
                        corners = corners,
                        isBatchRemaining = isBatchRemaining
                    )
                } else {
                    _isLoading.value = false
                    _statusMessage.value = "Failed to load image for perspective crop"
                }
            } catch (e: Exception) {
                _isLoading.value = false
                _statusMessage.value = "Error processing crop: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    /**
     * Enhancement completed, save page to database and either proceed to next batch item or open DocumentDetail.
     */
    fun onEnhanceCompleted(
        baseCroppedBitmap: Bitmap,
        originalPath: String,
        filterMode: String,
        brightness: Float,
        contrast: Float,
        rotationDegrees: Int,
        corners: Corners,
        targetDocumentId: Long?,
        pageId: Long?,
        manual: ManualAdjustments = ManualAdjustments(lightness = brightness, contrast = contrast)
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            val context = getApplication<Application>()

            val processedBmp = withContext(Dispatchers.Default) {
                DocumentProcessor.applyEnhancements(
                    source = baseCroppedBitmap,
                    filterMode = filterMode,
                    brightness = brightness,
                    contrast = contrast,
                    rotationDegrees = rotationDegrees,
                    manual = manual
                )
            }

            val processedFilename = "page_${System.currentTimeMillis()}.jpg"
            val processedPath = DocumentProcessor.saveBitmapToFile(context, processedBmp, processedFilename, quality = 98)
            processedBmp.recycle()

            val docId = if (targetDocumentId != null && targetDocumentId > 0) {
                targetDocumentId
            } else {
                // Create a new Document
                val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                val newDoc = DocumentEntity(
                    title = "Scan ${timeFormat.format(Date())}",
                    pageCount = 1,
                    coverImagePath = processedPath
                )
                dao.insertDocument(newDoc)
            }

            if (pageId != null && pageId > 0) {
                // Updating existing page
                val updatedPage = DocumentPageEntity(
                    id = pageId,
                    documentId = docId,
                    pageIndex = 0, // will retain index
                    originalImagePath = originalPath,
                    processedImagePath = processedPath,
                    filterMode = filterMode,
                    brightness = brightness,
                    contrast = contrast,
                    rotationDegrees = rotationDegrees,
                    cropCorners = corners.toNormalizedString()
                )
                dao.updatePage(updatedPage)
            } else {
                // Inserting new page into document
                val existingPages = dao.getPagesForDocument(docId)
                val newPage = DocumentPageEntity(
                    documentId = docId,
                    pageIndex = existingPages.size,
                    originalImagePath = originalPath,
                    processedImagePath = processedPath,
                    filterMode = filterMode,
                    brightness = brightness,
                    contrast = contrast,
                    rotationDegrees = rotationDegrees,
                    cropCorners = corners.toNormalizedString()
                )
                dao.insertPage(newPage)
                dao.updateDocumentMeta(docId, existingPages.size + 1, processedPath)
            }

            _isLoading.value = false

            // Check if more items in batch queue
            val queue = _batchQueue.value
            if (queue.isNotEmpty()) {
                val next = queue.first()
                _batchQueue.value = queue.drop(1)
                _currentScreen.value = AppScreen.Crop(
                    originalImagePath = next,
                    targetDocumentId = docId,
                    isBatchRemaining = _batchQueue.value.isNotEmpty()
                )
            } else {
                _activeDocumentId.value = docId
                loadDocument(docId)
                _currentScreen.value = AppScreen.DocumentDetail(docId)
                triggerAutoSyncIfEnabled(docId)
            }
        }
    }

    /**
     * Reorders an item in the batch capture queue.
     */
    fun reorderBatchQueue(fromIndex: Int, toIndex: Int) {
        val current = _batchQueue.value.toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices) {
            val item = current.removeAt(fromIndex)
            current.add(toIndex, item)
            _batchQueue.value = current
        }
    }

    /**
     * Removes an item from the batch capture queue.
     */
    fun removeBatchItem(index: Int) {
        val current = _batchQueue.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            _batchQueue.value = current
        }
    }

    /**
     * Reorders pages of a saved document and preserves the new order in database.
     */
    fun reorderDocumentPages(documentId: Long, newOrder: List<DocumentPageEntity>) {
        viewModelScope.launch {
            _isLoading.value = true
            newOrder.forEachIndexed { index, page ->
                dao.updatePage(page.copy(pageIndex = index))
            }
            val cover = newOrder.firstOrNull()?.processedImagePath ?: ""
            dao.updateDocumentMeta(documentId, newOrder.size, cover)
            loadDocument(documentId)
            _isLoading.value = false
            triggerAutoSyncIfEnabled(documentId)
        }
    }

    /**
     * Saves all document page JPEGs to the device gallery.
     */
    suspend fun saveJpegsToGallery(document: DocumentEntity, pages: List<DocumentPageEntity>): Int = withContext(Dispatchers.IO) {
        val context = getApplication<Application>()
        val files = pages.sortedBy { it.pageIndex }.map { File(it.processedImagePath) }
        PdfManager.saveJpegsToGallery(context, files, document.title)
    }

    /**
     * Rotate an existing page 90 degrees clockwise and update file & database.
     */
    fun rotatePage(page: DocumentPageEntity) {
        viewModelScope.launch {
            _isLoading.value = true
            val context = getApplication<Application>()
            val currentBmp = DocumentProcessor.loadBitmapFromFile(page.processedImagePath)
            if (currentBmp != null) {
                val newRotation = (page.rotationDegrees + 90) % 360
                val rotatedBmp = DocumentProcessor.applyEnhancements(
                    source = currentBmp,
                    filterMode = "ORIGINAL",
                    rotationDegrees = 90
                )
                currentBmp.recycle()

                val newFilename = "page_rot_${System.currentTimeMillis()}.jpg"
                val newPath = DocumentProcessor.saveBitmapToFile(context, rotatedBmp, newFilename)
                rotatedBmp.recycle()

                val updated = page.copy(
                    processedImagePath = newPath,
                    rotationDegrees = newRotation
                )
                dao.updatePage(updated)
                triggerAutoSyncIfEnabled(page.documentId)
            }
            _isLoading.value = false
        }
    }

    /**
     * Move page left or right in order.
     */
    fun movePage(documentId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            val pages = dao.getPagesForDocument(documentId).toMutableList()
            if (fromIndex in pages.indices && toIndex in pages.indices) {
                val moved = pages.removeAt(fromIndex)
                pages.add(toIndex, moved)
                pages.forEachIndexed { index, p ->
                    dao.updatePage(p.copy(pageIndex = index))
                }
                triggerAutoSyncIfEnabled(documentId)
            }
        }
    }

    /**
     * Delete an individual page from a document.
     */
    fun deletePage(documentId: Long, pageId: Long) {
        viewModelScope.launch {
            dao.deletePageById(pageId)
            val remainingPages = dao.getPagesForDocument(documentId).sortedBy { it.pageIndex }
            if (remainingPages.isEmpty()) {
                dao.deleteDocumentById(documentId)
                _currentScreen.value = AppScreen.Home
            } else {
                remainingPages.forEachIndexed { index, remainingPage ->
                    if (remainingPage.pageIndex != index) {
                        dao.updatePage(remainingPage.copy(pageIndex = index))
                    }
                }
                val cover = remainingPages.first().processedImagePath
                dao.updateDocumentMeta(documentId, remainingPages.size, cover)
                triggerAutoSyncIfEnabled(documentId)
            }
        }
    }

    fun renameDocument(documentId: Long, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            dao.renameDocument(documentId, newTitle.trim())
            triggerAutoSyncIfEnabled(documentId)
        }
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            dao.deleteDocumentById(documentId)
            if (_activeDocumentId.value == documentId) {
                _activeDocumentId.value = null
                _currentScreen.value = AppScreen.Home
            }
        }
    }

    /**
     * Delete multiple selected document threads at once.
     */
    fun deleteMultipleDocuments(documentIds: List<Long>) {
        if (documentIds.isEmpty()) return
        viewModelScope.launch {
            documentIds.forEach { id ->
                dao.deleteDocumentById(id)
            }
            if (_activeDocumentId.value in documentIds) {
                _activeDocumentId.value = null
                _currentScreen.value = AppScreen.Home
            }
            _statusMessage.value = "Deleted ${documentIds.size} document(s)"
        }
    }

    /**
     * Generates PDF and returns the File for sharing or local saving.
     */
    suspend fun exportPdf(
        document: DocumentEntity,
        pages: List<DocumentPageEntity>,
        pageSize: PdfPageSize,
        quality: PdfQuality,
        customScaleFactor: Float = 1.0f
    ): File? = withContext(Dispatchers.IO) {
        try {
            val context = getApplication<Application>()
            val paths = pages.sortedBy { it.pageIndex }.map { it.processedImagePath }
            PdfManager.generatePdf(context, paths, document.title, pageSize, quality, customScaleFactor)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Generates a single-page PDF for a specific page from a document/PDF batch.
     */
    suspend fun exportSinglePagePdf(
        document: DocumentEntity,
        page: DocumentPageEntity,
        pageNumber: Int,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.HIGH,
        customScaleFactor: Float = 1.0f
    ): File? = withContext(Dispatchers.IO) {
        try {
            val context = getApplication<Application>()
            PdfManager.generatePdf(
                context = context,
                pageImagePaths = listOf(page.processedImagePath),
                documentTitle = "${document.title}_Page_$pageNumber",
                pageSize = pageSize,
                quality = quality,
                customScaleFactor = customScaleFactor
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Generates a separate PDF containing any chosen subset of pages from a document thread.
     * [selectedPageNumbers] are 1-based page numbers matching the document order.
     */
    suspend fun exportSelectedPagesPdf(
        document: DocumentEntity,
        selectedPages: List<DocumentPageEntity>,
        selectedPageNumbers: List<Int>,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.HIGH,
        customScaleFactor: Float = 1.0f
    ): File? = withContext(Dispatchers.IO) {
        try {
            if (selectedPages.isEmpty()) return@withContext null
            val context = getApplication<Application>()
            val paths = selectedPages.sortedBy { it.pageIndex }.map { it.processedImagePath }
            val suffix = PdfManager.formatPageSelectionSuffix(selectedPageNumbers)
            PdfManager.generatePdf(
                context = context,
                pageImagePaths = paths,
                documentTitle = "${document.title}_$suffix",
                pageSize = pageSize,
                quality = quality,
                customScaleFactor = customScaleFactor
            )
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Compiles multiple document threads together into a single combined PDF.
     */
    suspend fun exportMultipleDocumentsPdf(
        documentIds: List<Long>,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.HIGH,
        customScaleFactor: Float = 1.0f
    ): File? = withContext(Dispatchers.IO) {
        try {
            val context = getApplication<Application>()
            val allPaths = mutableListOf<String>()
            for (id in documentIds) {
                val pages = dao.getPagesForDocument(id).sortedBy { it.pageIndex }
                allPaths.addAll(pages.map { it.processedImagePath })
            }
            if (allPaths.isEmpty()) return@withContext null
            val timeFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
            val title = "Batch_Scans_${timeFormat.format(Date())}"
            PdfManager.generatePdf(context, allPaths, title, pageSize, quality, customScaleFactor)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Collects all page image files across multiple selected document threads.
     */
    suspend fun getAllImageFilesForDocuments(documentIds: List<Long>): List<File> = withContext(Dispatchers.IO) {
        val files = mutableListOf<File>()
        for (id in documentIds) {
            val pages = dao.getPagesForDocument(id).sortedBy { it.pageIndex }
            for (page in pages) {
                val f = File(page.processedImagePath)
                if (f.exists()) files.add(f)
            }
        }
        files
    }

    // =========================================================================
    // Google Drive Sync Actions (OAuth via Play Services AuthorizationClient)
    // =========================================================================

    fun setDriveAutoSync(enabled: Boolean) {
        viewModelScope.launch {
            drivePrefs.setAutoSyncEnabled(enabled)
        }
    }

    fun setDriveWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            drivePrefs.setWifiOnly(wifiOnly)
        }
    }

    fun setDriveUploadQuality(quality: PdfQuality) {
        viewModelScope.launch {
            drivePrefs.setUploadQuality(quality.name)
        }
    }

    suspend fun completeDriveConnection(accessToken: String) {
        val context = getApplication<Application>()
        try {
            val profile = GoogleDriveSyncManager.fetchUserInfo(accessToken)
            drivePrefs.saveConnectedAccount(profile.email, profile.name)
            val currentSettings = drivePrefs.settingsFlow.first()
            val folderId = GoogleDriveSyncManager.ensurePaperScanFolder(
                accessToken = accessToken,
                existingFolderId = currentSettings.driveFolderId
            )
            drivePrefs.saveDriveFolderId(folderId)
            _driveSyncState.value = DriveSyncUiState()
            _statusMessage.value = "Connected to Google Drive"
        } catch (e: DriveAuthExpiredException) {
            GoogleDriveSyncManager.clearInvalidToken(context, accessToken)
            _driveSyncState.value = DriveSyncUiState(errorMessage = e.message, needsReauth = true)
        } catch (e: Exception) {
            // Still record account connection even if folder creation waits until first sync
            _driveSyncState.value = DriveSyncUiState(errorMessage = e.message ?: "Unable to finish Drive setup")
        }
    }

    fun disconnectGoogleDrive() {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val email = drivePrefs.settingsFlow.first().accountEmail
            GoogleDriveSyncManager.revokeGoogleAccess(context, email)
            drivePrefs.clearConnection()
            dao.clearAllSyncMetadata()
            _driveSyncState.value = DriveSyncUiState()
            _statusMessage.value = "Disconnected from Google Drive"
        }
    }

    fun triggerAutoSyncIfEnabled(documentId: Long) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            val settings = drivePrefs.settingsFlow.first()
            if (!settings.isConnected || !settings.autoSyncEnabled) return@launch
            if (!GoogleDriveSyncManager.isNetworkAvailable(context)) return@launch
            if (settings.wifiOnly && !GoogleDriveSyncManager.isOnWifi(context)) return@launch
            try {
                val authResult = GoogleDriveSyncManager.authorizeSilentlyOrPromptResult(context)
                if (!authResult.hasResolution() && !authResult.accessToken.isNullOrBlank()) {
                    syncSingleDocumentWithToken(documentId, authResult.accessToken!!)
                }
            } catch (_: Throwable) {
                // Silent skip on background auto-sync; user can retry from Google Drive Sync screen
            }
        }
    }

    fun syncSingleDocumentWithToken(
        documentId: Long,
        accessToken: String,
        allowMobileDataOverride: Boolean = false
    ) {
        viewModelScope.launch {
            val doc = dao.getDocumentById(documentId) ?: return@launch
            syncDocumentsInternal(listOf(doc), accessToken, allowMobileDataOverride)
        }
    }

    fun syncAllDocumentsWithToken(
        accessToken: String,
        allowMobileDataOverride: Boolean = false
    ) {
        viewModelScope.launch {
            val docs = dao.getAllDocumentsList()
            if (docs.isEmpty()) {
                _statusMessage.value = "No documents to sync"
                return@launch
            }
            syncDocumentsInternal(docs, accessToken, allowMobileDataOverride)
        }
    }

    private suspend fun syncDocumentsInternal(
        documentsToSync: List<DocumentEntity>,
        accessToken: String,
        allowMobileDataOverride: Boolean = false
    ) {
        val context = getApplication<Application>()
        val settings = drivePrefs.settingsFlow.first()
        if (!GoogleDriveSyncManager.isNetworkAvailable(context)) {
            _driveSyncState.value = DriveSyncUiState(errorMessage = "No internet connection available.")
            return
        }
        if (settings.wifiOnly && !allowMobileDataOverride && !GoogleDriveSyncManager.isOnWifi(context)) {
            _driveSyncState.value = DriveSyncUiState(
                errorMessage = "Wi-Fi Only is enabled. Connect to Wi-Fi, turn off Wi-Fi Only, or tap Sync to use mobile data."
            )
            return
        }
        if (_driveSyncState.value.isSyncing) return

        val quality = PdfQuality.entries.firstOrNull { it.name == settings.uploadQualityName } ?: PdfQuality.REGULAR
        val total = documentsToSync.size
        var completed = 0
        var failureCount = 0

        _driveSyncState.value = DriveSyncUiState(
            isSyncing = true,
            completedItems = 0,
            totalItems = total,
            progressMessage = "Preparing Google Drive folder…"
        )

        try {
            val folderId = GoogleDriveSyncManager.ensurePaperScanFolder(
                accessToken = accessToken,
                existingFolderId = settings.driveFolderId
            )
            drivePrefs.saveDriveFolderId(folderId)

            for (doc in documentsToSync) {
                _driveSyncState.value = DriveSyncUiState(
                    isSyncing = true,
                    completedItems = completed,
                    totalItems = total,
                    progressMessage = "Syncing \"${doc.title}\" (${completed + 1} of $total)…"
                )
                dao.updateDocumentSyncStatus(doc.id, "SYNCING")
                try {
                    val pages = dao.getPagesForDocument(doc.id).sortedBy { it.pageIndex }
                    if (pages.isEmpty()) {
                        dao.updateDocumentSyncStatus(doc.id, "NOT_SYNCED")
                        completed++
                        continue
                    }
                    val pdfFile = withContext(Dispatchers.IO) {
                        PdfManager.generatePdf(
                            context = context,
                            pageImagePaths = pages.map { it.processedImagePath },
                            documentTitle = doc.title,
                            pageSize = PdfPageSize.A4,
                            quality = quality
                        )
                    }
                    val driveId = GoogleDriveSyncManager.uploadOrUpdateDocumentPdf(
                        accessToken = accessToken,
                        folderId = folderId,
                        existingDriveFileId = doc.driveFileId,
                        documentTitle = doc.title,
                        pdfFile = pdfFile
                    )
                    // Clean up temporary export PDF after upload to save device storage
                    withContext(Dispatchers.IO) {
                        try {
                            pdfFile.delete()
                        } catch (_: Exception) {}
                    }
                    val now = System.currentTimeMillis()
                    dao.updateDocumentSyncState(
                        documentId = doc.id,
                        driveFileId = driveId,
                        lastSyncedAt = now,
                        syncStatus = "SYNCED"
                    )
                    completed++
                } catch (authErr: DriveAuthExpiredException) {
                    dao.updateDocumentSyncStatus(doc.id, "ERROR")
                    throw authErr
                } catch (_: Exception) {
                    failureCount++
                    dao.updateDocumentSyncStatus(doc.id, "ERROR")
                    completed++
                }
            }

            drivePrefs.setLastSyncTime(System.currentTimeMillis())
            if (failureCount == 0) {
                _driveSyncState.value = DriveSyncUiState()
                _statusMessage.value = "Synced $total document${if (total == 1) "" else "s"} to Google Drive"
            } else {
                _driveSyncState.value = DriveSyncUiState(
                    errorMessage = "$failureCount of $total document(s) failed to sync. Please retry."
                )
            }
        } catch (authErr: DriveAuthExpiredException) {
            GoogleDriveSyncManager.clearInvalidToken(context, accessToken)
            _driveSyncState.value = DriveSyncUiState(
                errorMessage = authErr.message ?: "Google session expired. Please reconnect.",
                needsReauth = true
            )
        } catch (e: Exception) {
            _driveSyncState.value = DriveSyncUiState(
                errorMessage = e.message ?: "Google Drive sync failed. Please try again."
            )
        }
    }
}
