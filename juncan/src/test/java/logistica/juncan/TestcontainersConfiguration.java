package logistica.juncan;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL con PostGIS en Docker para tests y para {@link TestJuncanApplication}.
 * Si se define la variable {@code DB_URL}, se usa esa base de datos en su lugar.
 */
@TestConfiguration(proxyBeanMethods = false)
@ConditionalOnExpression("'${DB_URL:}'.isEmpty()")
class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		// La migración V1 necesita PostGIS: misma versión que en RDS.
		return new PostgreSQLContainer(DockerImageName.parse("postgis/postgis:16-3.5")
				.asCompatibleSubstituteFor("postgres"));
	}

}
