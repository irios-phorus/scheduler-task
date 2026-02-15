package com.aiven.scheduler.config

import org.springframework.stereotype.Component
import java.net.InetAddress

@Component
class InstanceId {
    val value: String = "${InetAddress.getLocalHost().hostName}-${ProcessHandle.current().pid()}"
}
