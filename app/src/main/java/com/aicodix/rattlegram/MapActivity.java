package com.aicodix.rattlegram;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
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
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class MapActivity extends AppCompatActivity implements LocationListener, SensorEventListener {
    private static final int LOCATION_PERMISSION_REQUEST = 41;
    private static final String LOCATION_MARKER = "[[OR_LOC:";
    private static final String OUTGOING_MARKER = "[[OR_OUT]]";
    private static final String ORGANIC_MAPS_PACKAGE = "app.organicmaps";
    private static final int OR_GREEN = Color.rgb(105, 240, 46);

    private OfflinePositionView offlineView;
    private LocationManager locationManager;
    private TextView connectionInfo;
    private Location ownLocation;
    private SharedPreferences operatorPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener locationListener = (prefs, key) -> {
        if (key != null && key.startsWith("operatorLocation_"))
            refreshOperatorFromPreferences(key.substring("operatorLocation_".length()));
    };
    private final Map<String, Operator> operators = new HashMap<>();
    private String selectedCallsign;
    private boolean headingUp;
    private SensorManager sensorManager;
    private Sensor rotationSensor;
    private float compassAzimuth = Float.NaN;
    private CompassToggleView compassToggle;
    private float offlineZoom = 1f;

    private static class Operator {
        String callsign;
        double latitude, longitude;
        int color;
        long updatedAt;
        long lastAgeMinute = -1L;
        Operator(String callsign, double latitude, double longitude, int color, long updatedAt) {
            this.callsign = callsign;
            this.latitude = latitude;
            this.longitude = longitude;
            this.color = color;
            this.updatedAt = updatedAt;
        }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(6), dp(8), dp(8));
        root.setBackgroundColor(Color.rgb(17, 24, 29));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.map_radar_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(16);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setPadding(dp(8), 0, dp(8), 0);
        header.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1f));

        compassToggle = new CompassToggleView(this);
        compassToggle.setOnClickListener(v -> {
            headingUp = !headingUp;
            updateCompassToggle();
            if (offlineView != null) offlineView.invalidate();
        });
        header.addView(compassToggle, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(header);

        connectionInfo = new TextView(this);
        connectionInfo.setTextColor(Color.WHITE);
        connectionInfo.setTextSize(13);
        connectionInfo.setGravity(Gravity.CENTER_VERTICAL);
        connectionInfo.setMaxLines(2);
        connectionInfo.setMinHeight(dp(48));
        connectionInfo.setPadding(dp(14), dp(7), dp(14), dp(7));
        connectionInfo.setBackgroundColor(Color.rgb(25, 35, 40));
        connectionInfo.setText("Válassz állomást a távolság kijelzéséhez");
        root.addView(connectionInfo, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout radarContainer = new FrameLayout(this);
        offlineView = new OfflinePositionView(this);
        radarContainer.addView(offlineView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(radarContainer, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button exportButton = new Button(this);
        exportButton.setText(R.string.organic_maps_export);
        exportButton.setAllCaps(false);
        exportButton.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable buttonBackground = new android.graphics.drawable.GradientDrawable();
        buttonBackground.setColor(Color.rgb(35, 85, 45));
        buttonBackground.setCornerRadius(dp(10));
        buttonBackground.setStroke(dp(1), OR_GREEN);
        exportButton.setBackground(buttonBackground);
        exportButton.setOnClickListener(v -> exportPointsToOrganicMaps());
        LinearLayout.LayoutParams exportParams = new LinearLayout.LayoutParams(-1, dp(54));
        exportParams.topMargin = dp(8);
        root.addView(exportButton, exportParams);

        setContentView(root);

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
            if (rotationSensor == null) rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ORIENTATION);
        }
        updateCompassToggle();

        operatorPreferences = getSharedPreferences("operator_locations", MODE_PRIVATE);
        loadOperatorPositions();
        handleSharedLocationIntent();
        updateDistanceInfo();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void handleSharedLocationIntent() {
        Intent intent = getIntent();
        if (!intent.hasExtra("location_latitude") || !intent.hasExtra("location_longitude")) return;
        double lat = intent.getDoubleExtra("location_latitude", Double.NaN);
        double lon = intent.getDoubleExtra("location_longitude", Double.NaN);
        if (!isValidCoordinate(lat, lon)) return;
        String callsign = intent.getStringExtra("location_callsign");
        if (callsign == null || callsign.trim().isEmpty()) callsign = "ISMERETLEN";
        callsign = callsign.trim().toUpperCase(Locale.ROOT);
        String ownCall = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE)
                .getString("callSign", "").trim().toUpperCase(Locale.ROOT);
        if (callsign.equals(ownCall)) return;
        Operator operator = operators.get(callsign);
        if (operator == null) {
            int color = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE)
                    .getInt("senderColor_" + callsign, Color.rgb(255, 138, 0));
            operator = new Operator(callsign, lat, lon, color, System.currentTimeMillis());
            operators.put(callsign, operator);
        } else {
            operator.latitude = lat;
            operator.longitude = lon;
            operator.updatedAt = System.currentTimeMillis();
        }
        selectedCallsign = callsign;
        fitAllPositions();
        drawConnection(operator);
    }

    private boolean isValidCoordinate(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon)
                && lat >= -90.0 && lat <= 90.0 && lon >= -180.0 && lon <= 180.0;
    }

    private void loadOperatorPositions() {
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
                double lat = Double.parseDouble(coords[0]);
                double lon = Double.parseDouble(coords[1]);
                if (!isValidCoordinate(lat, lon)) continue;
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
                    if (isValidCoordinate(savedOwn.getLatitude(), savedOwn.getLongitude()))
                        onLocationChanged(savedOwn);
                } catch (NumberFormatException ignored) { }
            }
        }
        fitAllPositions();
        updateDistanceInfo();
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
                double lat = Double.parseDouble(coords[0]);
                double lon = Double.parseDouble(coords[1]);
                if (!isValidCoordinate(lat, lon)) continue;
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
        String[] coords = raw.split(",", 2);
        if (coords.length != 2) return;
        try {
            double lat = Double.parseDouble(coords[0]);
            double lon = Double.parseDouble(coords[1]);
            if (!isValidCoordinate(lat, lon)) return;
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
            offlineZoom = 1f;
            fitAllPositions();
            if (selectedCallsign != null && selectedCallsign.equalsIgnoreCase(id)) drawConnection(op);
            updateDistanceInfo();
        } catch (NumberFormatException ignored) { }
    }

    private void fitAllPositions() {
        if (offlineView != null) {
            offlineView.fitRangeToAllPositions();
            offlineView.invalidate();
        }
    }

    private String formatAge(long time) {
        if (time <= 0L) return "régi adat";
        long mins = Math.max(0L, (System.currentTimeMillis() - time) / 60000L);
        if (mins < 1L) return "1 min";
        if (mins < 60L) return mins + " min";
        long h = mins / 60L, rem = mins % 60L;
        return rem == 0L ? h + "h" : h + "h" + rem + "min";
    }

    private void updateDistanceInfo() {
        if (connectionInfo == null) return;
        if (selectedCallsign == null || !operators.containsKey(selectedCallsign)) {
            connectionInfo.setText(ownLocation == null
                    ? "GPS-helyzetre várakozás"
                    : "Válassz állomást a távolság kijelzéséhez");
            return;
        }
        Operator operator = operators.get(selectedCallsign);
        if (ownLocation == null) {
            connectionInfo.setText(operator.callsign + "\nSaját GPS-helyzetre várakozás");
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
    }

    private void drawConnection(Operator operator) {
        updateDistanceInfo();
        if (offlineView != null) offlineView.invalidate();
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
                    locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 10f, this);
                else if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                    locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 10f, this);
            }
        } catch (SecurityException ignored) { }
    }

    private void showLastKnownLocation() {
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
        if (!isValidCoordinate(location.getLatitude(), location.getLongitude())) return;
        ownLocation = new Location(location);
        fitAllPositions();
        updateDistanceInfo();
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

    private void exportPointsToOrganicMaps() {
        // Refresh from the latest persisted GPS messages before creating the export.
        loadOperatorPositions();
        if (ownLocation == null && operators.isEmpty()) {
            Toast.makeText(this, R.string.no_partner_points_export, Toast.LENGTH_LONG).show();
            return;
        }
        String ownCall = getSharedPreferences("MainActivity_preferences", MODE_PRIVATE)
                .getString("callSign", "").trim().toUpperCase(Locale.ROOT);
        StringBuilder gpx = new StringBuilder(512 + operators.size() * 180);
        gpx.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<gpx version=\"1.1\" creator=\"Orfeusz Rattlegram\" ")
                .append("xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
                .append("<metadata><name>Orfeusz állomások</name></metadata>\n");

        // Own station is marked green; partner stations are marked orange.
        if (ownLocation != null && isValidCoordinate(ownLocation.getLatitude(), ownLocation.getLongitude())) {
            String ownName = ownCall.isEmpty() ? "SAJÁT" : ownCall;
            appendGpxWaypoint(gpx, ownLocation.getLatitude(), ownLocation.getLongitude(),
                    "🟢 " + ownName, "Orfeusz saját állomás: " + ownName);
        }
        for (Operator op : operators.values()) {
            if (!isValidCoordinate(op.latitude, op.longitude)) continue;
            appendGpxWaypoint(gpx, op.latitude, op.longitude,
                    "🟠 " + op.callsign, "Orfeusz partnerállomás: " + op.callsign);
        }
        gpx.append("</gpx>");

        try {
            File exportDir = new File(getCacheDir(), "exports");
            if (!exportDir.exists() && !exportDir.mkdirs()) throw new IllegalStateException("Nem hozható létre az exportmappa.");
            File file = new File(exportDir, "orfeusz-partnerpontok.gpx");
            try (FileOutputStream stream = new FileOutputStream(file);
                 OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                writer.write(gpx.toString());
                writer.flush();
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", file);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("application/gpx+xml");
            share.setPackage(ORGANIC_MAPS_PACKAGE);
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.setClipData(ClipData.newUri(getContentResolver(), "Orfeusz partnerpontok", uri));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivity(share);
            } catch (ActivityNotFoundException notInstalled) {
                openOrganicMapsStore();
            }
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.organic_maps_export_failed, e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void appendGpxWaypoint(StringBuilder gpx, double latitude, double longitude,
                                   String name, String description) {
        gpx.append("<wpt lat=\"").append(String.format(Locale.US, "%.7f", latitude))
                .append("\" lon=\"").append(String.format(Locale.US, "%.7f", longitude)).append("\">")
                .append("<name>").append(escapeXml(name)).append("</name>")
                .append("<desc>").append(escapeXml(description)).append("</desc>")
                .append("</wpt>\n");
    }

    private String escapeXml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }

    private void openOrganicMapsStore() {
        Toast.makeText(this, R.string.organic_maps_not_installed, Toast.LENGTH_LONG).show();
        Uri marketUri = Uri.parse("market://details?id=" + ORGANIC_MAPS_PACKAGE);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, marketUri));
        } catch (ActivityNotFoundException noPlayStore) {
            Uri webUri = Uri.parse("https://play.google.com/store/apps/details?id=" + ORGANIC_MAPS_PACKAGE);
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, webUri));
            } catch (ActivityNotFoundException noBrowser) {
                Toast.makeText(this, R.string.play_store_unavailable, Toast.LENGTH_LONG).show();
            }
        }
    }

    private void updateCompassToggle() {
        if (compassToggle != null) {
            compassToggle.setState(compassAzimuth, headingUp, rotationSensor != null);
            compassToggle.setContentDescription(headingUp
                    ? "Iránykövetés bekapcsolva, koppints a kikapcsoláshoz"
                    : "Iránykövetés kikapcsolva, koppints a bekapcsoláshoz");
        }
    }

    private class CompassToggleView extends View {
        private final Paint compassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float azimuth = Float.NaN;
        private boolean active;
        private boolean available;

        CompassToggleView(Context context) {
            super(context);
            setClickable(true);
            setFocusable(true);
        }

        void setState(float value, boolean enabled, boolean sensorAvailable) {
            azimuth = value;
            active = enabled;
            available = sensorAvailable;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float radius = Math.min(cx, cy) - dp(4);
            compassPaint.setStyle(Paint.Style.FILL);
            compassPaint.setColor(active ? Color.rgb(35, 85, 45) : Color.rgb(38, 55, 61));
            canvas.drawCircle(cx, cy, radius, compassPaint);
            compassPaint.setStyle(Paint.Style.STROKE);
            compassPaint.setStrokeWidth(dp(2));
            compassPaint.setColor(active ? OR_GREEN : Color.rgb(135, 155, 160));
            canvas.drawCircle(cx, cy, radius, compassPaint);
            canvas.save();
            canvas.rotate(Float.isNaN(azimuth) ? 0f : -azimuth, cx, cy);
            compassPaint.setStyle(Paint.Style.FILL);
            compassPaint.setColor(active ? OR_GREEN : Color.WHITE);
            Path needle = new Path();
            needle.moveTo(cx, cy - radius * 0.66f);
            needle.lineTo(cx - radius * 0.22f, cy + radius * 0.18f);
            needle.lineTo(cx, cy + radius * 0.06f);
            needle.lineTo(cx + radius * 0.22f, cy + radius * 0.18f);
            needle.close();
            canvas.drawPath(needle, compassPaint);
            canvas.restore();
            compassPaint.setTextAlign(Paint.Align.CENTER);
            compassPaint.setTextSize(dp(9));
            compassPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            compassPaint.setColor(Color.WHITE);
            String degrees = available && !Float.isNaN(azimuth)
                    ? String.format(Locale.getDefault(), "%.0f°", azimuth) : "—";
            canvas.drawText(degrees, cx, cy + radius * 0.72f, compassPaint);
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
                Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(),
                        op.latitude, op.longitude, result);
                maxDistance = Math.max(maxDistance, result[0]);
            }
            autoRangeMeters = Math.max(2000f,
                    (float) (Math.ceil((maxDistance * 1.15f) / 500f) * 500f));
        }

        OfflinePositionView(Context context) {
            super(context);
            setBackgroundColor(Color.rgb(13, 48, 29));
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            canvas.drawColor(Color.rgb(13, 48, 29));
            paint.setColor(Color.rgb(31, 75, 47));
            paint.setStrokeWidth(dp(1));
            for (float x = 0; x < w; x += dp(36)) canvas.drawLine(x, 0, x, h, paint);
            for (float y = 0; y < h; y += dp(36)) canvas.drawLine(0, y, w, y, paint);
            if (ownLocation == null) {
                paint.setColor(Color.WHITE);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(dp(16));
                canvas.drawText("Várakozás GPS-koordinátákra", cx, cy, paint);
                return;
            }
            canvas.save();
            if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(-compassAzimuth, cx, cy);
            float maxRadius = Math.min(w, h) * 0.44f;
            float pxPerMeter = maxRadius / autoRangeMeters * offlineZoom;
            int ringStep = Math.max(500, (int) (Math.ceil(autoRangeMeters / 4f / 500f) * 500f));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            for (int ring = ringStep; ring <= autoRangeMeters; ring += ringStep) {
                float rr = ring * pxPerMeter;
                if (rr > maxRadius * 1.02f) break;
                paint.setColor(0x8878d8a0);
                canvas.drawCircle(cx, cy, rr, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setTextAlign(Paint.Align.LEFT);
                paint.setTextSize(dp(10));
                paint.setColor(0xffd5e8d8);
                canvas.save();
                if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth, cx, cy);
                canvas.drawText(String.format(Locale.getDefault(), "%.1f", ring / 1000f),
                        cx + rr + dp(3), cy - dp(3), paint);
                canvas.restore();
                paint.setStyle(Paint.Style.STROKE);
            }
            paint.setStyle(Paint.Style.FILL);
            for (Operator op : operators.values()) {
                float[] distanceBearing = new float[2];
                Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(),
                        op.latitude, op.longitude, distanceBearing);
                float bearing = (float) Math.toRadians(distanceBearing[1]);
                float radius = distanceBearing[0] * pxPerMeter;
                float qx = cx + (float) Math.sin(bearing) * radius;
                float qy = cy - (float) Math.cos(bearing) * radius;
                if (radius <= maxRadius) {
                    if (op.callsign.equals(selectedCallsign)) {
                        paint.setColor(0xff78d8a0);
                        paint.setStrokeWidth(dp(2));
                        canvas.drawLine(cx, cy, qx, qy, paint);
                    }
                    paint.setColor(op.color);
                    canvas.drawCircle(qx, qy, dp(9), paint);
                    paint.setColor(Color.WHITE);
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawCircle(qx, qy, dp(9), paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(dp(12));
                    paint.setShadowLayer(dp(3), 0f, 0f, Color.BLACK);
                    canvas.save();
                    if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth, qx, qy);
                    canvas.drawText(op.callsign, qx, qy - dp(16), paint);
                    canvas.restore();
                    paint.clearShadowLayer();
                } else {
                    float edge = maxRadius - dp(18);
                    float ex = cx + (float) Math.sin(bearing) * edge;
                    float ey = cy - (float) Math.cos(bearing) * edge;
                    paint.setColor(op.color);
                    Path arrow = new Path();
                    arrow.moveTo(ex, ey - dp(11));
                    arrow.lineTo(ex - dp(8), ey + dp(7));
                    arrow.lineTo(ex, ey + dp(3));
                    arrow.lineTo(ex + dp(8), ey + dp(7));
                    arrow.close();
                    canvas.save();
                    canvas.rotate(distanceBearing[1], ex, ey);
                    canvas.drawPath(arrow, paint);
                    canvas.restore();
                    paint.setColor(Color.WHITE);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(dp(11));
                    paint.setShadowLayer(dp(3), 0f, 0f, Color.BLACK);
                    canvas.save();
                    if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth, ex, ey);
                    canvas.drawText(op.callsign, ex, ey + dp(20), paint);
                    canvas.restore();
                    paint.clearShadowLayer();
                }
            }
            paint.setColor(0xff69f02e);
            canvas.drawCircle(cx, cy, dp(10), paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            canvas.drawCircle(cx, cy, dp(17), paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(dp(12));
            canvas.save();
            if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth, cx, cy);
            canvas.drawText("SAJÁT", cx, cy - dp(23), paint);
            canvas.restore();
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setColor(0xffd5e8d8);
            paint.setTextSize(dp(11));
            canvas.save();
            if (headingUp && !Float.isNaN(compassAzimuth)) canvas.rotate(compassAzimuth, cx, cy);
            canvas.drawText(String.format(Locale.getDefault(), "OFFLINE RADAR  •  %.1f km-es skála",
                    autoRangeMeters / 1000f), dp(12), dp(24), paint);
            canvas.drawText(headingUp ? "IRÁNYBA ÁLLÍTVA" : "ÉSZAK FELÉ", dp(12), dp(44), paint);
            canvas.restore();
            canvas.restore();
        }

        private void selectOperatorAt(float touchX, float touchY) {
            if (ownLocation == null) return;
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float maxRadius = Math.min(getWidth(), getHeight()) * 0.44f;
            float pxPerMeter = maxRadius / autoRangeMeters * offlineZoom;
            float rotation = headingUp && !Float.isNaN(compassAzimuth)
                    ? (float) Math.toRadians(-compassAzimuth) : 0f;
            float cos = (float) Math.cos(rotation), sin = (float) Math.sin(rotation);
            Operator nearest = null;
            float nearestDistance = dp(26);
            for (Operator op : operators.values()) {
                float[] distanceBearing = new float[2];
                Location.distanceBetween(ownLocation.getLatitude(), ownLocation.getLongitude(),
                        op.latitude, op.longitude, distanceBearing);
                float bearing = (float) Math.toRadians(distanceBearing[1]);
                float radius = distanceBearing[0] * pxPerMeter;
                if (radius > maxRadius) radius = maxRadius - dp(18);
                float dx = (float) Math.sin(bearing) * radius;
                float dy = -(float) Math.cos(bearing) * radius;
                float screenX = cx + dx * cos - dy * sin;
                float screenY = cy + dx * sin + dy * cos;
                float hitDistance = (float) Math.hypot(touchX - screenX, touchY - screenY);
                if (hitDistance <= nearestDistance) {
                    nearestDistance = hitDistance;
                    nearest = op;
                }
            }
            if (nearest != null) {
                selectedCallsign = nearest.callsign;
                drawConnection(nearest);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getPointerCount() >= 2) {
                float dx = event.getX(0) - event.getX(1);
                float dy = event.getY(0) - event.getY(1);
                float span = (float) Math.hypot(dx, dy);
                if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN) {
                    pinchStart = span;
                    pinchZoomStart = offlineZoom;
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE && pinchStart > 0f) {
                    offlineZoom = Math.max(0.5f, Math.min(12f, pinchZoomStart * span / pinchStart));
                    invalidate();
                    return true;
                }
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP && pinchStart == 0f) {
                selectOperatorAt(event.getX(), event.getY());
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_POINTER_UP
                    || event.getActionMasked() == MotionEvent.ACTION_UP) pinchStart = 0f;
            return true;
        }
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            float[] r = new float[9];
            float[] o = new float[3];
            SensorManager.getRotationMatrixFromVector(r, event.values);
            SensorManager.getOrientation(r, o);
            compassAzimuth = (float) ((Math.toDegrees(o[0]) + 360.0) % 360.0);
        } else if (event.sensor.getType() == Sensor.TYPE_ORIENTATION) {
            compassAzimuth = (event.values[0] + 360f) % 360f;
        }
        updateCompassToggle();
        if (headingUp && offlineView != null) offlineView.invalidate();
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }

    @Override protected void onResume() {
        super.onResume();
        if (sensorManager != null && rotationSensor != null)
            sensorManager.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_NORMAL);
        if (operatorPreferences != null)
            operatorPreferences.registerOnSharedPreferenceChangeListener(locationListener);
        loadOperatorPositions();
        requestAndShowLocation();
    }

    @Override protected void onPause() {
        if (sensorManager != null) sensorManager.unregisterListener(this);
        if (operatorPreferences != null)
            operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener);
        if (locationManager != null) locationManager.removeUpdates(this);
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (operatorPreferences != null)
            operatorPreferences.unregisterOnSharedPreferenceChangeListener(locationListener);
        if (locationManager != null) locationManager.removeUpdates(this);
        super.onDestroy();
    }
}
