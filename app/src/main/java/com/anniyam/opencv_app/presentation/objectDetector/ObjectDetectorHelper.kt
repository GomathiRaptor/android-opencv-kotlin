package com.anniyam.opencv_app.presentation.objectDetector

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import org.tensorflow.lite.task.vision.detector.Detection
import org.tensorflow.lite.task.vision.detector.ObjectDetector

import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.classifier.ImageClassifier.createFromFileAndOptions

class ObjectDetectorHelper(val context: Context) {
    private var objectDetector:  ObjectDetector? = null

    init {
        try {
            val options = ObjectDetector.ObjectDetectorOptions.builder()
                .setMaxResults(5)
                .setScoreThreshold(0.5f)
                .build()

            // Ensure obj_detection.tflite is in src/main/assets/
            objectDetector = ObjectDetector.createFromFileAndOptions(
                context,
                "obj_detection.tflite",
                options
            )
            Log.d("TFLite", "Object Detector initialized successfully")
        } catch (e: Exception) {
            Log.e("TFLite", "Failed to initialize Object Detector: ${e.message}")
            // This is where the "Metadata" error or "Native Address" error is caught
        }
    }


    fun detect(bitmap: Bitmap): List<DetectionResult> {
        val image = TensorImage.fromBitmap(bitmap)
        val results = objectDetector?.detect(image)


        return results?.map { detection ->
            val category = detection.categories.firstOrNull()
            DetectionResult(
                label = category?.label ?: "Unknown",
                confidence = category?.score ?: 0f,
                boundingBox = detection.boundingBox // <--- ADDED THIS
            )        } ?: emptyList()
    }
}

data class DetectionResult(
    val label: String,
    val confidence: Float,
    val boundingBox: RectF // <--- ADDED THIS
)