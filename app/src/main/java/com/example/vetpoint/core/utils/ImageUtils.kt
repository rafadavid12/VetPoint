package com.example.vetpoint.core.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.InputStream

object ImageUtils {

    // Convierte el Uri de la galería a un String Base64 optimizado (máx 500px para no saturar memoria/Firestore)
    fun uriToBase64(context: Context, uri: Uri): String? {
        return try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val originalBitmap = BitmapFactory.decodeStream(inputStream) ?: return null

            // Redimensionar proporcionalmente para rendimiento óptimo
            val maxDimension = 500
            val width = originalBitmap.width
            val height = originalBitmap.height
            val ratio = width.toFloat() / height.toFloat()

            val finalWidth: Int
            val finalHeight: Int
            if (width > height) {
                finalWidth = maxDimension
                finalHeight = (maxDimension / ratio).toInt()
            } else {
                finalHeight = maxDimension
                finalWidth = (maxDimension * ratio).toInt()
            }

            val resizedBitmap = Bitmap.createScaledBitmap(originalBitmap, finalWidth, finalHeight, true)
            val outputStream = ByteArrayOutputStream()
            // Compresión JPEG al 70%
            resizedBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
            val byteArray = outputStream.toByteArray()

            Base64.encodeToString(byteArray, Base64.DEFAULT)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Convierte el String Base64 guardado en Firestore/Room de vuelta a Bitmap
    fun base64ToBitmap(base64Str: String): Bitmap? {
        return try {
            val decodedBytes = Base64.decode(base64Str, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        } catch (e: Exception) {
            null
        }
    }
}