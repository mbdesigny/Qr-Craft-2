package com.example.scanner

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.ScanContentType
import com.example.data.ScanSource
import com.example.util.ScanActionHelper
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

data class DetectedCode(
    val rawValue: String,
    val formatName: String,
    val contentType: ScanContentType,
    val source: ScanSource,
    val timestamp: Long = System.currentTimeMillis()
)

class BarcodeAnalyzer(
    private val onCodeDetected: (DetectedCode) -> Unit
) : ImageAnalysis.Analyzer {

    private val isPaused = AtomicBoolean(false)
    private val isProcessing = AtomicBoolean(false)
    private val isClosed = AtomicBoolean(false)

    private val scanner: BarcodeScanner = BarcodeScanning.getClient(defaultOptions())

    fun setPaused(paused: Boolean) {
        isPaused.set(paused)
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage == null || isClosed.get() || isPaused.get() || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }

        val inputImage = try {
            InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        } catch (_: Throwable) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }

        try {
            scanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    if (!isClosed.get() && !isPaused.get()) {
                        val best = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                        if (best != null) {
                            val raw = best.rawValue.orEmpty().trim()
                            if (raw.isNotEmpty() && isPaused.compareAndSet(false, true)) {
                                onCodeDetected(
                                    DetectedCode(
                                        rawValue = raw,
                                        formatName = ScanActionHelper.formatDisplayName(best.format),
                                        contentType = ScanActionHelper.classifyContentType(best),
                                        source = ScanSource.CAMERA
                                    )
                                )
                            }
                        }
                    }
                }
                .addOnCompleteListener {
                    isProcessing.set(false)
                    imageProxy.close()
                }
        } catch (_: Throwable) {
            isProcessing.set(false)
            imageProxy.close()
        }
    }

    /**
     * Thread-safe close: marks closed immediately so no new frames enter ML Kit,
     * and releases the underlying scanner cleanly without crashing in-flight callbacks.
     */
    fun close() {
        if (isClosed.compareAndSet(false, true)) {
            isPaused.set(true)
            runCatching { scanner.close() }
        }
    }

    companion object {
        fun defaultOptions(): BarcodeScannerOptions = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_CODE_93,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_PDF417,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E
            )
            .build()

        fun scanFromUri(
            context: Context,
            uri: Uri,
            onResult: (DetectedCode?) -> Unit,
            onError: () -> Unit
        ) {
            val inputImage = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull()
            if (inputImage == null) {
                onError()
                return
            }

            val scanner = BarcodeScanning.getClient(defaultOptions())
            scanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    val best = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    if (best != null) {
                        val raw = best.rawValue.orEmpty().trim()
                        onResult(
                            DetectedCode(
                                rawValue = raw,
                                formatName = ScanActionHelper.formatDisplayName(best.format),
                                contentType = ScanActionHelper.classifyContentType(best),
                                source = ScanSource.GALLERY
                            )
                        )
                    } else {
                        onResult(null)
                    }
                }
                .addOnFailureListener { onError() }
                .addOnCompleteListener { runCatching { scanner.close() } }
        }
    }
}
