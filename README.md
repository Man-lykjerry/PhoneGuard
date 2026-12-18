# PhoneGuard

**An Android-first personal phone recovery system with a Django backend and web dashboard.**

PhoneGuard is a personal phone recovery project designed to help users register Android devices, collect location information, securely queue location updates when offline, and upload them to a central server when connectivity returns.

The project is currently under active development.

## Features

### Android application
- Device registration using a configurable enrollment code.
- Secure storage of device credentials using Android encrypted preferences.
- Manual collection of the device's current location.
- Location data saved locally before upload.
- Offline location queue with automatic upload retries when connectivity returns.
- Background synchronization using Android WorkManager.
- Location records include latitude, longitude, GPS accuracy, battery level and timestamp.
- Duplicate upload protection using unique client-side location IDs.

### Django backend
- Device registration and token generation.
- SHA-256 hashing of stored device tokens.
- Bearer-token authentication for registered devices.
- Location update validation and storage.
- Device listing and location history endpoints.
- Staff-protected web dashboard.
- Location history visualization.

## Project structure

```text
PhoneGuard/
├── android-app/
│   ├── app/
│   │   └── src/main/
│   │       ├── java/com/phoneguard/app/
│   │       │   ├── MainActivity.kt
│   │       │   └── LocationSyncWorker.kt
│   │       └── AndroidManifest.xml
│   ├── build.gradle.kts
│   └── settings.gradle.kts
├── config/
│   ├── settings.py
│   ├── urls.py
│   └── ...
├── devices/
│   ├── authentication.py
│   ├── models.py
│   ├── serializers.py
│   ├── urls.py
│   └── views.py
├── templates/
│   └── dashboard.html
├── manage.py
├── requirements.txt
└── .gitignore
```

## Technology stack

| Component | Technology |
|---|---|
| Android application | Kotlin |
| Android build system | Gradle |
| Location services | Google Play Services Location |
| Background synchronization | Android WorkManager |
| Secure local storage | AndroidX Security Crypto |
| Backend | Python / Django |
| API | Django REST Framework |
| Database | SQLite (development configuration) |
| Dashboard | HTML, CSS, JavaScript |

## Requirements

- Python 3.12 or newer compatible with the pinned dependencies.
- Java JDK 17.
- Android SDK 36.
- Android Gradle Plugin 8.13.0.
- Android device running Android 8.0 (API 26) or newer, or an Android emulator.
- Git.

## Backend setup

Clone the repository:

```bash
git clone https://github.com/YOUR_USERNAME/PhoneGuard.git
cd PhoneGuard
```

Create and activate a Python virtual environment:

**Windows PowerShell**

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
```

Install dependencies:

```powershell
pip install -r requirements.txt
```

Configure the Django environment variables:

```powershell
$env:DJANGO_SECRET_KEY = "replace-with-a-strong-random-secret"
$env:DJANGO_DEBUG = "True"
$env:DJANGO_ALLOWED_HOSTS = "127.0.0.1,localhost"
$env:PHONEGUARD_ENROLLMENT_CODE = "choose-a-private-enrollment-code"
```

Create the database tables:

```powershell
python manage.py migrate
```

Create an administrator account:

```powershell
python manage.py createsuperuser
```

Start the development server:

```powershell
python manage.py runserver
```

The backend will be available at:

```text
http://127.0.0.1:8000/
```

Dashboard:

```text
http://127.0.0.1:8000/api/dashboard/
```

Django administration:

```text
http://127.0.0.1:8000/admin/
```

## Android application setup

Open the `android-app` directory in Android Studio.

The Android application uses the Gradle property `PHONEGUARD_BASE_URL` to configure its backend address.

The default address is:

```text
http://10.0.2.2:8000
```

This address is intended for an Android emulator communicating with a backend running on the host computer.

For a physical Android device, use your computer's local network IP address instead:

```powershell
.\gradlew.bat -PPHONEGUARD_BASE_URL=http://YOUR_COMPUTER_IP:8000 assembleDebug
```

For example, replace `YOUR_COMPUTER_IP` with the laptop's actual LAN IP address.

When testing with a physical phone, start Django so it accepts connections from the local network:

```powershell
python manage.py runserver 0.0.0.0:8000
```

Also configure `DJANGO_ALLOWED_HOSTS` to include the laptop's LAN IP address. Ensure the firewall allows the development server connection.

To build the Android debug APK:

```powershell
.\gradlew.bat assembleDebug
```

The APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## API endpoints

All API endpoints are served under `/api/`.

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/dashboard/` | Web dashboard |
| POST | `/api/devices/register/` | Register an Android device |
| POST | `/api/locations/` | Submit a location update |
| GET | `/api/devices/` | Retrieve registered devices |
| GET | `/api/devices/<device_id>/history/` | Retrieve a device's location history |

### Device registration

Registration requires an enrollment code supplied through the `X-Enrollment-Code` HTTP header.

The backend generates a device token and returns it during successful registration. The raw token is not stored in the database; its SHA-256 hash is stored instead.

### Location submission

Location updates require Bearer-token authentication.

Each location update includes a unique client location ID to help prevent duplicate records when queued updates are retried.

The device-list and location-history endpoints require administrator permissions. The dashboard requires staff authentication.

## Current development status

PhoneGuard is an evolving project. The current implementation supports manual, one-shot location collection and offline queuing.

It does **not** currently provide continuous automatic GPS tracking.

The offline queue and synchronization mechanism are designed to preserve pending location records across temporary network interruptions. However, uninstalling the app, clearing its data, or losing access to its encrypted storage can prevent recovery of unsynchronized records.

Potential future improvements include:

- Configurable periodic location collection.
- More advanced offline recovery mechanisms.
- Improved device management.
- Production deployment and secure HTTPS communication.
- Additional recovery and synchronization strategies.

## Security considerations

- Never commit real Django secret keys or enrollment codes.
- Never commit device tokens, private signing keys or local database files.
- Use HTTPS in production.
- Configure secure production settings before deployment.
- Restrict enrollment-code access.
- Review Android permissions and background execution restrictions before introducing automatic tracking.
- Use strong administrator credentials.

The included configuration is intended for development and testing, not as a production deployment template.

## Contributing

PhoneGuard is currently a personal development project. Suggestions, bug reports and contributions are welcome.

## License

No open-source license has been assigned yet. All rights are reserved by the project owner unless a license is added.