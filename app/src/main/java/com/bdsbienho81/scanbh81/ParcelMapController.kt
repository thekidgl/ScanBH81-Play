package com.bdsbienho81.scanbh81

import android.content.Context
import android.graphics.*
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt

data class ParcelVertex(
    val id: Int,
    val x: Double,
    val y: Double,
    val lat: Double,
    val lng: Double,
    val calcLen: Double
)

data class ParcelData(
    val name: String,
    val provinceName: String,
    val areaM2: Double,
    val perimeterM: Double,
    val centroidLat: Double,
    val centroidLng: Double,
    val vertices: List<ParcelVertex>
)

class ParcelMapController(private val context: Context) {

    var currentParcel: ParcelData? = null
        private set

    private var activePolygon: Polygon? = null
    private val activeMarkers = mutableListOf<Marker>()

    fun parseParcelJson(jsonStr: String): ParcelData? {
        return try {
            val obj = JSONObject(jsonStr)
            val arr = obj.optJSONArray("points") ?: JSONArray()
            val list = mutableListOf<ParcelVertex>()
            var sumLat = 0.0
            var sumLng = 0.0

            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val lat = p.optDouble("lat", Double.NaN)
                val lng = p.optDouble("lng", Double.NaN)
                if (lat.isNaN() || lng.isNaN()) continue
                sumLat += lat
                sumLng += lng
                list.add(
                    ParcelVertex(
                        id = p.optInt("id", i + 1),
                        x = p.optDouble("x", 0.0),
                        y = p.optDouble("y", 0.0),
                        lat = lat,
                        lng = lng,
                        calcLen = p.optDouble("calcLen", 0.0)
                    )
                )
            }
            if (list.isEmpty()) return null

            val cLat = obj.optDouble("centroidLat", sumLat / list.size)
            val cLng = obj.optDouble("centroidLng", sumLng / list.size)

            ParcelData(
                name = obj.optString("parcelName", "Thửa đất mới").ifBlank { "Thửa đất mới" },
                provinceName = obj.optString("provinceName", ""),
                areaM2 = obj.optDouble("areaM2", 0.0),
                perimeterM = obj.optDouble("perimeterM", 0.0),
                centroidLat = cLat,
                centroidLng = cLng,
                vertices = list
            )
        } catch (_: Exception) {
            null
        }
    }

    fun renderParcel(googleMap: GoogleMap, parcel: ParcelData, animateCamera: Boolean = true) {
        clearMap()
        currentParcel = parcel
        val pts = parcel.vertices
        if (pts.isEmpty()) return

        val latLngs = pts.map { LatLng(it.lat, it.lng) }

        if (latLngs.size >= 3) {
            activePolygon = googleMap.addPolygon(
                PolygonOptions()
                    .addAll(latLngs)
                    .strokeColor(Color.parseColor("#FACC15"))
                    .strokeWidth(7f)
                    .fillColor(Color.argb(72, 59, 130, 246))
                    .zIndex(2f)
            )
        }

        if (pts.size >= 2) {
            val edgeCount = if (pts.size >= 3) pts.size else 1
            for (i in 0 until edgeCount) {
                val p1 = pts[i]
                val p2 = pts[(i + 1) % pts.size]
                val mid = LatLng((p1.lat + p2.lat) / 2.0, (p1.lng + p2.lng) / 2.0)
                val bearing = calcBearingDeg(p1.lat, p1.lng, p2.lat, p2.lng)
                val normalBearing = (bearing + 90.0) % 360.0
                val dirInfo = bearingToVietnameseDirection(normalBearing)
                val lenLabel = String.format("%.2f m", p1.calcLen)

                val edgeMarker = googleMap.addMarker(
                    MarkerOptions()
                        .position(mid)
                        .anchor(0.5f, 0.5f)
                        .icon(BitmapDescriptorFactory.fromBitmap(createEdgeLabelBitmap(lenLabel)))
                        .title("Cạnh ${p1.id} → ${p2.id}: $lenLabel")
                        .snippet("Hướng vuông góc cạnh: $dirInfo")
                        .zIndex(3f)
                )
                if (edgeMarker != null) activeMarkers.add(edgeMarker)
            }
        }

        for (pt in pts) {
            val vMarker = googleMap.addMarker(
                MarkerOptions()
                    .position(LatLng(pt.lat, pt.lng))
                    .anchor(0.5f, 0.5f)
                    .icon(BitmapDescriptorFactory.fromBitmap(createVertexBitmap(pt.id.toString())))
                    .title("Đỉnh số ${pt.id} (${parcel.name})")
                    .snippet(String.format("VN-2000: X=%.2f, Y=%.2f", pt.x, pt.y))
                    .zIndex(4f)
            )
            if (vMarker != null) activeMarkers.add(vMarker)
        }

        if (animateCamera) {
            fitParcel(googleMap)
        }
    }

    fun fitParcel(googleMap: GoogleMap) {
        val parcel = currentParcel ?: return
        if (parcel.vertices.size == 1) {
            val p = parcel.vertices[0]
            googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lng), 19f))
            return
        }
        val builder = LatLngBounds.Builder()
        parcel.vertices.forEach { builder.include(LatLng(it.lat, it.lng)) }
        try {
            googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(builder.build(), 130))
        } catch (_: Exception) {
            googleMap.moveCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(parcel.centroidLat, parcel.centroidLng), 18f
                )
            )
        }
    }

    fun clearMap() {
        activePolygon?.remove()
        activePolygon = null
        activeMarkers.forEach { it.remove() }
        activeMarkers.clear()
    }

    fun calcBearingDeg(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLng = (lng2 - lng1) * cos(Math.toRadians((lat1 + lat2) / 2.0))
        val dLat = lat2 - lat1
        val deg = Math.toDegrees(atan2(dLng, dLat))
        return (deg + 360.0) % 360.0
    }

    fun bearingToVietnameseDirection(deg: Double): String {
        val d = ((deg % 360.0) + 360.0) % 360.0
        val name = when {
            d >= 337.5 || d < 22.5 -> "Bắc (Đông Tứ Trạch)"
            d < 67.5 -> "Đông Bắc (Tây Tứ Trạch)"
            d < 112.5 -> "Đông (Đông Tứ Trạch)"
            d < 157.5 -> "Đông Nam (Đông Tứ Trạch)"
            d < 202.5 -> "Nam (Đông Tứ Trạch)"
            d < 247.5 -> "Tây Nam (Tây Tứ Trạch)"
            d < 292.5 -> "Tây (Tây Tứ Trạch)"
            else -> "Tây Bắc (Tây Tứ Trạch)"
        }
        return "$name • ${d.roundToInt()}°"
    }

    private fun createVertexBitmap(text: String): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (24 * density).roundToInt()
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f
        val r = size / 2f - 2f * density

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DC2626")
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (if (text.length >= 3) 9f else 11f) * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        canvas.drawCircle(cx, cy, r, fillPaint)
        canvas.drawCircle(cx, cy, r, strokePaint)
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, cx, cy - yOffset, textPaint)
        return bmp
    }

    private fun createEdgeLabelBitmap(text: String): Bitmap {
        val density = context.resources.displayMetrics.density
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE047")
            textSize = 10.5f * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val padX = (6 * density).roundToInt()
        val padY = (3 * density).roundToInt()
        val textW = textPaint.measureText(text).roundToInt()
        val w = textW + padX * 2
        val h = (18 * density).roundToInt() + padY

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(1f, 1f, w - 1f, h - 1f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 15, 23, 42)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FACC15")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }

        canvas.drawRoundRect(rect, 5f * density, 5f * density, bgPaint)
        canvas.drawRoundRect(rect, 5f * density, 5f * density, borderPaint)
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, w / 2f, h / 2f - yOffset, textPaint)
        return bmp
    }
}
