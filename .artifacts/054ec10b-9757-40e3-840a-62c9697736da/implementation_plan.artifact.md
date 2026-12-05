# Implementation Plan - Logout Confirmation & Loading States

Add the missing logout confirmation screen and implement global loading indicators for a more realistic and polished user experience.

## Proposed Changes

### 1. Logout Confirmation (Screen 12)
- **[NEW] [fragment_logout.xml](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/res/layout/fragment_logout.xml)**: Design the logout screen with the large icon, "Log out of your account?" message, a Red "Log out" button, and a "Cancel" text button.
- **[NEW] [LogoutFragment.kt](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/java/com/example/homework2/ui/fragments/main/LogoutFragment.kt)**:
    - Handle "Log out" action: Clear session in `UserViewModel` and navigate to Login.
    - Handle "Cancel": Return to the previous screen.
- **[MODIFY] [nav_graph.xml](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/res/navigation/nav_graph.xml)**: Add `logoutFragment` as a destination and update the action from `MoreFragment`.

### 2. Global Loading System
- **[NEW] [view_loading_overlay.xml](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/res/layout/view_loading_overlay.xml)**: A semi-transparent overlay with a centered `ProgressBar` styled with the WinArena purple.
- **[MODIFY] [activity_main.xml](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/res/layout/activity_main.xml)**: Include the loading overlay at the top level (last child) to ensure it covers all content.
- **[MODIFY] [MainActivity.kt](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/java/com/example/homework2/MainActivity.kt)**: Observe the `isLoading` state from `UserViewModel` and toggle the visibility of the global loading overlay.

### 3. Integrated Loading Transitions
- **[MODIFY] [LoginFragment.kt](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/java/com/example/homework2/ui/fragments/auth/LoginFragment.kt)**: Show loading for 1-2 seconds when the "Login" button is clicked before navigating.
- **[MODIFY] [StartKycFragment.kt](file:///C:/Users/crist/AndroidStudioProjects/homework2/app/src/main/java/com/example/homework2/ui/fragments/kyc/StartKycFragment.kt)** & others: Add brief loading states when "submitting" or "continuing" to simulate background processing.

## Verification Plan

### Manual Verification
- **Logout**: Go to "More", click "Logout", verify the confirmation screen appears, and that both "Log out" and "Cancel" work correctly.
- **Loading**: Observe the loading spinner when:
    - The app first launches.
    - Clicking "Login".
    - Progressing through KYC steps.
- **Visuals**: Ensure the loading overlay is correctly centered and doesn't flicker unnecessarily.

## User Review Required

> [!IMPORTANT]
> The Logout screen will be a dedicated Fragment instead of a Dialog to perfectly match the full-screen layout shown in the design (Screen 12).

> [!TIP]
> I will use a short `delay()` in the Kotlin code to simulate the loading process, making the UI transitions feel more intentional and fluid.

Does this plan to add the Logout screen and the global loading system work for you?
