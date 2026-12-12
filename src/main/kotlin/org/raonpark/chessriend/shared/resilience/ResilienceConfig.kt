package org.raonpark.chessriend.shared.resilience

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@Configuration
@EnableConfigurationProperties(InfraStoreProperties::class)
class ResilienceConfig {

    @Bean
    fun systemClock(): Clock = Clock.systemUTC()
}
