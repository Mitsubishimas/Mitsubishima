package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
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
    private TextView tvCVTData;
    private Button btnConnect;
    private Button btnScan;
    private Button btnClearDTC;
    private Button btnResetOil;
    
    private ELM327Connection elm327;
    private BluetoothAdapter bluetoothAdapter;
    private Handler handler;
    private boolean monitoring = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        
        tvStatus = findViewById(R.id.tvStatus);
        tvData = findViewById(R.id.tvData);
        tvCVTData = findViewById(R.id.tvCVTData);
        btnConnect = findViewById(R.id.btnConnect);
        btnScan = findViewById(R.id.btnScan);
        btnClearDTC = findViewById(R.id.btnClearDTC);
        btnResetOil = findViewById(R.id.btnResetOil);
        
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        handler = new Handler(Looper.getMainLooper());
        
        btnConnect.setOnClickListener(v -> connectToELM327());
        btnScan.setOnClickListener(v -> startCVTMonitoring());
        btnClearDTC.setOnClickListener(v -> clearErrors());
        btnResetOil.setOnClickListener(v -> resetOilCounter());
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
            tvStatus.setText("❌ ELM327 не найден в сопряжённых");
            return;
        }
        
        try {
            BluetoothSocket socket = elmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
            elm327 = new ELM327Connection(socket);
            
            new Thread(() -> {
                if (elm327.connect()) {
                    runOnUiThread(() -> tvStatus.setText("✅ Подключено к " + elmDevice.getName()));
                } else {
                    runOnUiThread(() -> tvStatus.setText("❌ Ошибка подключения"));
                }
            }).start();
        } catch (Exception e) {
            tvStatus.setText("❌ Ошибка: " + e.getMessage());
        }
    }

    private void startCVTMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        tvStatus.setText("📊 Мониторинг CVT...");
        
        new Thread(() -> {
            while (monitoring && elm327.isConnected()) {
                Map<String, Object> data = elm327.getAllCVTData();
                
                runOnUiThread(() -> updateDisplay(data));
                
                try {
                    Thread.sleep(1000); // Обновление раз в секунду
                } catch (InterruptedException e) {
                    break;
                }
            }
        }).start();
    }
    
    private void updateDisplay(Map<String, Object> data) {
        StringBuilder sb = new StringBuilder();
        sb.append("=== ДВИГАТЕЛЬ ===\n");
        sb.append(String.format("Обороты: %.0f об/мин\n", data.get("rpm")));
        sb.append(String.format("Скорость: %.0f км/ч\n", data.get("speed")));
        sb.append(String.format("Дроссель: %.1f%%\n", data.get("throttle")));
        sb.append(String.format("Темп. ОЖ: %.0f°C\n", data.get("coolantTemp")));
        
        tvData.setText(sb.toString());
        
        StringBuilder cvtSb = new StringBuilder();
        cvtSb.append("=== ВАРИАТОР CVT ===\n");
        cvtSb.append(String.format("Темп. масла: %.0f°C", data.get("cvtTemp")));
        
        double cvtTemp = (double) data.get("cvtTemp");
        if (JatcoCVTPIDs.isCriticalTemp(cvtTemp)) {
            cvtSb.append(" 🔥 КРИТИЧЕСКАЯ!");
        } else if (!JatcoCVTPIDs.isNormalTemp(cvtTemp)) {
            cvtSb.append(" ⚠️");
        }
        cvtSb.append("\n");
        
        cvtSb.append(String.format("Давление 1: %.2f MPa\n", data.get("primaryPressure")));
        cvtSb.append(String.format("Давление 2: %.2f MPa\n", data.get("secondaryPressure")));
        cvtSb.append(String.format("Передача: %.2f:1\n", data.get("gearRatio")));
        cvtSb.append(String.format("Шаг. мотор: %.0f шагов\n", data.get("stepMotor")));
        cvtSb.append(String.format("Гидротр-р: %s\n", data.get("tcStatus")));
        
        double oilDeg = (double) data.get("oilDegradation");
        cvtSb.append(String.format("Износ масла: %.0f%% - %s\n", 
                 oilDeg, JatcoCVTPIDs.getCVTHealth(oilDeg)));
        
        tvCVTData.setText(cvtSb.toString());
    }

    private void clearErrors() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                // Сначала читаем ошибки
                List<String> dtcs = elm327.getDTCs();
                StringBuilder sb = new StringBuilder("Найдены ошибки:\n");
                for (String dtc : dtcs) {
                    sb.append(dtc).append("\n");
                }
                
                runOnUiThread(() -> {
                    tvStatus.setText(sb.toString());
                    Toast.makeText(MainActivity.this, "Проверьте ошибки перед сбросом", Toast.LENGTH_LONG).show();
                });
                
                // Затем очищаем
                Thread.sleep(2000);
                String result = elm327.clearDTC();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "DTC очищены", Toast.LENGTH_SHORT).show());
            }).start();
        }
    }
    
    private void resetOilCounter() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                Toast.makeText(MainActivity.this, 
                    "⚠️ Сброс счётчика масла - только после замены!", Toast.LENGTH_LONG).show();
                String result = elm327.resetOilDegradationCounter();
                runOnUiThread(() -> tvStatus.setText("Счётчик масла сброшен"));
            }).start();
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
