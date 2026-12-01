package logistica.juncan.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Tareas periódicas (p. ej. la transferencia al transportista tras el retraso de la entrega). */
@Configuration
@EnableScheduling
class SchedulingConfig {
}
