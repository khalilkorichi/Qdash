# Qdash (قداشّ)

An offline-first personal and family finance Android application built for Algeria (`com.qdash`), with full Arabic RTL support, DZD/centime handling, CCP/BaridiMob account tracking, debt planning, and multi-provider AI voice and chat assistance.

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)

## Features

- **Accounts & Transfers**: Track multiple accounts (including CCP and BaridiMob), record transfers, save reusable transaction templates, and manage entrusted funds (*Amana*).
- **Transactions & Categorization**: Log income and expenses with search, custom categories, rule-based categorization backed by an Algerian keyword dictionary, and daily financial aggregates.
- **Budgets, Savings & Subscriptions**: Manage budget goals, savings goals with contribution history, recurring subscriptions, and financial plans.
- **Salary Management**: Organize salary distributions, envelopes, and payment delay tracking.
- **Debt Management**: Track regular and installment debts linked to wallet balances, compare **Snowball**, **Avalanche**, and **Custom** payoff strategies, and export repayment plans to PDF.
- **Postal Document Simulator**: Store postal profiles and generate/export postal documents as PDF.
- **Currency & Analytics**: Track exchange rates, multi-currency valuations, and spending insights.
- **AI Assistant & Voice**: Unified AI layer supporting 5 providers — **Google Gemini**, **OpenRouter**, **OpenCode Zen**, **NVIDIA NIM**, and **AgentRouter** — with bring-your-own-key (BYOK) configuration in Settings, tool calling, vision support, and Algerian Arabic (`ar-DZ`) voice input/output with dinar and centime parsing.
- **Security & Backups**: Biometric lock support, AES-256-GCM encrypted backups (including PBKDF2-based v2 encryption), scheduled background backups via WorkManager, and optional Google Drive sync.
- **Home Screen Widget**: Quick-balance Android home screen widget.
- **In-App Updates**: Background update checker backed by [`update.json`](update.json) with SHA-256 verification and GitHub Releases fallback.

## Download

Download the latest signed APK from the [GitHub Releases](https://github.com/khalilkorichi/Qdash/releases) page.

- **Minimum Android version**: Android 7.0 (API 24)
- **Target / Compile SDK**: API 36

## Tech Stack

| Area | Technologies |
| :--- | :--- |
| **Language** | Kotlin 2.2.10 (Java 11 bytecode target) |
| **UI** | Jetpack Compose (BOM 2024.09.00), Material 3, Navigation Compose 2.8.9, Coil 2.7.0 |
| **Architecture** | Clean Architecture + MVVM, manual DI (`AppContainerImpl`) |
| **Storage** | Room 2.7.0 (SQLite, schema v34, 26 entities, exported schemas), DataStore Preferences 1.1.7 |
| **Async & Background** | Kotlin Coroutines 1.10.2, WorkManager 2.9.0, App Startup 1.1.1, Profile Installer 1.4.1 |
| **Networking** | Retrofit 2.12.0, OkHttp 4.10.0, Moshi 1.15.2 (KSP), Jsoup 1.18.3 |
| **Build** | Android Gradle Plugin 9.1.1, Gradle 9.3.1, KSP 2.3.5, Secrets Gradle Plugin 2.0.1 |
| **Testing** | JUnit 4, Robolectric 4.16.1, Roborazzi 1.59.0, Compose UI Test, Coroutines Test, Room Testing |

## Project Structure

```text
.
├── app/
│   ├── schemas/                 # Exported Room database schemas
│   └── src/main/java/com/qdash/
│       ├── core/                # Shared data migrations, DI, preferences, security, UI, utils
│       ├── data/                # AI clients, backup, categorization, Room DAOs/entities, remote, repositories, updater, workers
│       ├── domain/              # AI catalog/prompts, models, repository interfaces, use cases
│       ├── presentation/        # Compose screens, ViewModels, navigation, components
│       ├── ui/                  # Design system tokens/components and theme
│       └── widget/              # Home screen quick-balance widget
├── docs/                        # Additional technical documentation
├── gradle/                      # Version catalog and Gradle wrapper
├── .env.example                 # Placeholder environment variables for Secrets Gradle Plugin
└── update.json                  # Release metadata consumed by the in-app updater
```

## Building from Source

### Prerequisites

- Android Studio supporting AGP 9.1.1 / Gradle 9.3.1
- JDK 17 or newer
- Android SDK Platform 36

### Configuration

1. **Clone the repository**
   ```bash
   git clone https://github.com/khalilkorichi/Qdash.git
   cd Qdash
   ```

2. **Environment file & AI API keys (optional)**
   - Copy `.env.example` to `.env` if needed by the Secrets Gradle Plugin.
   - To inject API keys at build time, export `GEMINI_API_KEY`, `OPENROUTER_API_KEY`, and/or `NVIDIA_API_KEY`.
   - Alternatively, enter custom provider keys directly inside the app under **Settings → Advanced → Custom AI API Keys**.

3. **Google Drive backup (optional)**
   - Add your OAuth client ID to `local.properties`:
     ```properties
     google.client.id=YOUR_GOOGLE_CLIENT_ID
     ```

4. **Signing keystores**
   - Keystores are excluded from version control.
   - **Debug builds** expect `debug.keystore` at the repository root (store/key password `android`, alias `androiddebugkey`), which you can generate locally with `keytool`.
   - **Release builds** use the following environment variables when `KEYSTORE_PATH` points to an existing keystore (or when `my-upload-key.jks` exists at the repository root):
     - `KEYSTORE_PATH`
     - `STORE_PASSWORD`
     - `KEY_ALIAS` (defaults to `upload`)
     - `KEY_PASSWORD`

### Build & Test Commands

> **Note:** Only the Windows Gradle wrapper (`gradlew.bat`) is tracked in this repository. On macOS/Linux, build from Android Studio or install Gradle 9.3.1.

```powershell
# Build debug APK
.\gradlew.bat assembleDebug

# Build minified release APK
.\gradlew.bat assembleRelease

# Run unit tests
.\gradlew.bat testDebugUnitTest
```

## Additional Documentation

The following in-depth guides are available in Arabic:

- [AI Models & Providers Guide](ai_models_and_providers.md)
- [Debt System Architecture Guide](debt_system_guide.md)
- [Debt Repayment Plan Guide](docs/DEBT_PLAN_GUIDE.md)

## Security Note

Never commit keystores (`*.keystore`, `*.jks`), `.env`, `local.properties`, or local SQLite database files. If you discover a security issue, please open a private report or contact the repository maintainer before disclosing it publicly.

## License

This project is licensed under the [MIT License](LICENSE).
