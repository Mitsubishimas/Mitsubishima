package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    
    // UI элементы
    private TextView tvStatus;
    private TextView tvData;
    private TextView tvLogCounter;
    private TextView tvTripHistory;
    private Button btnConnect;
    private Button btnScan;
    private Button btnClearDTC;
    private Button btnResetOil;
    private Button btnStartLog;
    private Button btnExport;
    private Button btnSummary;
    private Button btnService;
    
    // Графики
    private GraphView graphTemp;
    private GraphView graphPressure;
    private GraphView graphRatio;
    private TemperatureGauge tempGauge;
    
    // Компоненты
    private ELM327Connection elm327;
    private BluetoothAdapter bluetoothAdapter;
    private Handler handler;
    private DataLogger dataLogger;
    private ExportManager exportManager;
    private TripDatabase tripDatabase;
    
    // Состояние
    private boolean monitoring = false;
    private double tripDistance = 0;
    private double lastSpeed = 0;
    private long lastUpdateTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        initUI();
        setupGraphs();
        
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        handler = new Handler(Looper.getMainLooper());
        dataLogger = new DataLogger();
        exportManager = new ExportManager(this);
        tripDatabase = new TripDatabase(this);
        
        // Проверяем, есть ли уже подключение в Application
        ELM327Connection existingConnection = ((MainApplication) getApplication()).getConnection();
        if (existingConnection != null && existingConnection.isConnected()) {
            elm327 = existingConnection;
            tvStatus.setText("✅ Подключение восстановлено");
            enableConnectedButtons(true);
        }
        
        // Показываем историю поездок
        updateTripHistory();
    }
    
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }
    
    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
    
    private void initUI() {
        tvStatus = findViewById(R.id.tvStatus);
        tvData = findViewById(R.id.tvData);
        tvLogCounter = findViewById(R.id.tvLogCounter);
        tvTripHistory = findViewById(R.id.tvTripHistory);
        
        btnConnect = findViewById(R.id.btnConnect);
        btnScan = findViewById(R.id.btnScan);
        btnClearDTC = findViewById(R.id.btnClearDTC);
        btnResetOil = findViewById(R.id.btnResetOil);
        btnStartLog = findViewById(R.id.btnStartLog);
        btnExport = findViewById(R.id.btnExport);
        btnSummary = findViewById(R.id.btnSummary);
        btnService = findViewById(R.id.btnService);
        
        graphTemp = findViewById(R.id.graphTemp);
        graphPressure = findViewById(R.id.graphPressure);
        graphRatio = findViewById(R.id.graphRatio);
        tempGauge = findViewById(R.id.tempGauge);
        
        btnConnect.setOnClickListener(v -> connectToELM327());
        btnScan.setOnClickListener(v -> toggleMonitoring());
        btnClearDTC.setOnClickListener(v -> readDTC());
        btnResetOil.setOnClickListener(v -> resetOilCounter());
        btnStartLog.setOnClickListener(v -> toggleLogging());
        btnExport.setOnClickListener(v -> exportData());
        btnSummary.setOnClickListener(v -> showSummary());
        btnService.setOnClickListener(v -> openServiceMenu());
        
        enableConnectedButtons(false);
    }
    
    private void setupGraphs() {
        graphTemp.setConfig("Температура масла CVT", "°C", 0, 150, Color.RED);
        graphTemp.setThreshold(110, Color.RED);
        
        graphPressure.setConfig("Давление шкивов", "MPa", 0, 5, Color.BLUE);
        graphPressure.enableSecondaryLine(Color.MAGENTA);
        
        graphRatio.setConfig("Передаточное отношение", ":1", 0, 3, Color.rgb(0, 128, 0));
    }
    
    private void enableConnectedButtons(boolean enabled) {
        btnScan.setEnabled(enabled);
        btnStartLog.setEnabled(enabled);
        btnService.setEnabled(enabled);
        btnClearDTC.setEnabled(enabled);
        btnResetOil.setEnabled(enabled);
        btnExport.setEnabled(enabled);
        btnSummary.setEnabled(enabled);
    }

    // === ПОДКЛЮЧЕНИЕ ===
    
    private void connectToELM327() {
        if (elm327 != null && elm327.isConnected()) {
            disconnectFromELM327();
            return;
        }
        
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (!bluetoothAdapter.isEnabled()) {
            Toast.makeText(this, "Включите Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        BluetoothDevice elmDevice = null;
        
        for (BluetoothDevice device : pairedDevices) {
            String name = device.getName();
            if (name != null && (name.contains("OBD") || name.contains("ELM") || 
                name.contains("Vgate") || name.contains("Viecar"))) {
                elmDevice = device;
                break;
            }
        }
        
        if (elmDevice == null) {
            tvStatus.setText("❌ ELM327 не найден в сопряжённых");
            Toast.makeText(this, "Сопрягите ELM327 в настройках Bluetooth", Toast.LENGTH_LONG).show();
            return;
        }
        
        tvStatus.setText("🔄 Подключение...");
        btnConnect.setEnabled(false);
        
        BluetoothDevice finalElmDevice = elmDevice;
        new Thread(() -> {
            try {
                BluetoothSocket socket = finalElmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
                elm327 = new ELM327Connection(socket);
                
                if (elm327.connect()) {
                    ((MainApplication) getApplication()).setConnection(elm327);
                    
                    runOnUiThread(() -> {
                        tvStatus.setText("✅ Подключено к " + finalElmDevice.getName());
                        btnConnect.setText("Отключить");
                        btnConnect.setEnabled(true);
                        enableConnectedButtons(true);
                    });
                } else {
                    runOnUiThread(() -> {
                        tvStatus.setText("❌ Ошибка подключения");
                        btnConnect.setEnabled(true);
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvStatus.setText("❌ Ошибка: " + e.getMessage());
                    btnConnect.setEnabled(true);
                });
            }
        }).start();
    }
    
    private void disconnectFromELM327() {
        if (monitoring) stopMonitoring();
        if (dataLogger.isLogging()) {
            dataLogger.stopLogging();
            btnStartLog.setText("📝 Лог");
            tvLogCounter.setVisibility(View.GONE);
        }
        
        if (elm327 != null) {
            new Thread(() -> {
                elm327.disconnect();
                ((MainApplication) getApplication()).setConnection(null);
                
                runOnUiThread(() -> {
                    elm327 = null;
                    tvStatus.setText("Статус: Отключено");
                    btnConnect.setText("🔌 Подключить");
                    btnConnect.setEnabled(true);
                    enableConnectedButtons(false);
                });
            }).start();
        }
    }

    // === МОНИТОРИНГ ===
    
    private void toggleMonitoring() {
        if (!monitoring) startMonitoring();
        else stopMonitoring();
    }
    
    private void startMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        tripDistance = 0;
        lastSpeed = 0;
        lastUpdateTime = System.currentTimeMillis();
        tvStatus.setText("📊 Мониторинг CVT...");
        btnScan.setText("⏹️ Стоп");
        
        graphTemp.clearData();
        graphPressure.clearData();
        graphRatio.clearData();
        
        new Thread(() -> {
            while (monitoring && elm327 != null && elm327.isConnected()) {
                try {
                    Map<String, Object> data = elm327.getAllCVTData();
                    
                    double currentSpeed = (double) data.get("speed");
                    long currentTime = System.currentTimeMillis();
                    double hours = (currentTime - lastUpdateTime) / 3600000.0;
                    if (lastUpdateTime > 0 && hours > 0) {
                        tripDistance += ((currentSpeed + lastSpeed) / 2.0) * hours;
                    }
                    lastSpeed = currentSpeed;
                    lastUpdateTime = currentTime;
                    
                    if (dataLogger.isLogging()) dataLogger.logData(data);
                    
                    Map<String, Object> finalData = data;
                    runOnUiThread(() -> updateUI(finalData));
                    
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    try { Thread.sleep(1000); } catch (InterruptedException ie) { break; }
                }
            }
            
            runOnUiThread(() -> {
                if (monitoring) {
                    tvStatus.setText("❌ Соединение потеряно");
                    btnConnect.setText("🔌 Подключить");
                    enableConnectedButtons(false);
                    monitoring = false;
                }
                btnScan.setText("📊 Старт");
            });
        }).start();
    }
    
    private void updateUI(Map<String, Object> data) {
        try {
            double cvtTemp = (double) data.get("cvtTemp");
            tempGauge.setTemperature((float) cvtTemp);
            graphTemp.addDataPoint((float) cvtTemp);
            graphPressure.addDataPoint((float)(double) data.get("primaryPressure"));
            graphPressure.addSecondaryDataPoint((float)(double) data.get("secondaryPressure"));
            graphRatio.addDataPoint((float)(double) data.get("gearRatio"));
            
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Обороты: %.0f об/мин | ", data.get("rpm")));
            sb.append(String.format("Скорость: %.0f км/ч\n", data.get("speed")));
            sb.append(String.format("Темп. масла: %.0f°C | ", cvtTemp));
            sb.append(String.format("Давл: %.2f MPa\n", data.get("primaryPressure")));
            sb.append(String.format("Передача: %.2f:1 | ", data.get("gearRatio")));
            sb.append(String.format("Износ масла: %.0f%%", data.get("oilDegradation")));
            if (tripDistance > 0) sb.append(String.format("\nПробег: %.1f км", tripDistance));
            
            tvData.setText(sb.toString());
            
            if (dataLogger.isLogging()) {
                tvLogCounter.setVisibility(View.VISIBLE);
                tvLogCounter.setText(String.format("📝 Записей: %d", dataLogger.getSampleCount()));
            }
            
            if (JatcoCVTPIDs.isCriticalTemp(cvtTemp)) {
                tvStatus.setText("🔥 КРИТИЧЕСКИЙ ПЕРЕГРЕВ CVT!");
            }
        } catch (Exception e) {
            tvStatus.setText("⚠️ Ошибка отображения");
        }
    }
    
    private void stopMonitoring() {
        monitoring = false;
        btnScan.setText("📊 Старт");
        tvStatus.setText("Мониторинг остановлен");
        if (tripDistance > 0.1) {
            tripDatabase.saveTrip(dataLogger, tripDistance);
            updateTripHistory();
        }
    }

    // === ЛОГИРОВАНИЕ ===
    
    private void toggleLogging() {
        if (!dataLogger.isLogging()) {
            dataLogger.startLogging();
            btnStartLog.setText("⏹️ Стоп лог");
            tvLogCounter.setVisibility(View.VISIBLE);
            Toast.makeText(this, "Логирование начато", Toast.LENGTH_SHORT).show();
        } else {
            dataLogger.stopLogging();
            btnStartLog.setText("📝 Лог");
            tvLogCounter.setVisibility(View.GONE);
            showSummary();
        }
    }
    
    private void showSummary() {
        if (dataLogger.getSampleCount() == 0) {
            Toast.makeText(this, "Нет данных", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String summary = dataLogger.generateSummary();
        new AlertDialog.Builder(this)
            .setTitle("📊 Статистика")
            .setMessage(summary)
            .setPositiveButton("OK", null)
            .setNeutralButton("📤 Поделиться", (d, w) -> 
                exportManager.shareText(summary, "Статистика CVT"))
            .setNegativeButton("💾 JSON", (d, w) -> {
                File f = dataLogger.saveJSONReport();
                if (f != null) Toast.makeText(this, "Сохранено", Toast.LENGTH_SHORT).show();
            })
            .show();
    }
    
    private void exportData() {
        String[] options = {"📦 ZIP архив", "📤 Поделиться логом", "🗑️ Очистить всё", "Отмена"};
        new AlertDialog.Builder(this)
            .setTitle("Экспорт")
            .setItems(options, (d, w) -> {
                switch (w) {
                    case 0:
                        File zip = exportManager.exportAllLogsAsZip();
                        if (zip != null) exportManager.shareFile(zip);
                        break;
                    case 1:
                        File log = dataLogger.getLogFile();
                        if (log != null) exportManager.shareFile(log);
                        break;
                    case 2:
                        exportManager.clearAllLogs();
                        tripDatabase.clearHistory();
                        updateTripHistory();
                        Toast.makeText(this, "Очищено", Toast.LENGTH_SHORT).show();
                        break;
                }
            }).show();
    }

    // === СЕРВИС ===
    
    private void openServiceMenu() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        if (monitoring) {
            new AlertDialog.Builder(this)
                .setTitle("Остановить мониторинг?")
                .setPositiveButton("Да", (d, w) -> {
                    stopMonitoring();
                    startActivity(new Intent(this, ServiceActivity.class));
                })
                .setNegativeButton("Нет", null).show();
        } else {
            startActivity(new Intent(this, ServiceActivity.class));
        }
    }

    // === DTC ===
    
    private void readDTC() {
        if (elm327 == null || !elm327.isConnected()) return;
        
        tvStatus.setText("🔍 Чтение ошибок...");
        new Thread(() -> {
            List<String> dtcs = elm327.getDTCs();
            StringBuilder sb = new StringBuilder();
            if (dtcs.isEmpty() || dtcs.get(0).equals("Нет ошибок")) {
                sb.append("✅ Ошибок нет");
            } else {
                sb.append("Ошибки:\n");
                for (String dtc : dtcs) sb.append("• ").append(dtc).append("\n");
            }
            String msg = sb.toString();
            runOnUiThread(() -> {
                tvStatus.setText("✅ Чтение завершено");
                new AlertDialog.Builder(this)
                    .setTitle("🔧 DTC")
                    .setMessage(msg)
                    .setPositiveButton("OK", null)
                    .setNegativeButton("Сбросить", (d, w) -> {
                        new Thread(() -> {
                            elm327.clearDTC();
                            runOnUiThread(() -> Toast.makeText(this, "DTC сброшены", Toast.LENGTH_SHORT).show());
                        }).start();
                    }).show();
            });
        }).start();
    }
    
    private void resetOilCounter() {
        if (elm327 == null || !elm327.isConnected()) return;
        new AlertDialog.Builder(this)
            .setTitle("🛢️ Сброс счётчика")
            .setMessage("Только после замены масла!")
            .setPositiveButton("Да", (d, w) -> openServiceMenu())
            .setNegativeButton("Нет", null).show();
    }
    
    private void updateTripHistory() {
        List<TripDatabase.TripSummary> trips = tripDatabase.getAllTrips();
        if (trips.isEmpty()) {
            tvTripHistory.setText("История пуста");
            return;
        }
        StringBuilder sb = new StringBuilder("=== ИСТОРИЯ ===\n\n");
        for (int i = 0; i < Math.min(10, trips.size()); i++) {
            sb.append(trips.get(i).toString()).append("\n");
        }
        tvTripHistory.setText(sb.toString());
    }

    @Override
    protected void onDestroy() {
        monitoring = false;
        if (dataLogger != null && dataLogger.isLogging()) dataLogger.stopLogging();
        super.onDestroy();
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        if (elm327 != null && elm327.isConnected()) {
            tvStatus.setText("✅ Подключено");
            btnConnect.setText("Отключить");
            enableConnectedButtons(true);
        } else if (elm327 != null) {
            elm327 = null;
            ((MainApplication) getApplication()).setConnection(null);
            tvStatus.setText("❌ Соединение потеряно");
            btnConnect.setText("🔌 Подключить");
            enableConnectedButtons(false);
        }
    }
}
