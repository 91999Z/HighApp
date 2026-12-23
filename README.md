# High App

High App is an Android application that helps students discover people at their school, build connections, and chat with other students. It uses Supabase for authentication and persistent application data.

## Features

- Email/password sign-in and account creation
- Student profiles with grade, district, school, interests, and bio
- Profile discovery with name, interest, club, and grade filters
- Connection requests and a connected-student directory
- Live chat for connected users
- Student verification requests
- Admin review of pending verification requests
- Row-level security for Supabase tables and access to data

## Tech Stack

- Android SDK 36
- Java 11
- Android Gradle Plugin 9.0.1
- Material Components
- OkHttp
- Supabase Auth and REST API
- Native C++ example code

## Prerequisites

- Android Studio
- Android SDK 36
- A device or emulator running Android 7.0 (API 24) or newer
- A configured Supabase project

## Supabase Setup

The app requires Supabase authentication and database tables.

1. Create or open a Supabase project.
2. Run `supabase_setup.sql` in the Supabase SQL Editor.
3. Confirm that Email authentication is enabled.
4. Configure the Site URL and allowed redirect URLs under **Authentication → URL Configuration**.
5. Set your project URL and publishable key in `app/src/main/java/com/example/highapp/AppConstants.java`.

Additional setup details are documented in [`SUPABASE_SETUP.md`](SUPABASE_SETUP.md).

The database defines:

- `profiles`
- `verification_requests`
- `connections`
- `messages`

Supabase Row Level Security is used to restrict access by profile ownership, school, district, connection status, and admin role.

## Build and Run

Open the project in Android Studio, allow Gradle to sync, and run the `app` configuration on an emulator or connected device.

From the command line:

```bash
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Run the unit tests with:

```bash
./gradlew test
```

## First Use

1. Create an account from the sign-in screen.
2. Confirm the account email, then sign in.
3. Complete your profile.
4. Discover profiles, create connections, and chat.
5. Submit a student verification request if required.

The account whose email matches `ADMIN_EMAIL` in `AppConstants.java` can open the admin panel and approve or reject verification requests.

## Project Structure

```text
app/src/main/
├── java/com/example/highapp/
│   ├── data/          # Profile storage
│   ├── model/         # App data models
│   ├── ui/            # RecyclerView adapters
│   ├── MainActivity.java
│   ├── LoginActivity.java
│   ├── ProfileDetailActivity.java
│   ├── AdminActivity.java
│   └── SupabaseClient.java
├── res/layout/        # Activity and item layouts
├── res/values/        # Strings, colors, and themes
└── AndroidManifest.xml
```

## License

No license has been added to this repository. All rights are reserved by the repository owner unless a license is added.
