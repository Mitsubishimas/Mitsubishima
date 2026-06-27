package com.mitsubishima.scanner;

import android.bluetooth.BluetoothSocket;
import android.util.Log;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class ELM327Connection {
    private static final String TAG = "ELM327";
    private BluetoothSocket socket;
    private InputStream inputStream;
    private OutputStream outputStream;
    private boolean connected = false;

    public ELM327Connection(BluetoothSocket socket) {
        this.socket = socket;
    }

    public boolean connect() {
        try {
            socket.connect();
            inputStream = socket.getInputStream();
            outputStream = socket.getOutputStream();
            connected = true;
            
            // Инициализация ELM327
            sendCommand("ATZ");      // Сброс
            Thread.sleep(1000);
            sendCommand("ATE0");     // Выключить эхо
            sendCommand("ATL0");     // Выключить перевод строки
            sendCommand("ATH1");     // Включить заголовки
            sendCommand("ATS0");     // Выключить пробелы
            sendCommand("ATSP6");    // Протокол CAN 11/500
            
            Log.d(TAG, "ELM327 инициализирован");
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Ошибка подключения: " + e.getMessage());
            return false;
        }
    }

    private String sendCommand(String command) {
        try {
            outputStream.write((command + "\r").getBytes());
            outputStream.flush();
            Thread.sleep(200);
            
            byte[] buffer = new byte[1024];
            int bytes = inputStream.read(buffer);
            String response = new String(buffer, 0, bytes).trim();
            
            Log.d(TAG, "CMD: " + command + " RESP: " + response);
            return response;
        } catch (Exception e) {
            Log.e(TAG, "Ошибка команды: " + e.getMessage());
            return "ERROR";
        }
    }

    public String getRPM() {
        return sendCommand("010C");  // PID для оборотов
    }

    public String getSpeed() {
        return sendCommand("010D");  // PID для скорости
    }

    public String getTemperature() {
        return sendCommand("0105");  // PID для температуры ОЖ
    }

    public List<String> getCVTData() {
        List<String> data = new ArrayList<>();
        data.add(sendCommand("0105")); // Температура масла CVT
        data.add(sendCommand("010C")); // Обороты двигателя
        data.add(sendCommand("010D")); // Скорость
        return data;
    }

    public String getDTC() {
        return sendCommand("03");    // Чтение кодов ошибок
    }

    public String clearDTC() {
        return sendCommand("04");    // Сброс кодов ошибок
    }

    public boolean isConnected() {
        return connected && socket.isConnected();
    }

    public void disconnect() {
        try {
            if (socket != null && socket.isConnected()) {
                socket.close();
                connected = false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Ошибка отключения: " + e.getMessage());
        }
    }
}
