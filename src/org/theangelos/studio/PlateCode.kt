/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.WriterException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.math.max
import org.json.JSONException
import org.json.JSONObject
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle

/** A look with the name of whoever signed it. */
internal class Signed(val look: AngelStyle, val author: String)

/**
 * The writing on a plate: a look inside a QR code.
 *
 * The bytes are compressed and written in base 45 (RFC 9285), whose alphabet is the one QR codes
 * pack best. It stays small enough to survive the compression of messaging apps.
 */
internal object PlateCode {
    private const val MARK = "ANGEL1:"
    private const val ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"
    private const val MAX_AUTHOR = 24
    /** Far more than any look needs. A plate may come from anyone. */
    private const val MAX_BYTES = 32 * 1024
    private const val MAX_SIDE = 2400

    /** The modules of the code, dark on transparent, one pixel each. Null if it does not fit. */
    fun draw(signed: Signed, ink: Int): Bitmap? {
        val hints =
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 0)
        val matrix =
            try {
                QRCodeWriter().encode(write(signed), BarcodeFormat.QR_CODE, 0, 0, hints)
            } catch (e: WriterException) {
                Log.e(TAG, "The look does not fit in a plate", e)
                return null
            }
        val pixels =
            IntArray(matrix.width * matrix.height) {
                if (matrix.get(it % matrix.width, it / matrix.width)) ink else 0
            }
        return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    }

    /** Looks for a plate in a picture. Null if there is none or it cannot be opened. */
    fun find(context: Context, picture: Uri): Signed? {
        val bitmap =
            try {
                val source = ImageDecoder.createSource(context.contentResolver, picture)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val side = max(info.size.width, info.size.height)
                    if (side > MAX_SIDE) {
                        decoder.setTargetSize(
                            max(1, info.size.width * MAX_SIDE / side),
                            max(1, info.size.height * MAX_SIDE / side),
                        )
                    }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Could not open the picture", e)
                return null
            } catch (e: SecurityException) {
                Log.w(TAG, "Not allowed to open the picture", e)
                return null
            }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return scan(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))?.let(::read)
    }

    private fun scan(source: LuminanceSource): String? {
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source))) {
            try {
                return QRCodeReader().decode(BinaryBitmap(binarizer), hints).text
            } catch (e: ReaderException) {
                // The other way of telling dark from light may still work.
            }
        }
        return null
    }

    private fun write(signed: Signed): String {
        // Whatever is as it comes does not have to be said.
        val look =
            AngelOptions.all.fold(signed.look) { look, option ->
                if (look[option] == option.default) look.reset(option) else look
            }
        val json = JSONObject().put("look", JSONObject(look.toJson()))
        val author = signed.author.trim().take(MAX_AUTHOR)
        if (author.isNotEmpty()) json.put("by", author)
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setDictionary(Dictionary)
        deflater.setInput(json.toString().toByteArray())
        deflater.finish()
        val out = ByteArrayOutputStream()
        val block = ByteArray(1024)
        while (!deflater.finished()) out.write(block, 0, deflater.deflate(block))
        deflater.end()
        return MARK + base45(out.toByteArray())
    }

    private fun read(text: String): Signed? {
        if (!text.startsWith(MARK)) return null
        val bytes = bytes(text.substring(MARK.length)) ?: return null
        val inflater = Inflater(true)
        // Raw data needs one more byte to finish.
        inflater.setInput(bytes + 0)
        inflater.setDictionary(Dictionary)
        val out = ByteArrayOutputStream()
        val block = ByteArray(1024)
        try {
            while (!inflater.finished()) {
                val count = inflater.inflate(block)
                if (count == 0 && !inflater.finished()) return null
                out.write(block, 0, count)
                if (out.size() > MAX_BYTES) return null
            }
            val json = JSONObject(out.toString(Charsets.UTF_8.name()))
            val look = AngelStyle.fromJson(json.getJSONObject("look").toString()) ?: return null
            // Written by someone else, so nothing that could break the line.
            val author = json.optString("by").filterNot { it.isISOControl() }.take(MAX_AUTHOR)
            return Signed(look, author)
        } catch (e: DataFormatException) {
            Log.w(TAG, "The plate is damaged", e)
        } catch (e: JSONException) {
            Log.w(TAG, "The plate does not have a look", e)
        } finally {
            inflater.end()
        }
        return null
    }

    private fun base45(bytes: ByteArray) = buildString {
        for (i in bytes.indices step 2) {
            val first = bytes[i].toInt() and 0xff
            val pair = i + 1 < bytes.size
            var value = if (pair) first * 256 + (bytes[i + 1].toInt() and 0xff) else first
            repeat(if (pair) 3 else 2) {
                append(ALPHABET[value % 45])
                value /= 45
            }
        }
    }

    private fun bytes(text: String): ByteArray? {
        val out = ByteArrayOutputStream()
        for (group in text.chunked(3)) {
            if (group.length == 1) return null
            var value = 0
            for (letter in group.reversed()) {
                val digit = ALPHABET.indexOf(letter)
                if (digit < 0) return null
                value = value * 45 + digit
            }
            if (value > if (group.length == 3) 0xffff else 0xff) return null
            if (group.length == 3) out.write(value shr 8)
            out.write(value and 0xff)
        }
        return out.toByteArray()
    }

    private const val TAG = "AngelStudio"

    /**
     * What looks usually say, which then takes almost no room. Never change it, not even to add new
     * options: plates already sent could not be read. A new one needs a new [MARK].
     */
    private val Dictionary =
        """
            {"look":{
            "color.pigment":,"color.hue":,"color.saturation":,"color.ground":,"color.system":,
            "color.palette":,"material.blur":,"material.veil":,"material.opacity":,
            "material.grain":,"material.rim":,"material.tier":,"type.display":,"type.text":,
            "type.lock":,"type.system":,"type.weight":,"type.capitals":,"lock.ink":,"lock.big":,
            "lock.depth":,"lock.media":,"lock.charge":,"shape.corners":,"shape.dialogs":,
            "shape.icons":,"shape.icon_oil":,"motion.speed":,"motion.bounce":,"motion.system":,
            "motion.haptics":,"control.enabled":,"control.order":,"control.connections":,
            "control.sliders":,"control.slider_shape":,"control.slider_percent":,
            "control.mirrored":,"control.volume":,"control.gap":,"control.margin":,
            "control.mascot":,"control.remarks":,"tile.columns":,"tile.rows_compact":,
            "tile.shape":,"tile.fill":,"tile.idle":,"tile.palette":,"tile.size":,"tile.icon":,
            "tile.labels":,"tile.label_size":,"notification.corners":,"notification.gap":,
            "volume.corners":,"volume.width":,"volume.height":,"notification.opacity":,
            "notification.text":,"notification.media":,"notification.media_color":,
            "home.icons":,"home.names":,"home.blur":,"home.menu_blur":,"home.menu_corners":,
            "home.dots":,"bar.clock":,"bar.seconds":,"bar.battery":,"bar.percent":,
            "bar.clock_size":,"bar.icons":,"bar.battery_size":,"bar.inset":,"bar.pulldown":,
            "bar.sleep":,"handle.visible":,"handle.width":,"handle.thickness":,"back.corners":,
            "back.size":,"back.arrow":,true,"by":"
            """
            .filterNot { it.isWhitespace() }
            .toByteArray()
}
