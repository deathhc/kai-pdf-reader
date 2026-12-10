package com.kaipdf.reader.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kaipdf.reader.data.ManagedPageItem
import com.kaipdf.reader.pdf.PdfRendererManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageManagerScreen(
    pageCount: Int,
    renderVersion: Int,
    rendererManager: PdfRendererManager,
    pendingImagePath: String?,
    onConsumePendingImage: () -> Unit,
    onRequestAddImage: () -> Unit,
    onBack: () -> Unit,
    onApply: (List<ManagedPageItem>) -> Unit
) {
    val pages = remember(pageCount, renderVersion) {
        mutableStateListOf<ManagedPageItem>().apply {
            for (i in 0 until pageCount) {
                add(ManagedPageItem(originalPageIndex = i))
            }
        }
    }

    LaunchedEffect(pendingImagePath) {
        if (pendingImagePath != null) {
            pages.add(ManagedPageItem(originalPageIndex = -1, imagePath = pendingImagePath))
            onConsumePendingImage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Kelola Halaman", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${pages.size} halaman",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    Button(
                        onClick = { onApply(pages.toList()) },
                        enabled = pages.isNotEmpty(),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Terapkan")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            pages.add(ManagedPageItem(originalPageIndex = -1, isBlank = true))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hal. Kosong")
                    }
                    OutlinedButton(
                        onClick = onRequestAddImage,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Tambah Foto")
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            itemsIndexed(pages, key = { _, item -> item.id }) { index, item ->
                ManagedPageCard(
                    displayNumber = index + 1,
                    total = pages.size,
                    item = item,
                    renderVersion = renderVersion,
                    rendererManager = rendererManager,
                    onRotate = {
                        pages[index] = item.copy(extraRotation = (item.extraRotation + 90) % 360)
                    },
                    onMoveEarlier = {
                        if (index > 0) {
                            val moved = pages.removeAt(index)
                            pages.add(index - 1, moved)
                        }
                    },
                    onMoveLater = {
                        if (index < pages.lastIndex) {
                            val moved = pages.removeAt(index)
                            pages.add(index + 1, moved)
                        }
                    },
                    onDelete = {
                        if (pages.size > 1) {
                            pages.removeAt(index)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ManagedPageCard(
    displayNumber: Int,
    total: Int,
    item: ManagedPageItem,
    renderVersion: Int,
    rendererManager: PdfRendererManager,
    onRotate: () -> Unit,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onDelete: () -> Unit
) {
    var thumb by remember(item.id, renderVersion) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id, renderVersion) {
        thumb = when {
            item.isBlank -> null
            item.imagePath != null -> withContext(Dispatchers.IO) {
                BitmapFactory.decodeFile(item.imagePath)
            }
            item.originalPageIndex >= 0 -> rendererManager.renderPage(item.originalPageIndex, 340)
            else -> null
        }
    }

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF8FAFC)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Halaman $displayNumber",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .rotate(item.extraRotation.toFloat())
                    )
                } else {
                    Text(
                        text = if (item.isBlank) "Halaman Kosong" else "Memuat...",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B)
                    )
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "$displayNumber",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                if (item.extraRotation != 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = "${item.extraRotation}°",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onMoveEarlier,
                    enabled = displayNumber > 1,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Geser kiri", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onRotate,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Putar 90 derajat", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = onDelete,
                    enabled = total > 1,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus halaman",
                        tint = if (total > 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveLater,
                    enabled = displayNumber < total,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Geser kanan", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}
