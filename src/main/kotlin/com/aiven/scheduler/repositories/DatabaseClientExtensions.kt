package com.aiven.scheduler.repositories

import org.springframework.r2dbc.core.DatabaseClient

fun <T : Any> DatabaseClient.GenericExecuteSpec.bindOrNull(
    name: String, value: T?, type: Class<T>,
): DatabaseClient.GenericExecuteSpec =
    if (value != null) bind(name, value) else bindNull(name, type)
