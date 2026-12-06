package com.aicodix.rattlegram;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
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
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.MapLibreMap;

public class MapActivity extends AppCompatActivity implements LocationListener {
    private static final int LOCATION_PERMISSION_REQUEST = 41;
    private static final String STYLE_URL = "https://tiles.openfreemap.org/styles/liberty";
    private MapView mapView;
    private MapLibreMap map;
    private LocationManager locationManager;
    private Marker ownMarker;
    private boolean centeredOnLocation;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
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
        TextView attribution = new TextView(this);
        attribution.setText(R.string.map_attribution);
        attribution.setTextColor(Color.WHITE);
        attribution.setTextSize(11);
        attribution.setGravity(Gravity.CENTER);
        attribution.setPadding(dp(6), dp(4), dp(6), dp(4));
        attribution.setBackgroundColor(Color.rgb(25, 35, 40));

        root.addView(actions);
        root.addView(mapView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(attribution);
        setContentView(root);

        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(mapLibreMap -> {
            map = mapLibreMap;
            map.setStyle(STYLE_URL, style -> {
                boolean hasSharedPosition = getIntent().hasExtra("location_latitude")
                        && getIntent().hasExtra("location_longitude");
                double latitude = getIntent().getDoubleExtra("location_latitude", 46.84);
                double longitude = getIntent().getDoubleExtra("location_longitude", 16.84);
                map.setCameraPosition(new CameraPosition.Builder()
                        .target(new LatLng(latitude, longitude))
                        .zoom(hasSharedPosition ? 14.0 : 9.0)
                        .build());
                if (hasSharedPosition) {
                    centeredOnLocation = true;
                    map.addMarker(new MarkerOptions()
                            .position(new LatLng(latitude, longitude))
                            .title(getString(R.string.location_shared)));
                }
                showLastKnownLocation();
                if (getIntent().getBooleanExtra("open_map_download", false)) showDownloadWarning();
            });
        });

        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        locate.setOnClickListener(v -> requestAndShowLocation());
        download.setOnClickListener(v -> showDownloadWarning());
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void requestAndShowLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    LOCATION_PERMISSION_REQUEST);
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
        } catch (SecurityException ignored) {
            Toast.makeText(this, R.string.map_location_permission, Toast.LENGTH_LONG).show();
        }
    }

    private void showLastKnownLocation() {
        if (map == null) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;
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

    @Override
    public void onLocationChanged(@NonNull Location location) {
        if (map == null) return;
        LatLng position = new LatLng(location.getLatitude(), location.getLongitude());
        if (ownMarker != null) map.removeMarker(ownMarker);
        ownMarker = map.addMarker(new MarkerOptions().position(position).title(getString(R.string.map_my_location)));
        if (!centeredOnLocation) {
            map.animateCamera(org.maplibre.android.camera.CameraUpdateFactory.newLatLngZoom(position, 14.0));
            centeredOnLocation = true;
        }
    }

    private void showDownloadWarning() {
        new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
                .setTitle(R.string.map_data_warning_title)
                .setMessage(R.string.map_data_warning)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.okay, (dialog, which) ->
                        new AlertDialog.Builder(this, R.style.Theme_AlertDialog)
                                .setMessage(R.string.map_download_unavailable)
                                .setPositiveButton(R.string.okay, null)
                                .show())
                .show();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            boolean granted = false;
            for (int result : grantResults)
                if (result == PackageManager.PERMISSION_GRANTED) granted = true;
            if (granted) requestAndShowLocation();
            else Toast.makeText(this, R.string.map_location_permission, Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onStart() { super.onStart(); mapView.onStart(); }
    @Override protected void onResume() { super.onResume(); mapView.onResume(); requestAndShowLocation(); }
    @Override protected void onPause() {
        if (locationManager != null) locationManager.removeUpdates(this);
        mapView.onPause();
        super.onPause();
    }
    @Override protected void onStop() { mapView.onStop(); super.onStop(); }
    @Override public void onLowMemory() { super.onLowMemory(); mapView.onLowMemory(); }
    @Override protected void onDestroy() { if (locationManager != null) locationManager.removeUpdates(this); mapView.onDestroy(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(@NonNull Bundle outState) { super.onSaveInstanceState(outState); mapView.onSaveInstanceState(outState); }
}
