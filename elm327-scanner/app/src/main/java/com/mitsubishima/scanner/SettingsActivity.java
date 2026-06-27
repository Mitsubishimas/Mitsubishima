package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Set;

public class SettingsActivity extends AppCompatActivity {
    private TextView tvAppVersion;
    private TextView tvDeviceInfo;
    private TextView tvBluetoothStatus;
    private TextView tvUpdateStatus;
    private Button btnCheckUpdate;
    private Button btnBluetoothSettings;
    private Button btnPairedDevices;
    private Button btnGitHubRepo;
    private Button btnClearData;
    private Button btnAbout;
    private ProgressBar progressUpdate;
    
    private static final String GITHUB_API_URL = 
        "https://api.github.com/repos/Mitsubishima/CVT_Pro/releases/latest";
    private static final String GITHUB_REPO_URL = 
        "https://github.com/Mitsubishima/CVT_Pro";
    
    private String currentVersion = "1.0.0";
    private String latestVersion = null;
    private String downloadUrl = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        
        initUI();
        loadAppInfo();
        checkBluetoothStatus();
    }
    
    private void initUI() {
        tvAppVersion = findViewById(R.id.tvAppVersion);
        tvDeviceInfo = findViewById(R.id.tvDeviceInfo);
        tvBluetoothStatus = findViewById(R.id.tvBluetoothStatus);
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus);
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate);
        btnBluetoothSettings = findViewById(R.id.btnBluetoothSettings);
        btnPairedDevices = findViewById(R.id.btnPairedDevices);
        btnGitHubRepo = findViewById(R.id.btnGitHubRepo);
        btnClearData = findViewById(R.id.btnClearData);
        btnAbout = findViewById(R.id.btnAbout);
        progressUpdate = findViewById(R.id.progressUpdate);
        
        btnCheckUpdate.setOnClickListener(v -> checkForUpdates());
        btnBluetoothSettings.setOnClickListener(v -> openBluetoothSettings());
        btnPairedDevices.setOnClickListener(v -> showPairedDevices());
        btnGitHubRepo.setOnClickListener(v -> openGitHubRepo());
        btnClearData.setOnClickListener(v -> confirmClearData());
        btnAbout.setOnClickListener(v -> showAboutDialog());
    }
    
    private void loadAppInfo() {
        try {
            PackageInfo packageInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
            currentVersion = packageInfo.versionName;
            int versionCode = packageInfo.versionCode;
            
            tvAppVersion.setText(String.format("CVT Pro v%s (сборка %d)", currentVersion, versionCode));
            
            // Информация об устройстве
            String deviceInfo = String.format(
                "Android %s (API %d)\nПроизводитель: %s\nМодель: %s",
                android.os.Build.VERSION.RELEASE,
                android.os.Build.VERSION.SDK_INT,
                android.os.Build.MANUFACTURER,
                android.os.Build.MODEL
            );
            tvDeviceInfo.setText(deviceInfo);
            
        } catch (PackageManager.NameNotFoundException e) {
            tvAppVersion.setText("CVT Pro v1.0.0");
        }
    }
    
    private void checkBluetoothStatus() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            tvBluetoothStatus.setText("❌ Bluetooth не поддерживается");
            return;
        }
        
        if (adapter.isEnabled()) {
            Set<BluetoothDevice> pairedDevices = adapter.getBondedDevices();
            int elmCount = 0;
            StringBuilder sb = new StringBuilder("✅ Bluetooth включен\n");
            
            for (BluetoothDevice device : pairedDevices) {
                String name = device.getName();
                if (name != null && (name.contains("OBD") || name.contains("ELM") || 
                    name.contains("Vgate"))) {
                    elmCount++;
                }
            }
            
            sb.append(String.format("Сопряжено устройств: %d\n", pairedDevices.size()));
            sb.append(String.format("ELM327 адаптеров: %d", elmCount));
            
            tvBluetoothStatus.setText(sb.toString());
        } else {
            tvBluetoothStatus.setText("❌ Bluetooth выключен\nВключите для подключения к ELM327");
        }
    }
    
    private void checkForUpdates() {
        tvUpdateStatus.setText("🔄 Проверка обновлений...");
        progressUpdate.setVisibility(View.VISIBLE);
        btnCheckUpdate.setEnabled(false);
        
        new Thread(() -> {
            try {
                URL url = new URL(GITHUB_API_URL);
                HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setRequestProperty("Accept", "application/vnd.github.v3+json");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();
                
                // Простой парсинг JSON (без библиотек)
                String json = response.toString();
                latestVersion = extractJsonValue(json, "tag_name");
                downloadUrl = extractJsonValue(json, "html_url");
                
                runOnUiThread(() -> {
                    progressUpdate.setVisibility(View.GONE);
                    btnCheckUpdate.setEnabled(true);
                    
                    if (latestVersion != null && !latestVersion.isEmpty()) {
                        latestVersion = latestVersion.replace("v", "");
                        
                        if (isNewerVersion(latestVersion, currentVersion)) {
                            tvUpdateStatus.setText(String.format(
                                "🔔 Доступна новая версия: v%s\nТекущая: v%s", 
                                latestVersion, currentVersion));
                            showUpdateDialog();
                        } else {
                            tvUpdateStatus.setText(String.format(
                                "✅ Установлена последняя версия: v%s", currentVersion));
                            Toast.makeText(this, "Обновлений нет", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        tvUpdateStatus.setText("❌ Не удалось проверить обновления");
                    }
                });
                
            } catch (Exception e) {
                runOnUiThread(() -> {
                    progressUpdate.setVisibility(View.GONE);
                    btnCheckUpdate.setEnabled(true);
                    tvUpdateStatus.setText("❌ Ошибка подключения к GitHub\n" + e.getMessage());
                });
            }
        }).start();
    }
    
    private String extractJsonValue(String json, String key) {
        String searchKey = "\"" + key + "\":";
        int startIndex = json.indexOf(searchKey);
        if (startIndex == -1) return null;
        
        startIndex += searchKey.length();
        while (startIndex < json.length() && json.charAt(startIndex) == ' ') {
            startIndex++;
        }
        
        if (json.charAt(startIndex) == '"') {
            startIndex++;
            int endIndex = json.indexOf('"', startIndex);
            if (endIndex == -1) return null;
            return json.substring(startIndex, endIndex);
        }
        
        return null;
    }
    
    private boolean isNewerVersion(String latest, String current) {
        try {
            String[] latestParts = latest.split("\\.");
            String[] currentParts = current.split("\\.");
            
            int length = Math.max(latestParts.length, currentParts.length);
            for (int i = 0; i < length; i++) {
                int latestNum = i < latestParts.length ? Integer.parseInt(latestParts[i]) : 0;
                int currentNum = i < currentParts.length ? Integer.parseInt(currentParts[i]) : 0;
                
                if (latestNum > currentNum) return true;
                if (latestNum < currentNum) return false;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        return false;
    }
    
    private void showUpdateDialog() {
        new AlertDialog.Builder(this)
            .setTitle("🔔 Доступно обновление")
            .setMessage(String.format(
                "Новая версия CVT Pro v%s доступна!\n\n" +
                "Текущая версия: v%s\n\n" +
                "Открыть страницу загрузки?",
                latestVersion, currentVersion))
            .setPositiveButton("📥 Скачать", (dialog, which) -> {
                if (downloadUrl != null) {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl));
                    startActivity(intent);
                }
            })
            .setNegativeButton("Позже", null)
            .show();
    }
    
    private void openBluetoothSettings() {
        Intent intent = new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS);
        startActivity(intent);
    }
    
    private void showPairedDevices() {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Set<BluetoothDevice> devices = adapter.getBondedDevices();
        if (devices.isEmpty()) {
            Toast.makeText(this, "Нет сопряжённых устройств", Toast.LENGTH_SHORT).show();
            return;
        }
        
        StringBuilder sb = new StringBuilder("Сопряжённые устройства:\n\n");
        int count = 0;
        for (BluetoothDevice device : devices) {
            count++;
            String name = device.getName();
            String address = device.getAddress();
            
            sb.append(String.format("%d. %s\n", count, name != null ? name : "Неизвестно"));
            sb.append(String.format("   MAC: %s\n", address));
            
            if (name != null && (name.contains("OBD") || name.contains("ELM") || 
                name.contains("Vgate"))) {
                sb.append("   ✅ ELM327 адаптер\n");
            }
            sb.append("\n");
        }
        
        new AlertDialog.Builder(this)
            .setTitle("📱 Bluetooth устройства")
            .setMessage(sb.toString())
            .setPositiveButton("OK", null)
            .setNegativeButton("Настройки Bluetooth", (dialog, which) -> openBluetoothSettings())
            .show();
    }
    
    private void openGitHubRepo() {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL));
        startActivity(intent);
    }
    
    private void confirmClearData() {
        new AlertDialog.Builder(this)
            .setTitle("🗑️ Очистка данных")
            .setMessage("Будут удалены:\n" +
                       "• Все логи и отчёты\n" +
                       "• История поездок\n" +
                       "• Настройки приложения\n\n" +
                       "Это действие нельзя отменить. Продолжить?")
            .setPositiveButton("Да, очистить", (dialog, which) -> {
                ExportManager exportManager = new ExportManager(this);
                exportManager.clearAllLogs();
                
                TripDatabase tripDatabase = new TripDatabase(this);
                tripDatabase.clearHistory();
                
                Toast.makeText(this, "Данные очищены", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Отмена", null)
            .show();
    }
    
    private void showAboutDialog() {
        String about = String.format(
            "=== CVT Pro ===\n\n" +
            "Версия: %s\n\n" +
            "Диагностическое приложение для вариаторов Jatco\n\n" +
            "Поддерживаемые автомобили:\n" +
            "• Nissan (Murano, Teana, X-Trail, Qashqai, Juke)\n" +
            "• Mitsubishi (Outlander, Lancer)\n" +
            "• Renault (Koleos, Captur)\n" +
            "• Suzuki Kizashi\n\n" +
            "Требуется ELM327 v1.5\n\n" +
            "© 2024 CVT Pro Team\n" +
            "Open Source на GitHub",
            currentVersion
        );
        
        new AlertDialog.Builder(this)
            .setTitle("ℹ️ О приложении")
            .setMessage(about)
            .setPositiveButton("OK", null)
            .setNeutralButton("GitHub", (dialog, which) -> openGitHubRepo())
            .show();
    }
}
