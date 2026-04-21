package com.example.module5_pr3

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Определение цветов - фиолетовый и синий (единая гамма)
val PrimaryPurple = Color(0xFF9C27B0)  // Фиолетовый
val SecondaryBlue = Color(0xFF2196F3)  // Синий
val DarkPurple = Color(0xFF6A1B9A)     // Тёмно-фиолетовый
val LightPurple = Color(0xFFF3E5F5)    // Светло-фиолетовый для фона

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val viewModel = GalleryViewModel(this)
        setContent {
            GalleryApp(viewModel)
        }
    }
}

data class PhotoFile(
    val name: String,
    val path: String,
    val uri: Uri
)

class GalleryViewModel(private val context: Context) : ViewModel() {
    private val _photos = MutableStateFlow<List<PhotoFile>>(emptyList())
    val photos: StateFlow<List<PhotoFile>> = _photos

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage

    private val picturesDir: File
        get() {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
            dir?.mkdirs()
            return dir ?: context.filesDir
        }

    init {
        loadPhotos()
    }

    private fun loadPhotos() {
        viewModelScope.launch(Dispatchers.IO) {
            val files = picturesDir.listFiles() ?: emptyArray()
            val photos = files
                .filter { it.isFile && it.name.endsWith(".jpg") }
                .sortedByDescending { it.lastModified() }
                .map { file ->
                    PhotoFile(
                        name = file.name,
                        path = file.absolutePath,
                        uri = Uri.fromFile(file)
                    )
                }

            _photos.value = photos
        }
    }

    fun savePhotoFromCamera(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val filename = "IMG_$timestamp.jpg"
                val file = File(picturesDir, filename)

                file.createNewFile()
                file.outputStream().use { output ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                }

                val photoFile = PhotoFile(
                    name = filename,
                    path = file.absolutePath,
                    uri = Uri.fromFile(file)
                )

                _photos.value = listOf(photoFile) + _photos.value
                _snackbarMessage.value = "Фото сохранено"
                viewModelScope.launch {
                    kotlinx.coroutines.delay(2000)
                    _snackbarMessage.value = null
                }
            } catch (e: Exception) {
                _snackbarMessage.value = "Ошибка: ${e.message}"
            }
        }
    }

    fun exportPhotoToGallery(photo: PhotoFile) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val inputFile = File(photo.path)
                val bitmap = BitmapFactory.decodeFile(inputFile.absolutePath)

                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, photo.name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MyAppExported")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }

                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    contentValues
                )

                if (uri != null) {
                    context.contentResolver.openOutputStream(uri).use { output ->
                        if (output != null) {
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentValues.clear()
                        contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                        context.contentResolver.update(uri, contentValues, null, null)
                    }

                    _snackbarMessage.value = "Фото добавлено в галерею"
                    viewModelScope.launch {
                        kotlinx.coroutines.delay(3000)
                        _snackbarMessage.value = null
                    }
                }
            } catch (e: Exception) {
                _snackbarMessage.value = "Ошибка при экспорте: ${e.message}"
            }
        }
    }

    fun deletePhoto(filename: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(picturesDir, filename)
            file.delete()
            _photos.value = _photos.value.filter { it.name != filename }
            _snackbarMessage.value = "Фото удалено"
            viewModelScope.launch {
                kotlinx.coroutines.delay(2000)
                _snackbarMessage.value = null
            }
        }
    }

    fun clearSnackbarMessage() {
        _snackbarMessage.value = null
    }
}

@Composable
fun GalleryApp(viewModel: GalleryViewModel) {
    val customColorScheme = lightColorScheme(
        primary = PrimaryPurple,
        secondary = SecondaryBlue,
        background = Color.White,
        surface = Color.White
    )

    MaterialTheme(colorScheme = customColorScheme) {
        GalleryContent(viewModel)
    }
}

@Composable
fun GalleryContent(viewModel: GalleryViewModel) {
    val photos by viewModel.photos.collectAsState()
    val snackbarMessage by viewModel.snackbarMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            viewModel.savePhotoFromCamera(bitmap)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.CAMERA] == true) {
            cameraLauncher.launch(null)
        }
    }

    fun takePhoto() {
        val requiredPermissions = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            requiredPermissions.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(requiredPermissions.toTypedArray())
    }

    if (snackbarMessage != null) {
        scope.launch {
            snackbarHostState.showSnackbar(snackbarMessage ?: "")
            viewModel.clearSnackbarMessage()
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { takePhoto() },
                containerColor = PrimaryPurple,
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить фото", tint = Color.White)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(padding)
        ) {
            Text(
                text = "Моя галерея",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryPurple,
                modifier = Modifier.padding(16.dp)
            )

            if (photos.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "У вас пока нет фото",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryPurple
                    )
                    Button(
                        onClick = { takePhoto() },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.padding(top = 16.dp)
                    ) {
                        Text("Сделать первое фото", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp)
                ) {
                    items(photos) { photo ->
                        PhotoGridItem(photo, viewModel)
                    }
                }
            }
        }
    }
}

@Composable
fun PhotoGridItem(photo: PhotoFile, viewModel: GalleryViewModel) {
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Удалить фото", fontWeight = FontWeight.Bold, color = PrimaryPurple) },
            text = { Text("Вы уверены, что хотите удалить это фото?", color = Color.Gray) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePhoto(photo.name)
                        showDeleteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Удалить", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Отмена", color = PrimaryPurple)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .size(120.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Gray)
            .combinedClickable(
                onClick = { showMenu = true },
                onLongClick = { showDeleteDialog = true }
            )
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )

        // Кнопка меню (три точки) для экспорта
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(bottomStart = 8.dp))
        ) {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Меню",
                    tint = SecondaryBlue,
                    modifier = Modifier.size(16.dp)
                )
            }

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier
                    .background(Color.White)
                    .padding(4.dp)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            "Экспорт в галерею",
                            fontWeight = FontWeight.Medium,
                            color = PrimaryPurple
                        )
                    },
                    onClick = {
                        viewModel.exportPhotoToGallery(photo)
                        showMenu = false
                    }
                )
            }
        }
    }
}