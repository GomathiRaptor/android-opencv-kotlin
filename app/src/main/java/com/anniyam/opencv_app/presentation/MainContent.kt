package com.anniyam.opencv_app.presentation

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.result.launch
import androidx.annotation.RequiresApi
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText

import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.anniyam.opencv_app.presentation.objectDetector.DetectionResult
import com.anniyam.opencv_app.presentation.objectDetector.ObjectDetectorHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

@RequiresApi(Build.VERSION_CODES.P)
@Composable
fun MainContent(isOpenCVLoaded: Boolean) {

    var sdkStatus by remember { mutableStateOf("Initializing...") }
    var detectedObject by remember { mutableStateOf("Nothing detected") }
    var detectionResults by remember { mutableStateOf(emptyList<DetectionResult>()) }

    val context = LocalContext.current
    val detector = remember { ObjectDetectorHelper(context) }

    LaunchedEffect(Unit) {
        sdkStatus = if (isOpenCVLoaded) "OpenCV & TFLite Active ✅" else "OpenCV Failed ❌"
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text("AI Object Detector", style = MaterialTheme.typography.headlineMedium)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
                .background(Color.Black)
        ) {

            CameraPreview(detector) { results ->
                detectionResults = results

                // ✅ MULTIPLE OBJECTS TEXT
                detectedObject = if (results.isNotEmpty()) {
                    results.joinToString("\n") {
                        "${it.label} ${(it.confidence * 100).toInt()}%"
                    }
                } else {
                    "Nothing detected"
                }
            }

            DetectionOverlay(detectionResults)
        }
        Spacer(modifier = Modifier.height(30.dp))


        Card(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("SDK Status: $sdkStatus")
                Text("Detection:\n$detectedObject", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
fun CameraPreview(
    detector: ObjectDetectorHelper,
    onResultsDetected: (List<DetectionResult>) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val scope = rememberCoroutineScope()

    AndroidView(factory = { previewView }) { view ->

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(view.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val analysisExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

            imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->

                val bitmap = imageProxy.toBitmap()

                if (bitmap != null) {

                    // 🔹 OpenCV processing
                    val mat = Mat()
                    Utils.bitmapToMat(bitmap, mat)

                 //   Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGB2GRAY)
                  // Imgproc.cvtColor(mat, mat, Imgproc.COLOR_GRAY2RGB)

                    val processedBitmap = Bitmap.createBitmap(
                        mat.cols(),
                        mat.rows(),
                        Bitmap.Config.ARGB_8888
                    )
                    Utils.matToBitmap(mat, processedBitmap)
                    mat.release()

                    // 🔹 Detection (already background thread now)
                    val detections = detector.detect(processedBitmap)

                    // 🔹 Send result to UI
                    (context as android.app.Activity).runOnUiThread {
                        onResultsDetected(detections)
                    }
                }

                imageProxy.close()
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                cameraSelector,
                preview,
                imageAnalysis
            )

        }, context.mainExecutor)
    }
}

fun ImageProxy.toBitmap(): Bitmap? {

    val yBuffer = planes[0].buffer
    val uBuffer = planes[1].buffer
    val vBuffer = planes[2].buffer

    val ySize = yBuffer.remaining()
    val uSize = uBuffer.remaining()
    val vSize = vBuffer.remaining()

    val nv21 = ByteArray(ySize + uSize + vSize)

    yBuffer.get(nv21, 0, ySize)
    vBuffer.get(nv21, ySize, vSize)
    uBuffer.get(nv21, ySize + vSize, uSize)

    val yuvImage = android.graphics.YuvImage(
        nv21,
        android.graphics.ImageFormat.NV21,
        width,
        height,
        null
    )

    val out = java.io.ByteArrayOutputStream()
    yuvImage.compressToJpeg(
        android.graphics.Rect(0, 0, width, height),
        100,
        out
    )

    val imageBytes = out.toByteArray()
    return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
}
@Composable
fun DetectionOverlay(detections: List<DetectionResult>) {

    Canvas(modifier = Modifier.fillMaxSize()) {

        detections.forEach { detection ->

            val rect = detection.boundingBox

            drawRect(
                color = Color.Green,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width(), rect.height()),
                style = Stroke(width = 4f)
            )
            // 🔹 Draw Text
            drawContext.canvas.nativeCanvas.drawText(
                "${detection.label} ${(detection.confidence * 100).toInt()}%",
                rect.left,
                rect.top - 10,
                android.graphics.Paint().apply {
                    color = android.graphics.Color.GREEN
                    textSize = 40f
                }
            )
        }
    }
}
