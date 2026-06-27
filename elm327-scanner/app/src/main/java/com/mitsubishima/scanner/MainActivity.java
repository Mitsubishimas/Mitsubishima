package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
        
        // Показываем историю поездок
        updateTripHistory();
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
    }
    
    private void setupGraphs() {
        graphTemp.setConfig("Температура масла CVT", "°C", 0, 150, Color.RED);
        graphTemp.setThreshold(110, Color.RED);
        
        graphPressure.setConfig("Давление шкивов", "MPa", 0, 5, Color.BLUE);
        graphPressure.enableSecondaryLine(Color.MAGENTA);
        
        graphRatio.setConfig("Передаточное отношение", ":1", 0, 3, Color.rgb(0, 128, 0));
    }

    // === ПОДКЛЮЧЕНИЕ ===
    
    private void connectToELM327() {
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        BluetoothDevice elmDevice = null;
        
        for (BluetoothDevice device : pairedDevices) {
            if (device.getName().contains("OBD") || device.getName().contains("ELM")) {
                elmDevice = device;
                break;
            }
        }
        
        if (elmDevice == null) {
            tvStatus.setText("❌ ELM327 не найден");
            return;
        }
        
        try {
            BluetoothSocket socket = elmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
            elm327 = new ELM327Connection(socket);
            
            new Thread(() -> {
                if (elm327.connect()) {
                    runOnUiThread(() -> {
                        tvStatus.setText("✅ Подключено к " + elmDevice.getName());
                        btnScan.setEnabled(true);
                        btnStartLog.setEnabled(true);
                    });
                } else {
                    runOnUiThread(() -> tvStatus.setText("❌ Ошибка подключения"));
                }
            }).start();
        } catch (Exception e) {
            tvStatus.setText("❌ Ошибка: " + e.getMessage());
        }
    }

    // === МОНИТОРИНГ ===
    
    private void toggleMonitoring() {
        if (!monitoring) {
            startMonitoring();
            btnScan.setText("⏹️ Стоп");
        } else {
            stopMonitoring();
            btnScan.setText("📊 Старт");
        }
    }
    
    private void startMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        tripDistance = 0;
        lastUpdateTime = System.currentTimeMillis();
        tvStatus.setText("📊 Мониторинг...");
        
        // Очищаем графики
        graphTemp.clearData();
        graphPressure.clearData();
        graphRatio.clearData();
        
        new Thread(() -> {
            while (monitoring && elm327.isConnected()) {
                Map<String, Object> data = elm327.getAllCVTData();
                
                // Расчёт пройденного расстояния
                double currentSpeed = (double) data.get("speed");
                long currentTime = System.currentTimeMillis();
                double hours = (currentTime - lastUpdateTime) / 3600000.0;
                tripDistance += (currentSpeed + lastSpeed) / 2.0 * hours;
                lastSpeed = currentSpeed;
                lastUpdateTime = currentTime;
                
                // Логирование
                if (dataLogger.isLogging()) {
                    dataLogger.logData(data);
                }
                
                runOnUiThread(() -> updateUI(data));
                
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    break;
                }
            }
            
            runOnUiThread(() -> {
                tvStatus.setText("Мониторинг остановлен");
                btnScan.setText("📊 Старт");
            });
        }).start();
    }
    
    private void updateUI(Map<String, Object> data) {
        double cvtTemp = (double) data.get("cvtTemp");
        
        // Обновляем графики
        tempGauge.setTemperature((float) cvtTemp);
        graphTemp.addDataPoint((float) cvtTemp);
cat > /workspaces/Mitsubishima/elm327-scanner/app/src/main/java/com/mitsubishima/scanner/MainActivity.java << 'EOF'
package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
        
        // Показываем историю поездок
        updateTripHistory();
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
    }
    
    private void setupGraphs() {
        graphTemp.setConfig("Температура масла CVT", "°C", 0, 150, Color.RED);
        graphTemp.setThreshold(110, Color.RED);
        
        graphPressure.setConfig("Давление шкивов", "MPa", 0, 5, Color.BLUE);
        graphPressure.enableSecondaryLine(Color.MAGENTA);
        
        graphRatio.setConfig("Передаточное отношение", ":1", 0, 3, Color.rgb(0, 128, 0));
    }

    // === ПОДКЛЮЧЕНИЕ ===
    
    private void connectToELM327() {
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        BluetoothDevice elmDevice = null;
        
        for (BluetoothDevice device : pairedDevices) {
            if (device.getName().contains("OBD") || device.getName().contains("ELM")) {
                elmDevice = device;
                break;
            }
        }
        
        if (elmDevice == null) {
            tvStatus.setText("❌ ELM327 не найден");
            return;
        }
        
        try {
            BluetoothSocket socket = elmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
            elm327 = new ELM327Connection(socket);
            
            new Thread(() -> {
                if (elm327.connect()) {
                    runOnUiThread(() -> {
                        tvStatus.setText("✅ Подключено к " + elmDevice.getName());
                        btnScan.setEnabled(true);
                        btnStartLog.setEnabled(true);
                    });
                } else {
                    runOnUiThread(() -> tvStatus.setText("❌ Ошибка подключения"));
                }
            }).start();
        } catch (Exception e) {
            tvStatus.setText("❌ Ошибка: " + e.getMessage());
        }
    }

    // === МОНИТОРИНГ ===
    
    private void toggleMonitoring() {
        if (!monitoring) {
            startMonitoring();
            btnScan.setText("⏹️ Стоп");
        } else {
            stopMonitoring();
            btnScan.setText("📊 Старт");
        }
    }
    
    private void startMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        tripDistance = 0;
        lastUpdateTime = System.currentTimeMillis();
        tvStatus.setText("📊 Мониторинг...");
        
        // Очищаем графики
        graphTemp.clearData();
        graphPressure.clearData();
        graphRatio.clearData();
        
        new Thread(() -> {
            while (monitoring && elm327.isConnected()) {
                Map<String, Object> data = elm327.getAllCVTData();
                
                // Расчёт пройденного расстояния
                double currentSpeed = (double) data.get("speed");
                long currentTime = System.currentTimeMillis();
                double hours = (currentTime - lastUpdateTime) / 3600000.0;
                tripDistance += (currentSpeed + lastSpeed) / 2.0 * hours;
                lastSpeed = currentSpeed;
                lastUpdateTime = currentTime;
                
                // Логирование
                if (dataLogger.isLogging()) {
                    dataLogger.logData(data);
                }
                
                runOnUiThread(() -> updateUI(data));
                
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    break;
                }
            }
            
            runOnUiThread(() -> {
                tvStatus.setText("Мониторинг остановлен");
                btnScan.setText("📊 Старт");
            });
        }).start();
    }
    
    private void updateUI(Map<String, Object> data) {
        double cvtTemp = (double) data.get("cvtTemp");
        
        // Обновляем графики
        tempGauge.setTemperature((float) cvtTemp);
        graphTemp.addDataPoint((float) cvtTemp);
        graphPressure.addDataPoint((float)(double) data.get("primaryPressure"));
        graphPressure.addSecondaryDataPoint((float)(double) data.get("secondaryPressure"));
        graphRatio.addDataPoint((float)(double) data.get("gearRatio"));
        
        // Текстовые данные
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Обороты: %.0f | ", data.get("rpm")));
        sb.append(String.format("Скорость: %.0f км/ч\n", data.get("speed")));
        sb.append(String.format("Дроссель: %.1f%% | ", data.get("throttle")));
        sb.append(String.format("Темп. ОЖ: %.0f°C\n", data.get("coolantTemp")));
        sb.append(String.format("Пробег поездки: %.1f км\n", tripDistance));
        sb.append(String.format("Износ масла: %.0f%% - %s", 
                 data.get("oilDegradation"), 
                 JatcoCVTPIDs.getCVTHealth((double) data.get("oilDegradation"))));
        
        tvData.setText(sb.toString());
        
        // Обновляем счётчик лога
        if (dataLogger.isLogging()) {
            tvLogCounter.setVisibility(View.VISIBLE);
            tvLogCounter.setText(String.format("📝 Лог: %d записей", dataLogger.getSampleCount()));
        }
        
        // Критические предупреждения
        if (JatcoCVTPIDs.isCriticalTemp(cvtTemp)) {
            tvStatus.setText("🔥 КРИТИЧЕСКАЯ ТЕМПЕРАТУРА CVT!");
        }
    }
    
    private void stopMonitoring() {
        monitoring = false;
        
        // Сохраняем поездку в базу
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
            
            // Показываем диалог с результатами
            showSummary();
        }
    }
    
    private void showSummary() {
        if (dataLogger.getSampleCount() == 0) {
            Toast.makeText(this, "Нет данных для отображения", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String summary = dataLogger.generateSummary();
        
        new AlertDialog.Builder(this)
            .setTitle("📊 Статистика поездки")
            .setMessage(summary)
            .setPositiveButton("OK", null)
            .setNeutralButton("Поделиться", (dialog, which) -> 
                exportManager.shareText(summary, "Статистика CVT"))
            .setNegativeButton("Сохранить JSON", (dialog, which) -> {
                File jsonFile = dataLogger.saveJSONReport();
                if (jsonFile != null) {
                    Toast.makeText(this, "JSON сохранён", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }
    
    private void exportData() {
        String[] options = {"Экспорт ZIP", "Поделиться логами", "Очистить все логи", "Отмена"};
        
        new AlertDialog.Builder(this)
            .setTitle("Экспорт данных")
            .setItems(options, (dialog, which) -> {
                switch (which) {
                    case 0:
                        File zipFile = exportManager.exportAllLogsAsZip();
                        if (zipFile != null) {
                            Toast.makeText(this, "ZIP создан: " + zipFile.getName(), 
                                         Toast.LENGTH_LONG).show();
                            exportManager.shareFile(zipFile);
                        } else {
                            Toast.makeText(this, "Нет файлов для экспорта", 
                                         Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 1:
                        File logFile = dataLogger.getLogFile();
                        if (logFile != null && logFile.exists()) {
                            exportManager.shareFile(logFile);
                        } else {
                            Toast.makeText(this, "Сначала запишите лог", 
                                         Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 2:
                        new AlertDialog.Builder(this)
                            .setTitle("Очистка логов")
                            .setMessage("Удалить все сохранённые логи и отчёты?")
                            .setPositiveButton("Да", (d, w) -> {
                                exportManager.clearAllLogs();
                                tripDatabase.clearHistory();
                                updateTripHistory();
                                Toast.makeText(this, "Логи очищены", 
                                             Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Нет", null)
                            .show();
                        break;
                }
            })
            .show();
    }
    
    private void updateTripHistory() {
        List<TripDatabase.TripSummary> trips = tripDatabase.getAllTrips();
        if (trips.isEmpty()) {
            tvTripHistory.setText("История поездок пуста");
            return;
        }
        
        StringBuilder sb = new StringBuilder("=== ИСТОРИЯ ПОЕЗДОК ===\n\n");
        for (int i = 0; i < Math.min(10, trips.size()); i++) {
            sb.append(trips.get(i).toString()).append("\n");
        }
        if (trips.size() > 10) {
            sb.append("... и ещё ").append(trips.size() - 10).append(" поездок");
        }
        
        tvTripHistory.setText(sb.toString());
    }

    // === DTC ===
    
    private void readDTC() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                List<String> dtcs = elm327.getDTCs();
                StringBuilder sb = new StringBuilder("Коды ошибок:\n");
                for (String dtc : dtcs) {
                    sb.append("• ").append(dtc).append("\n");
                }
                
                runOnUiThread(() -> {
                    new AlertDialog.Builder(this)
                        .setTitle("🔧 Диагностика")
                        .setMessage(sb.toString())
                        .setPositiveButton("OK", null)
                        .setNegativeButton("Сбросить DTC", (dialog, which) -> {
                            new Thread(() -> {
                                String result = elm327.clearDTC();
                                runOnUiThread(() -> 
                                    Toast.makeText(this, "DTC очищены", Toast.LENGTH_SHORT).show());
                            }).start();
                        })
                        .show();
                });
            }).start();
        }
    }
    
    private void resetOilCounter() {
        if (elm327 != null && elm327.isConnected()) {
            new AlertDialog.Builder(this)
                .setTitle("⚠️ Сброс счётчика масла")
                .setMessage("ВНИМАНИЕ! Сбрасывать только после замены масла в CVT!\n\nПродолжить?")
                .setPositiveButton("Да, сбросить", (dialog, which) -> {
                    new Thread(() -> {
                        String result = elm327.resetOilDegradationCounter();
                        runOnUiThread(() -> 
                            Toast.makeText(this, "✅ Счётчик масла сброшен", 
                                         Toast.LENGTH_SHORT).show());
                    }).start();
                })
                .setNegativeButton("Отмена", null)
                .show();
        } else {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        monitoring = false;
        if (dataLogger.isLogging()) {
            dataLogger.stopLogging();
        }
        if (elm327 != null) {
            elm327.disconnect();
        }
        super.onDestroy();
    }
}
