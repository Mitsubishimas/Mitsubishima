package com.mitsubishima.scanner;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

public class ServiceActivity extends AppCompatActivity {
    private TextView tvServiceLog;
    private ProgressBar progressBar;
    private ScrollView scrollView;
    
    private Button btnResetOil;
    private Button btnCalibrateMotor;
    private Button btnLearnPressure;
    private Button btnAdjustIdle;
    private Button btnLearnIdle;
    private Button btnTestSolenoids;
    private Button btnAdaptCreep;
    private Button btnReadFirmware;
    private Button btnClearLog;
    
    private CVTServiceFunctions serviceFunctions;
    private Handler handler;
    private StringBuilder logBuilder = new StringBuilder();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_service);
        
        initUI();
        
        handler = new Handler(Looper.getMainLooper());
        
        // Получаем подключение из MainActivity
        ELM327Connection connection = ((MainApplication) getApplication()).getConnection();
        serviceFunctions = new CVTServiceFunctions(connection);
    }
    
    private void initUI() {
        tvServiceLog = findViewById(R.id.tvServiceLog);
        progressBar = findViewById(R.id.progressBar);
        scrollView = findViewById(R.id.scrollView);
        
        btnResetOil = findViewById(R.id.btnResetOil);
        btnCalibrateMotor = findViewById(R.id.btnCalibrateMotor);
        btnLearnPressure = findViewById(R.id.btnLearnPressure);
        btnAdjustIdle = findViewById(R.id.btnAdjustIdle);
        btnLearnIdle = findViewById(R.id.btnLearnIdle);
        btnTestSolenoids = findViewById(R.id.btnTestSolenoids);
        btnAdaptCreep = findViewById(R.id.btnAdaptCreep);
        btnReadFirmware = findViewById(R.id.btnReadFirmware);
        btnClearLog = findViewById(R.id.btnClearLog);
        
        btnResetOil.setOnClickListener(v -> confirmAndExecute(
            "Сброс счётчика масла",
            "⚠️ ВНИМАНИЕ!\nСбрасывать только после замены масла!\n\nПродолжить?",
            () -> serviceFunctions.resetOilDegradationCounter()
        ));
        
        btnCalibrateMotor.setOnClickListener(v -> confirmAndExecute(
            "Калибровка шагового мотора",
            "Будет выполнена калибровка шагового мотора CVT.\nДвигатель должен работать на холостом ходу.\n\nПродолжить?",
            () -> serviceFunctions.calibrateStepMotor()
        ));
        
        btnLearnPressure.setOnClickListener(v -> confirmAndExecute(
            "Обучение давлению",
            "Процедура обучения давления CVT.\nДвигатель должен быть прогрет.\nСелектор в положении P.\n\nПродолжить?",
            () -> serviceFunctions.learnCVTPressure()
        ));
        
        btnAdjustIdle.setOnClickListener(v -> showIdleAdjustDialog());
        
        btnLearnIdle.setOnClickListener(v -> confirmAndExecute(
            "Обучение подачи воздуха ХХ",
            "Условия:\n• Двигатель прогрет\n• Все потребители выключены\n• Кондиционер выключен\n• Руль прямо\n\nПродолжить?",
            () -> serviceFunctions.learnIdleAirVolume()
        ));
        
        btnTestSolenoids.setOnClickListener(v -> executeService(
            "Тест соленоидов", 
            () -> serviceFunctions.testSolenoids()
        ));
        
        btnAdaptCreep.setOnClickListener(v -> confirmAndExecute(
            "Адаптация точки трогания",
            "Автомобиль должен стоять на ровной поверхности.\nНажмите и удерживайте педаль тормоза.\n\nПродолжить?",
            () -> serviceFunctions.adaptCreepPoint()
        ));
        
        btnReadFirmware.setOnClickListener(v -> executeService(
            "Чтение прошивки",
            () -> serviceFunctions.readTCUFirmware()
        ));
        
        btnClearLog.setOnClickListener(v -> {
            logBuilder = new StringBuilder();
            tvServiceLog.setText("");
        });
    }
    
    private void confirmAndExecute(String title, String message, ServiceFunction function) {
        new AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Выполнить", (dialog, which) -> executeService(title, function))
            .setNegativeButton("Отмена", null)
            .show();
    }
    
    private void executeService(String name, ServiceFunction function) {
        addLog("=== " + name + " ===\n");
        setLoading(true);
        
        new Thread(() -> {
            CVTServiceFunctions.ServiceResult result = function.execute();
            
            runOnUiThread(() -> {
                setLoading(false);
                
                if (result.isSuccess()) {
                    addLog("✅ " + result.message + "\n");
                    Toast.makeText(this, result.message, Toast.LENGTH_SHORT).show();
                } else {
                    addLog("❌ " + result.message + "\n");
                    new AlertDialog.Builder(this)
                        .setTitle("Ошибка")
                        .setMessage(result.message)
                        .setPositiveButton("OK", null)
                        .show();
                }
                
                addLog("─────────────────────\n");
            });
        }).start();
    }
    
    private void showIdleAdjustDialog() {
        String[] options = {"600 об/мин", "650 об/мин", "700 об/мин", "750 об/мин", "800 об/мин"};
        int[] values = {600, 650, 700, 750, 800};
        
        new AlertDialog.Builder(this)
            .setTitle("Коррекция оборотов ХХ")
            .setItems(options, (dialog, which) -> {
                int targetRPM = values[which];
                executeService(
                    "Коррекция ХХ: " + targetRPM + " об/мин",
                    () -> serviceFunctions.adjustIdleSpeed(targetRPM)
                );
            })
            .show();
    }
    
    private void addLog(String message) {
        logBuilder.append(message);
        tvServiceLog.setText(logBuilder.toString());
        
        // Прокрутка вниз
        scrollView.post(() -> scrollView.fullScroll(View.FOCUS_DOWN));
    }
    
    private void setLoading(boolean loading) {
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        
        // Блокируем кнопки во время выполнения
        btnResetOil.setEnabled(!loading);
        btnCalibrateMotor.setEnabled(!loading);
        btnLearnPressure.setEnabled(!loading);
        btnAdjustIdle.setEnabled(!loading);
        btnLearnIdle.setEnabled(!loading);
        btnTestSolenoids.setEnabled(!loading);
        btnAdaptCreep.setEnabled(!loading);
        btnReadFirmware.setEnabled(!loading);
    }
    
    // Функциональный интерфейс для лямбд
    interface ServiceFunction {
        CVTServiceFunctions.ServiceResult execute();
    }
}
