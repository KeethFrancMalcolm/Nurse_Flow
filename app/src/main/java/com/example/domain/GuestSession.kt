package com.example.domain

fun interface GuestSession {
    suspend fun ownerId(): String
}
