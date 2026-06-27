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
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    
    private TextView tvStatus;
    private TextView tvData;
    private Button btnConnect;
    private Button btnScan;
    private Button btnClearDTC;
    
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
        btnConnect = findViewById(R.id.btnConnect);
        btnScan = findViewById(R.id.btnScan);
        btnClearDTC = findViewById(R.id.btnClearDTC);
        
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter();
        handler = new Handler(Looper.getMainLooper());
        
        btnConnect.setOnClickListener(v -> connectToELM327());
        btnScan.setOnClickListener(v -> startMonitoring());
        btnClearDTC.setOnClickListener(v -> clearErrors());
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
            tvStatus.setText("ELM327 не найден");
            return;
        }
        
        try {
            BluetoothSocket socket = elmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
            elm327 = new ELM327Connection(socket);
            
            new Thread(() -> {
                if (elm327.connect()) {
                    runOnUiThread(() -> tvStatus.setText("Подключено"));
                } else {
                    runOnUiThread(() -> tvStatus.setText("Ошибка подключения"));
                }
            }).start();
        } catch (Exception e) {
            tvStatus.setText("Ошибка: " + e.getMessage());
        }
    }

    private void startMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        new Thread(() -> {
            while (monitoring && elm327.isConnected()) {
                String rpm = elm327.getRPM();
                String speed = elm327.getSpeed();
                String temp = elm327.getTemperature();
                
                runOnUiThread(() -> {
                    String data = "Обороты: " + rpm + "\n" +
                                 "Скорость: " + speed + "\n" +
                                 "Температура: " + temp;
                    tvData.setText(data);
                });
                
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }).start();
    }

    private void clearErrors() {
        if (elm327 != null && elm327.isConnected()) {
            new Thread(() -> {
                String result = elm327.clearDTC();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "DTC очищены", Toast.LENGTH_SHORT).show());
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
