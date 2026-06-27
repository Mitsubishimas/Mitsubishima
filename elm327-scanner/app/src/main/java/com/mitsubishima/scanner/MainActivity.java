package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    
    private TextView tvStatus;
    private TextView tvData;
    private Button btnConnect;
    private Button btnScan;
    private Button btnClearDTC;
    private Button btnResetOil;
    
    private GraphView graphTemp;
    private GraphView graphPressure;
    private GraphView graphRatio;
    private TemperatureGauge tempGauge;
    
    private ELM327Connection elm327;
    private BluetoothAdapter bluetoothAdapter;
    private Handler handler;
    private boolean monitoring = false;
    
    private long startTime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        // Инициализация UI
        tvStatus = findViewById(R.id.tvStatus);
        tvData = findViewById(R.id.tvData);
        btnConnect = findViewById(R.id.btnConnect);
        btnScan = findViewById(R.id.btnScan);
        btnClearDTC = findViewById(R.id.btnClearDTC);
        btnResetOil = findViewById(R.id.btnResetOil);
        
        graphTemp = findViewById(R.id.graphTemp);
        graphPressure = findViewById(R.id.graphPressure);
        graphRatio = findViewById(R.id.graphRatio);
        tempGauge = findViewById(R.id.tempGauge);
        
        // Настройка графиков
        setupGraphs();
        
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        handler = new Handler(Looper.getMainLooper());
        
        btnConnect.setOnClickListener(v -> connectToELM327());
        btnScan.setOnClickListener(v -> toggleMonitoring());
        btnClearDTC.setOnClickListener(v -> readDTC());
        btnResetOil.setOnClickListener(v -> resetOilCounter());
    }
    
    private void setupGraphs() {
        // График температуры
        graphTemp.setConfig("Температура масла CVT", "°C", 0, 150, Color.RED);
        graphTemp.setThreshold(110, Color.RED);
        
        // График давления (первичный + вторичный шкивы)
        graphPressure.setConfig("Давление шкивов", "MPa", 0, 5, Color.BLUE);
        graphPressure.enableSecondaryLine(Color.MAGENTA);
        
        // График передаточного отношения
        graphRatio.setConfig("Передаточное отношение", ":1", 0, 3, Color.rgb(0, 128, 0));
    }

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
            tvStatus.setText("❌ ELM327 не найден в сопряжённых устройствах");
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
                    });
                } else {
                    runOnUiThread(() -> tvStatus.setText("❌ Ошибка подключения"));
                }
            }).start();
        } catch (Exception e) {
            tvStatus.setText("❌ Ошибка: " + e.getMessage());
        }
    }
    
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
        startTime = System.currentTimeMillis();
        tvStatus.setText("📊 Мониторинг активен...");
        
        // Очищаем графики перед началом
        graphTemp.clearData();
        graphPressure.clearData();
        graphRatio.clearData();
        
        new Thread(() -> {
            while (monitoring && elm327.isConnected()) {
                Map<String, Object> data = elm327.getAllCVTData();
                
                long elapsed = System.currentTimeMillis() - startTime;
                
                runOnUiThread(() -> updateUI(data, elapsed));
                
                try {
                    Thread.sleep(500); // Обновление 2 раза в секунду для плавных графиков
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
    
    private void updateUI(Map<String, Object> data, long elapsed) {
        // Обновляем термометр
        double cvtTemp = (double) data.get("cvtTemp");
        tempGauge.setTemperature((float) cvtTemp);
        
        // Обновляем графики
        graphTemp.addDataPoint((float) cvtTemp);
        graphPressure.addDataPoint((float)(double) data.get("primaryPressure"));
        graphPressure.addSecondaryDataPoint((float)(double) data.get("secondaryPressure"));
        graphRatio.addDataPoint((float)(double) data.get("gearRatio"));
        
        // Обновляем текстовые данные
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("Обороты: %.0f об/мин | ", data.get("rpm")));
        sb.append(String.format("Скорость: %.0f км/ч\n", data.get("speed")));
        sb.append(String.format("Дроссель: %.1f%% | ", data.get("throttle")));
        sb.append(String.format("Темп. ОЖ: %.0f°C\n", data.get("coolantTemp")));
        sb.append(String.format("Шаг. мотор: %.0f | ", data.get("stepMotor")));
        sb.append(String.format("Гидротр-р: %s\n", data.get("tcStatus")));
        sb.append(String.format("Износ масла: %.0f%% - %s", 
                 data.get("oilDegradation"), 
                 JatcoCVTPIDs.getCVTHealth((double) data.get("oilDegradation"))));
        
        tvData.setText(sb.toString());
        
        // Проверка критических значений
        if (JatcoCVTPIDs.isCriticalTemp(cvtTemp)) {
            tvStatus.setText("🔥 КРИТИЧЕСКАЯ ТЕМПЕРАТУРА CVT!");
        }
    }
    
    private void stopMonitoring() {
        monitoring = false;
    }
    
    private void readDTC() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                List<String> dtcs = elm327.getDTCs();
                StringBuilder sb = new StringBuilder("Коды ошибок:\n");
                for (String dtc : dtcs) {
                    sb.append("• ").append(dtc).append("\n");
                }
                
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, sb.toString(), Toast.LENGTH_LONG).show();
                    tvStatus.setText(sb.toString());
                });
            }).start();
        }
    }
    
    private void resetOilCounter() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, 
                    "⚠️ Сброс счётчика - только после замены масла!", Toast.LENGTH_LONG).show());
                
                String result = elm327.resetOilDegradationCounter();
                runOnUiThread(() -> tvStatus.setText("✅ Счётчик масла сброшен"));
            }).start();
        } else {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        monitoring = false;
        if (elm327 != null) {
            elm327.disconnect();
        }
        super.onDestroy();
    }
}
