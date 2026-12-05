# Walkthrough - Project Architecture Refined

I have refactored the project structure to follow best practices by separating each screen into its own Kotlin file and adding dedicated previews.

## Key Architectural Changes

### 1. Modular File Structure
Screens are now organized into logical sub-packages within `ui.screens`:
- **`auth/`**: `LoginScreen`, `ForgotPasswordScreen`, `EmailSentScreen`, `LoginErrorScreen`, `EmailValidationScreen`.
- **`main/`**: `MainContainer` (hosting navigation), `HomeScreen`, `MoreScreen`.
- **`kyc/`**: `StartKYCScreen`, `UploadIDScreen`, `ProofOfAddressScreen`, `DocumentsSentScreen`, `VerificationStatusScreen`.

### 2. Dedicated Previews
Every screen now includes its own `@Preview` function at the end of the file. This allows you to:
- View and iterate on each design independently in the Android Studio Split/Design view.
- Test different UI states (like verified vs unverified) without running the full app.

### 3. Clean Imports
Updated `MainActivity.kt` to use the new package structure, keeping the main entry point clean and focused.

## Benefits
- **Maintainability**: Smaller files are easier to read and modify.
- **Collaboration**: Multiple people can work on different screens without causing merge conflicts in large files.
- **Speed**: The Compose Preview panel loads faster when rendering individual screen files.

## How to use Previews
Open any file in the `ui/screens/` sub-folders and switch to the **Design** or **Split** tab in the top-right corner of Android Studio. You will see the live preview of that specific screen.
