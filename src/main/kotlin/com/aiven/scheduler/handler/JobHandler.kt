package com.aiven.scheduler.handler

interface JobHandler {
    val type: String
    suspend fun execute(payload: String)
}
