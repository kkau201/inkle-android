package com.kaylakautai.inkle.ui.search

import android.content.Context
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * Opens Google's barcode scanner (its UI runs in Play services, so the app needs no camera
 * permission). Kept thin: what a scanned value means is decided in the ViewModel, where it can be
 * tested without ML Kit.
 *
 * [onScanned] gets the raw value. Cancelling calls neither callback; [onFailed] is for when the
 * scanner can't run (e.g. Play services is missing or too old).
 */
internal fun startBarcodeScan(
    context: Context,
    onScanned: (String?) -> Unit,
    onFailed: () -> Unit
) {
    val options = GmsBarcodeScannerOptions.Builder()
        // An ISBN-13 is an EAN-13 barcode.
        .setBarcodeFormats(Barcode.FORMAT_EAN_13)
        .enableAutoZoom()
        .build()
    GmsBarcodeScanning.getClient(context, options)
        .startScan()
        .addOnSuccessListener { onScanned(it.rawValue) }
        .addOnFailureListener { onFailed() }
}
