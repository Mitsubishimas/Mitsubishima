package com.mitsubishima.scanner;

import android.bluetooth.BluetoothSocket;
import android.util.Log;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ELM327Connection {
    private static final String TAG = "ELM327_CVT";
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
            
            // Базовая инициализация ELM327
            sendCommand("ATZ");      // Сброс
            Thread.sleep(1000);
            sendCommand("ATE0");     // Выключить эхо
            sendCommand("ATL0");     // Выключить перевод строки
            sendCommand("ATH1");     // Включить заголовки
            sendCommand("ATS0");     // Выключить пробелы
            sendCommand("ATSP6");    // Протокол CAN 11/500
            
            // Проверяем связь
            String version = sendCommand("ATI");
            Log.d(TAG, "Версия ELM327: " + version);
            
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
            
            Log.d(TAG, "CMD: " + command + " -> " + response);
            return response;
        } catch (Exception e) {
            Log.e(TAG, "Ошибка команды: " + e.getMessage());
            return "ERROR";
        }
    }
    
    // Парсинг ответа (Hex -> Dec)
    private double parseResponse(String hexResponse) {
        try {
            // Убираем всё кроме цифр и букв A-F
            String cleanHex = hexResponse.replaceAll("[^0-9A-Fa-f]", "");
            if (cleanHex.length() >= 2) {
                return Integer.parseInt(cleanHex.substring(cleanHex.length() - 2), 16);
            }
        } catch (Exception e) {
            Log.e(TAG, "Ошибка парсинга: " + e.getMessage());
        }
        return 0.0;
    }

    // === СТАНДАРТНЫЕ OBD2 ПАРАМЕТРЫ ===
    
    public double getEngineRPM() {
        String response = sendCommand(JatcoCVTPIDs.ENGINE_RPM);
        // Формула: (A*256 + B) / 4
        return parseResponse(response) * 6.4;
    }
    
    public double getVehicleSpeed() {
        String response = sendCommand(JatcoCVTPIDs.VEHICLE_SPEED);
        return parseResponse(response);
    }
    
    public double getCoolantTemp() {
        String response = sendCommand(JatcoCVTPIDs.COOLANT_TEMP);
        return parseResponse(response) - 40;
    }
    
    public double getThrottlePosition() {
        String response = sendCommand(JatcoCVTPIDs.THROTTLE_POSITION);
        return parseResponse(response) * 100.0 / 255.0;
    }
    
    // === СПЕЦИФИЧНЫЕ CVT ПАРАМЕТРЫ ===
    
    public double getCVTFluidTemp() {
        String response = sendCommand(JatcoCVTPIDs.CVT_FLUID_TEMP);
        return parseResponse(response) - 40; // Коррекция как для ОЖ
    }
    
    public double getCVTPrimaryPressure() {
        String response = sendCommand(JatcoCVTPIDs.CVT_PRIMARY_PRESSURE);
        return parseResponse(response) * 0.01; // Перевод в MPa
    }
    
    public double getCVTSecondaryPressure() {
        String response = sendCommand(JatcoCVTPIDs.CVT_SECONDARY_PRESSURE);
        return parseResponse(response) * 0.01;
    }
    
    public double getCVTGearRatio() {
        String response = sendCommand(JatcoCVTPIDs.CVT_GEAR_RATIO);
        double raw = parseResponse(response);
        return raw * 0.01; // 0.01 = 1:1, 2.5 = low, 0.4 = overdrive
    }
    
    public double getCVTStepMotorPosition() {
        String response = sendCommand(JatcoCVTPIDs.CVT_STEP_MOTOR);
        return parseResponse(response); // 0-255 шагов
    }
    
    public String getTorqueConverterStatus() {
        String response = sendCommand(JatcoCVTPIDs.CVT_TORQUE_CONVERTER);
        double status = parseResponse(response);
        if (status < 1) return "Разблокирован";
        if (status < 127) return "Частичная блокировка";
        return "Заблокирован";
    }
    
    public double getOilDegradation() {
        String response = sendCommand(JatcoCVTPIDs.CVT_OIL_DEGRADATION);
        return parseResponse(response); // 0-100%
    }
    
    // === NISSAN СПЕЦИФИЧНЫЕ ===
    
    public double getNissanCVTTemp() {
        String response = sendCommand(JatcoCVTPIDs.NISSAN_CVT_TEMP);
        return parseResponse(response) - 40;
    }
    
    public double getEngineTorque() {
        String response = sendCommand(JatcoCVTPIDs.NISSAN_ENGINE_TORQUE);
        return parseResponse(response); // Nm
    }

    // === ПОЛУЧЕНИЕ ВСЕХ ДАННЫХ ===
    
    public Map<String, Object> getAllCVTData() {
        Map<String, Object> data = new HashMap<>();
        
        data.put("rpm", getEngineRPM());
        data.put("speed", getVehicleSpeed());
        data.put("coolantTemp", getCoolantTemp());
        data.put("throttle", getThrottlePosition());
        data.put("cvtTemp", getCVTFluidTemp());
        data.put("primaryPressure", getCVTPrimaryPressure());
        data.put("secondaryPressure", getCVTSecondaryPressure());
        data.put("gearRatio", getCVTGearRatio());
        data.put("stepMotor", getCVTStepMotorPosition());
        data.put("tcStatus", getTorqueConverterStatus());
        data.put("oilDegradation", getOilDegradation());
        
        return data;
    }
    
    // === DTC (КОДЫ ОШИБОК) ===
    
    public List<String> getDTCs() {
        List<String> dtcList = new ArrayList<>();
        String response = sendCommand("03"); // Чтение DTC
        
        // Парсим ответ
        if (response.contains("43")) {
            String[] parts = response.split("43");
            for (String part : parts) {
                if (part.length() >= 4) {
                    String decoded = JatcoCVTPIDs.decodeDTC("43" + part.trim());
                    dtcList.add(decoded);
                }
            }
        }
        
        return dtcList.isEmpty() ? List.of("Нет ошибок") : dtcList;
    }
    
    public String clearDTC() {
        return sendCommand("04");
    }
    
    // === СЕРВИСНЫЕ ФУНКЦИИ ===
    
    public String resetOilDegradationCounter() {
        // Команда сброса счётчика старения масла
        // (Требует специального доступа, зависит от модели CVT)
        return sendCommand("ATSH7E0"); // Установка заголовка для TCU
    }
    
    public boolean isConnected() {
        return connected && socket.isConnected();
    }

    public void disconnect() {
        try {
            if (socket != null && socket.isConnected()) {
                sendCommand("ATPC"); // Закрыть протокол
                socket.close();
                connected = false;
            }
        } catch (Exception e) {
            Log.e(TAG, "Ошибка отключения: " + e.getMessage());
        }
    }
}
