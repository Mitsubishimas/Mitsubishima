# CVT Pro - Диагностика вариаторов Jatco

[![Version](https://img.shields.io/badge/version-1.0.0-blue.svg)](https://github.com/Mitsubishima/CVT_Pro/releases)
[![License](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-5.0%2B-brightgreen.svg)](https://developer.android.com)

Профессиональное диагностическое приложение для вариаторов Jatco (Nissan, Mitsubishi, Renault, Suzuki).

## 📱 Возможности

- 🔍 **Чтение и сброс DTC** кодов ошибок
- 📊 **Мониторинг в реальном времени** (температура, давление, передаточное отношение)
- 📈 **Графики и визуализация** параметров CVT
- 🛢️ **Сброс счётчика старения масла**
- ⚙️ **Сервисные функции** (калибровка, адаптации, тесты соленоидов)
- 📝 **Логирование** поездок в CSV и JSON
- 📤 **Экспорт данных** для анализа
- 📋 **История поездок** с статистикой

## 🚗 Поддерживаемые автомобили

- **Nissan:** Murano, Teana, X-Trail, Qashqai, Juke, Note, Tiida
- **Mitsubishi:** Outlander, Lancer
- **Renault:** Koleos, Captur
- **Suzuki:** Kizashi

## 🔧 Требования

- Android 5.0+
- ELM327 Bluetooth адаптер **v1.5** (v2.0+ не поддерживается!)
- Автомобиль с вариатором Jatco

## 📥 Установка

1. Скачайте последний APK из [Releases](https://github.com/Mitsubishima/CVT_Pro/releases)
2. Разрешите установку из неизвестных источников
3. Подключите ELM327 к автомобилю
4. Сопрягите адаптер в настройках Bluetooth
5. Запустите приложение и подключитесь

## 🛠️ Сборка из исходников

```bash
git clone https://github.com/Mitsubishima/CVT_Pro.git
cd CVT_Pro
./gradlew assembleRelease

## Шаг 15: Собираем релиз

```bash
cd /workspaces/Mitsubishima/elm327-scanner

# Даём права на выполнение gradlew если нужно
chmod +x gradlew 2>/dev/null || true

# Создаём локальные свойства если нет
echo "sdk.dir=/opt/android-sdk" > local.properties 2>/dev/null || true

# Коммитим все изменения
cd /workspaces/Mitsubishima
git add -A
git commit -m "Release v1.0.0: Settings, icons, update checker, full feature set"
git push origin main

# Создаём тег релиза
git tag -a v1.0.0 -m "CVT Pro v1.0.0 Release

Features:
- Real-time CVT monitoring with graphs
- DTC reading and clearing
- Oil degradation counter reset
- Service functions (calibrations, adaptations)
- Trip logging and history
- Data export (CSV, JSON, ZIP)
- Settings with update checker
- Bluetooth device management"
git push origin v1.0.0
cat > /workspaces/Mitsubishima/CHANGELOG.md << 'EOF'
# Changelog

## [1.0.0] - 2024

### Добавлено
- 🎉 Первый релиз CVT Pro
- 📊 Мониторинг параметров CVT в реальном времени
- 📈 Графики температуры, давления, передаточного отношения
- 🌡️ Термометр масла CVT с цветовой индикацией
- 🔍 Чтение и сброс кодов ошибок (DTC)
- 🛢️ Сброс счётчика старения масла (с security access)
- ⚙️ Сервисные функции:
  - Калибровка шагового мотора
  - Обучение давлению CVT
  - Коррекция оборотов холостого хода
  - Обучение подачи воздуха ХХ
  - Тест соленоидов CVT
  - Адаптация точки трогания
  - Чтение версии прошивки TCU
- 📝 Логирование поездок в CSV
- 📊 Экспорт статистики в JSON
- 📦 Экспорт всех данных в ZIP
- 📋 История поездок с базой данных SQLite
- 📤 Шаринг отчётов через мессенджеры
- ⚙️ Меню настроек:
  - Проверка обновлений через GitHub API
  - Информация о Bluetooth устройствах
  - Очистка данных
  - Информация о приложении
- 🎨 Векторные иконки и тёмная тема
- 📱 Адаптивный интерфейс

### Требования
- Android 5.0+
- ELM327 v1.5
- Вариатор Jatco
