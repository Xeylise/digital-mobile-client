package com.example.homework2.ui.navigation

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object LoginError : Screen("login_error")
    object EmailValidation : Screen("email_validation")
    object ForgotPassword : Screen("forgot_password")
    object EmailSent : Screen("email_sent")
    object Main : Screen("main") // This will host Home, Bets, Profile, More
    object StartKYC : Screen("start_kyc")
    object UploadID : Screen("upload_id")
    object ProofOfAddress : Screen("proof_of_address")
    object DocumentsSent : Screen("documents_sent")
    object VerificationStatus : Screen("verification_status")
}

sealed class BottomBarScreen(val route: String, val title: String, val icon: Int) {
    object Home : BottomBarScreen("home", "Home", 0) // Placeholder icon ids
    object Bets : BottomBarScreen("bets", "Bets", 0)
    object Profile : BottomBarScreen("profile", "Profile", 0)
    object More : BottomBarScreen("more", "More", 0)
}
