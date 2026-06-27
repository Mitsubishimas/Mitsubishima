package com.mitsubishima.scanner;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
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
        
        // Назначаем обработчики
        btnConnect.setOnClickListener(v -> connectToELM327());
        btnScan.setOnClickListener(v -> toggleMonitoring());
        btnClearDTC.setOnClickListener(v -> readDTC());
        btnResetOil.setOnClickListener(v -> resetOilCounter());
        btnStartLog.setOnClickListener(v -> toggleLogging());
        btnExport.setOnClickListener(v -> exportData());
        btnSummary.setOnClickListener(v -> showSummary());
        btnService.setOnClickListener(v -> openServiceMenu());
        
        // Изначально кнопки заблокированы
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

    // === ПОДКЛЮЧЕНИЕ К ELM327 ===
    
    private void connectToELM327() {
        // Если уже подключены - отключаемся
        if (elm327 != null && elm327.isConnected()) {
            disconnectFromELM327();
            return;
        }
        
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается на устройстве", Toast.LENGTH_SHORT).show();
            return;
        }
        
        if (!bluetoothAdapter.isEnabled()) {
            Toast.makeText(this, "Включите Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }
        
        Set<BluetoothDevice> pairedDevices = bluetoothAdapter.getBondedDevices();
        BluetoothDevice elmDevice = null;
        
        // Ищем ELM327 в сопряжённых устройствах
        for (BluetoothDevice device : pairedDevices) {
            String name = device.getName();
            if (name != null && (name.contains("OBD") || name.contains("ELM") || 
                name.contains("Vgate") || name.contains("Viecar"))) {
                elmDevice = device;
                break;
            }
        }
        
        if (elmDevice == null) {
            tvStatus.setText("❌ ELM327 не найден в сопряжённых устройствах");
            Toast.makeText(this, "Сопрягите ELM327 в настройках Bluetooth", Toast.LENGTH_LONG).show();
            return;
        }
        
        tvStatus.setText("🔄 Подключение к " + elmDevice.getName() + "...");
        btnConnect.setEnabled(false);
        
        BluetoothDevice finalElmDevice = elmDevice;
        new Thread(() -> {
            try {
                BluetoothSocket socket = finalElmDevice.createRfcommSocketToServiceRecord(SPP_UUID);
                elm327 = new ELM327Connection(socket);
                
                if (elm327.connect()) {
                    // Сохраняем подключение в Application
                    ((MainApplication) getApplication()).setConnection(elm327);
                    
                    runOnUiThread(() -> {
                        tvStatus.setText("✅ Подключено к " + finalElmDevice.getName());
                        btnConnect.setText("Отключить");
                        btnConnect.setEnabled(true);
                        enableConnectedButtons(true);
                        Toast.makeText(this, "Подключение установлено", Toast.LENGTH_SHORT).show();
                    });
                } else {
                    runOnUiThread(() -> {
                        tvStatus.setText("❌ Ошибка подключения к " + finalElmDevice.getName());
                        btnConnect.setEnabled(true);
                        Toast.makeText(this, "Не удалось подключиться. Проверьте адаптер.", Toast.LENGTH_LONG).show();
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvStatus.setText("❌ Ошибка: " + e.getMessage());
                    btnConnect.setEnabled(true);
                    Toast.makeText(this, "Ошибка подключения: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }
    
    private void disconnectFromELM327() {
        if (monitoring) {
            stopMonitoring();
        }
        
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
                    Toast.makeText(this, "Отключено", Toast.LENGTH_SHORT).show();
                });
            }).start();
        }
    }

    // === МОНИТОРИНГ ===
    
    private void toggleMonitoring() {
        if (!monitoring) {
            startMonitoring();
        } else {
            stopMonitoring();
        }
    }
    
    private void startMonitoring() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        monitoring = true;
        tripDistance = 0;
        lastSpeed = 0;
        lastUpdateTime = System.currentTimeMillis();
        
        tvStatus.setText("📊 Мониторинг CVT...");
        btnScan.setText("⏹️ Стоп");
        
        // Очищаем графики перед началом
        graphTemp.clearData();
        graphPressure.clearData();
        graphRatio.clearData();
        
        new Thread(() -> {
            while (monitoring && elm327 != null && elm327.isConnected()) {
                try {
                    Map<String, Object> data = elm327.getAllCVTData();
                    
                    // Расчёт пройденного расстояния
                    double currentSpeed = (double) data.get("speed");
                    long currentTime = System.currentTimeMillis();
                    double hours = (currentTime - lastUpdateTime) / 3600000.0;
                    
                    if (lastUpdateTime > 0 && hours > 0) {
                        tripDistance += ((currentSpeed + lastSpeed) / 2.0) * hours;
                    }
                    
                    lastSpeed = currentSpeed;
                    lastUpdateTime = currentTime;
                    
                    // Логирование если активно
                    if (dataLogger.isLogging()) {
                        dataLogger.logData(data);
                    }
                    
                    Map<String, Object> finalData = data;
                    runOnUiThread(() -> updateUI(finalData));
                    
                    Thread.sleep(500); // Обновление 2 раза в секунду
                    
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        tvStatus.setText("⚠️ Ошибка чтения данных");
                    });
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException ie) {
                        break;
                    }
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
            
            // Обновляем термометр и графики
            tempGauge.setTemperature((float) cvtTemp);
            graphTemp.addDataPoint((float) cvtTemp);
            
            double primaryPressure = (double) data.get("primaryPressure");
            double secondaryPressure = (double) data.get("secondaryPressure");
            graphPressure.addDataPoint((float) primaryPressure);
            graphPressure.addSecondaryDataPoint((float) secondaryPressure);
            
            graphRatio.addDataPoint((float)(double) data.get("gearRatio"));
            
            // Текстовые данные
            StringBuilder sb = new StringBuilder();
            sb.append("=== ДВИГАТЕЛЬ ===\n");
            sb.append(String.format("Обороты: %.0f об/мин\n", data.get("rpm")));
            sb.append(String.format("Скорость: %.0f км/ч\n", data.get("speed")));
            sb.append(String.format("Дроссель: %.1f%%\n", data.get("throttle")));
            sb.append(String.format("Темп. ОЖ: %.0f°C\n\n", data.get("coolantTemp")));
            
            sb.append("=== ВАРИАТОР ===\n");
            sb.append(String.format("Темп. масла CVT: %.0f°C\n", cvtTemp));
            sb.append(String.format("Давление 1: %.2f MPa\n", primaryPressure));
            sb.append(String.format("Давление 2: %.2f MPa\n", secondaryPressure));
            sb.append(String.format("Передача: %.2f:1\n", data.get("gearRatio")));
            sb.append(String.format("Шаг. мотор: %.0f шагов\n", data.get("stepMotor")));
            sb.append(String.format("Гидротр-р: %s\n", data.get("tcStatus")));
            
            double oilDeg = (double) data.get("oilDegradation");
            sb.append(String.format("Износ масла: %.0f%% (%s)\n", oilDeg, 
                     JatcoCVTPIDs.getCVTHealth(oilDeg)));
            
            if (tripDistance > 0) {
                sb.append(String.format("\nПробег поездки: %.1f км", tripDistance));
            }
            
            tvData.setText(sb.toString());
            
            // Обновляем счётчик лога
            if (dataLogger.isLogging()) {
                tvLogCounter.setVisibility(View.VISIBLE);
                tvLogCounter.setText(String.format("📝 Записей в лог: %d", dataLogger.getSampleCount()));
            }
            
            // Проверка критических значений
            if (JatcoCVTPIDs.isCriticalTemp(cvtTemp)) {
                tvStatus.setText("🔥 КРИТИЧЕСКИЙ ПЕРЕГРЕВ CVT! ТЕМПЕРАТУРА: " + String.format("%.0f°C", cvtTemp));
            } else if (!JatcoCVTPIDs.isNormalTemp(cvtTemp)) {
                tvStatus.setText("⚠️ Повышенная температура CVT: " + String.format("%.0f°C", cvtTemp));
            }
            
        } catch (Exception e) {
            tvStatus.setText("⚠️ Ошибка отображения данных");
        }
    }
    
    private void stopMonitoring() {
        monitoring = false;
        btnScan.setText("📊 Старт");
        tvStatus.setText("Мониторинг остановлен");
        
        // Сохраняем поездку в базу если был пробег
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
            tvLogCounter.setText("📝 Логирование активно");
            Toast.makeText(this, "Логирование начато", Toast.LENGTH_SHORT).show();
        } else {
            dataLogger.stopLogging();
            btnStartLog.setText("📝 Лог");
            tvLogCounter.setVisibility(View.GONE);
            Toast.makeText(this, "Лог сохранён", Toast.LENGTH_SHORT).show();
            
            // Показываем диалог с результатами
            showSummary();
        }
    }
    
    private void showSummary() {
        if (dataLogger.getSampleCount() == 0) {
            Toast.makeText(this, "Нет данных для отображения статистики", Toast.LENGTH_SHORT).show();
            return;
        }
        
        String summary = dataLogger.generateSummary();
        
        new AlertDialog.Builder(this)
            .setTitle("📊 Статистика поездки")
            .setMessage(summary)
            .setPositiveButton("OK", null)
            .setNeutralButton("📤 Поделиться", (dialog, which) -> 
                exportManager.shareText(summary, "Статистика CVT поездки"))
            .setNegativeButton("💾 Сохранить JSON", (dialog, which) -> {
                File jsonFile = dataLogger.saveJSONReport();
                if (jsonFile != null) {
                    Toast.makeText(this, "JSON отчёт сохранён: " + jsonFile.getName(), 
                                 Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Ошибка сохранения JSON", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }
    
    private void exportData() {
        String[] options = {
            "📦 Экспорт всех логов в ZIP", 
            "📤 Поделиться текущим логом", 
            "🗑️ Очистить все логи и историю", 
            "Отмена"
        };
        
        new AlertDialog.Builder(this)
            .setTitle("📤 Экспорт данных")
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
                            Toast.makeText(this, "Сначала запустите логирование", 
                                         Toast.LENGTH_SHORT).show();
                        }
                        break;
                    case 2:
                        new AlertDialog.Builder(this)
                            .setTitle("⚠️ Очистка всех данных")
                            .setMessage("Будут удалены все сохранённые логи, отчёты и история поездок.\n\nПродолжить?")
                            .setPositiveButton("Да, удалить", (d, w) -> {
                                exportManager.clearAllLogs();
                                tripDatabase.clearHistory();
                                updateTripHistory();
                                tvStatus.setText("Все логи очищены");
                                Toast.makeText(this, "Логи и история очищены", 
                                             Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton("Отмена", null)
                            .show();
                        break;
                }
            })
            .show();
    }

    // === СЕРВИСНЫЕ ФУНКЦИИ ===
    
    private void openServiceMenu() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        // Проверяем, что мониторинг остановлен
        if (monitoring) {
            new AlertDialog.Builder(this)
                .setTitle("⚠️ Мониторинг активен")
                .setMessage("Для входа в сервисное меню необходимо остановить мониторинг.\n\nОстановить мониторинг?")
                .setPositiveButton("Да", (dialog, which) -> {
                    stopMonitoring();
                    startActivity(new Intent(this, ServiceActivity.class));
                })
                .setNegativeButton("Нет", null)
                .show();
        } else {
            startActivity(new Intent(this, ServiceActivity.class));
        }
    }

    // === ДИАГНОСТИКА DTC ===
    
    private void readDTC() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        tvStatus.setText("🔍 Чтение кодов ошибок...");
        
        new Thread(() -> {
            List<String> dtcs = elm327.getDTCs();
            StringBuilder sb = new StringBuilder();
            
            if (dtcs.isEmpty() || dtcs.get(0).equals("Нет ошибок")) {
                sb.append("✅ Ошибок не обнаружено");
            } else {
                sb.append("Найдены коды ошибок:\n\n");
                for (String dtc : dtcs) {
                    sb.append("• ").append(dtc).append("\n");
                }
                sb.append("\nРекомендуется проверить ошибки перед сбросом.");
            }
            
            String message = sb.toString();
            
            runOnUiThread(() -> {
                tvStatus.setText("✅ Чтение DTC завершено");
                
                AlertDialog.Builder builder = new AlertDialog.Builder(this)
                    .setTitle("🔧 Диагностика DTC")
                    .setMessage(message)
                    .setPositiveButton("OK", null);
                
                // Кнопка сброса только если есть ошибки
                if (!dtcs.isEmpty() && !dtcs.get(0).equals("Нет ошибок")) {
                    builder.setNegativeButton("🗑️ Сбросить DTC", (dialog, which) -> {
                        new AlertDialog.Builder(this)
                            .setTitle("⚠️ Сброс кодов ошибок")
                            .setMessage("Вы уверены, что хотите сбросить все коды ошибок?\n\n" +
                                       "Убедитесь, что проблема устранена!")
                            .setPositiveButton("Да, сбросить", (d, w) -> {
                                new Thread(() -> {
                                    String result = elm327.clearDTC();
                                    runOnUiThread(() -> {
                                        tvStatus.setText("✅ DTC успешно сброшены");
                                        Toast.makeText(this, "Коды ошибок очищены", 
                                                     Toast.LENGTH_SHORT).show();
                                    });
                                }).start();
                            })
                            .setNegativeButton("Отмена", null)
                            .show();
                    });
                }
                
                builder.show();
            });
        }).start();
    }
    
    private void resetOilCounter() {
        if (elm327 == null || !elm327.isConnected()) {
            Toast.makeText(this, "Сначала подключитесь к ELM327", Toast.LENGTH_SHORT).show();
            return;
        }
        
        new AlertDialog.Builder(this)
            .setTitle("🛢️ Сброс счётчика старения масла")
            .setMessage("⚠️ ВНИМАНИЕ!\n\n" +
                       "Сбрасывайте счётчик ТОЛЬКО после фактической замены масла в вариаторе!\n\n" +
                       "Неправильное использование может привести к преждевременному износу CVT.\n\n" +
                       "Продолжить сброс?")
            .setPositiveButton("✅ Да, масло заменено", (dialog, which) -> {
                // Открываем сервисное меню для сброса
                openServiceMenu();
            })
            .setNegativeButton("❌ Отмена", null)
            .show();
    }
    
    private void updateTripHistory() {
        List<TripDatabase.TripSummary> trips = tripDatabase.getAllTrips();
        
        if (trips.isEmpty()) {
            tvTripHistory.setText("📋 История поездок пуста\nНачните мониторинг для записи поездок");
            return;
        }
        
        StringBuilder sb = new StringBuilder();
        sb.append("=== 📋 ИСТОРИЯ ПОЕЗДОК ===\n\n");
        
        int count = Math.min(10, trips.size());
        for (int i = 0; i < count; i++) {
            TripDatabase.TripSummary trip = trips.get(i);
            sb.append(String.format("%d. %s\n", i + 1, trip.date));
            sb.append(String.format("   Tср: %.0f°C | Tmax: %.0f°C | Vmax: %.0f км/ч\n", 
                     trip.avgTemp, trip.maxTemp, trip.maxSpeed));
            if (trip.distance > 0) {
                sb.append(String.format("   Пробег: %.1f км", trip.distance));
            }
            if (trip.warnings > 0) {
                sb.append(String.format(" | ⚠️ Предупреждений: %d", trip.warnings));
            }
            sb.append("\n\n");
        }
        
        if (trips.size() > 10) {
            sb.append(String.format("... и ещё %d поездок\n", trips.size() - 10));
        }
        
        tvTripHistory.setText(sb.toString());
    }

    @Override
    protected void onDestroy() {
        // Останавливаем мониторинг при уничтожении Activity
        if (monitoring) {
            monitoring = false;
        }
        
        // Закрываем логгер если активен
        if (dataLogger != null && dataLogger.isLogging()) {
            dataLogger.stopLogging();
        }
        
        // НЕ отключаем ELM327 здесь, так как подключение может использоваться 
        // в ServiceActivity. Отключение происходит только по явной команде пользователя.
        
        super.onDestroy();
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        
        // Проверяем состояние подключения при возврате в Activity
        if (elm327 != null && elm327.isConnected()) {
            tvStatus.setText("✅ Подключено");
            btnConnect.setText("Отключить");
            enableConnectedButtons(true);
        } else if (elm327 != null && !elm327.isConnected()) {
            // Соединение потеряно
            elm327 = null;
            ((MainApplication) getApplication()).setConnection(null);
            tvStatus.setText("❌ Соединение потеряно");
            btnConnect.setText("🔌 Подключить");
            enableConnectedButtons(false);
        }
    }
}
