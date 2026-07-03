package com.example.aplikacja

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

import android.annotation.SuppressLint
import android.content.Intent
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import java.io.File

import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.compose.runtime.remember

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.camera.core.AspectRatio
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.text.selection.SelectionContainer

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.FileOutputStream

fun createPdfFromText(context: android.content.Context, text: String) {

    val pdfDocument = PdfDocument()

    val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
    val page = pdfDocument.startPage(pageInfo)

    val canvas = page.canvas
    val paint = Paint().apply {
        textSize = 12f
    }

    var y = 40

    text.split("\n").forEach { line ->
        canvas.drawText(line, 20f, y.toFloat(), paint)
        y += 20
    }

    pdfDocument.finishPage(page)

    val file = File(
        context.cacheDir,
        "scan_${System.currentTimeMillis()}.pdf"
    )

    pdfDocument.writeTo(FileOutputStream(file))
    pdfDocument.close()

    openPdf(context, file)
}

fun openPdf(context: android.content.Context, file: File) {

    val uri = FileProvider.getUriForFile(
        context,
        context.packageName + ".provider",
        file
    )

    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/pdf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    context.startActivity(intent)
}

val detectedText = mutableStateOf("")

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) != PackageManager.PERMISSION_GRANTED
        ) {

            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.CAMERA),
                100
            )
        }

        setContent {
            CameraPreview()
        }
    }
}
@Composable
fun CameraPreview() {

    val context = LocalContext.current

    val screen = remember { mutableStateOf("camera") }

    val clipboardManager = LocalClipboardManager.current

    val imageCapture = remember { mutableStateOf<ImageCapture?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->

        if (uri != null) {
            val image = InputImage.fromFilePath(context, uri)

            val recognizer =
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    detectedText.value = visionText.text
                    screen.value = "result"
                }
                .addOnFailureListener {
                    detectedText.value = "OCR error"
                    screen.value = "result"
                }
        }
    }


    Box(
        modifier = androidx.compose.ui.Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {

        if (screen.value == "camera") {

            AndroidView(
                factory = {

                    val previewView = PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }

                    val cameraProviderFuture =
                        ProcessCameraProvider.getInstance(context)

                    cameraProviderFuture.addListener({

                        val cameraProvider = cameraProviderFuture.get()

                        val preview = Preview.Builder()
                            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                            .build()

                        val capture = ImageCapture.Builder()
                            .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()

                        imageCapture.value = capture   // 🔥 TYLKO TU ZAPISUJESZ

                        preview.surfaceProvider = previewView.surfaceProvider

                        val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                        cameraProvider.unbindAll()

                        cameraProvider.bindToLifecycle(
                            context as ComponentActivity,
                            cameraSelector,
                            preview,
                            capture   // 🔥 używamy TEJ SAMEJ instancji
                        )

                    }, ContextCompat.getMainExecutor(context))

                    previewView
                },
                modifier = androidx.compose.ui.Modifier.fillMaxSize()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                // 🖼 GALERIA (lewy, mniejszy)
                Button(
                    onClick = {
                        galleryLauncher.launch("image/*")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFEEEEEE),
                        contentColor = Color.Black
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 2.dp
                    )
                ) {
                    Text("Galeria")
                }

                // 📷 ZRÓB ZDJĘCIE (prawy, główny)
                Button(
                    onClick = {

                        val photoFile = File(context.cacheDir, "photo.jpg")

                        val outputOptions =
                            ImageCapture.OutputFileOptions.Builder(photoFile).build()

                        imageCapture.value?.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {

                                override fun onImageSaved(
                                    outputFileResults: ImageCapture.OutputFileResults
                                ) {
                                    recognizeTextFromImage(context, photoFile)
                                    screen.value = "result"
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    Log.d("PHOTO", "Błąd zdjęcia")
                                }
                            }
                        )
                    }
                ) {
                    Text("Zrób zdjęcie")
                }
            }

        } else {

            BackHandler {
                screen.value = "camera"
            }

            val scrollState = rememberScrollState()
            val clipboardManager = LocalClipboardManager.current

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFF2F2F2)) // delikatne tło jak w Lens
            ) {

                // 🔥 KARTA TEKSTU
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(
                        defaultElevation = 10.dp
                    )
                ) {

                    SelectionContainer {
                        Text(
                            text = detectedText.value,
                            color = Color.Black,
                            modifier = Modifier
                                .padding(16.dp)
                                .verticalScroll(scrollState)
                        )
                    }
                }

                // PRZYCISKI NA DOLE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    Button(
                        onClick = {
                            screen.value = "camera"
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Skanuj")
                    }

                    Button(
                        onClick = {
                            clipboardManager.setText(
                                AnnotatedString(detectedText.value)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Kopiuj")
                    }

                    Button(
                        onClick = {
                            createPdfFromText(context, detectedText.value)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "PDF",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("UnsafeOptInUsageError")
private fun processImageProxy(
    imageProxy: ImageProxy
) {

    val mediaImage = imageProxy.image

    if (mediaImage != null) {

        val image = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        val recognizer = TextRecognition.getClient(
            TextRecognizerOptions.DEFAULT_OPTIONS
        )

        recognizer.process(image)
            .addOnSuccessListener { visionText ->

                Log.d(
                    "OCR_TEXT",
                    visionText.text
                )
            }
            .addOnFailureListener {

                Log.d(
                    "OCR_TEXT",
                    "OCR error"
                )
            }
            .addOnCompleteListener {

                imageProxy.close()
            }

    } else {

        imageProxy.close()
    }
}
fun recognizeTextFromImage(context: android.content.Context, file: java.io.File) {

    val image = com.google.mlkit.vision.common.InputImage.fromFilePath(
        context,
        android.net.Uri.fromFile(file)
    )

    val recognizer =
        com.google.mlkit.vision.text.TextRecognition.getClient(
            com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
        )

    recognizer.process(image)
        .addOnSuccessListener { visionText ->

            detectedText.value = visionText.text
        }
        .addOnFailureListener {

            detectedText.value = "OCR error"
        }
}

