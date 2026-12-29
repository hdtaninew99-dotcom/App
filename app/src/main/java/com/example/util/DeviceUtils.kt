package com.example.util

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.Locale

data class RealGpsResult(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val address: String,
    val mockSuspected: Boolean
)

object DeviceUtils {

    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentGpsLocation(context: Context): Result<RealGpsResult> {
        if (!isLocationEnabled(context)) {
            return Result.failure(IllegalStateException("GPS belum aktif. Aktifkan lokasi pada perangkat lalu coba lagi."))
        }
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val location: Location? = withTimeoutOrNull(12_000L) {
                try {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
                } catch (_: Exception) {
                    null
                }
            } ?: run {
                cts.cancel()
                try {
                    client.lastLocation.await()
                } catch (_: Exception) {
                    null
                }
            }

            if (location == null) {
                return Result.failure(
                    IllegalStateException("Lokasi gagal diperoleh. Pastikan sinyal GPS baik lalu coba kembali.")
                )
            }

            val isMock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                location.isMock
            } else {
                @Suppress("DEPRECATION")
                location.isFromMockProvider
            }

            val address = resolveAddress(context, location.latitude, location.longitude)
            Result.success(
                RealGpsResult(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracyMeters = location.accuracy.toDouble().coerceAtLeast(0.0),
                    address = address,
                    mockSuspected = isMock
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Gagal membaca GPS: ${e.localizedMessage ?: "coba kembali"}")
            )
        }
    }

    private suspend fun resolveAddress(context: Context, lat: Double, lng: Double): String =
        withContext(Dispatchers.IO) {
            try {
                val geocoder = Geocoder(context, Locale.Builder().setLanguage("id").setRegion("ID").build())
                @Suppress("DEPRECATION")
                val list = geocoder.getFromLocation(lat, lng, 1)
                val first = list?.firstOrNull()
                val formatted = listOfNotNull(
                    first?.thoroughfare,
                    first?.subLocality,
                    first?.locality,
                    first?.subAdminArea,
                    first?.adminArea
                ).distinct().joinToString(", ")
                formatted.ifBlank { "%.5f, %.5f".format(lat, lng) }.take(280)
            } catch (_: Exception) {
                "%.5f, %.5f".format(lat, lng)
            }
        }

    fun compressBitmapToBase64(
        bitmap: Bitmap,
        maxDimension: Int = 360,
        quality: Int = 62,
        mirrorHorizontal: Boolean = false
    ): String {
        val ratio = minOf(
            maxDimension.toFloat() / bitmap.width.coerceAtLeast(1),
            maxDimension.toFloat() / bitmap.height.coerceAtLeast(1),
            1f
        )
        val matrix = Matrix().apply {
            postScale(if (mirrorHorizontal) -ratio else ratio, ratio)
        }
        val resized = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        var currentQuality = quality
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, currentQuality, out)
            bytes = out.toByteArray()
            currentQuality -= 10
        } while (bytes.size > 110_000 && currentQuality >= 25)
        if (resized != bitmap) resized.recycle()
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun compressUriToBase64(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val input = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("File gambar tidak dapat dibaca."))
                val original = input.use { BitmapFactory.decodeStream(it) }
                    ?: return@withContext Result.failure(IllegalStateException("Format gambar tidak didukung."))
                val encoded = compressBitmapToBase64(original, maxDimension = 480, quality = 65)
                original.recycle()
                if (encoded.length > 195_000) {
                    Result.failure(IllegalStateException("Ukuran gambar terlalu besar setelah dikompresi."))
                } else {
                    Result.success(encoded)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
