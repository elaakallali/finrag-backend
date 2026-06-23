package com.talan.finrag;

import com.talan.finrag.config.ParserProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(ParserProperties.class)
public class FinragApplication {

	public static void main(String[] args) {
		SpringApplication.run(FinragApplication.class, args);
	}

}
