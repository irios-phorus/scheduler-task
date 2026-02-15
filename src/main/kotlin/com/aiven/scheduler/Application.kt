package com.aiven.scheduler

import com.aiven.scheduler.config.PollerConfig
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.boot.runApplication

@SpringBootApplication
@EnableConfigurationProperties(PollerConfig::class)
class Application

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}
