package com.mitsubishima.scanner;

import android.os.Environment;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DataLogger {
    private static final String TAG = "DataLogger";
    private FileWriter csvWriter;
    private boolean logging = false;
    private File logFile;
    private long startTime;
    
    // Статистика
    private List<Double> tempHistory = new ArrayList<>();
    private List<Double> pressureHistory = new ArrayList<>();
    private List<Double> rpmHistory = new ArrayList<>();
    private List<Double> speedHistory = new ArrayList<>();
    
    private double maxTemp = Double.MIN_VALUE;
    private double minTemp = Double.MAX_VALUE;
    private double maxPressure = Double.MIN_VALUE;
    private double maxRPM = Double.MIN_VALUE;
    private double maxSpeed = Double.MIN_VALUE;
    
    private int highTempWarnings = 0;
    private int criticalTempWarnings = 0;
    private long totalSamples = 0;

    public void startLogging() {
        try {
            // Создаём директорию для логов
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS), "CVTz50_Logs");
            if (!dir.exists()) dir.mkdirs();
            
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            logFile = new File(dir, "CVT_LOG_" + timestamp + ".csv");
            
            csvWriter = new FileWriter(logFile);
            
            // Заголовки CSV
            csvWriter.write("Timestamp,Elapsed,RPM,Speed,Throttle,CoolantTemp," +
                          "CVTTemp,PrimaryPressure,SecondaryPressure,GearRatio," +
                          "StepMotor,TCStatus,OilDegradation,TempWarning\n");
            
            logging = true;
            startTime = System.currentTimeMillis();
            
            // Сбрасываем статистику
            resetStats();
            
            Log.d(TAG, "Логирование начато: " + logFile.getAbsolutePath());
        } catch (IOException e) {
            Log.e(TAG, "Ошибка создания лог-файла: " + e.getMessage());
        }
    }
    
    private void resetStats() {
        tempHistory.clear();
        pressureHistory.clear();
        rpmHistory.clear();
        speedHistory.clear();
        
        maxTemp = Double.MIN_VALUE;
        minTemp = Double.MAX_VALUE;
        maxPressure = Double.MIN_VALUE;
        maxRPM = Double.MIN_VALUE;
        maxSpeed = Double.MIN_VALUE;
        
        highTempWarnings = 0;
        criticalTempWarnings = 0;
        totalSamples = 0;
    }
    
    public void logData(Map<String, Object> data) {
        if (!logging || csvWriter == null) return;
        
        try {
            totalSamples++;
            
            double cvtTemp = (double) data.get("cvtTemp");
            double primaryPressure = (double) data.get("primaryPressure");
            double rpm = (double) data.get("rpm");
            double speed = (double) data.get("speed");
            
            // Обновляем статистику
            tempHistory.add(cvtTemp);
            pressureHistory.add(primaryPressure);
            rpmHistory.add(rpm);
            speedHistory.add(speed);
            
            maxTemp = Math.max(maxTemp, cvtTemp);
            minTemp = Math.min(minTemp, cvtTemp);
            maxPressure = Math.max(maxPressure, primaryPressure);
            maxRPM = Math.max(maxRPM, rpm);
            maxSpeed = Math.max(maxSpeed, speed);
            
            String warning = "NORMAL";
            if (cvtTemp >= 110) {
                criticalTempWarnings++;
                warning = "CRITICAL";
            } else if (cvtTemp >= 95) {
                highTempWarnings++;
                warning = "HIGH";
            }
            
            // Пишем в CSV
            String timestamp = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
            long elapsed = System.currentTimeMillis() - startTime;
            
            String line = String.format(Locale.US,
                "%s,%d,%.0f,%.0f,%.1f,%.0f,%.0f,%.2f,%.2f,%.2f,%.0f,%s,%.0f,%s\n",
                timestamp,
                elapsed,
                rpm,
                speed,
                data.get("throttle"),
                data.get("coolantTemp"),
                cvtTemp,
                primaryPressure,
                data.get("secondaryPressure"),
                data.get("gearRatio"),
                data.get("stepMotor"),
                data.get("tcStatus"),
                data.get("oilDegradation"),
                warning
            );
            
            csvWriter.write(line);
            csvWriter.flush();
            
        } catch (IOException e) {
            Log.e(TAG, "Ошибка записи: " + e.getMessage());
        }
    }
    
    public String generateSummary() {
        if (totalSamples == 0) return "Нет данных";
        
        StringBuilder sb = new StringBuilder();
        sb.append("=== СТАТИСТИКА ПОЕЗДКИ ===\n\n");
        sb.append(String.format("Длительность: %.1f мин\n", 
                 (System.currentTimeMillis() - startTime) / 60000.0));
        sb.append(String.format("Всего измерений: %d\n\n", totalSamples));
        
        sb.append("ТЕМПЕРАТУРА CVT:\n");
        sb.append(String.format("  Максимальная: %.0f°C\n", maxTemp));
        sb.append(String.format("  Минимальная: %.0f°C\n", minTemp));
        sb.append(String.format("  Средняя: %.1f°C\n", calculateAverage(tempHistory)));
        sb.append(String.format("  Предупреждений (>95°C): %d\n", highTempWarnings));
        sb.append(String.format("  Критических (>110°C): %d\n\n", criticalTempWarnings));
        
        sb.append("ДАВЛЕНИЕ:\n");
        sb.append(String.format("  Максимальное: %.2f MPa\n\n", maxPressure));
        
        sb.append("ДВИГАТЕЛЬ:\n");
        sb.append(String.format("  Макс. обороты: %.0f об/мин\n", maxRPM));
        sb.append(String.format("  Макс. скорость: %.0f км/ч\n", maxSpeed));
        
        // Оценка состояния
        sb.append("\nОЦЕНКА СОСТОЯНИЯ:\n");
        if (criticalTempWarnings > 0) {
            sb.append("⚠️ КРИТИЧЕСКИЙ ПЕРЕГРЕВ! Проверьте систему охлаждения CVT!\n");
        } else if (highTempWarnings > 10) {
            sb.append("⚠️ Частый перегрев. Рекомендуется проверка радиатора CVT.\n");
        } else if (maxTemp > 100) {
            sb.append("⚡ Были превышения температуры. Контролируйте стиль вождения.\n");
        } else {
            sb.append("✅ Температурный режим в норме.\n");
        }
        
        return sb.toString();
    }
    
    private double calculateAverage(List<Double> values) {
        if (values.isEmpty()) return 0;
        double sum = 0;
        for (double v : values) {
            sum += v;
        }
        return sum / values.size();
    }
    
    public String exportJSON() {
        try {
            JSONObject root = new JSONObject();
            root.put("date", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
            root.put("duration_ms", System.currentTimeMillis() - startTime);
            root.put("total_samples", totalSamples);
            
            // Статистика
            JSONObject stats = new JSONObject();
            stats.put("max_temp", maxTemp);
            stats.put("min_temp", minTemp);
            stats.put("avg_temp", calculateAverage(tempHistory));
            stats.put("max_pressure", maxPressure);
            stats.put("max_rpm", maxRPM);
            stats.put("max_speed", maxSpeed);
            stats.put("high_temp_warnings", highTempWarnings);
            stats.put("critical_temp_warnings", criticalTempWarnings);
            root.put("statistics", stats);
            
            // Сырые данные (последние 100 точек для компактности)
            JSONArray tempArray = new JSONArray();
            int start = Math.max(0, tempHistory.size() - 100);
            for (int i = start; i < tempHistory.size(); i++) {
                tempArray.put(tempHistory.get(i));
            }
            root.put("temp_history", tempArray);
            
            return root.toString(2);
        } catch (Exception e) {
            Log.e(TAG, "Ошибка экспорта JSON: " + e.getMessage());
            return "{}";
        }
    }
    
    public void stopLogging() {
        logging = false;
        try {
            if (csvWriter != null) {
                // Добавляем сводку в конец файла
                csvWriter.write("\n\n=== СТАТИСТИКА ===\n");
                csvWriter.write(generateSummary().replace("\n", "\r\n"));
                csvWriter.close();
                Log.d(TAG, "Лог сохранён: " + logFile.getAbsolutePath());
            }
        } catch (IOException e) {
            Log.e(TAG, "Ошибка закрытия файла: " + e.getMessage());
        }
    }
    
    public File saveJSONReport() {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS), "CVTz50_Reports");
            if (!dir.exists()) dir.mkdirs();
            
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File jsonFile = new File(dir, "CVT_Report_" + timestamp + ".json");
            
            FileWriter writer = new FileWriter(jsonFile);
            writer.write(exportJSON());
            writer.close();
            
            return jsonFile;
        } catch (IOException e) {
            Log.e(TAG, "Ошибка сохранения JSON: " + e.getMessage());
            return null;
        }
    }
    
    public boolean isLogging() {
        return logging;
    }
    
    public File getLogFile() {
        return logFile;
    }
    
    public long getSampleCount() {
        return totalSamples;
    }
}
