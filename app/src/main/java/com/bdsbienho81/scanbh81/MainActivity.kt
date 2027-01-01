package com.bdsbienho81.scanbh81

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.*
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.location.LocationServices
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private var googleMap: GoogleMap? = null
    private lateinit var mapController: ParcelMapController
    private var currentMapType = GoogleMap.MAP_TYPE_HYBRID

    private lateinit var tvParcelTitle: TextView
    private lateinit var tvParcelMeta: TextView
    private lateinit var infoChipCard: LinearLayout
    private lateinit var tvAreaPerimeter: TextView
    private lateinit var tvDistanceInfo: TextView
    private lateinit var scannerOverlay: FrameLayout
    private lateinit var scannerWebView: WebView
    private lateinit var btnMapType: Button

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingCameraPermissionRequest: PermissionRequest? = null

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris = WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data)
        filePathCallback?.onReceiveValue(uris)
        filePathCallback = null
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val locGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            enableMyLocationOnMap()
        }
        val camGranted = grants[Manifest.permission.CAMERA] == true
        pendingCameraPermissionRequest?.let { req ->
            if (camGranted) req.grant(req.resources) else req.deny()
            pendingCameraPermissionRequest = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mapController = ParcelMapController(this)
        bindViews()
        setupGoogleMap()
        setupScannerWebView()
        setupAdMobBanner()
        setupBackNavigation()
    }

    private fun bindViews() {
        tvParcelTitle = findViewById(R.id.tvParcelTitle)
        tvParcelMeta = findViewById(R.id.tvParcelMeta)
        infoChipCard = findViewById(R.id.infoChipCard)
        tvAreaPerimeter = findViewById(R.id.tvAreaPerimeter)
        tvDistanceInfo = findViewById(R.id.tvDistanceInfo)
        scannerOverlay = findViewById(R.id.scannerOverlay)
        scannerWebView = findViewById(R.id.scannerWebView)
        btnMapType = findViewById(R.id.btnMapType)

        btnMapType.setOnClickListener { cycleMapType() }
        findViewById<Button>(R.id.btnOpenScanner).setOnClickListener {
            scannerOverlay.visibility = View.VISIBLE
        }
        findViewById<Button>(R.id.btnCloseScanner).setOnClickListener {
            scannerOverlay.visibility = View.GONE
        }
        findViewById<Button>(R.id.btnFitParcel).setOnClickListener {
            val map = googleMap ?: return@setOnClickListener
            if (mapController.currentParcel != null) {
                mapController.fitParcel(map)
            } else {
                Toast.makeText(this, "Chưa có thửa đất. Nhấn 'Quét sổ đỏ' trước nhé!", Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btnDirections).setOnClickListener {
            val p = mapController.currentParcel
            if (p == null) {
                Toast.makeText(this, "Chưa có tọa độ thửa đất để chỉ đường.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val url = String.format(
                "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f&travelmode=driving",
                p.centroidLat, p.centroidLng
            )
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        findViewById<Button>(R.id.btnShareParcel).setOnClickListener { openShareMenu() }
    }

    private fun setupGoogleMap() {
        val mapFrag = supportFragmentManager.findFragmentById(R.id.mapFragment) as SupportMapFragment
        mapFrag.getMapAsync(this)
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        map.mapType = currentMapType
        map.uiSettings.apply {
            isZoomControlsEnabled = true
            isCompassEnabled = true
            isMyLocationButtonEnabled = true
            isMapToolbarEnabled = false
        }
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(14.0465, 108.0015), 13f))
        enableMyLocationOnMap()
    }

    private fun cycleMapType() {
        val map = googleMap ?: return
        when (currentMapType) {
            GoogleMap.MAP_TYPE_HYBRID -> {
                currentMapType = GoogleMap.MAP_TYPE_SATELLITE
                btnMapType.text = "Vệ tinh"
            }
            GoogleMap.MAP_TYPE_SATELLITE -> {
                currentMapType = GoogleMap.MAP_TYPE_NORMAL
                btnMapType.text = "Phố"
            }
            else -> {
                currentMapType = GoogleMap.MAP_TYPE_HYBRID
                btnMapType.text = "Vệ tinh+"
            }
        }
        map.mapType = currentMapType
    }

    @SuppressLint("MissingPermission")
    private fun enableMyLocationOnMap() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED) {
            googleMap?.isMyLocationEnabled = true
            updateDistanceFromCurrentGps()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun updateDistanceFromCurrentGps() {
        val p = mapController.currentParcel ?: return
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (fine != PackageManager.PERMISSION_GRANTED) return

        val fused = LocationServices.getFusedLocationProviderClient(this)
        fused.lastLocation.addOnSuccessListener { loc: Location? ->
            if (loc != null) {
                val results = FloatArray(1)
                Location.distanceBetween(loc.latitude, loc.longitude, p.centroidLat, p.centroidLng, results)
                val meters = results[0]
                val txt = if (meters < 1000f) "${meters.toInt()} m" else String.format("%.2f km", meters / 1000f)
                tvDistanceInfo.text = "Cách bạn: $txt (đường chim bay)"
                tvDistanceInfo.visibility = View.VISIBLE
            }
        }
    }

    private fun openShareMenu() {
        val p = mapController.currentParcel
        val map = googleMap
        if (p == null || map == null) {
            Toast.makeText(this, "Hãy quét 1 thửa đất trước khi chia sẻ!", Toast.LENGTH_SHORT).show()
            return
        }
        val items = arrayOf(
            "📸 Chia sẻ Ảnh thẻ vệ tinh Google (.PNG)",
            "🗺️ Gửi file .KML (Mở Google Earth)",
            "💬 Gửi tin nhắn tóm tắt BĐS qua Zalo"
        )
        AlertDialog.Builder(this)
            .setTitle("Chia sẻ ${p.name}")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> ShareHelper.shareMapSnapshotCard(this, map, p)
                    1 -> ShareHelper.shareKmlFile(this, p)
                    2 -> ShareHelper.shareZaloSummary(this, p)
                }
            }
            .show()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupScannerWebView() {
        scannerWebView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
        }

        val bridge = WebBridge(
            context = this,
            onParcelReceived = { json ->
                runOnUiThread {
                    val parcel = mapController.parseParcelJson(json)
                    val map = googleMap
                    if (parcel != null && map != null) {
                        scannerOverlay.visibility = View.GONE
                        mapController.renderParcel(map, parcel, animateCamera = true)
                        tvParcelTitle.text = "${parcel.name} • BDS Biển Hồ 81"
                        tvParcelMeta.text = parcel.provinceName
                        tvAreaPerimeter.text = String.format(
                            "DT: %.2f m²  •  CV: %.2f m  •  %d đỉnh",
                            parcel.areaM2, parcel.perimeterM, parcel.vertices.size
                        )
                        infoChipCard.visibility = View.VISIBLE
                        updateDistanceFromCurrentGps()
                    }
                }
            },
            onCloseScanner = {
                runOnUiThread { scannerOverlay.visibility = View.GONE }
            }
        )
        scannerWebView.addJavascriptInterface(bridge, "AndroidBridge")

        scannerWebView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                val cam = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CAMERA)
                if (cam == PackageManager.PERMISSION_GRANTED) {
                    request.grant(request.resources)
                } else {
                    pendingCameraPermissionRequest = request
                    permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    fileChooserLauncher.launch(params.createIntent())
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }

        scannerWebView.loadUrl("file:///android_asset/www/index.html")
    }

    private fun setupAdMobBanner() {
        MobileAds.initialize(this) {}
        val container = findViewById<FrameLayout>(R.id.adBannerContainer)
        val adView = AdView(this).apply {
            adUnitId = BuildConfig.ADMOB_BANNER_ID
            setAdSize(AdSize.BANNER)
        }
        container.removeAllViews()
        container.addView(adView)
        adView.loadAd(AdRequest.Builder().build())
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (scannerOverlay.visibility == View.VISIBLE) {
                    scannerOverlay.visibility = View.GONE
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }
}
