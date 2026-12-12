package com.example.util

object StringsL10n {
    fun tabHome(lang: String) = when (lang) {
        "es" -> "Inicio"
        "fr" -> "Accueil"
        else -> "Home"
    }

    fun tabExplore(lang: String) = when (lang) {
        "es" -> "Explorar"
        "fr" -> "Explorer"
        else -> "Explore"
    }

    fun tabCreate(lang: String) = when (lang) {
        "es" -> "Crear"
        "fr" -> "Créer"
        else -> "Create"
    }

    fun tabChat(lang: String) = when (lang) {
        "es" -> "Chat"
        "fr" -> "Messages"
        else -> "Chat"
    }

    fun tabProfile(lang: String) = when (lang) {
        "es" -> "Perfil"
        "fr" -> "Profil"
        else -> "Profile"
    }

    fun offlineBanner(lang: String) = when (lang) {
        "es" -> "Sin conexión a internet. Algunas funciones pueden estar limitadas."
        "fr" -> "Hors ligne. Certaines fonctionnalités peuvent être limitées."
        else -> "No internet connection. Cloud sync will resume automatically when online."
    }

    fun forYou(lang: String) = when (lang) {
        "es" -> "Para ti"
        "fr" -> "Pour vous"
        else -> "For You"
    }

    fun following(lang: String) = when (lang) {
        "es" -> "Siguiendo"
        "fr" -> "Abonnements"
        else -> "Following"
    }

    fun friends(lang: String) = when (lang) {
        "es" -> "Amigos"
        "fr" -> "Amis"
        else -> "Friends"
    }

    fun trending(lang: String) = when (lang) {
        "es" -> "Tendencias"
        "fr" -> "Tendances"
        else -> "Trending"
    }

    fun reels(lang: String) = when (lang) {
        "es" -> "Reels"
        "fr" -> "Reels"
        else -> "Reels"
    }
}
