# FocusTomato

Application Android Pomodoro minimaliste, 100 % locale et hors-ligne, inspirée de la sobriété éditoriale d'Obsidian.

## Philosophie & Contraintes

- **100 % hors-ligne** : aucune dépendance réseau, aucun compte, aucune publicité, aucune télémétrie.
- **Zéro dérive temporelle** : le moteur `PomodoroEngine` calcule le temps restant uniquement à partir des horodatages (`timestamp`), garantissant l'exactitude en arrière-plan et en mode Doze.
- **Résilience arrière-plan** :
  - `PomodoroService` (`foregroundServiceType="specialUse"`) avec notification persistante non-dismissible utilisant `Chronometer` natif (`setUsesChronometer(true)` / `setChronometerCountDown(true)`) et actions Pause / Passer via `PendingIntent`.
  - `ExactAlarmScheduler` (`AlarmManager.setExactAndAllowWhileIdle`) pour déclencher la fin de phase même en veille profonde.
  - Snapshot local DataStore et `BootReceiver` pour restaurer l'état après arrêt du processus ou redémarrage de l'appareil.
  - `setShowWhenLocked(true)` sur `MainActivity` pour l'affichage direct sur écran verrouillé.

## Architecture

- `core/` : logique métier Kotlin pure (`PomodoroEngine`, `StatsCalculator`) testable sans dépendance Android.
- `data/` : base Room locale (`TaskEntity`, `SubTaskEntity`, `TagEntity`, `SessionEntity`), `SettingsDataStore` (préférences et snapshot minuteur) et repositories.
- `service/` : `PomodoroService`, `TimerCoordinator`, `NotificationHelper`, `SoundPlayer` (`SoundPool` + `res/raw/*.wav`), `ExactAlarmReceiver` et `BootReceiver`.
- `ui/` : Jetpack Compose Material 3 (`MainActivity`, `MainScreen`, `TasksScreen`, `StatsScreen`, `SettingsScreen`) avec thèmes Clair, Sombre et Papier, polices locales (`Space Grotesk`, `JetBrains Mono`, `Inter`) et graphiques en Compose Canvas pur.
- `widget/`, `tile/`, `shortcuts/` : widget Jetpack Glance, tuile Quick Settings (`TileService`) et raccourcis dynamiques/statiques d'appui long sur l'icône.
- `di/` : conteneur d'injection typé `AppContainer`.

## Build & Tests

```bash
# Compiler l'application en Debug
gradle assembleDebug

# Exécuter les tests unitaires JUnit et Robolectric
gradle :app:testDebugUnitTest
```
