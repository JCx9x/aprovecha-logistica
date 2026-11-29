package logistica.juncan;

import org.springframework.boot.SpringApplication;

public class TestJuncanApplication {

	public static void main(String[] args) {
		SpringApplication.from(JuncanApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
