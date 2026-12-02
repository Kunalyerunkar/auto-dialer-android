package com.autodialer.helper

data class Contact(
    val id: Long,
    val name: String,
    val phone: String,
    val status: String = "Pending"
)
