package com.bdsbienho81.scanbh81

import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import com.google.android.gms.maps.GoogleMap
import java.io.File
import java.io.FileOutputStream

object ShareHelper {

    fun shareMapSnapshotCard(context: Context, googleMap: GoogleMap, parcel: ParcelData) {
        googleMap.snapshot { mapBitmap ->
            if (mapBitmap == null) return@snapshot
            val footerH = 150
            val out = Bitmap.createBitmap(mapBitmap.width, mapBitmap.height + footerH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawBitmap(mapBitmap, 0f, 0f, null)

            val bgPaint = Paint().apply { color = Color.parseColor("#0F172A") }
            canvas.drawRect(0f, mapBitmap.height.toFloat(), out.width.toFloat(), out.height.toFloat(), bgPaint)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 36f
                typeface = Typeface.DEFAULT_BOLD
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FDE047")
                textSize = 28f
                typeface = Typeface.DEFAULT_BOLD
            }
            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                textSize = 22f
            }

            val baseY = mapBitmap.height.toFloat()
            canvas.drawText("${parcel.name} • ${parcel.provinceName}", 28f, baseY + 46f, titlePaint)
            canvas.drawText(
                String.format("DT: %.2f m²  |  CV: %.2f m  |  %d đỉnh", parcel.areaM2, parcel.perimeterM, parcel.vertices.size),
                28f, baseY + 90f, subPaint
            )
            canvas.drawText("ScanBH81 • BDS Biển Hồ 81 (Zalo: 08.8888.7781)", 28f, baseY + 128f, brandPaint)

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val pngFile = File(exportDir, "scanbh81_${System.currentTimeMillis()}.png")
            FileOutputStream(pngFile).use { fos -> out.compress(Bitmap.CompressFormat.PNG, 95, fos) }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pngFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, buildZaloSummaryText(parcel))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Chia sẻ ảnh thửa đất qua Zalo / Facebook"))
        }
    }

    fun shareKmlFile(context: Context, parcel: ParcelData) {
        if (parcel.vertices.isEmpty()) return
        val ring = (parcel.vertices + parcel.vertices.first())
            .joinToString(" ") { String.format("%.7f,%.7f,0", it.lng, it.lat) }

        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <name>${parcel.name}</name>
                <Style id="pStyle">
                  <LineStyle><color>ff15ccfa</color><width>3</width></LineStyle>
                  <PolyStyle><color>4d3b82f6</color></PolyStyle>
                </Style>
                <Placemark>
                  <name>${parcel.name}</name>
                  <styleUrl>#pStyle</styleUrl>
                  <Polygon>
                    <outerBoundaryIs><LinearRing><coordinates>$ring</coordinates></LinearRing></outerBoundaryIs>
                  </Polygon>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val kmlFile = File(exportDir, "scanbh81_${System.currentTimeMillis()}.kml")
        kmlFile.writeText(kml, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", kmlFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.google-earth.kml+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Gửi file .KML qua Zalo / Google Earth"))
    }

    fun shareZaloSummary(context: Context, parcel: ParcelData) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, buildZaloSummaryText(parcel))
        }
        context.startActivity(Intent.createChooser(intent, "Gửi thông tin thửa đất"))
    }

    private fun buildZaloSummaryText(parcel: ParcelData): String {
        val mapLink = String.format("https://www.google.com/maps?q=%.6f,%.6f", parcel.centroidLat, parcel.centroidLng)
        return buildString {
            appendLine("📍 ${parcel.name.uppercase()} — ${parcel.provinceName}")
            appendLine(String.format("📐 Diện tích: %.2f m² | Chu vi: %.2f m (%d đỉnh)", parcel.areaM2, parcel.perimeterM, parcel.vertices.size))
            appendLine("🗺️ Google Maps: $mapLink")
            append("(Quét bằng ScanBH81 — BDS Biển Hồ 81)")
        }
    }
}
