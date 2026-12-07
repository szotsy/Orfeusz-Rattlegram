package com.aicodix.rattlegram;

import android.Manifest;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import org.maplibre.android.MapLibre;
import org.maplibre.android.annotations.Marker;
import org.maplibre.android.annotations.MarkerOptions;
import org.maplibre.android.annotations.Polyline;
import org.maplibre.android.annotations.PolylineOptions;
import org.maplibre.android.annotations.IconFactory;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.geometry.LatLngBounds;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.MapLibreMap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MapActivity extends AppCompatActivity implements LocationListener, SensorEventListener {
    private static final int LOCATION_PERMISSION_REQUEST = 41;
    private static final String STYLE_URL = "asset://styles/orfeusz_outdoor.json";
    private static final String LOCATION_MARKER = "[[OR_LOC:";
    private static final String OUTGOING_MARKER = "[[OR_OUT]]";
    private static final int OR_GREEN = Color.rgb(105, 240, 46);
    private MapView mapView;
    private OfflinePositionView offlineView;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private FrameLayout mapContainer;
    private MapLibreMap map;
    private LocationManager locationManager;
    private Marker ownMarker;
    private Polyline connectionLine;
    private TextView connectionInfo;
    private Location ownLocation;
    private SharedPreferences operatorPreferences;
    // Position markers are updated only by the SharedPreferences location event.
    private final SharedPreferences.OnSharedPreferenceChangeListener locationListener = (prefs, key) -> {
        if (key != null && key.startsWith("operatorLocation_"))
            refreshOperatorFromPreferences(key.substring("operatorLocation_".length()));
    };
    private final Map<Marker, Operator> operatorMarkers = new HashMap<>();
    private final Map<String, Operator> operators = new HashMap<>();
    private String selectedCallsign;
    private boolean centeredOnLocation;
    private boolean headingUp = false;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private float compassAzimuth = Float.NaN;
    private TextView compassInfo;
    private TextView onlineButton, offlineButton;
    private boolean offlineMode;
    private boolean initialAutoFitDone;
    private float offlineZoom = 1f, pinchStart = 0f, pinchZoomStart = 1f;

    private static class Operator {
        String callsign;
        double latitude, longitude;
        int color;
        long updatedAt;
        long lastAgeMinute = -1L;
        Marker marker;
        Operator(String callsign, double latitude, double longitude, int color, long updatedAt) { this.callsign = callsign; this.latitude = latitude; this.longitude = longitude; this.color = color; this.updatedAt = updatedAt; }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        MapLibre.getInstance(this);
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(17, 24, 29));
        final int screenWidthDp = getResources().getConfiguration().screenWidthDp;
        final int controlHeightDp = screenWidthDp < 360 ? 42 : (screenWidthDp < 420 ? 46 : 50);
        final int controlTextSp = screenWidthDp < 360 ? 10 : (screenWidthDp < 420 ? 11 : 13);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        actions.setPadding(dp(2), dp(2), dp(2), dp(2));
        actions.setBackgroundColor(Color.rgb(25, 35, 40));
        actions.setVisibility(View.VISIBLE);
        actions.setAlpha(1f);
        TextView compassButton = createMapControl("ÉSZAK", controlTextSp);
        onlineButton = createMapControl("TÉRKÉP", controlTextSp);
        offlineButton = createMapControl("RADAR", controlTextSp);
        TextView[] controls = {compassButton, onlineButton, offlineButton};
        for (TextView control : controls) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(controlHeightDp), 1f);
            params.setMargins(dp(2), 0, dp(2), 0);
            actions.addView(control, params);
        }
        actions.setMinimumHeight(dp(controlHeightDp + 4));
        actions.setFocusable(false);
        mapView = new MapView(this);
        offlineView = new OfflinePositionView(this);
        connectionInfo = new TextView(this);
        connectionInfo.setTextColor(Color.WHITE);
        connectionInfo.setTextSize(13);
        connectionInfo.setGravity(Gravity.CENTER);
        connectionInfo.setMaxLines(2);
        connectionInfo.setMinHeight(dp(48));
        connectionInfo.setPadding(dp(12), dp(7), dp(12), dp(7));
        connectionInfo.setBackgroundColor(Color.rgb(25, 35, 40));
        connectionInfo.setVisibility(View.VISIBLE);
        connectionInfo.setText("Válassz állomást a távolság kijelzéséhez");
        compassInfo = new TextView(this);
        compassInfo.setTextColor(Color.WHITE); compassInfo.setTextSize(13); compassInfo.setGravity(Gravity.CENTER);
        compassInfo.setPadding(dp(10), dp(6), dp(10), dp(6)); compassInfo.setBackgroundColor(Color.rgb(25,35,40));
        compassInfo.setText("Iránytű: —");
        TextView attribution = new TextView(this);
        attribution.setText(R.string.map_attribution);
        attribution.setTextColor(Color.WHITE);
        attribution.setTextSize(11);
        attribution.setGravity(Gravity.CENTER);
        attribution.setPadding(dp(6), dp(4), dp(6), dp(4));
        attribution.setBackgroundColor(Color.rgb(25, 35, 40));
        // Map controls are an always-on overlay above BOTH map renderers.
        // Adding this last guarantees it stays visible over the offline radar.
        mapContainer = new FrameLayout(this);
        mapContainer.addView(mapView, new FrameLayout.LayoutParams(-1, -1));
        mapContainer.addView(offlineView, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout mapOverlay = new LinearLayout(this);
        mapOverlay.setOrientation(LinearLayout.VERTICAL);
        mapOverlay.setGravity(Gravity.TOP);
        mapOverlay.setBackgroundColor(Color.TRANSPARENT);
        actions.setVisibility(View.VISIBLE);
        actions.setAlpha(1f);
        mapOverlay.addView(actions, new LinearLayout.LayoutParams(-1, dp(controlHeightDp + 4)));
        connectionInfo.setVisibility(View.VISIBLE);
        connectionInfo.setBackgroundColor(Color.rgb(25, 35, 40));
        mapOverlay.addView(connectionInfo, new LinearLayout.LayoutParams(-1, -2));
        compassInfo.setVisibility(View.VISIBLE);
        compassInfo.setBackgroundColor(Color.rgb(25, 35, 40));
        mapOverlay.addView(compassInfo, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams overlayParams = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        mapOverlay.setVisibility(View.VISIBLE);
        mapOverlay.setAlpha(1f);
        mapOverlay.setElevation(dp(24));
        mapOverlay.setTranslationZ(dp(24));
        mapOverlay.setClipChildren(false);
        mapOverlay.setClipToPadding(false);
        actions.setElevation(dp(25));
        connectionInfo.setElevation(dp(25));
        compassInfo.setElevation(dp(25));
        mapContainer.addView(mapOverlay, overlayParams);
        mapOverlay.bringToFront();
        root.addView(mapContainer, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(attribution);
        setContentView(root);
        mapView.onCreate(savedInstanceState);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) { rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR); if (rotationSensor == null) rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ORIENTATION); }
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        updateNetworkMode();
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network network) { runOnUiThread(() -> updateNetworkMode()); }
            @Override public void onLost(Network network) { runOnUiThread(() -> updateNetworkMode()); }
            @Override public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) { runOnUiThread(() -> updateNetworkMode()); }
        };
        try { connectivityManager.registerDefaultNetworkCallback(networkCallback); } catch (Exception ignored) { }
        operatorPreferences = getSharedPreferences("operator_locations", MODE_PRIVATE);
        loadOperatorPositions();
        updateDistanceInfo();
        compassButton.setOnClickListener(v -> {
            headingUp = !headingUp;
            compassButton.setText(headingUp ? "IRÁNYBA" : "ÉSZAK");
            updateMapControlStates(compassButton);
            applyMapOrientation();
            if (offlineView != null) offlineView.invalidate();
        });
        onlineButton.setOnClickListener(v -> setMapMode(false));
        offlineButton.setOnClickListener(v -> setMapMode(true));
        updateMapControlStates(compassButton);
        mapView.getMapAsync(mapLibreMap -> {
            map = mapLibreMap;
            map.setStyle(STYLE_URL, style -> {
                boolean shared = getIntent().hasExtra("location_latitude") && getIntent().hasExtra("location_longitude");
                double lat = getIntent().getDoubleExtra("location_latitude", 46.84);
                double lon = getIntent().getDoubleExtra("location_longitude", 16.84);
                map.setCameraPosition(new CameraPosition.Builder().target(new LatLng(lat, lon))
                        .zoom(shared ? 14.0 : 9.0).bearing(0.0).build());
                map.getUiSettings().setScrollGesturesEnabled(true);
                map.getUiSettings().setRotateGesturesEnabled(false);
                map.getUiSettings().setTiltGesturesEnabled(false);
                map.getUiSettings().setZoomGesturesEnabled(true);
                loadOperatorPositions();
                if (shared) {
                    centeredOnLocation = true;
                    String sharedCallsign = getIntent().getStringExtra("location_callsign");
                    if (sharedCallsign == null || sharedCallsign.trim().isEmpty()) sharedCallsign = getString(R.string.map_shared_location);
                    SharedPreferences prefs = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE);
                    String ownCall = prefs.getString("callSign", "").trim().toUpperCase(Locale.ROOT);
                    if (!sharedCallsign.equalsIgnoreCase(ownCall)) {
                        sharedCallsign = sharedCallsign.trim().toUpperCase(Locale.ROOT);
                        selectedCallsign = sharedCallsign;
                        Operator operator = operators.get(sharedCallsign);
                        if (operator == null) {
                            int markerColor = prefs.getInt("senderColor_" + sharedCallsign.toUpperCase(Locale.ROOT), Color.rgb(255, 138, 0));
                            operator = new Operator(sharedCallsign, lat, lon, markerColor, operatorPreferences.getLong("operatorLocationTime_" + sharedCallsign, System.currentTimeMillis()));
                            operators.put(sharedCallsign, operator);
                        } else {
                            operator.latitude = lat;
                            operator.longitude = lon;
                            operator.updatedAt = operatorPreferences.getLong("operatorLocationTime_" + sharedCallsign, System.currentTimeMillis());
                        }
                        if (operator.marker != null) {
                            map.removeMarker(operator.marker);
                            operatorMarkers.remove(operator.marker);
                        }
                        operator.marker = map.addMarker(new MarkerOptions().position(new LatLng(lat, lon))
                                .icon(IconFactory.getInstance(this).fromBitmap(createPin(operator.callsign, operator.color, operator.updatedAt)))
                                .title(operator.callsign));
                        operatorMarkers.put(operator.marker, operator);
                    }
                }
                showLastKnownLocation();
                fitAllPositions();
                // When opened from a received location message, immediately
                // connect that operator to the saved/current own GPS position.
                if (selectedCallsign != null) {
                    Operator selected = operators.get(selectedCallsign);
                    if (selected != null) drawConnection(selected);
                }
                map.setOnMarkerClickListener(marker -> {
                    Operator operator = operatorMarkers.get(marker);
                    if (operator != null) {
                        selectedCallsign = operator.callsign;
                        if (offlineView != null) offlineView.invalidate();
                        drawConnection(operator);
                        return true;
                    }
                    return false;
                });
                
            });
        });
    }

    private void updateNetworkMode() {
        if (!hasValidatedInternet()) setMapMode(true);
    }
    private boolean hasValidatedInternet() {
        try { Network n=connectivityManager==null?null:connectivityManager.getActiveNetwork(); NetworkCapabilities caps=n==null?null:connectivityManager.getNetworkCapabilities(n); return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED); }
        catch(Exception ignored){return false;}
    }
    private void setMapMode(boolean offline) {
        offlineMode=offline;
        if(offlineView!=null)offlineView.setVisibility(offline?View.VISIBLE:View.GONE);
        if(mapView!=null)mapView.setVisibility(offline?View.GONE:View.VISIBLE);
        if(onlineButton!=null)onlineButton.setEnabled(hasValidatedInternet());
        if(offlineButton!=null)offlineButton.setEnabled(!offline);
        if(offlineView!=null)offlineView.invalidate();
        updateMapControlStates(null);
    }

    private TextView createMapControl(String label, int textSizeSp) {
        TextView control = new TextView(this);
        control.setText(label);
        control.setTextColor(Color.WHITE);
        control.setTextSize(textSizeSp);
        control.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
        control.setGravity(Gravity.CENTER);
        control.setSingleLine(true);
        control.setIncludeFontPadding(false);
        control.setPadding(dp(1), 0, dp(1), 0);
        control.setMinWidth(0);
        control.setMinimumHeight(0);
        control.setMaxLines(1);
        control.setMinimumWidth(0);
        control.setVisibility(View.VISIBLE);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(38, 55, 61));
        background.setCornerRadius(dp(7));
        background.setStroke(dp(1), Color.rgb(75, 105, 110));
        control.setBackground(background);
        control.setClickable(true);
        control.setFocusable(true);
        return control;
    }

    private void updateMapControlStates(TextView compassButton) {
        setMapControlSelected(compassButton, headingUp);
        setMapControlSelected(onlineButton, !offlineMode && hasValidatedInternet());
        setMapControlSelected(offlineButton, offlineMode);
    }

    private void setMapControlSelected(TextView control, boolean selected) {
        if (control == null) return;
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? Color.rgb(48, 105, 58) : Color.rgb(38, 55, 61));
        background.setCornerRadius(dp(7));
        background.setStroke(dp(1), selected ? OR_GREEN : Color.rgb(75, 105, 110));
        control.setBackground(background);
        control.setTextColor(selected ? Color.rgb(220, 255, 220) : Color.WHITE);
    }

    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }

    private void loadOperatorPositions() {
        // Operator locations live in their own application-wide preference file.
        // Also import the previous MainActivity-private store for upgrade compatibility.
        SharedPreferences prefs = operatorPreferences;
        SharedPreferences legacyPrefs = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE);
        String ownCall = legacyPrefs.getString("callSign", "").trim().toUpperCase(Locale.ROOT);
        operators.clear();

        loadOperatorPositionsFrom(prefs, ownCall);
        loadOperatorPositionsFrom(legacyPrefs, ownCall);

        // Recover older location messages that predate persistent per-operator storage.
        for (int i = 99; i >= 0; i--) {
            String raw = legacyPrefs.getString("m" + i, null);
            if (raw == null) continue;
            if (raw.startsWith(OUTGOING_MARKER)) raw = raw.substring(OUTGOING_MARKER.length());
            if (!raw.startsWith(LOCATION_MARKER)) continue;
            int markerEnd = raw.indexOf("]]");
            if (markerEnd < 0) continue;
            String[] coords = raw.substring(LOCATION_MARKER.length(), markerEnd).split(",", 2);
            if (coords.length != 2) continue;
            String[] fields = raw.substring(markerEnd + 2).split("\\n", 2)[0].split(" - ", 3);
            if (fields.length < 2) continue;
            String sender = fields[1].trim().toUpperCase(Locale.ROOT);
            if (sender.isEmpty() || sender.equals(ownCall) || operators.containsKey(sender)) continue;
            try {
                double lat = Double.parseDouble(coords[0]), lon = Double.parseDouble(coords[1]);
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180) continue;
                int color = legacyPrefs.getInt("senderColor_" + sender, Color.rgb(255, 138, 0));
                operators.put(sender, new Operator(sender, lat, lon, color, 0L));
            } catch (NumberFormatException ignored) { }
        }

        String ownCoords = legacyPrefs.getString("ownLocation", null);
        if (ownCoords != null) {
            String[] own = ownCoords.split(",", 2);
            if (own.length == 2) {
                try {
                    Location savedOwn = new Location("saved");
                    savedOwn.setLatitude(Double.parseDouble(own[0]));
                    savedOwn.setLongitude(Double.parseDouble(own[1]));
                    onLocationChanged(savedOwn);
                } catch (NumberFormatException ignored) { }
            }
        }
        operatorMarkers.clear();
        if (map != null) {
            for (Operator operator : operators.values()) {
                operator.marker = map.addMarker(new MarkerOptions()
                        .position(new LatLng(operator.latitude, operator.longitude))
                        .icon(IconFactory.getInstance(this).fromBitmap(createPin(operator.callsign, operator.color, operator.updatedAt)))
                        .title(operator.callsign));
                operatorMarkers.put(operator.marker, operator);
            }
        }
        if (offlineView != null) offlineView.invalidate();
    }

    private void loadOperatorPositionsFrom(SharedPreferences prefs, String ownCall) {
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("operatorLocation_") || !(entry.getValue() instanceof String)) continue;
            String suffix = key.substring("operatorLocation_".length());
            String sender = suffix.trim().toUpperCase(Locale.ROOT);
            if (sender.isEmpty() || sender.equals(ownCall) || operators.containsKey(sender)) continue;
            String[] coords = ((String) entry.getValue()).split(",", 2);
            if (coords.length != 2) continue;
            try {
                double lat = Double.parseDouble(coords[0]), lon = Double.parseDouble(coords[1]);
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180) continue;
                int color = prefs.getInt("senderColor_" + suffix,
                        prefs.getInt("senderColor_" + sender, Color.rgb(255, 138, 0)));
                long time = prefs.getLong("operatorLocationTime_" + suffix,
                        prefs.getLong("operatorLocationTime_" + sender, 0L));
                operators.put(sender, new Operator(sender, lat, lon, color, time));
            } catch (NumberFormatException ignored) { }
        }
    }

    private void refreshOperatorFromPreferences(String callsign) {
        if (operatorPreferences == null) return;
        String id = callsign.trim().toUpperCase(Locale.ROOT);
        String own = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE)
                .getString("callSign", "").trim().toUpperCase(Locale.ROOT);
        if (id.isEmpty() || id.equals(own)) return;
        String raw = operatorPreferences.getString("operatorLocation_" + id, null);
        if (raw == null) return;
        String[] c = raw.split(",", 2);
        if (c.length != 2) return;
        try {
            double lat = Double.parseDouble(c[0]), lon = Double.parseDouble(c[1]);
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return;
            int color = operatorPreferences.getInt("senderColor_" + id, Color.rgb(255, 138, 0));
            long time = operatorPreferences.getLong("operatorLocationTime_" + id, System.currentTimeMillis());
            Operator op = operators.get(id);
            if (op == null) {
                op = new Operator(id, lat, lon, color, time);
                operators.put(id, op);
            } else if (Double.compare(op.latitude, lat) == 0
                    && Double.compare(op.longitude, lon) == 0
                    && op.color == color && op.updatedAt == time) {
                return;
            } else {
                op.latitude = lat;
                op.longitude = lon;
                op.color = color;
                op.updatedAt = time;
            }
            op.lastAgeMinute = System.currentTimeMillis() / 60000L;
            refreshOperatorMarker(op);
            if (selectedCallsign != null && selectedCallsign.equalsIgnoreCase(id))
                drawConnection(op);
            offlineZoom = 1f;
            fitAllPositions();
            if (offlineView != null) offlineView.invalidate();
            if (selectedCallsign != null && selectedCallsign.equalsIgnoreCase(id) && map != null) drawConnection(op);
        } catch (NumberFormatException ignored) { }
    }

    // Fit the initial view and every newly received remote position. Later manual zooms remain untouched.
    private void fitAllPositions() {
        if (ownLocation == null && operators.isEmpty()) return;
        if (offlineView != null) {
            offlineView.fitRangeToAllPositions();
            offlineView.invalidate();
        }
        if (map == null) return;
        try {
            LatLngBounds.Builder bounds = new LatLngBounds.Builder();
            boolean hasPoint = false;
            if (ownLocation != null) {
                bounds.include(new LatLng(ownLocation.getLatitude(), ownLocation.getLongitude()));
                hasPoint = true;
            }
            for (Operator op : operators.values()) {
                bounds.include(new LatLng(op.latitude, op.longitude));
                hasPoint = true;
            }
            if (!hasPoint) return;
            if (ownLocation != null && operators.isEmpty()) {
                map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(
                        new LatLng(ownLocation.getLatitude(), ownLocation.getLongitude()), 14.0));
            } else {
                map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngBounds(bounds.build(), dp(64)));
            }
            initialAutoFitDone = true;
        } catch (Exception ignored) { }
    }

    private void refreshOperatorMarker(Operator op) {
        if (map == null) return;
        if (op.marker != null) { map.removeMarker(op.marker); operatorMarkers.remove(op.marker); }
        op.marker = map.addMarker(new MarkerOptions().position(new LatLng(op.latitude, op.longitude))
                .icon(IconFactory.getInstance(this).fromBitmap(createPin(op.callsign, op.color, op.updatedAt))).title(op.callsign));
        operatorMarkers.put(op.marker, op);
    }

    private String formatAge(long time) {
        if (time <= 0L) return "régi adat";
        long mins = Math.max(0L, (System.currentTimeMillis() - time) / 60000L);
        if (mins < 1L) return "1 min";
        if (mins < 60L) return mins + " min";
        long h = mins / 60L, rem = mins % 60L;
        return rem == 0L ? h + "h" : h + "h" + rem + "min";
    }

    private Bitmap createPin(String label, int color, long updatedAt) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(dp(12));
        paint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        String age = label.equals(getString(R.string.map_own_short)) ? "" : formatAge(updatedAt);
        paint.setTextSize(dp(10)); float ageWidth = paint.measureText(age);
        paint.setTextSize(dp(12)); float textWidth = paint.measureText(label);
        int width = Math.max(dp(64), (int)Math.max(textWidth, ageWidth) + dp(18));
        int height = dp(68);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        paint.setColor(Color.BLACK);
        paint.setShadowLayer(dp(2), 0, dp(1), Color.BLACK);
        canvas.drawRoundRect(dp(2), dp(2), width - dp(2), dp(38), dp(7), dp(7), paint);
        paint.clearShadowLayer();
        paint.setColor(Color.rgb(25, 35, 40));
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(dp(2), dp(2), width - dp(2), dp(38), dp(7), dp(7), paint);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(3));
        canvas.drawRoundRect(dp(3), dp(3), width - dp(3), dp(37), dp(6), dp(6), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(12));
        canvas.drawText(label, width / 2f, dp(16), paint);
        paint.setTextSize(dp(10)); canvas.drawText(age, width / 2f, dp(31), paint);
        paint.setColor(color); Path pin = new Path();
        pin.moveTo(width / 2f - dp(9), dp(39)); pin.lineTo(width / 2f + dp(9), dp(39));
        pin.lineTo(width / 2f, dp(60)); pin.close(); canvas.drawPath(pin, paint);
        paint.setColor(Color.WHITE); canvas.drawCircle(width / 2f, dp(47), dp(5), paint);
        return bitmap;
    }

    private void updateDistanceInfo() {
        if (connectionInfo == null) return;
        if (selectedCallsign == null || !operators.containsKey(selectedCallsign)) {
            connectionInfo.setText(ownLocation == null
                    ? "GPS-helyzetre várakozás"
                    : "Válassz állomást a távolság kijelzéséhez");
            connectionInfo.setVisibility(View.VISIBLE);
            return;
        }
        Operator operator = operators.get(selectedCallsign);
        if (ownLocation == null) {
            connectionInfo.setText(operator.callsign + "\nSaját GPS-helyzetre várakozás");
            connectionInfo.setVisibility(View.VISIBLE);
            return;
        }
        float[] result = new float[1];
        Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(),
                operator.latitude, operator.longitude, result);
        Location destination = new Location("operator");
        destination.setLatitude(operator.latitude);
        destination.setLongitude(operator.longitude);
        float bearing = ownLocation.bearingTo(destination);
        String direction = String.format(Locale.getDefault(), "%.0f°", (bearing + 360f) % 360f);
        String distance = result[0] >= 1000f
                ? String.format(Locale.getDefault(), "%.1f km", Math.round(result[0] / 100f) / 10f)
                : String.format(Locale.getDefault(), "%.0f m", result[0]);
        connectionInfo.setText(operator.callsign + "\n" + distance + "  •  " + direction);
        connectionInfo.setVisibility(View.VISIBLE);
    }

    private void drawConnection(Operator operator) {
        if (connectionLine != null && map != null) {
            map.removePolyline(connectionLine);
            connectionLine = null;
        }
        updateDistanceInfo();
        if (ownLocation == null || map == null) return;
        LatLng from = new LatLng(ownLocation.getLatitude(), ownLocation.getLongitude());
        LatLng to = new LatLng(operator.latitude, operator.longitude);
        connectionLine = map.addPolyline(new PolylineOptions().add(from, to).color(OR_GREEN).width(3));
    }

    private void requestAndShowLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION_REQUEST);
            return;
        }
        showLastKnownLocation();
        try {
            if (locationManager != null) {
                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                    locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 5f, this);
                else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                    locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 5f, this);
            }
        } catch (SecurityException ignored) { }
    }

    private void showLastKnownLocation() {
        if (map == null) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            Location best = null;
            if (locationManager != null) {
                Location gps = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                Location network = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (gps != null) best = gps;
                if (network != null && (best == null || network.getTime() > best.getTime())) best = network;
            }
            if (best != null) onLocationChanged(best);
        } catch (SecurityException ignored) { }
    }

    @Override public void onLocationChanged(@NonNull Location location) {
        ownLocation = new Location(location);
        if (offlineView != null) offlineView.invalidate();
        if (!initialAutoFitDone && !operators.isEmpty()) fitAllPositions();
        if (map == null) return;
        LatLng position = new LatLng(location.getLatitude(), location.getLongitude());
        if (ownMarker != null) map.removeMarker(ownMarker);
        ownMarker = map.addMarker(new MarkerOptions().position(position)
                .icon(IconFactory.getInstance(this).fromBitmap(createPin(getString(R.string.map_own_short), OR_GREEN, 0L)))
                .title(getString(R.string.map_my_location)));
        double followZoom = centeredOnLocation ? map.getCameraPosition().zoom : 14.0;
        map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(
                new CameraPosition.Builder().target(position)
                        .zoom(followZoom)
                        .bearing(headingUp && !Float.isNaN(compassAzimuth) ? compassAzimuth : 0.0)
                        .build()));
        centeredOnLocation = true;
        if (selectedCallsign != null && operators.containsKey(selectedCallsign))
            drawConnection(operators.get(selectedCallsign));
        else
            updateDistanceInfo();
    }

    private void showDownloadWarning() {
        new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
                .setTitle(R.string.map_data_warning_title).setMessage(R.string.map_data_warning)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.okay, (dialog, which) ->
                        new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
                                .setMessage(R.string.map_download_unavailable).setPositiveButton(R.string.okay, null).show())
                .show();
    }

    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            boolean granted = false;
            for (int result : grantResults) if (result == PackageManager.PERMISSION_GRANTED) granted = true;
            if (granted) requestAndShowLocation();
            else Toast.makeText(this, R.string.map_location_permission, Toast.LENGTH_LONG).show();
        }
    }


    private class OfflinePositionView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float pinchStart = 0f, pinchZoomStart = 1f;
        private float autoRangeMeters = 2000f;
        void fitRangeToAllPositions() {
            if (ownLocation == null) return;
            float maxDistance = 0f;
            for (Operator op : operators.values()) {
                float[] result = new float[1];
                Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(), op.latitude, op.longitude, result);
                maxDistance = Math.max(maxDistance, result[0]);
            }
            autoRangeMeters = Math.max(2000f, (float)(Math.ceil((maxDistance * 1.15f) / 500f) * 500f));
        }
        OfflinePositionView(Context context) { super(context); setBackgroundColor(Color.rgb(13, 48, 29)); }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w=getWidth(), h=getHeight(), cx=w/2f, cy=h/2f;
            canvas.drawColor(Color.rgb(13,48,29));
            paint.setColor(Color.rgb(31,75,47)); paint.setStrokeWidth(dp(1));
            for(float x=0;x<w;x+=dp(36)) canvas.drawLine(x,0,x,h,paint);
            for(float y=0;y<h;y+=dp(36)) canvas.drawLine(0,y,w,y,paint);
            if(ownLocation==null){
                paint.setColor(Color.WHITE); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(16));
                canvas.drawText("Várakozás GPS-koordinátákra",cx,cy,paint);
                return;
            }
            canvas.save();
            if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(-compassAzimuth,cx,cy);
            float maxRadius=Math.min(w,h)*0.44f;
            float pxPerMeter=maxRadius/autoRangeMeters*offlineZoom;
            int ringStep = Math.max(500, (int)(Math.ceil(autoRangeMeters / 4f / 500f) * 500f));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1));
            for(int ring=ringStep;ring<=autoRangeMeters;ring+=ringStep){
                float rr=ring*pxPerMeter;
                if(rr>maxRadius*1.02f) break;
                paint.setColor(0x8878d8a0); canvas.drawCircle(cx,cy,rr,paint);
                paint.setStyle(Paint.Style.FILL); paint.setTextAlign(Paint.Align.LEFT);
                paint.setTextSize(dp(10)); paint.setColor(0xffd5e8d8);
                canvas.save();
                if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth,cx,cy);
                canvas.drawText(String.format(Locale.getDefault(),"%.1f",ring/1000f),cx+rr+dp(3),cy-dp(3),paint);
                canvas.restore();
                paint.setStyle(Paint.Style.STROKE);
            }
            paint.setStyle(Paint.Style.FILL);
            for(Operator op:operators.values()){
                float[] distanceBearing=new float[2];
                Location.distanceBetween(ownLocation.getLatitude(),ownLocation.getLongitude(),op.latitude,op.longitude,distanceBearing);
                float bearing=(float)Math.toRadians(distanceBearing[1]);
                float radius=distanceBearing[0]*pxPerMeter;
                float qx=cx+(float)Math.sin(bearing)*radius, qy=cy-(float)Math.cos(bearing)*radius;
                if(radius<=maxRadius){
                    if(op.callsign.equals(selectedCallsign)){
                        paint.setColor(0xff78d8a0); paint.setStrokeWidth(dp(2)); canvas.drawLine(cx,cy,qx,qy,paint);
                    }
                    paint.setColor(op.color); canvas.drawCircle(qx,qy,dp(9),paint);
                    paint.setColor(Color.WHITE); paint.setStyle(Paint.Style.STROKE); canvas.drawCircle(qx,qy,dp(9),paint); paint.setStyle(Paint.Style.FILL);
                    paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(12));
                    paint.setShadowLayer(dp(3), 0f, 0f, Color.BLACK);
                    canvas.save();
                    if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth,qx,qy);
                    canvas.drawText(op.callsign,qx,qy-dp(16),paint);
                    canvas.restore();
                    paint.clearShadowLayer();
                } else {
                    float edge=maxRadius-dp(18), ex=cx+(float)Math.sin(bearing)*edge, ey=cy-(float)Math.cos(bearing)*edge;
                    paint.setColor(op.color); Path arrow=new Path(); arrow.moveTo(ex,ey-dp(11)); arrow.lineTo(ex-dp(8),ey+dp(7)); arrow.lineTo(ex,ey+dp(3)); arrow.lineTo(ex+dp(8),ey+dp(7)); arrow.close(); canvas.drawPath(arrow,paint);
                    paint.setColor(Color.WHITE);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(11));
                    paint.setShadowLayer(dp(3), 0f, 0f, Color.BLACK);
                    canvas.save();
                    if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth,ex,ey);
                    canvas.drawText(op.callsign,ex,ey+dp(20),paint);
                    canvas.restore();
                    paint.clearShadowLayer();
                }
            }
            paint.setColor(0xff69f02e); canvas.drawCircle(cx,cy,dp(10),paint);
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(2)); canvas.drawCircle(cx,cy,dp(17),paint); paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(dp(12));
            canvas.save();
            if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth,cx,cy);
            canvas.drawText("SAJÁT",cx,cy-dp(23),paint);
            canvas.restore();
            paint.setTextAlign(Paint.Align.LEFT); paint.setColor(0xffd5e8d8); paint.setTextSize(dp(11));
            canvas.save();
            if(headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth,cx,cy);
            canvas.drawText(String.format(Locale.getDefault(), "OFFLINE RADAR  •  %.1f km-es skála", autoRangeMeters / 1000f),dp(12),dp(24),paint);
            canvas.drawText(headingUp?"IRÁNYBA ÁLLÍTVA":"ÉSZAK FELÉ",dp(12),dp(44),paint);
            canvas.restore();
            canvas.restore();
        }
        private void selectOperatorAt(float touchX, float touchY) {
            if (ownLocation == null) return;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float maxRadius = Math.min(getWidth(), getHeight()) * 0.44f;
            float pxPerMeter = maxRadius / autoRangeMeters * offlineZoom;
            float rotation = headingUp && !Float.isNaN(compassAzimuth)
                    ? (float)Math.toRadians(-compassAzimuth) : 0f;
            float cos = (float)Math.cos(rotation), sin = (float)Math.sin(rotation);
            Operator nearest = null;
            float nearestDistance = dp(26);
            for (Operator op : operators.values()) {
                float[] distanceBearing = new float[2];
                Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(),
                        op.latitude, op.longitude, distanceBearing);
                float bearing = (float)Math.toRadians(distanceBearing[1]);
                float radius = distanceBearing[0] * pxPerMeter;
                if (radius > maxRadius) radius = maxRadius - dp(18);
                float dx = (float)Math.sin(bearing) * radius;
                float dy = -(float)Math.cos(bearing) * radius;
                float screenX = cx + dx * cos - dy * sin;
                float screenY = cy + dx * sin + dy * cos;
                float hitDistance = (float)Math.hypot(touchX - screenX, touchY - screenY);
                if (hitDistance <= nearestDistance) {
                    nearestDistance = hitDistance;
                    nearest = op;
                }
            }
            if (nearest != null) {
                selectedCallsign = nearest.callsign;
                drawConnection(nearest);
                invalidate();
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event){
            if(event.getPointerCount()>=2){
                float dx=event.getX(0)-event.getX(1),dy=event.getY(0)-event.getY(1),span=(float)Math.hypot(dx,dy);
                if(event.getActionMasked()==MotionEvent.ACTION_POINTER_DOWN){pinchStart=span;pinchZoomStart=offlineZoom;return true;}
                if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&pinchStart>0f){offlineZoom=Math.max(0.5f,Math.min(12f,pinchZoomStart*span/pinchStart));invalidate();return true;}
            }
            if(event.getActionMasked()==MotionEvent.ACTION_UP && pinchStart==0f){
                selectOperatorAt(event.getX(), event.getY());
                return true;
            }
            if(event.getActionMasked()==MotionEvent.ACTION_POINTER_UP||event.getActionMasked()==MotionEvent.ACTION_UP)pinchStart=0f;
            return true;
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if(event.sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){float[] r=new float[9];float[] o=new float[3];SensorManager.getRotationMatrixFromVector(r,event.values);SensorManager.getOrientation(r,o);compassAzimuth=(float)((Math.toDegrees(o[0])+360.0)%360.0);}
        else if(event.sensor.getType()==Sensor.TYPE_ORIENTATION) compassAzimuth=(event.values[0]+360f)%360f;
        if(compassInfo!=null)compassInfo.setText(rotationSensor==null?"Iránytű: nem érhető el":String.format(Locale.getDefault(),"Iránytű  %.0f°",compassAzimuth));
        if(offlineView!=null)offlineView.invalidate();
        applyMapOrientation();
    }
    private void applyMapOrientation() {
        if (map == null) return;
        try {
            map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.bearingTo(
                    headingUp && !Float.isNaN(compassAzimuth) ? compassAzimuth : 0f));
        } catch (Exception ignored) { }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override protected void onStart() { super.onStart(); mapView.onStart(); }
    @Override protected void onResume() { super.onResume(); mapView.onResume(); if(sensorManager!=null&&rotationSensor!=null)sensorManager.registerListener(this,rotationSensor,SensorManager.SENSOR_DELAY_UI); updateNetworkMode(); if (operatorPreferences != null) operatorPreferences.registerOnSharedPreferenceChangeListener(locationListener); requestAndShowLocation(); }
    @Override protected void onPause() { if(sensorManager!=null)sensorManager.unregisterListener(this); if (operatorPreferences != null) operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener); if (locationManager != null) locationManager.removeUpdates(this); mapView.onPause(); super.onPause(); }
    @Override protected void onStop() { mapView.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapView.onLowMemory(); }
    @Override protected void onDestroy() { if (connectivityManager != null && networkCallback != null) try { connectivityManager.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) { } if (operatorPreferences != null) operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener); if (locationManager != null) locationManager.removeUpdates(this); mapView.onDestroy(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState); }
}
