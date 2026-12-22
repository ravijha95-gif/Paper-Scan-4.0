package com.example.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DocumentEntity
import com.example.data.DocumentPageEntity
import com.example.processor.PdfManager
import com.example.processor.PdfPageSize
import com.example.processor.PdfQuality
import com.example.ui.components.FullScreenZoomDialog
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DocumentDetailScreen(
    viewModel: HomeViewModel,
    documentId: Long,
    onBack: () -> Unit,
    onAddPageCamera: () -> Unit,
    onAdjustCrop: (page: DocumentPageEntity) -> Unit,
    onOpenDriveSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Ensure document and pages are actively loaded immediately upon opening
    LaunchedEffect(documentId) {
        viewModel.loadDocument(documentId)
    }

    val docWithPages by viewModel.activeDocumentWithPages.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    var activePageIndex by remember { mutableIntStateOf(0) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDocDialog by remember { mutableStateOf(false) }
    var pageToDelete by remember { mutableStateOf<DocumentPageEntity?>(null) }
    var showExportSheet by remember { mutableStateOf(false) }
    var openExportInSelectMode by remember { mutableStateOf(false) }
    var showReorderSheet by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showFullScreenZoom by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var zoomOffset by remember { mutableStateOf(Offset.Zero) }

    // Multi-page selection mode for sharing any subset of pages as a separate PDF or JPEGs
    var isPageSelectionMode by remember { mutableStateOf(false) }
    val selectedPageIds = remember { mutableStateListOf<Long>() }

    // Multi-photo picker launcher for adding pages from gallery
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onPhotosImported(uris, targetDocumentId = documentId)
        }
    }

    // Document/File picker launcher for adding PDF documents or files
    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onFilesImported(uris, targetDocumentId = documentId)
        }
    }

    val document = docWithPages?.document
    val pages = docWithPages?.pages?.sortedBy { it.pageIndex } ?: emptyList()

    // Remove any stale selected IDs if pages are deleted
    LaunchedEffect(pages) {
        val validIds = pages.map { it.id }.toSet()
        selectedPageIds.removeAll { it !in validIds }
        if (pages.size <= 1 && isPageSelectionMode) {
            isPageSelectionMode = false
            selectedPageIds.clear()
        }
    }

    // Intercept back press to exit multi-page selection mode before closing the document
    BackHandler(enabled = isPageSelectionMode) {
        isPageSelectionMode = false
        selectedPageIds.clear()
    }

    // Clamp activePageIndex to valid bounds
    val safePageIndex = if (pages.isNotEmpty()) activePageIndex.coerceIn(0, pages.size - 1) else 0
    val activePage = if (pages.isNotEmpty() && safePageIndex in pages.indices) pages[safePageIndex] else null

    fun exitSelectionMode() {
        isPageSelectionMode = false
        selectedPageIds.clear()
    }

    fun shareSelectedPagesAsPdf(
        selectedPages: List<DocumentPageEntity>,
        selectedPageNumbers: List<Int>,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.HIGH,
        scaleFactor: Float = 1.0f
    ) {
        val doc = document ?: return
        if (selectedPages.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.select_at_least_one_page), Toast.LENGTH_SHORT).show()
            return
        }
        val label = PdfManager.formatPageSelectionLabel(selectedPageNumbers)
        coroutineScope.launch {
            val pdfFile = viewModel.exportSelectedPagesPdf(
                document = doc,
                selectedPages = selectedPages,
                selectedPageNumbers = selectedPageNumbers,
                pageSize = pageSize,
                quality = quality,
                customScaleFactor = scaleFactor
            )
            if (pdfFile != null && pdfFile.exists()) {
                val shareIntent = PdfManager.createSharePdfIntent(
                    context,
                    pdfFile,
                    "${doc.title} - $label"
                )
                context.startActivity(Intent.createChooser(shareIntent, "Share $label as PDF"))
            } else {
                Toast.makeText(context, "Failed to compile PDF for $label", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun shareSelectedPagesAsJpegs(
        selectedPages: List<DocumentPageEntity>,
        selectedPageNumbers: List<Int>,
        scaleFactor: Float = 1.0f
    ) {
        val doc = document ?: return
        if (selectedPages.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.select_at_least_one_page), Toast.LENGTH_SHORT).show()
            return
        }
        coroutineScope.launch {
            val ordered = selectedPages.sortedBy { it.pageIndex }
            val files = ordered.map { File(it.processedImagePath) }.filter { it.exists() }
            if (files.isEmpty()) {
                Toast.makeText(context, "Selected image files not found", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val suffix = PdfManager.formatPageSelectionSuffix(selectedPageNumbers)
            val label = PdfManager.formatPageSelectionLabel(selectedPageNumbers)
            val targetFiles = if (scaleFactor < 0.98f) {
                PdfManager.exportResizedJpegs(context, files, "${doc.title}_$suffix", scaleFactor, 90)
            } else files
            val shareIntent = if (targetFiles.size == 1) {
                PdfManager.createShareImageIntent(context, targetFiles.first(), "${doc.title}_$suffix")
            } else {
                PdfManager.createShareMultipleImagesIntent(context, targetFiles, "${doc.title} - $label")
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share $label as JPEG${if (targetFiles.size == 1) "" else "s"}"))
        }
    }

    fun shareSinglePageAsPdf(
        page: DocumentPageEntity,
        pageIndex: Int,
        pageSize: PdfPageSize = PdfPageSize.A4,
        quality: PdfQuality = PdfQuality.HIGH,
        scaleFactor: Float = 1.0f
    ) {
        shareSelectedPagesAsPdf(
            selectedPages = listOf(page),
            selectedPageNumbers = listOf(pageIndex + 1),
            pageSize = pageSize,
            quality = quality,
            scaleFactor = scaleFactor
        )
    }

    fun shareSinglePageAsJpeg(
        page: DocumentPageEntity,
        pageIndex: Int,
        scaleFactor: Float = 1.0f
    ) {
        shareSelectedPagesAsJpegs(
            selectedPages = listOf(page),
            selectedPageNumbers = listOf(pageIndex + 1),
            scaleFactor = scaleFactor
        )
    }

    Scaffold(
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars),
        topBar = {
            if (isPageSelectionMode) {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.n_selected, selectedPageIds.size),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { exitSelectionMode() },
                            modifier = Modifier.testTag("exit_page_selection_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Exit page selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (selectedPageIds.size == pages.size) {
                                    selectedPageIds.clear()
                                } else {
                                    selectedPageIds.clear()
                                    selectedPageIds.addAll(pages.map { it.id })
                                }
                            },
                            modifier = Modifier.testTag("select_all_pages_button")
                        ) {
                            Icon(
                                if (selectedPageIds.size == pages.size) Icons.Default.Deselect else Icons.Default.SelectAll,
                                contentDescription = stringResource(
                                    if (selectedPageIds.size == pages.size) R.string.deselect_all else R.string.select_all
                                )
                            )
                        }

                        Button(
                            onClick = {
                                openExportInSelectMode = true
                                showExportSheet = true
                            },
                            enabled = selectedPageIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("share_selected_pages_top_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Share (${selectedPageIds.size})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
            TopAppBar(
                title = {
                    Column(
                        modifier = Modifier
                            .clickable { showRenameDialog = true }
                            .padding(vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = document?.title ?: "Document",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Rename",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (pages.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.page_n_of_m, safePageIndex + 1, pages.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Export & Share Button
                    Button(
                        onClick = {
                            openExportInSelectMode = false
                            showExportSheet = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("detail_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Export / Share",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // More Options Dropdown
                    Box {
                        IconButton(onClick = { showTopMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(
                            expanded = showTopMenu,
                            onDismissRequest = { showTopMenu = false }
                        ) {
                            if (pages.size > 1) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.select_pages_to_share)) },
                                    leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        selectedPageIds.clear()
                                        activePage?.let { selectedPageIds.add(it.id) }
                                        isPageSelectionMode = true
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.reorder_pages_title)) },
                                leadingIcon = { Icon(Icons.Default.Reorder, contentDescription = null) },
                                onClick = {
                                    showTopMenu = false
                                    showReorderSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rename_document)) },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    showTopMenu = false
                                    showRenameDialog = true
                                }
                            )
                            activePage?.let { page ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share_current_pdf)) },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        shareSinglePageAsPdf(page, safePageIndex)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.share_current_jpeg)) },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showTopMenu = false
                                        shareSinglePageAsJpeg(page, safePageIndex)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sync_to_drive)) },
                                leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                                onClick = {
                                    showTopMenu = false
                                    onOpenDriveSync()
                                },
                                modifier = Modifier.testTag("detail_sync_to_drive_menu_item")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete_document)) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showTopMenu = false
                                    showDeleteDocDialog = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Main Page Large Preview with Pinch-to-Zoom & Pan
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading && pages.isEmpty()) {
                    CircularProgressIndicator()
                } else if (activePage != null && File(activePage.processedImagePath).exists()) {
                    Card(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(safePageIndex) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    zoomScale = (zoomScale * zoom).coerceIn(1f, 5f)
                                    val maxOffsetX = 450f * (zoomScale - 1f)
                                    val maxOffsetY = 650f * (zoomScale - 1f)
                                    zoomOffset = if (zoomScale > 1.05f) {
                                        Offset(
                                            (zoomOffset.x + pan.x).coerceIn(-maxOffsetX, maxOffsetX),
                                            (zoomOffset.y + pan.y).coerceIn(-maxOffsetY, maxOffsetY)
                                        )
                                    } else Offset.Zero
                                }
                            }
                            .pointerInput(zoomScale) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (zoomScale > 1.1f) {
                                            zoomScale = 1f
                                            zoomOffset = Offset.Zero
                                        } else {
                                            zoomScale = 2.5f
                                        }
                                    }
                                )
                            },
                        shape = RoundedCornerShape(12.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = File(activePage.processedImagePath),
                                contentDescription = "Page ${safePageIndex + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = zoomOffset.x,
                                        translationY = zoomOffset.y
                                    )
                            )

                            // Quick Zoom Fullscreen Button overlay
                            IconButton(
                                onClick = { showFullScreenZoom = true },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                    .size(38.dp)
                                    .testTag("action_zoom_fullscreen_overlay")
                            ) {
                                Icon(
                                    Icons.Default.ZoomIn,
                                    contentDescription = "Zoom inspection",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            // Zoom level pill indicator & quick reset
                            if (zoomScale > 1.05f) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color.Black.copy(alpha = 0.7f),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                        .clickable {
                                            zoomScale = 1f
                                            zoomOffset = Offset.Zero
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${(zoomScale * 100).roundToInt()}%",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = "Reset zoom",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    CircularProgressIndicator()
                }
            }

            // Page Action Quick Bar (or Multi-Page Share Bar when selecting multiple pages)
            if (isPageSelectionMode) {
                val chosenPairs = pages.mapIndexedNotNull { idx, page ->
                    if (page.id in selectedPageIds) idx to page else null
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                shareSelectedPagesAsPdf(
                                    selectedPages = chosenPairs.map { it.second },
                                    selectedPageNumbers = chosenPairs.map { it.first + 1 }
                                )
                            },
                            enabled = chosenPairs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_share_selected_pdf_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "PDF (${chosenPairs.size})",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                shareSelectedPagesAsJpegs(
                                    selectedPages = chosenPairs.map { it.second },
                                    selectedPageNumbers = chosenPairs.map { it.first + 1 }
                                )
                            },
                            enabled = chosenPairs.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_share_selected_jpegs_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "JPEG${if (chosenPairs.size == 1) "" else "s"} (${chosenPairs.size})",
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        IconButton(
                            onClick = {
                                openExportInSelectMode = true
                                showExportSheet = true
                            },
                            enabled = chosenPairs.isNotEmpty(),
                            modifier = Modifier.testTag("quick_selected_export_options_button")
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = "Resize and export options",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            } else if (activePage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .align(Alignment.CenterHorizontally)
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Inspect Zoom
                        IconButton(
                            onClick = { showFullScreenZoom = true },
                            modifier = Modifier.testTag("action_zoom_page")
                        ) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom & Inspect")
                        }

                        // Select multiple pages to share
                        if (pages.size > 1) {
                            IconButton(
                                onClick = {
                                    selectedPageIds.clear()
                                    selectedPageIds.add(activePage.id)
                                    isPageSelectionMode = true
                                },
                                modifier = Modifier.testTag("action_select_pages")
                            ) {
                                Icon(Icons.Default.Checklist, contentDescription = stringResource(R.string.select_pages_to_share))
                            }
                        }

                        // Reorder all pages
                        IconButton(
                            onClick = { showReorderSheet = true },
                            modifier = Modifier.testTag("action_reorder_all_pages")
                        ) {
                            Icon(Icons.Default.Reorder, contentDescription = "Rearrange pages")
                        }

                        // Rotate active page 90 degrees
                        IconButton(
                            onClick = { viewModel.rotatePage(activePage) },
                            modifier = Modifier.testTag("action_rotate_page")
                        ) {
                            Icon(Icons.Default.RotateRight, contentDescription = "Rotate page")
                        }

                        // Re-crop / adjust corners
                        IconButton(
                            onClick = { onAdjustCrop(activePage) },
                            modifier = Modifier.testTag("action_crop_page")
                        ) {
                            Icon(Icons.Default.Crop, contentDescription = "Adjust crop")
                        }

                        // Export & Share quick action
                        IconButton(
                            onClick = {
                                openExportInSelectMode = false
                                showExportSheet = true
                            },
                            modifier = Modifier.testTag("action_quick_export")
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Export & Share",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        // Move page Left
                        IconButton(
                            onClick = {
                                if (safePageIndex > 0) {
                                    viewModel.movePage(documentId, safePageIndex, safePageIndex - 1)
                                    activePageIndex = safePageIndex - 1
                                }
                            },
                            enabled = safePageIndex > 0,
                            modifier = Modifier.testTag("action_move_left")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move left")
                        }

                        // Move page Right
                        IconButton(
                            onClick = {
                                if (safePageIndex < pages.size - 1) {
                                    viewModel.movePage(documentId, safePageIndex, safePageIndex + 1)
                                    activePageIndex = safePageIndex + 1
                                }
                            },
                            enabled = safePageIndex < pages.size - 1,
                            modifier = Modifier.testTag("action_move_right")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move right")
                        }

                        // Delete Page
                        IconButton(
                            onClick = { pageToDelete = activePage },
                            modifier = Modifier.testTag("action_delete_page")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete page", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Bottom Horizontal Page Thumbnails Carousel + Add Page Button
            Surface(
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                        val isActive = index == safePageIndex
                        val isChecked = page.id in selectedPageIds
                        var showThumbnailMenu by remember { mutableStateOf(false) }

                        Box {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .combinedClickable(
                                        onClick = {
                                            if (isPageSelectionMode) {
                                                if (isChecked) selectedPageIds.remove(page.id)
                                                else selectedPageIds.add(page.id)
                                                activePageIndex = index
                                            } else {
                                                activePageIndex = index
                                            }
                                        },
                                        onLongClick = {
                                            if (!isPageSelectionMode) {
                                                showThumbnailMenu = true
                                            }
                                        }
                                    )
                                    .testTag("thumbnail_item_$index")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp, 84.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFE2E8F0))
                                        .border(
                                            width = if ((isPageSelectionMode && isChecked) || (!isPageSelectionMode && isActive)) 3.dp else 1.dp,
                                            color = if ((isPageSelectionMode && isChecked) || (!isPageSelectionMode && isActive)) {
                                                MaterialTheme.colorScheme.primary
                                            } else Color.LightGray,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                ) {
                                    AsyncImage(
                                        model = File(page.processedImagePath),
                                        contentDescription = "Thumbnail ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    if (isPageSelectionMode && isChecked) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                        )
                                    }

                                    // Number Badge
                                    Surface(
                                        shape = CircleShape,
                                        color = if ((isPageSelectionMode && isChecked) || (!isPageSelectionMode && isActive)) {
                                            MaterialTheme.colorScheme.primary
                                        } else Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(4.dp)
                                            .size(18.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    if (isPageSelectionMode) {
                                        // Selection Checkbox Indicator
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isChecked) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .border(
                                                    width = 1.5.dp,
                                                    color = Color.White,
                                                    shape = CircleShape
                                                )
                                        ) {
                                            if (isChecked) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        // Quick More / Share / Delete Menu Trigger on thumbnail
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .clickable { showThumbnailMenu = true }
                                                .testTag("thumbnail_menu_button_$index")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    contentDescription = "Page ${index + 1} options",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = showThumbnailMenu,
                                onDismissRequest = { showThumbnailMenu = false }
                            ) {
                                if (pages.size > 1) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.select_multiple_pages)) },
                                        leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
                                        onClick = {
                                            showThumbnailMenu = false
                                            selectedPageIds.clear()
                                            selectedPageIds.add(page.id)
                                            isPageSelectionMode = true
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Share Page ${index + 1} as PDF") },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showThumbnailMenu = false
                                        shareSinglePageAsPdf(page, index)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share Page ${index + 1} as JPEG") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showThumbnailMenu = false
                                        shareSinglePageAsJpeg(page, index)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Page ${index + 1}") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showThumbnailMenu = false
                                        pageToDelete = page
                                    }
                                )
                            }
                        }
                    }

                    // Add Page via Camera or Gallery
                    item {
                        var showAddMenu by remember { mutableStateOf(false) }
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .size(64.dp, 84.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showAddMenu = true }
                                    .testTag("add_page_thumbnail_button")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = "Add Page",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Add",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showAddMenu,
                                onDismissRequest = { showAddMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Scan with Camera") },
                                    leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        onAddPageCamera()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import from Gallery") },
                                    leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Import PDF / Documents") },
                                    leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                    onClick = {
                                        showAddMenu = false
                                        documentPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Rearrange & Manage Pages Bottom Sheet
    if (showReorderSheet && document != null && pages.isNotEmpty()) {
        ReorderPagesBottomSheet(
            pages = pages,
            onDismiss = { showReorderSheet = false },
            onSaveOrder = { newOrder ->
                viewModel.reorderDocumentPages(documentId, newOrder)
                showReorderSheet = false
                activePageIndex = 0
            },
            onDeletePage = { page ->
                viewModel.deletePage(documentId, page.id)
                activePageIndex = 0
            },
            onSharePagePdf = { page, idx ->
                showReorderSheet = false
                shareSinglePageAsPdf(page, idx)
            },
            onSharePageJpeg = { page, idx ->
                showReorderSheet = false
                shareSinglePageAsJpeg(page, idx)
            }
        )
    }

    // Rename Document Dialog
    if (showRenameDialog && document != null) {
        var newTitle by remember { mutableStateOf(document.title) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(stringResource(R.string.rename_document)) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    singleLine = true,
                    label = { Text("Document Title") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_document_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameDocument(document.id, newTitle)
                        showRenameDialog = false
                    },
                    modifier = Modifier.testTag("save_rename_button")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Delete Entire Document Dialog
    if (showDeleteDocDialog && document != null) {
        AlertDialog(
            onDismissRequest = { showDeleteDocDialog = false },
            title = { Text(stringResource(R.string.delete_document)) },
            text = { Text("Are you sure you want to delete \"${document.title}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDocument(document.id)
                        showDeleteDocDialog = false
                        onBack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDocDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Delete Single Page Dialog (works for ANY page in a batch with confirmation)
    pageToDelete?.let { page ->
        val deletingIndex = pages.indexOfFirst { it.id == page.id }.let { if (it >= 0) it else safePageIndex }
        val isLastPage = pages.size <= 1
        AlertDialog(
            onDismissRequest = { pageToDelete = null },
            title = { Text(stringResource(R.string.delete_page_confirm_title)) },
            text = {
                Text(
                    if (isLastPage) {
                        "This is the only page in this document. Deleting Page ${deletingIndex + 1} will also delete the entire document. Continue?"
                    } else {
                        "Are you sure you want to delete Page ${deletingIndex + 1} from this batch document? This action cannot be undone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePage(documentId, page.id)
                        pageToDelete = null
                        if (activePageIndex >= (pages.size - 1).coerceAtLeast(1)) {
                            activePageIndex = (pages.size - 2).coerceAtLeast(0)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_page_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pageToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Comprehensive Export & Share Modal Bottom Sheet (PDF + JPEGs + Multi-Page Selection + Resize)
    if (showExportSheet && document != null) {
        val initialIds = if (openExportInSelectMode && selectedPageIds.isNotEmpty()) {
            selectedPageIds.toSet()
        } else {
            null
        }
        ExportShareBottomSheet(
            document = document,
            pages = pages,
            activePageIndex = safePageIndex,
            initialSelectedPageIds = initialIds,
            onDismiss = {
                showExportSheet = false
                openExportInSelectMode = false
            },
            onSharePdf = { pageSize, quality, scaleFactor ->
                showExportSheet = false
                openExportInSelectMode = false
                coroutineScope.launch {
                    val pdfFile = viewModel.exportPdf(document, pages, pageSize, quality, customScaleFactor = scaleFactor)
                    if (pdfFile != null && pdfFile.exists()) {
                        val shareIntent = PdfManager.createSharePdfIntent(context, pdfFile, document.title)
                        context.startActivity(Intent.createChooser(shareIntent, "Share Document PDF"))
                    } else {
                        Toast.makeText(context, "Failed to compile PDF", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onShareSelectedPagesPdf = { selectedPages, selectedPageNumbers, pageSize, quality, scaleFactor ->
                showExportSheet = false
                openExportInSelectMode = false
                shareSelectedPagesAsPdf(selectedPages, selectedPageNumbers, pageSize, quality, scaleFactor)
            },
            onShareAllJpegs = { scaleFactor ->
                showExportSheet = false
                openExportInSelectMode = false
                coroutineScope.launch {
                    val files = pages.sortedBy { it.pageIndex }.map { File(it.processedImagePath) }
                    val resizedFiles = if (scaleFactor < 0.98f) {
                        PdfManager.exportResizedJpegs(context, files, document.title, scaleFactor, 90)
                    } else files
                    val shareIntent = PdfManager.createShareMultipleImagesIntent(context, resizedFiles, document.title)
                    context.startActivity(Intent.createChooser(shareIntent, "Share All Pages as JPEGs"))
                }
            },
            onShareSelectedJpegs = { selectedPages, selectedPageNumbers, scaleFactor ->
                showExportSheet = false
                openExportInSelectMode = false
                shareSelectedPagesAsJpegs(selectedPages, selectedPageNumbers, scaleFactor)
            },
            onSaveJpegsToGallery = { targetPages, _ ->
                showExportSheet = false
                openExportInSelectMode = false
                coroutineScope.launch {
                    val count = viewModel.saveJpegsToGallery(document, targetPages)
                    Toast.makeText(context, "Saved $count image${if (count == 1) "" else "s"} to Pictures/PaperScan", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    // Fullscreen precision zoom inspection
    if (showFullScreenZoom && activePage != null) {
        FullScreenZoomDialog(
            imageFile = File(activePage.processedImagePath),
            title = "${document?.title} - Page ${safePageIndex + 1}",
            onDismiss = { showFullScreenZoom = false }
        )
    }
}

/**
 * Interactive Manage & Reorder Pages Bottom Sheet allowing users to reorder, share any single page,
 * or delete any page (with confirmation dialog) in a batch document.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReorderPagesBottomSheet(
    pages: List<DocumentPageEntity>,
    onDismiss: () -> Unit,
    onSaveOrder: (List<DocumentPageEntity>) -> Unit,
    onDeletePage: (DocumentPageEntity) -> Unit,
    onSharePagePdf: (DocumentPageEntity, Int) -> Unit,
    onSharePageJpeg: (DocumentPageEntity, Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedPages = remember(pages) { mutableStateListOf(*pages.toTypedArray()) }
    var pagePendingDelete by remember { mutableStateOf<Pair<Int, DocumentPageEntity>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reorder_pages_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Reorder, share single page, or delete any page",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = { onSaveOrder(orderedPages.toList()) },
                    modifier = Modifier.testTag("save_reorder_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.done))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(orderedPages, key = { _, page -> page.id }) { index, page ->
                    var showPageShareMenu by remember { mutableStateOf(false) }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Thumbnail
                            Box(
                                modifier = Modifier
                                    .size(50.dp, 68.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.LightGray)
                            ) {
                                AsyncImage(
                                    model = File(page.processedImagePath),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Page Number Label
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Page ${index + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Filter: ${page.filterMode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Share Single Page Button + Menu
                            Box {
                                IconButton(
                                    onClick = { showPageShareMenu = true },
                                    modifier = Modifier.testTag("manage_share_page_$index")
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = "Share Page ${index + 1}",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                DropdownMenu(
                                    expanded = showPageShareMenu,
                                    onDismissRequest = { showPageShareMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Share Page ${index + 1} as PDF") },
                                        leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null) },
                                        onClick = {
                                            showPageShareMenu = false
                                            onSharePagePdf(page, index)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share Page ${index + 1} as JPEG") },
                                        leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                                        onClick = {
                                            showPageShareMenu = false
                                            onSharePageJpeg(page, index)
                                        }
                                    )
                                }
                            }

                            // Move Up
                            IconButton(
                                onClick = {
                                    if (index > 0) {
                                        val item = orderedPages.removeAt(index)
                                        orderedPages.add(index - 1, item)
                                    }
                                },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up")
                            }

                            // Move Down
                            IconButton(
                                onClick = {
                                    if (index < orderedPages.size - 1) {
                                        val item = orderedPages.removeAt(index)
                                        orderedPages.add(index + 1, item)
                                    }
                                },
                                enabled = index < orderedPages.size - 1
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down")
                            }

                            // Delete Page (opens confirmation dialog)
                            IconButton(
                                onClick = { pagePendingDelete = index to page },
                                modifier = Modifier.testTag("manage_delete_page_$index")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete Page ${index + 1}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pagePendingDelete?.let { (idx, page) ->
        val isLast = orderedPages.size <= 1
        AlertDialog(
            onDismissRequest = { pagePendingDelete = null },
            title = { Text(stringResource(R.string.delete_page_confirm_title)) },
            text = {
                Text(
                    if (isLast) {
                        "This is the only page in this document. Deleting Page ${idx + 1} will remove the document. Continue?"
                    } else {
                        "Are you sure you want to delete Page ${idx + 1} from this batch document? This action cannot be undone."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        orderedPages.removeAll { it.id == page.id }
                        onDeletePage(page)
                        pagePendingDelete = null
                        if (orderedPages.isEmpty()) {
                            onDismiss()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_manage_page_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pagePendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

/**
 * Full-featured Export & Share Bottom Sheet supporting PDF & JPEG export, all pages or any custom
 * subset of selected pages (e.g., 2 of 4 pages as a separate PDF), dynamic file size preview,
 * and customizable resolution resizing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportShareBottomSheet(
    document: DocumentEntity,
    pages: List<DocumentPageEntity>,
    activePageIndex: Int,
    initialSelectedPageIds: Set<Long>? = null,
    onDismiss: () -> Unit,
    onSharePdf: (pageSize: PdfPageSize, quality: PdfQuality, scaleFactor: Float) -> Unit,
    onShareSelectedPagesPdf: (selectedPages: List<DocumentPageEntity>, selectedPageNumbers: List<Int>, pageSize: PdfPageSize, quality: PdfQuality, scaleFactor: Float) -> Unit,
    onShareAllJpegs: (scaleFactor: Float) -> Unit,
    onShareSelectedJpegs: (selectedPages: List<DocumentPageEntity>, selectedPageNumbers: List<Int>, scaleFactor: Float) -> Unit,
    onSaveJpegsToGallery: (targetPages: List<DocumentPageEntity>, scaleFactor: Float) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) } // 0: PDF, 1: JPEG / Images

    var selectedPageSize by remember { mutableStateOf(PdfPageSize.A4) }
    var selectedQuality by remember { mutableStateOf(PdfQuality.HIGH) }
    var resizeScale by remember { mutableFloatStateOf(1.0f) }

    // All pages vs custom multi-page selection for batch documents
    var shareAllPages by remember(initialSelectedPageIds) {
        mutableStateOf(initialSelectedPageIds == null || pages.size <= 1)
    }
    val selectedIndices = remember(pages, activePageIndex, initialSelectedPageIds) {
        val initial = mutableStateListOf<Int>()
        if (initialSelectedPageIds != null) {
            pages.forEachIndexed { idx, page ->
                if (page.id in initialSelectedPageIds) initial.add(idx)
            }
        }
        if (initial.isEmpty() && pages.isNotEmpty()) {
            initial.add(activePageIndex.coerceIn(0, pages.size - 1))
        }
        initial
    }

    val isCustomSelection = !shareAllPages && pages.size > 1
    val sortedSelectedIndices = selectedIndices.distinct().sorted().filter { it in pages.indices }
    val selectedPageNumbers = sortedSelectedIndices.map { it + 1 }
    val targetPages = if (isCustomSelection) {
        sortedSelectedIndices.map { pages[it] }
    } else {
        pages
    }
    val hasValidTarget = targetPages.isNotEmpty()
    val selectionLabel = PdfManager.formatPageSelectionLabel(selectedPageNumbers)

    val imageFiles = remember(targetPages) { targetPages.map { File(it.processedImagePath) } }
    val estimatedPdfBytes = remember(selectedQuality, resizeScale, imageFiles) {
        if (imageFiles.isEmpty()) 0L
        else PdfManager.estimatePdfSize(imageFiles, resizeScale, selectedQuality.compressQuality)
    }
    val estimatedJpegBytes = remember(resizeScale, imageFiles) {
        if (imageFiles.isEmpty()) 0L
        else PdfManager.estimatePdfSize(imageFiles, resizeScale, 90)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            // Header Row with Title + Quick Share Button so Export/Share is immediately accessible
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.export_options_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${document.title} (${pages.size} ${if (pages.size == 1) "page" else "pages"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = {
                        if (selectedTab == 0) {
                            if (isCustomSelection) {
                                onShareSelectedPagesPdf(targetPages, selectedPageNumbers, selectedPageSize, selectedQuality, resizeScale)
                            } else {
                                onSharePdf(selectedPageSize, selectedQuality, resizeScale)
                            }
                        } else {
                            if (isCustomSelection) {
                                onShareSelectedJpegs(targetPages, selectedPageNumbers, resizeScale)
                            } else {
                                onShareAllJpegs(resizeScale)
                            }
                        }
                    },
                    enabled = hasValidTarget,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("header_quick_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            selectedTab == 0 && !isCustomSelection -> "Share PDF"
                            selectedTab == 0 && targetPages.size == 1 -> "P${selectedPageNumbers.first()} PDF"
                            selectedTab == 0 -> "${targetPages.size} Pg PDF"
                            !isCustomSelection -> "Share JPEGs"
                            targetPages.size == 1 -> "P${selectedPageNumbers.first()} JPEG"
                            else -> "${targetPages.size} JPEGs"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Tabs: PDF vs JPEG
            TabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.fillMaxWidth()
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("PDF Document", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                    icon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("JPEG Images", fontWeight = FontWeight.SemiBold, maxLines = 1) },
                    icon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            // Scrollable configuration body so options never push the action button off-screen
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Page Scope Selector for Multi-page / Batch PDF Documents
                if (pages.size > 1) {
                    Text(
                        text = "Pages to Export / Share",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (shareAllPages) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { shareAllPages = true }
                                .testTag("export_scope_all_pages")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = "All Pages (${pages.size})",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (shareAllPages) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (!shareAllPages) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    shareAllPages = false
                                    if (selectedIndices.isEmpty() && pages.isNotEmpty()) {
                                        selectedIndices.add(activePageIndex.coerceIn(0, pages.size - 1))
                                    }
                                }
                                .testTag("export_scope_select_pages")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.select_pages_scope, sortedSelectedIndices.size),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!shareAllPages) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (!shareAllPages) {
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (hasValidTarget) {
                                    "Selected: $selectionLabel (${targetPages.size} of ${pages.size})"
                                } else {
                                    stringResource(R.string.select_at_least_one_page)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hasValidTarget) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        if (sortedSelectedIndices.size == pages.size) {
                                            selectedIndices.clear()
                                        } else {
                                            selectedIndices.clear()
                                            selectedIndices.addAll(pages.indices)
                                        }
                                    },
                                    modifier = Modifier.testTag("export_toggle_all_pages_button")
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (sortedSelectedIndices.size == pages.size) R.string.clear_selection else R.string.select_all
                                        ),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Visual multi-select page thumbnail strip so users can pick any 2+ pages easily
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(pages, key = { _, page -> "export_${page.id}" }) { idx, page ->
                                val isChosen = idx in selectedIndices
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            if (isChosen) {
                                                selectedIndices.remove(idx)
                                            } else {
                                                selectedIndices.add(idx)
                                            }
                                        }
                                        .padding(2.dp)
                                        .testTag("export_select_page_chip_$idx")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp, 82.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFE2E8F0))
                                            .border(
                                                width = if (isChosen) 3.dp else 1.dp,
                                                color = if (isChosen) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                    ) {
                                        AsyncImage(
                                            model = File(page.processedImagePath),
                                            contentDescription = "Page ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isChosen) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                                            )
                                        }
                                        // Selection Check Circle
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isChosen) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .border(1.5.dp, Color.White, CircleShape)
                                        ) {
                                            if (isChosen) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Page ${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Dynamic File Size Indicator Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (selectedTab == 0) Icons.Default.PictureAsPdf else Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = when {
                                    !hasValidTarget -> "No Pages Selected"
                                    selectedTab == 0 && !isCustomSelection -> "Estimated PDF File Size (All ${pages.size} Pages)"
                                    selectedTab == 0 -> "Estimated PDF Size ($selectionLabel)"
                                    !isCustomSelection -> "Estimated Image(s) File Size (All ${pages.size} Pages)"
                                    else -> "Estimated Image Size ($selectionLabel)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (hasValidTarget) {
                                    "~${PdfManager.formatFileSize(if (selectedTab == 0) estimatedPdfBytes else estimatedJpegBytes)} (${(resizeScale * 100).roundToInt()}% Resolution)"
                                } else {
                                    "0 KB"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Resize Document / Resolution Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.resize_resolution),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(resizeScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                // Equal-width Preset Resolution Cards (prevents vertical text wrapping on narrow screens)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple(1.0f, "100%", "Original"),
                        Triple(0.75f, "75%", "Large"),
                        Triple(0.50f, "50%", "Medium"),
                        Triple(0.25f, "25%", "Small")
                    ).forEach { (scale, percentText, subLabel) ->
                        val isSelected = kotlin.math.abs(resizeScale - scale) < 0.04f
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { resizeScale = scale }
                                .testTag("resolution_preset_${(scale * 100).roundToInt()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = percentText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = subLabel,
                                    fontSize = 10.sp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Slider(
                    value = resizeScale,
                    onValueChange = { resizeScale = it },
                    valueRange = 0.25f..1.0f,
                    steps = 14,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (selectedTab == 0) {
                    // PDF Options
                    Text(
                        text = "Page Format",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPageSize = PdfPageSize.A4 }
                    ) {
                        RadioButton(
                            selected = selectedPageSize == PdfPageSize.A4,
                            onClick = { selectedPageSize = PdfPageSize.A4 }
                        )
                        Text(
                            text = "Standard A4 (Print-Grade 300 DPI)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPageSize = PdfPageSize.AUTO_FIT }
                    ) {
                        RadioButton(
                            selected = selectedPageSize == PdfPageSize.AUTO_FIT,
                            onClick = { selectedPageSize = PdfPageSize.AUTO_FIT }
                        )
                        Text(
                            text = "Auto-fit (Preserve exact scan dimensions)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Compression Quality",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))

                    PdfQuality.values().forEach { quality ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedQuality = quality }
                        ) {
                            RadioButton(
                                selected = selectedQuality == quality,
                                onClick = { selectedQuality = quality }
                            )
                            Text(
                                text = quality.label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pinned / Sticky Action Footer: Always visible at the bottom of the Export & Share sheet
            if (selectedTab == 0) {
                Button(
                    onClick = {
                        if (isCustomSelection) {
                            onShareSelectedPagesPdf(targetPages, selectedPageNumbers, selectedPageSize, selectedQuality, resizeScale)
                        } else {
                            onSharePdf(selectedPageSize, selectedQuality, resizeScale)
                        }
                    },
                    enabled = hasValidTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("confirm_export_pdf_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            !hasValidTarget -> "Select Pages to Share"
                            !isCustomSelection -> "Export & ${stringResource(R.string.share_pdf)}"
                            targetPages.size == 1 -> "Share Page ${selectedPageNumbers.first()} as PDF"
                            else -> "Share ${targetPages.size} Pages as PDF"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                // JPEG Options pinned cleanly
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Primary button matches active scope (All Pages vs Selected Pages)
                    Button(
                        onClick = {
                            if (isCustomSelection) {
                                onShareSelectedJpegs(targetPages, selectedPageNumbers, resizeScale)
                            } else {
                                onShareAllJpegs(resizeScale)
                            }
                        },
                        enabled = hasValidTarget,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("share_all_jpegs_button")
                    ) {
                        Icon(
                            if (isCustomSelection && targetPages.size == 1) Icons.Default.Share else Icons.Default.Collections,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                !hasValidTarget -> "Select Pages to Share"
                                !isCustomSelection -> stringResource(R.string.share_all_jpegs)
                                targetPages.size == 1 -> "Share Page ${selectedPageNumbers.first()} as JPEG"
                                else -> "Share ${targetPages.size} Pages as JPEGs"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Secondary share button for the alternate scope
                        OutlinedButton(
                            onClick = {
                                if (isCustomSelection) {
                                    onShareAllJpegs(resizeScale)
                                } else if (pages.isNotEmpty()) {
                                    val safeIdx = activePageIndex.coerceIn(0, pages.size - 1)
                                    onShareSelectedJpegs(listOf(pages[safeIdx]), listOf(safeIdx + 1), resizeScale)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("share_current_jpeg_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCustomSelection) {
                                    "All (${pages.size}) JPEGs"
                                } else {
                                    "Page ${activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)) + 1} JPEG"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Save to Gallery (saves only selected pages when in custom selection mode)
                        OutlinedButton(
                            onClick = { onSaveJpegsToGallery(targetPages, resizeScale) },
                            enabled = hasValidTarget,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_gallery_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isCustomSelection) "Save (${targetPages.size})" else "Save to Gallery",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = stringResource(R.string.created_by),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
