package com.aicodix.rattlegram;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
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
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.MapLibreMap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MapActivity extends AppCompatActivity implements LocationListener {
    private static final int LOCATION_PERMISSION_REQUEST = 41;
    private static final String STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private static final String LOCATION_MARKER = "[[OR_LOC:";
    private static final String OUTGOING_MARKER = "[[OR_OUT]]";
    private static final int OR_GREEN = Color.rgb(105, 240, 46);
    private MapView mapView;
    private MapLibreMap map;
    private LocationManager locationManager;
    private Marker ownMarker;
    private Polyline connectionLine;
    private TextView connectionInfo;
    private Location ownLocation;
    private SharedPreferences operatorPreferences;
    private final Handler ageHandler = new Handler();
    private final Runnable ageRefresh = new Runnable() { public void run() { if (map != null) for (Operator op : operators.values()) refreshOperatorMarker(op); ageHandler.postDelayed(this, 60000L); } };
    private final SharedPreferences.OnSharedPreferenceChangeListener locationListener = (prefs, key) -> { if (key != null && key.startsWith("operatorLocation_")) refreshOperatorFromPreferences(key.substring("operatorLocation_".length())); };
    private final Map<Marker, Operator> operatorMarkers = new HashMap<>();
    private final Map<String, Operator> operators = new HashMap<>();
    private String selectedCallsign;
    private boolean centeredOnLocation;

    private static class Operator {
        String callsign;
        double latitude, longitude;
        int color;
        long updatedAt;
        Marker marker;
        Operator(String callsign, double latitude, double longitude, int color, long updatedAt) { this.callsign = callsign; this.latitude = latitude; this.longitude = longitude; this.color = color; this.updatedAt = updatedAt; }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        MapLibre.getInstance(this);
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(17, 24, 29));
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(dp(12), dp(8), dp(12), dp(8));
        actions.setBackgroundColor(Color.rgb(25, 35, 40));
        Button locate = new Button(this);
        locate.setText(R.string.map_my_location);
        actions.addView(locate, new LinearLayout.LayoutParams(0, dp(48), 1f));
        Button download = new Button(this);
        download.setText(R.string.map_download);
        actions.addView(download, new LinearLayout.LayoutParams(0, dp(48), 1f));
        mapView = new MapView(this);
        connectionInfo = new TextView(this);
        connectionInfo.setTextColor(Color.WHITE);
        connectionInfo.setTextSize(14);
        connectionInfo.setGravity(Gravity.CENTER);
        connectionInfo.setPadding(dp(10), dp(8), dp(10), dp(8));
        connectionInfo.setBackgroundColor(Color.rgb(25, 35, 40));
        connectionInfo.setVisibility(View.GONE);
        TextView attribution = new TextView(this);
        attribution.setText(R.string.map_attribution);
        attribution.setTextColor(Color.WHITE);
        attribution.setTextSize(11);
        attribution.setGravity(Gravity.CENTER);
        attribution.setPadding(dp(6), dp(4), dp(6), dp(4));
        attribution.setBackgroundColor(Color.rgb(25, 35, 40));
        root.addView(actions);
        root.addView(connectionInfo);
        root.addView(mapView, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(attribution);
        setContentView(root);
        mapView.onCreate(savedInstanceState);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        operatorPreferences = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE);
        locate.setOnClickListener(v -> requestAndShowLocation());
        download.setOnClickListener(v -> showDownloadWarning());
        mapView.getMapAsync(mapLibreMap -> {
            map = mapLibreMap;
            map.setStyle(STYLE_URL, style -> {
                boolean shared = getIntent().hasExtra("location_latitude") && getIntent().hasExtra("location_longitude");
                double lat = getIntent().getDoubleExtra("location_latitude", 46.84);
                double lon = getIntent().getDoubleExtra("location_longitude", 16.84);
                map.setCameraPosition(new CameraPosition.Builder().target(new LatLng(lat, lon))
                        .zoom(shared ? 14.0 : 9.0).build());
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
                        drawConnection(operator);
                        return true;
                    }
                    return false;
                });
                if (getIntent().getBooleanExtra("open_map_download", false)) showDownloadWarning();
            });
        });
    }

    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }

    private void loadOperatorPositions() {
        SharedPreferences prefs = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE);
        String ownCall = prefs.getString("callSign", "").trim();
        operators.clear();
        // Keep the most recently received position for every callsign, independently
        // of the 100-message history shown on the main screen.
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if (!key.startsWith("operatorLocation_") || !(entry.getValue() instanceof String)) continue;
            String sender = key.substring("operatorLocation_".length()).trim().toUpperCase(Locale.ROOT);
            if (sender.isEmpty() || sender.equalsIgnoreCase(ownCall)) continue;
            String[] coords = ((String) entry.getValue()).split(",", 2);
            if (coords.length != 2) continue;
            try {
                double lat = Double.parseDouble(coords[0]), lon = Double.parseDouble(coords[1]);
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180) continue;
                int color = prefs.getInt("senderColor_" + key.substring("operatorLocation_".length), prefs.getInt("senderColor_" + sender, Color.rgb(255, 138, 0)));
                String storedSuffix = key.substring("operatorLocation_".length);
                long updatedAt = prefs.getLong("operatorLocationTime_" + storedSuffix, prefs.getLong("operatorLocationTime_" + sender, 0L));
                operators.put(sender, new Operator(sender, lat, lon, color, updatedAt));
            } catch (NumberFormatException ignored) { }
        }
        // Backward compatibility: recover position messages saved before persistent
        // per-operator storage was introduced.
        for (int i = 99; i >= 0; i--) {
            String raw = prefs.getString("m" + i, null);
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
            if (sender.isEmpty() || sender.equalsIgnoreCase(ownCall) || operators.containsKey(sender)) continue;
            try {
                double lat = Double.parseDouble(coords[0]), lon = Double.parseDouble(coords[1]);
                if (lat < -90 || lat > 90 || lon < -180 || lon > 180) continue;
                int color = prefs.getInt("senderColor_" + sender.toUpperCase(Locale.ROOT), Color.rgb(255, 138, 0));
                operators.put(sender, new Operator(sender, lat, lon, color, 0L));
            } catch (NumberFormatException ignored) { }
        }
        String ownCoords = prefs.getString("ownLocation", null);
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
        for (Operator operator : operators.values()) {
            operator.marker = map.addMarker(new MarkerOptions()
                    .position(new LatLng(operator.latitude, operator.longitude))
                    .icon(IconFactory.getInstance(this).fromBitmap(createPin(operator.callsign, operator.color, operator.updatedAt)))
                    .title(operator.callsign));
            operatorMarkers.put(operator.marker, operator);
        }
    }

    private void refreshOperatorFromPreferences(String callsign) {
        if (map == null || operatorPreferences == null) return;
        String id = callsign.trim().toUpperCase(Locale.ROOT);
        String own = operatorPreferences.getString("callSign", "").trim().toUpperCase(Locale.ROOT);
        if (id.isEmpty() || id.equals(own)) return;

        // Find the stored key case-insensitively. Older app versions may have
        // persisted callsigns with their original mixed-case spelling.
        String storedSuffix = null;
        String raw = null;
        for (Map.Entry<String, ?> entry : operatorPreferences.getAll().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("operatorLocation_")
                    && key.substring("operatorLocation_".length()).equalsIgnoreCase(id)
                    && entry.getValue() instanceof String) {
                storedSuffix = key.substring("operatorLocation_".length());
                raw = (String) entry.getValue();
                break;
            }
        }
        if (raw == null || storedSuffix == null) return;
        String[] c = raw.split(",", 2);
        if (c.length != 2) return;
        try {
            double lat = Double.parseDouble(c[0]), lon = Double.parseDouble(c[1]);
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return;
            int fallback = Color.rgb(255, 138, 0);
            int color = operatorPreferences.getInt("senderColor_" + storedSuffix,
                    operatorPreferences.getInt("senderColor_" + id, fallback));
            long time = operatorPreferences.getLong("operatorLocationTime_" + storedSuffix,
                    operatorPreferences.getLong("operatorLocationTime_" + id, System.currentTimeMillis()));
            Operator op = operators.get(id);
            if (op == null) {
                op = new Operator(id, lat, lon, color, time);
                operators.put(id, op);
            } else {
                op.latitude = lat;
                op.longitude = lon;
                op.color = color;
                op.updatedAt = time;
            }
            // Only this sender's marker is replaced. Every other operator remains
            // on the map when a new position arrives from another sender.
            refreshOperatorMarker(op);
            if (selectedCallsign != null && selectedCallsign.equalsIgnoreCase(id)) drawConnection(op);
        } catch (NumberFormatException ignored) { }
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

    private void drawConnection(Operator operator) {
        if (connectionLine != null) map.removePolyline(connectionLine);
        if (ownLocation == null) {
            connectionInfo.setText(getString(R.string.map_location_permission));
            connectionInfo.setVisibility(View.VISIBLE);
            return;
        }
        LatLng from = new LatLng(ownLocation.getLatitude(), ownLocation.getLongitude());
        LatLng to = new LatLng(operator.latitude, operator.longitude);
        connectionLine = map.addPolyline(new PolylineOptions().add(from, to).color(OR_GREEN).width(3));
        float[] result = new float[1];
        Location.distanceBetween(from.getLatitude(), from.getLongitude(), to.getLatitude(), to.getLongitude(), result);
        Location destination = new Location("operator");
        destination.setLatitude(operator.latitude);
        destination.setLongitude(operator.longitude);
        float bearing = ownLocation.bearingTo(destination);
        String direction = String.format(Locale.getDefault(), "%.0f°", (bearing + 360f) % 360f);
        String distance = result[0] >= 1000f
                ? String.format(Locale.getDefault(), "%.1f km", Math.round(result[0] / 100f) / 10f)
                : String.format(Locale.getDefault(), "%.0f m", result[0]);
        connectionInfo.setText(operator.callsign + "  •  " + distance + "  •  " + direction);
        connectionInfo.setVisibility(View.VISIBLE);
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
        if (map == null) return;
        ownLocation = new Location(location);
        LatLng position = new LatLng(location.getLatitude(), location.getLongitude());
        if (ownMarker != null) map.removeMarker(ownMarker);
        ownMarker = map.addMarker(new MarkerOptions().position(position)
                .icon(IconFactory.getInstance(this).fromBitmap(createPin(getString(R.string.map_own_short), OR_GREEN, 0L)))
                .title(getString(R.string.map_my_location)));
        if (!centeredOnLocation) {
            map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(position, 14.0));
            centeredOnLocation = true;
        }
        if (selectedCallsign != null && operators.containsKey(selectedCallsign))
            drawConnection(operators.get(selectedCallsign));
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

    @Override protected void onStart() { super.onStart(); mapView.onStart(); }
    @Override protected void onResume() { super.onResume(); mapView.onResume(); if (operatorPreferences != null) operatorPreferences.registerOnSharedPreferenceChangeListener(locationListener); ageHandler.removeCallbacks(ageRefresh); ageHandler.postDelayed(ageRefresh, 60000L); requestAndShowLocation(); }
    @Override protected void onPause() { if (operatorPreferences != null) operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener); ageHandler.removeCallbacks(ageRefresh); if (locationManager != null) locationManager.removeUpdates(this); mapView.onPause(); super.onPause(); }
    @Override protected void onStop() { mapView.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapView.onLowMemory(); }
    @Override protected void onDestroy() { ageHandler.removeCallbacks(ageRefresh); if (operatorPreferences != null) operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener); if (locationManager != null) locationManager.removeUpdates(this); mapView.onDestroy(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState); }
}
